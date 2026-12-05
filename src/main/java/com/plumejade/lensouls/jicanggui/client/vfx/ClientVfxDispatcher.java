package com.plumejade.lensouls.jicanggui.client.vfx;

import com.plumejade.lensouls.jicanggui.entity.FakeDebrisEntity;
import com.plumejade.lensouls.jicanggui.network.BossVfxPayload;
import com.plumejade.lensouls.jicanggui.network.TelegraphZonePayload;
import com.plumejade.lensouls.jicanggui.network.VfxKind;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * 客户端特效总控调度中心：接收服务端网络包，精准分发至
 * GLSL 世界渲染器、Photon 2 粒子桥、骨骼残影、无损假方块、定向震屏与全屏斩击闪线！
 */
public final class ClientVfxDispatcher {

    // 定向震屏状态
    private static long shakeStartNanos;
    private static float shakeDurationSec;
    private static float shakeStrength;

    // 全屏断首/奥义斩击闪线覆盖层状态
    private static long screenCutStartNanos;
    private static float screenCutDurationSec;
    private static int screenCutColor = 0xFFFF1E38;

    private ClientVfxDispatcher() {
    }

    public static void handleVfx(BossVfxPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;

        VfxKind kind = payload.kind();
        Vec3 pos = payload.pos();

        switch (kind) {
            case CAMERA_SHAKE -> triggerCameraShake(pos, payload.scale(), payload.durationTicks());
            case BEHEAD_SCREEN_CUT -> {
                screenCutStartNanos = System.nanoTime();
                screenCutDurationSec = Math.max(0.35F, payload.durationTicks() / 20.0F);
                screenCutColor = payload.color() != 0 ? payload.color() : 0xFFFF1E38;
                triggerCameraShake(pos, 1.35F, 16);
            }
            case GEO_AFTERIMAGE -> GeoAfterimageManager.add(pos, payload.yaw(), payload.color(), payload.durationTicks());
            case DEBRIS_RING -> spawnDebris(level, pos, payload.yaw(), payload.scale(), false);
            case DEBRIS_CONE -> spawnDebris(level, pos, payload.yaw(), payload.scale(), true);
            case SLASH_ARC_EMERALD -> {
                JicangguiWorldVfx.addSlashWave(pos, payload.yaw(), payload.pitch(), payload.scale(), 0.0F, 195.0F, payload.durationTicks());
                PhotonVfxBridge.play(level, pos, payload.yaw(), payload.pitch(), kind, payload.scale(), payload.color(), payload.durationTicks());
            }
            case SLASH_ARC_MAGMA -> {
                JicangguiWorldVfx.addSlashWave(pos, payload.yaw(), payload.pitch(), payload.scale(), 1.0F, 225.0F, payload.durationTicks());
                PhotonVfxBridge.play(level, pos, payload.yaw(), payload.pitch(), kind, payload.scale(), payload.color(), payload.durationTicks());
            }
            case COLOSSAL_SLASH_WAVE -> {
                // 双层交错超宽巨刃斩弧（核心焰弧 + 稍偏移气浪弧，极致张力！）
                JicangguiWorldVfx.addSlashWave(pos, payload.yaw(), payload.pitch(), payload.scale(), 1.0F, 265.0F, payload.durationTicks());
                JicangguiWorldVfx.addSlashWave(pos.add(0, 0.25D, 0), payload.yaw() + 14.0F, payload.pitch() * 0.6F,
                        payload.scale() * 1.12F, 1.0F, 240.0F, payload.durationTicks() + 3);
                PhotonVfxBridge.play(level, pos, payload.yaw(), payload.pitch(), kind, payload.scale(), payload.color(), payload.durationTicks());
            }
            case IGNI_FLAME_JET -> {
                JicangguiWorldVfx.addBurst(kind, pos, payload.yaw(), payload.pitch(), payload.scale(), payload.color(), payload.durationTicks());
                PhotonVfxBridge.play(level, pos, payload.yaw(), payload.pitch(), kind, payload.scale(), payload.color(), payload.durationTicks());
                spawnIgniEmbers(level, pos, payload.yaw(), payload.pitch(), payload.scale());
            }
            default -> {
                JicangguiWorldVfx.addBurst(kind, pos, payload.yaw(), payload.pitch(), payload.scale(), payload.color(), payload.durationTicks());
                PhotonVfxBridge.play(level, pos, payload.yaw(), payload.pitch(), kind, payload.scale(), payload.color(), payload.durationTicks());
            }
        }
    }

    public static void handleTelegraph(TelegraphZonePayload payload) {
        if (payload.isFadeOut()) {
            JicangguiWorldVfx.fadeOutTelegraph(payload.zoneId());
        } else {
            JicangguiWorldVfx.addTelegraph(payload);
        }
    }

    private static void triggerCameraShake(Vec3 sourcePos, float strength, int durationTicks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        double dist = mc.player.position().distanceTo(sourcePos);
        if (dist > 36.0D) return;
        float atten = (float) Math.max(0.15D, 1.0D - dist / 36.0D);
        float eff = strength * atten;
        if (eff >= shakeStrength * 0.5F || (System.nanoTime() - shakeStartNanos) / 1.0E9F > shakeDurationSec) {
            shakeStartNanos = System.nanoTime();
            shakeDurationSec = Math.max(0.25F, durationTicks / 20.0F);
            shakeStrength = Math.min(2.4F, eff);
        }
    }

    public static float[] sampleCameraShakeOffsets() {
        if (shakeStrength <= 0.001F || shakeDurationSec <= 0.0F) return null;
        float elapsed = (System.nanoTime() - shakeStartNanos) / 1.0E9F;
        if (elapsed >= shakeDurationSec) {
            shakeStrength = 0.0F;
            return null;
        }
        float env = (1.0F - elapsed / shakeDurationSec);
        env = env * env;
        float amp = shakeStrength * env * 2.8F;
        float dyaw = (float) (Math.sin(elapsed * 58.0D) * amp);
        float dpitch = (float) (Math.cos(elapsed * 49.0D) * amp * 0.85F);
        float droll = (float) (Math.sin(elapsed * 67.0D + 1.1D) * amp * 1.15F);
        return new float[]{dyaw, dpitch, droll};
    }

    public static float getScreenCutProgress() {
        if (screenCutDurationSec <= 0.0F) return -1.0F;
        float p = (System.nanoTime() - screenCutStartNanos) / 1.0E9F / screenCutDurationSec;
        if (p >= 1.0F) {
            screenCutDurationSec = 0.0F;
            return -1.0F;
        }
        return p;
    }

    public static int getScreenCutColor() {
        return screenCutColor;
    }

    private static void spawnDebris(ClientLevel level, Vec3 center, float yawDeg, float scale, boolean cone) {
        int count = Math.min(22, Math.max(8, (int) (10 * scale)));
        var rand = level.random;
        double baseYaw = Math.toRadians(yawDeg + 90.0D);
        for (int i = 0; i < count; i++) {
            double ang = cone
                    ? baseYaw + (rand.nextDouble() - 0.5D) * Math.toRadians(100.0D)
                    : (Math.PI * 2.0D * i / count) + (rand.nextDouble() - 0.5D) * 0.35D;
            double r = (0.5D + rand.nextDouble() * 1.6D) * Math.min(2.0D, scale);
            Vec3 spawn = new Vec3(center.x + Math.cos(ang) * r, center.y + 0.15D, center.z + Math.sin(ang) * r);
            BlockState ground = FakeDebrisEntity.sampleGround(level, spawn);
            double spd = (0.14D + rand.nextDouble() * 0.24D) * Math.min(1.6D, scale);
            Vec3 vel = new Vec3(Math.cos(ang) * spd, 0.34D + rand.nextDouble() * 0.30D, Math.sin(ang) * spd);
            FakeDebrisEntity debris = FakeDebrisEntity.createClient(level, spawn, vel, ground, 22 + rand.nextInt(14));
            level.addEntity(debris);
        }
    }

    /** 掐脖喷火补充原版炽热火星、熔岩滴与热烟，确保任意光影/无 Photon 环境下都有强烈包裹灼烧感。 */
    private static void spawnIgniEmbers(ClientLevel level, Vec3 origin, float yawDeg, float pitchDeg, float scale) {
        double yRad = Math.toRadians(yawDeg);
        double pRad = Math.toRadians(pitchDeg);
        double cosP = Math.cos(pRad);
        Vec3 fwd = new Vec3(-Math.sin(yRad) * cosP, -Math.sin(pRad), Math.cos(yRad) * cosP).normalize();
        Vec3 victimBody = origin.add(fwd.scale(0.42D * scale)).add(0.0D, -0.25D, 0.0D);
        var rand = level.random;

        // 1. 沿喷流高速喷出的火焰粒子
        for (int i = 0; i < 10; i++) {
            double jitter = 0.28D * scale;
            double px = origin.x + (rand.nextDouble() - 0.5D) * jitter;
            double py = origin.y + (rand.nextDouble() - 0.5D) * jitter;
            double pz = origin.z + (rand.nextDouble() - 0.5D) * jitter;
            double spd = 0.24D + rand.nextDouble() * 0.28D;
            level.addParticle(ParticleTypes.FLAME, px, py, pz,
                    fwd.x * spd + (rand.nextDouble() - 0.5D) * 0.14D,
                    fwd.y * spd + (rand.nextDouble() - 0.3D) * 0.14D,
                    fwd.z * spd + (rand.nextDouble() - 0.5D) * 0.14D);
        }
        // 2. 环绕玩家全身卷起的炽热火舌与熔岩火星
        for (int i = 0; i < 8; i++) {
            double ang = rand.nextDouble() * Math.PI * 2.0D;
            double r = (0.35D + rand.nextDouble() * 0.55D) * scale;
            double px = victimBody.x + Math.cos(ang) * r;
            double py = victimBody.y + (rand.nextDouble() - 0.45D) * 1.35D;
            double pz = victimBody.z + Math.sin(ang) * r;
            // 切向螺旋 + 上升热气流
            double tx = -Math.sin(ang) * 0.14D;
            double tz = Math.cos(ang) * 0.14D;
            level.addParticle(i % 2 == 0 ? ParticleTypes.FLAME : ParticleTypes.SMALL_FLAME,
                    px, py, pz, tx, 0.10D + rand.nextDouble() * 0.12D, tz);
        }
        for (int i = 0; i < 3; i++) {
            double px = victimBody.x + (rand.nextDouble() - 0.5D) * 0.75D;
            double py = victimBody.y + (rand.nextDouble() - 0.3D) * 1.10D;
            double pz = victimBody.z + (rand.nextDouble() - 0.5D) * 0.75D;
            level.addParticle(ParticleTypes.LAVA, px, py, pz, 0.0D, 0.05D, 0.0D);
        }
        level.addParticle(ParticleTypes.SMOKE,
                victimBody.x + (rand.nextDouble() - 0.5D) * 0.5D,
                victimBody.y + 0.75D,
                victimBody.z + (rand.nextDouble() - 0.5D) * 0.5D,
                fwd.x * 0.08D, 0.14D, fwd.z * 0.08D);
    }

    public static void reset() {
        JicangguiWorldVfx.clear();
        GeoAfterimageManager.clear();
        shakeStrength = 0.0F;
        screenCutDurationSec = 0.0F;
    }
}

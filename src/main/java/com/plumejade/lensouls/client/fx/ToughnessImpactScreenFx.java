package com.plumejade.lensouls.client.fx;

import com.plumejade.lensouls.boss.ToughnessFeedbackPacket;
import com.plumejade.lensouls.sound.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 削韧受拍反馈分派器（已彻底移除旧破防放射模糊、速度线与 RGB 频闪全屏后处理）。
 * <p>
 * <ul>
 *   <li>世界特效（菱形核心爆出电流/血丝 + Photon 2 微粒）：所有追踪者可见；</li>
 *   <li>镜头震动：仅当 {@code shooterEntityId == 本地玩家}，且紫态/定身受拍不震。</li>
 * </ul>
 */
public final class ToughnessImpactScreenFx {

    private static long lastShutter;

    private static final class Shutter implements ScreenFxEffect {
        private final int id;
        private final float strength;
        private float age;

        Shutter(int id, float gold) {
            this.id = id;
            this.strength = 0.56F + 0.44F * gold;
        }

        public boolean update(float dt) {
            age += dt;
            return age < 0.32F;
        }

        public void apply(ScreenFxManager.State state) {
            ClientLevel level = Minecraft.getInstance().level;
            Entity target = level == null ? null : level.getEntity(id);
            if (target == null || state.shutterPower >= strength) return;
            float[] p = ScreenProjector.project(WorldFx.position(target).add(0, target.getBbHeight() * 0.5, 0));
            if (p[2] < 0.5F || p[0] < 0 || p[0] > 1 || p[1] < 0 || p[1] > 1) return;
            state.shutterX = p[0];
            state.shutterY = p[1];
            state.shutterPhase = age / 0.32F;
            state.shutterPower = strength;
        }
    }

    private ToughnessImpactScreenFx() {
    }

    public static void trigger(int entityId, int shooterEntityId, byte hitKind, float power, float gold) {
        float effectiveGold = (hitKind == ToughnessFeedbackPacket.KIND_GOLD) ? gold : 0.0F;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level != null) {
            Entity target = level.getEntity(entityId);
            if (target != null) {
                if (hitKind == ToughnessFeedbackPacket.KIND_GOLD || hitKind == ToughnessFeedbackPacket.KIND_BREAK) {
                    SoundEvent sound = hitKind == ToughnessFeedbackPacket.KIND_BREAK
                            ? ModSounds.TOUGHNESS_BREAK.get() : ModSounds.TOUGHNESS_GOLD.get();
                    // 拍摄者用相对声源，旁观者保留目标处的空间定位。两条路径互斥。
                    if (mc.player != null && shooterEntityId == mc.player.getId()) {
                        mc.getSoundManager().play(new SimpleSoundInstance(sound.getLocation(), SoundSource.PLAYERS,
                                1.0F, 1.0F, SoundInstance.createUnseededRandom(), false, 0,
                                SoundInstance.Attenuation.NONE, 0.0, 0.0, 0.0, true));
                    } else {
                        level.playLocalSound(target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                                sound, SoundSource.PLAYERS, 1.0F, 1.0F, false);
                    }
                }
                // 若同一拍同时触发「韧性清空」与「时间定格」：优先挂载时停蓝色爆发，跳过本次红色爆裂避免红蓝叠糊；
                // 核心仍记录破定态，待时停蓝态 2.4s 褪去后自动平滑过渡到红破定接管。
                boolean freezeTakesPriority = hitKind == ToughnessFeedbackPacket.KIND_BREAK
                        && com.plumejade.lensouls.ability.client.ClientFreezeCache.isFrozen(entityId);
                if (!freezeTakesPriority) {
                    WorldFxBursts.toughnessCoreBurst(level, target, hitKind, power, effectiveGold);
                    Vec3 center = WorldFx.position(target).add(0, target.getBbHeight() * 0.50, 0);
                    float span = (float) Math.sqrt(target.getBbWidth() * target.getBbWidth()
                            + target.getBbHeight() * target.getBbHeight());
                    float scale = Math.max(0.62F, Math.min(3.60F, span / 1.90F));
                    CameraPhotonBridge.playToughnessBurst(level, center, hitKind, scale, power);
                }
                ToughnessCoreRenderer.notifyHit(entityId, hitKind, power);
            }
        }

        if (mc.player != null && (shooterEntityId < 0 || shooterEntityId == mc.player.getId())) {
            CameraShake.trigger(hitKind, power);
            if (effectiveGold > 0F && shooterEntityId == mc.player.getId()) {
                ScreenFxManager.push(new Shutter(entityId, effectiveGold));
                long now = System.nanoTime();
                if (lastShutter == 0L || now - lastShutter > 155_000_000L) {
                    lastShutter = now;
                    mc.player.playSound(ModSounds.LEVEL2_STAFF_CAMERA_SHOT.get(),
                            0.16F, 0.82F);
                    mc.player.playSound(net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_HIT, 0.22F, 1.18F);
                }
            }
        }
    }

    public static void trigger(boolean stun) {
        CameraShake.trigger(stun);
    }

    public static void reset() {
        lastShutter = 0L;
        CameraShake.reset();
    }
}

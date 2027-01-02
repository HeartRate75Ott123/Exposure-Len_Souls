package com.plumejade.lensouls.combat.vfx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.plumejade.lensouls.client.fx.ElementGpuParticles;
import com.plumejade.lensouls.combat.ronin.client.RoninClientHud;
import com.plumejade.lensouls.combat.xuyushi.GuardTimerPacket;
import com.plumejade.lensouls.combat.xuyushi.XuYuShiShaders;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.plumejade.lensouls.combat.vfx.CombatArtsFxPacket.*;
import static com.plumejade.lensouls.combat.vfx.CombatMotion.ease;

/**
 * 「虚与实」与「浪人剑技」世界空间 3D 体积与多着色器渲染器（AFTER_LEVEL，Iris 兼容）。
 * - combat_slash:  饱满 3D 弯曲哥特厚刃（恢复 578058d 基线）
 * - combat_volume: 3D 流体锥管 / 菲涅尔薄晶弧盾 / 360° 有机裂解爆裂穹壳 / 贴身流气膜
 * - combat_sigil:  地面与碰撞面撕裂冲击波 / 向心聚压螺旋气旋 / 音爆压缩环 / 精准斜斩切痕
 * - combat_flow:   双频滚动风噪连续丝带（迅击疾行、突进残带、剑气与飞弹尾迹）
 */
@OnlyIn(Dist.CLIENT)
public final class CombatArtsWorldRenderer {
    private static final int RED = 0xE82448;
    private static final int RED_HOT = 0xFF8C66;
    private static final int ICE = 0x42D4FF;
    private static final int GOLD = 0xFFB82E;
    private static final int STEEL = 0x9EC8E4;
    private static final int BRONZE = 0xB87E4C;
    private static final int WIND = 0x3EECE8;

    private static final float PAL_CRIMSON = 0f;
    private static final float PAL_ICE = 1f;
    private static final float PAL_GOLD = 2f;
    private static final float PAL_SWIFT = 3f;
    private static final float PAL_STEEL = 4f;

    private static final float VOL_TUBE = 0f;
    private static final float VOL_SHIELD = 1f;
    private static final float VOL_RUPTURE = 2f;
    private static final float VOL_VEIL = 3f;

    private static final float SIG_SHOCK = 0f;
    private static final float SIG_VORTEX = 1f;
    private static final float SIG_RING = 2f;
    private static final float SIG_CUT = 3f;

    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final List<Burst> bursts = new ArrayList<>();
    private static final Map<Integer, Aura> auras = new HashMap<>();
    private static final Map<Integer, Trail> trails = new HashMap<>();

    private CombatArtsWorldRenderer() {}

    private static final class Burst {
        final CombatArtsFxPacket event;
        final Vec3 origin;
        final Vec3 dir;
        final double born;
        final float duration;
        int sparkStep;

        Burst(CombatArtsFxPacket event, Vec3 origin, Vec3 dir, double born, float duration) {
            this.event = event;
            this.origin = origin;
            this.dir = dir;
            this.born = born;
            this.duration = duration;
        }
    }

    private static final class Aura {
        final GuardTimerPacket[] timers = new GuardTimerPacket[4];
        CombatArtsFxPacket stance;
        double released = Double.POSITIVE_INFINITY;
        float charge;
        float gold;
        double lastSwitch = -100;
        double parry = -100;
        double opened = -100;
        double activated = -100;
        double redHit = -100;
        double redActivate = -100;
        double blueDrHit = -100;
        double rangedDeploy = -100;

        float remaining(int kind, double tick) {
            GuardTimerPacket timer = timers[kind];
            if (timer == null || timer.duration() <= 0) return 0;
            return Mth.clamp((float) ((timer.endTick() - tick) / timer.duration()), 0, 1);
        }

        float envelope(int kind, double tick) {
            GuardTimerPacket timer = timers[kind];
            if (timer == null || timer.duration() <= 0) return 0;
            double left = timer.endTick() - tick;
            return ease((float) Math.min(left / 3.0, (timer.duration() - left) / 1.5));
        }

        boolean expired(double tick) {
            if (tick - released >= 4.5) stance = null;
            double last = Math.max(Math.max(lastSwitch, parry),
                    Math.max(Math.max(activated, redHit),
                            Math.max(Math.max(redActivate, blueDrHit), rangedDeploy)));
            if (stance != null || tick - last < 14) return false;
            for (GuardTimerPacket timer : timers) {
                if (timer != null && timer.endTick() + 8 > tick) return false;
            }
            return true;
        }
    }

    public static void clear() {
        bursts.clear();
        auras.clear();
        trails.clear();
        com.plumejade.lensouls.combat.xuyushi.ParryDistortScreenFx.clear();
    }

    public static boolean wantsRender() {
        return !bursts.isEmpty() || !auras.isEmpty() || !trails.isEmpty();
    }

    public static void timer(GuardTimerPacket timer) {
        Aura aura = auras.computeIfAbsent(timer.actorId(), key -> new Aura());
        aura.timers[timer.kind()] = timer;
    }

    public static float remaining(int actor, int kind, double tick) {
        Aura aura = auras.get(actor);
        return aura == null ? 0 : aura.remaining(kind, tick);
    }

    public static float envelope(int actor, int kind, double tick) {
        Aura aura = auras.get(actor);
        return aura == null ? 0 : aura.envelope(kind, tick);
    }

    public static float parryStanceAlpha(int actor, double tick) {
        Aura aura = auras.get(actor);
        return aura == null ? 0 : aura.envelope(GuardTimerPacket.PARRY, tick);
    }

    public static float parryStanceRenderAlpha(int actor, double tick) {
        Aura aura = auras.get(actor);
        if (aura == null) return 0f;
        GuardTimerPacket timer = aura.timers[GuardTimerPacket.PARRY];
        if (timer == null || timer.duration() <= 0) return 0f;
        double left = timer.endTick() - tick;
        double elapsed = timer.duration() - left;
        if (left <= 0.0 || elapsed < 0.0) return 0f;
        float enter = ease((float) (elapsed / 0.4));
        float exit = ease((float) (left / 3.6));
        return Math.min(enter, exit);
    }

    public static float parryExitProgress(int actor, double tick) {
        Aura aura = auras.get(actor);
        if (aura == null) return 0f;
        GuardTimerPacket timer = aura.timers[GuardTimerPacket.PARRY];
        if (timer == null || timer.duration() <= 0) return 0f;
        double left = timer.endTick() - tick;
        if (left <= 0.0) return 1f;
        if (left >= 3.6) return 0f;
        return Mth.clamp((float) (1.0 - left / 3.6), 0f, 1f);
    }

    public static float parryDeployProgress(int actor, double tick) {
        Aura aura = auras.get(actor);
        if (aura == null || aura.opened < 0.0) return 0f;
        double age = tick - aura.opened;
        if (age < 0.0) return 0f;
        return age >= 3.6 ? 1f : (float) (age / 3.6);
    }

    /** 中央弹反力场入场动感缩放曲线：紧凑爆发撑开 (0.20 -> 1.18) 后弹性回落锁稳 (1.18 -> 1.00)。 */
    public static float parryDeployScale(float dep) {
        float d = Mth.clamp(dep, 0f, 1f);
        if (d < 0.55f) {
            float k = d / 0.55f;
            return 0.20f + 0.98f * (1f - (1f - k) * (1f - k) * (1f - k));
        }
        float k = (d - 0.55f) / 0.45f;
        return 1.18f - 0.18f * ease(k);
    }

    public static float parrySuccessProgress(int actor, double tick) {
        Aura aura = auras.get(actor);
        if (aura == null || aura.parry < aura.opened) return -1f;
        double age = tick - aura.parry;
        return age >= 0.0 && age < 14.8 ? (float) (age / 14.8) : -1f;
    }

    public static float rangedDeployProgress(int actor, double tick) {
        Aura aura = auras.get(actor);
        if (aura == null) return -1f;
        double age = tick - aura.rangedDeploy;
        return age >= 0.0 && age < 10.4 ? (float) (age / 10.4) : -1f;
    }

    public static float redHitPulse(int actor, double tick) {
        Aura aura = auras.get(actor);
        if (aura == null) return 0f;
        float age = (float) (tick - aura.redHit);
        if (age < 0f || age >= 5.5f) return 0f;
        return ease(age / 0.65f) * ease(1f - age / 5.5f);
    }

    public static float redActivatePulse(int actor, double tick) {
        Aura aura = auras.get(actor);
        if (aura == null) return 0f;
        float age = (float) (tick - aura.redActivate);
        if (age < 0f || age >= 8.0f) return 0f;
        return ease(age / 0.75f) * ease(1f - age / 8.0f);
    }

    public static float blueDrRippleProgress(int actor, double tick) {
        Aura aura = auras.get(actor);
        if (aura == null) return 0f;
        double age = tick - aura.blueDrHit;
        return age >= 0.0 && age < 7.5 ? (float) (age / 7.5) : 0f;
    }

    public static float blueDeployPulse(int actor, double tick) {
        Aura aura = auras.get(actor);
        if (aura == null) return 0f;
        double start = Math.max(aura.rangedDeploy, aura.parry);
        float age = (float) (tick - start);
        if (age < 0f || age >= 9.0f) return 0f;
        return ease(age / 0.75f) * ease(1f - age / 9.0f);
    }

    public static float pulse(int actor, int kind, double tick) {
        Aura aura = auras.get(actor);
        if (aura == null) return 0;
        double start = switch (kind) {
            case KIND_SWITCH -> aura.lastSwitch;
            case KIND_XYS_BLUE_PARRY_SUCCESS -> aura.parry;
            default -> aura.activated;
        };
        float age = (float) (tick - start);
        return ease(age / 0.75f) * ease(1 - age / 7f);
    }

    public static void accept(CombatArtsFxPacket p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        double now = mc.level.getGameTime() + mc.getTimer().getGameTimeDeltaPartialTick(false);
        boolean self = p.actorId() == mc.player.getId();
        Vec3 pos = new Vec3(p.x(), p.y(), p.z());
        Vec3 dir = new Vec3(p.dx(), p.dy(), p.dz());
        dir = dir.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : dir.normalize();
        Aura aura = auras.computeIfAbsent(p.actorId(), key -> new Aura());
        boolean nearCam = self || mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(pos) < 576.0;

        float duration;
        switch (p.kind()) {
            case KIND_RONIN_STANCE_ENTER, KIND_RONIN_RESUME -> {
                aura.stance = p;
                aura.released = Double.POSITIVE_INFINITY;
                return;
            }
            case KIND_RONIN_EXIT -> {
                aura.released = now;
                return;
            }
            case KIND_SWITCH -> {
                bursts.removeIf(b -> b.event.kind() == KIND_XYS_RED_WINDUP && b.event.actorId() == p.actorId());
                aura.lastSwitch = now;
                duration = 0.22f;
            }
            case KIND_XYS_RED_WINDUP -> {
                bursts.removeIf(b -> b.event.kind() == KIND_XYS_RED_WINDUP && b.event.actorId() == p.actorId());
                if (p.scale() <= 0.01f) return;
                duration = Mth.clamp(p.scale(), 0.08f, 0.45f);
            }
            case KIND_XYS_BLUE_PARRY_STANCE -> {
                aura.opened = now;
                if (self) com.plumejade.lensouls.combat.xuyushi.ParryDistortScreenFx.triggerStance(p.actorId(), pos);
                return;
            }
            case KIND_XYS_BLUE_PARRY_SUCCESS -> {
                aura.parry = now;
                aura.activated = now;
                if (self) com.plumejade.lensouls.combat.xuyushi.ParryDistortScreenFx.triggerSuccess(p.actorId(), pos);
                duration = 0.74f;
                if (nearCam) {
                    Vector3f fwd = dir.toVector3f();
                    ElementGpuParticles.spawnBladeSwingSparks(pos, computeRight(fwd), fwd, 1, 1.35f);
                }
            }
            case KIND_XYS_RED_BUFF_ACTIVATE -> {
                aura.activated = now;
                aura.redActivate = now;
                return;
            }
            case KIND_XYS_BLUE_RANGED_GUARD -> {
                aura.activated = now;
                aura.rangedDeploy = now;
                return;
            }
            case KIND_XYS_RED_MELEE_WAVE -> {
                bursts.removeIf(b -> b.event.kind() == KIND_XYS_RED_WINDUP && b.event.actorId() == p.actorId());
                duration = 0.50f;
                if (nearCam) {
                    Vector3f fwd = dir.toVector3f();
                    ElementGpuParticles.spawnBladeSwingSparks(pos, computeRight(fwd), fwd, 0, 1.25f);
                }
            }
            case KIND_XYS_RED_BOW_BEAM -> {
                bursts.removeIf(b -> b.event.kind() == KIND_XYS_RED_WINDUP && b.event.actorId() == p.actorId());
                duration = 0.36f;
                if (nearCam) {
                    Vector3f fwd = dir.toVector3f();
                    ElementGpuParticles.spawnBladeStabSparks(pos, fwd, computeRight(fwd), 0, 1.35f);
                }
            }
            case KIND_XYS_RED_GUN_LAUNCH -> {
                bursts.removeIf(b -> b.event.kind() == KIND_XYS_RED_WINDUP && b.event.actorId() == p.actorId());
                duration = 0.62f;
            }
            case KIND_XYS_RED_GUN_EXPLODE -> {
                bursts.removeIf(b -> b.event.kind() == KIND_XYS_RED_GUN_LAUNCH && b.event.actorId() == p.actorId());
                duration = 0.48f;
                if (nearCam) {
                    Vector3f fwd = dir.toVector3f();
                    Vector3f r = computeRight(fwd);
                    ElementGpuParticles.spawnHitSplash(pos, r, fwd, 0, 1.55f);
                }
            }
            case KIND_RONIN_POWER_SLASH, KIND_RONIN_SWIFT_SLASH -> {
                boolean swift = p.kind() == KIND_RONIN_SWIFT_SLASH;
                duration = swift ? 0.42f : p.extra() > 0 ? 0.56f : 0.46f;
                if (nearCam) {
                    Vector3f fwd = dir.toVector3f();
                    ElementGpuParticles.spawnBladeSwingSparks(pos, computeRight(fwd), fwd,
                            swift ? 1 : (p.extra() > 0 ? 2 : 1),
                            swift ? 1.45f : (p.extra() > 0 ? 1.85f : 1.15f));
                }
            }
            case KIND_RONIN_HIT -> {
                duration = p.extra() == 1 ? 0.44f : 0.28f;
                if (nearCam) {
                    Vector3f fwd = dir.toVector3f();
                    Vector3f r = computeRight(fwd);
                    int el = p.extra() == 1 ? 2 : (p.extra() == 2 ? 1 : 4);
                    ElementGpuParticles.spawnHitSplash(pos, r, fwd, el, p.extra() == 1 ? 1.65f : 1.05f);
                }
            }
            case KIND_XYS_HIT -> {
                boolean isBow = Math.round(p.extra()) == XYS_HIT_BOW;
                if (isBow) {
                    duration = 0.40f;
                    if (nearCam) {
                        Vector3f fwd = dir.toVector3f();
                        Vector3f r = computeRight(fwd);
                        ElementGpuParticles.spawnBladeStabSparks(pos.add(dir.scale(0.32)), fwd, r, 0, 1.55f);
                        ElementGpuParticles.spawnHitSplash(pos, r, fwd, 0, 1.25f);
                    }
                } else {
                    int seg = Math.max(1, Math.min(3, Math.round(p.scale())));
                    duration = seg >= 3 ? 0.42f : 0.36f;
                    if (nearCam) {
                        Vector3f fwd = dir.toVector3f();
                        Vector3f r = computeRight(fwd);
                        ElementGpuParticles.spawnHitSplash(pos, r, fwd, 0, 1.35f + 0.14f * seg);
                        ElementGpuParticles.spawnBladeSwingSparks(pos, r, fwd, 0, 1.18f + 0.12f * seg);
                    }
                }
            }
            case KIND_XYS_RED_BUFF_HIT -> {
                aura.redHit = now;
                duration = 0.30f;
                if (nearCam) {
                    Vector3f fwd = dir.toVector3f();
                    ElementGpuParticles.spawnHitSplash(pos, computeRight(fwd), fwd, 0, 1.10f);
                }
            }
            case KIND_COUNTER -> {
                duration = 0.32f;
                if (nearCam) {
                    Vec3 hitPos = pos.add(dir.scale(p.scale()));
                    Vector3f fwd = dir.toVector3f();
                    ElementGpuParticles.spawnHitSplash(hitPos, computeRight(fwd), fwd, 1, 1.20f);
                }
            }
            case KIND_RONIN_POWER_PERFECT_PING -> duration = 0.22f;
            case KIND_RONIN_STANCE_BREAK -> duration = 0.36f;
            case KIND_XYS_BLUE_DR_HIT -> {
                aura.blueDrHit = now;
                duration = 0.30f;
            }
            default -> {
                return;
            }
        }

        if (bursts.size() >= 128) bursts.remove(0);
        boolean moving = p.kind() == KIND_XYS_RED_MELEE_WAVE || p.kind() == KIND_XYS_RED_GUN_LAUNCH;
        double born;
        if (moving) {
            born = Mth.clamp((double) p.startTick(), now - 4.0, now);
        } else if (p.kind() == KIND_XYS_HIT && Math.round(p.extra()) == XYS_HIT_BOW) {
            int idx = Math.max(1, Math.round(p.scale()));
            born = now + Math.min(2.0, (idx - 1) * 0.42);
        } else {
            born = now;
        }
        bursts.add(new Burst(p, pos, dir, born, duration));
    }

    public static void render(Minecraft mc, Vec3 eye, Matrix4f pose, float time, float partial, Frustum frustum) {
        if (mc.level == null || mc.player == null) return;
        double tick = mc.level.getGameTime() + partial;
        CombatFlow flow = new CombatFlow(eye, pose);

        var actors = auras.entrySet().iterator();
        while (actors.hasNext()) {
            var entry = actors.next();
            Aura aura = entry.getValue();
            Entity actor = mc.level.getEntity(entry.getKey());
            if (aura.expired(tick) || actor == null || !actor.isAlive()) {
                if (actor == null || !actor.isAlive()) trails.remove(entry.getKey());
                actors.remove();
                continue;
            }
            if (actor != mc.player && (actor.distanceToSqr(eye) > 48.0 * 48.0
                    || !frustum.isVisible(actor.getBoundingBox().inflate(2.5)))) {
                continue;
            }
            drawAura(mc, actor, aura, flow, pose, eye, tick, partial, time);
        }

        var paths = trails.values().iterator();
        while (paths.hasNext()) {
            if (!paths.next().draw(flow, tick)) paths.remove();
        }

        var it = bursts.iterator();
        while (it.hasNext()) {
            Burst b = it.next();
            if (tick < b.born) continue;
            float age = Math.max(0f, (float) ((tick - b.born) / 20.0));
            if (age >= b.duration) {
                it.remove();
                continue;
            }
            if (b.event.actorId() != mc.player.getId()) {
                double span = Math.max(6.0, Math.min(48.0, b.event.scale()));
                if (eye.distanceToSqr(b.origin) > 80.0 * 80.0
                        || !frustum.isVisible(new AABB(b.origin, b.origin.add(b.dir.scale(span))).inflate(6.0))) {
                    continue;
                }
            }
            drawBurst(mc, flow, b, age, time, pose, eye, partial);
        }

        flow.finish(time);
    }

    private static Vec3 side(Vec3 dir) {
        Vec3 right = dir.cross(UP);
        return right.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : right.normalize();
    }

    private static void drawAura(Minecraft mc, Entity actor, Aura aura, CombatFlow flow,
                                 Matrix4f pose, Vec3 cam, double tick, float partial, float time) {
        boolean self = actor == mc.player;
        boolean first = self && mc.options.getCameraType().isFirstPerson();
        Vec3 base = actor.getPosition(partial);
        Vec3 aim = first ? new Vec3(mc.gameRenderer.getMainCamera().getLookVector()) : actor.getViewVector(partial);
        if (aim.lengthSqr() < 1e-4) aim = new Vec3(0, 0, 1);
        else aim = aim.normalize();
        Vec3 right = first
                ? new Vec3(mc.gameRenderer.getMainCamera().getLeftVector()).scale(-1)
                : side(aim);
        if (right.lengthSqr() < 1e-4) right = new Vec3(1, 0, 0);
        else right = right.normalize();
        Vec3 up = right.cross(aim).normalize();
        boolean near = self || mc.player.distanceToSqr(base) < 22.0 * 22.0;

        // 1) 虚与实 · 蓝槽近战弹反架势（第一/第三人称统一 3D 前凸羽化小气浪穹壳）
        float guard = aura.envelope(GuardTimerPacket.PARRY, tick);
        float stanceA = parryStanceRenderAlpha(actor.getId(), tick);
        if (stanceA > 0.01f) {
            Vec3 eyePos = first ? mc.gameRenderer.getMainCamera().getPosition() : actor.getEyePosition(partial);
            double dist = first ? 1.12 : 0.94;
            HitResult wall = mc.level.clip(new ClipContext(eyePos, eyePos.add(aim.scale(dist + 0.30)),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, actor));
            if (wall.getType() != HitResult.Type.MISS) {
                dist = Math.max(0.56, eyePos.distanceTo(wall.getLocation()) - 0.16);
            }
            float dep = parryDeployProgress(actor.getId(), tick);
            float deployScale = parryDeployScale(dep);
            float exit = parryExitProgress(actor.getId(), tick);
            Vec3 domeBase = eyePos.add(aim.scale(dist + 0.12 * (deployScale - 0.5f)))
                    .subtract(up.scale(first ? 0.03 : 0.14));
            if (self) {
                com.plumejade.lensouls.combat.xuyushi.ParryDistortScreenFx.updateStanceAnchor(
                        domeBase.add(aim.scale(0.18)));
            }
            float breath = 1.0f + 0.018f * Mth.sin(time * 5.2f);
            float r3d = 0.64f * deployScale * breath * (1.0f + 0.24f * ease(exit));
            float depth = 0.26f * deployScale * (1.0f - 0.30f * exit);
            float inten = Mth.lerp(exit, 1.32f, 0.88f);
            drawParryWaveDome(flow, pose, cam, domeBase, right, up, aim,
                    r3d, depth, 0f, dep, time, inten, stanceA * 0.96f);
        }

        // 第三人称远程蓝槽开盾瞬时展开
        double deployAge = tick - aura.rangedDeploy;
        if (!first && deployAge >= 0.0 && deployAge < 10.4 && guard < 0.25f) {
            float dt = (float) (deployAge / 10.4);
            float env = dt < 0.18f ? ease(dt / 0.18f) : (dt > 0.58f ? ease(1f - (dt - 0.58f) / 0.42f) : 1f);
            Vec3 eyePos = actor.getEyePosition(partial);
            Vec3 domeCenter = eyePos.add(aim.scale(0.48)).subtract(up.scale(0.16));
            drawFresnelArcShield(flow, pose, cam, domeCenter, aim, right, up,
                    0.84f * (0.80f + 0.20f * env), 70f, 52f, ICE, env * 0.86f, time,
                    dt > 0.58f ? (dt - 0.58f) / 0.42f : 0f, 1.22f, near ? 16 : 10, near ? 8 : 5);
        }

        // 2) 虚与实 · 红槽增伤 / 蓝槽减伤常驻（第一人称改由屏幕边缘着色器绘制，此处仅负责第三人称）
        if (!first) {
            float redStr = aura.envelope(GuardTimerPacket.RED, tick);
            if (redStr > 0.01f) {
                float act = pulse(actor.getId(), KIND_XYS_RED_BUFF_ACTIVATE, tick);
                drawFlowVeil(flow, pose, cam, base.add(0, 0.35, 0), 0.58f, 0.72f, 0.92f,
                        RED, redStr * (0.58f + act * 0.34f), time, 1.12f, near ? 20 : 12);
            }

            float blueStr = aura.envelope(GuardTimerPacket.GUARD, tick);
            if (blueStr > 0.01f && guard < 0.35f) {
                float act = pulse(actor.getId(), KIND_XYS_BLUE_RANGED_GUARD, tick);
                drawClosedFresnelShell(flow, pose, cam, base.add(0, 0.96, 0),
                        0.64f, 0.96f, ICE, blueStr * (0.52f + act * 0.30f), time, 1.08f, near ? 18 : 10, near ? 8 : 5);
            }
        }

        // 3) 浪人剑技 · 蓄力聚压 / 迅击疾行尾迹
        CombatArtsFxPacket stance = aura.stance;
        if (stance == null) return;
        boolean swift = stance.extra() > 0.5f;
        float seconds = Math.max(0f, (float) (tick - stance.startTick()) * stance.scale() / 20f);
        float tail = ease(1f - (float) (tick - aura.released) / 4.5f);

        if (swift) {
            if (tick < aura.released && seconds > 0.06f) {
                Vec3 flatRight = side(new Vec3(aim.x, 0, aim.z));
                trails.computeIfAbsent(actor.getId(), id -> new Trail())
                        .sample(base.add(0, 0.72, 0), flatRight, tick);
            }
            return;
        }

        // 力击蓄力：脚底对数螺旋向心聚压气旋（对标文镜风系狼 Mode 9）+ 第三人称贴地气膜
        if (tick < aura.released) {
            aura.charge = self ? RoninClientHud.smoothChargeProgress() : Math.min(1f, seconds / 1.15f);
            aura.gold = self ? RoninClientHud.perfectGlow()
                    : ease((seconds - 0.55f) / 0.07f) * ease((0.99f - seconds) / 0.09f);
        }
        int steel = FastColor.ARGB32.lerp(ease((aura.charge - 0.783f) / 0.08f), STEEL, BRONZE);
        int color = FastColor.ARGB32.lerp(aura.gold, steel, GOLD);
        float energy = Math.min(1f, aura.charge * 1.85f) * tail;
        if (energy <= 0.02f) return;

        float vortexRadius = Mth.lerp(aura.charge, 1.55f, 1.18f) + 0.14f * aura.gold;
        float vortexAlpha = energy * (first ? 0.62f : 0.82f) * (0.76f + 0.24f * aura.gold);
        drawSigilPlane(flow, pose, cam, base.add(0, 0.06, 0),
                new Vec3(1, 0, 0), new Vec3(0, 0, 1),
                vortexRadius, SIG_VORTEX, aura.charge, time, 1.12f + 0.22f * aura.gold, color, vortexAlpha);

        if (!first && near) {
            drawFlowVeil(flow, pose, cam, base.add(0, 0.08, 0),
                    0.96f - 0.22f * aura.charge, 0.52f, 0.85f + 0.35f * aura.charge,
                    color, energy * (0.42f + 0.28f * aura.gold), time, 1.08f, 16);
        }
    }

    /** 等距连续采样队列，整条尾迹以单段无缝双频风噪丝带渲染。 */
    private static final class Trail {
        private static final int CAP = 24;
        private static final double MAX_AGE_TICKS = 6.0;
        final Vec3[] leftEdge = new Vec3[CAP];
        final Vec3[] rightEdge = new Vec3[CAP];
        final double[] birth = new double[CAP];
        final Vec3[] scratchLeft = new Vec3[CAP + 1];
        final Vec3[] scratchRight = new Vec3[CAP + 1];
        final double[] scratchW = new double[CAP + 1];
        final float[] scratchA = new float[CAP + 1];
        Vec3 lastPoint;
        Vec3 lastAxis;
        Vec3 head;
        Vec3 axis;
        double updated;
        int index;
        int count;

        void sample(Vec3 pos, Vec3 right, double now) {
            if (head == null || head.distanceToSqr(pos) > 9.0 || now - updated > 2.5) count = 0;
            head = pos;
            axis = right;
            updated = now;
            if (count == 0) {
                add(pos, right, now);
                return;
            }
            Vec3 last = lastPoint;
            Vec3 oldAxis = lastAxis;
            double start = birth[index];
            double dist = last.distanceTo(pos);
            if (dist < 0.09) return;
            int steps = Math.min(10, (int) (dist / 0.09));
            for (int i = 1; i <= steps; i++) {
                double f = (double) i / steps;
                add(last.lerp(pos, f), oldAxis.lerp(right, f).normalize(), start + (now - start) * f);
            }
        }

        void add(Vec3 pos, Vec3 right, double now) {
            index = (index + 1) % CAP;
            count = Math.min(CAP, count + 1);
            lastPoint = pos;
            lastAxis = right;
            Vec3 offset = right.scale(0.48);
            leftEdge[index] = pos.subtract(offset);
            rightEdge[index] = pos.add(offset);
            birth[index] = now;
        }

        boolean draw(CombatFlow flow, double now) {
            if (head == null || now - updated > MAX_AGE_TICKS) return false;
            int valid = 0;
            for (int i = 0; i < count; i++) {
                int j = (index - i + CAP) % CAP;
                if (now - birth[j] > MAX_AGE_TICKS) break;
                valid++;
            }
            if (valid == 0) return false;

            // 两侧共用寿命、宽度和渐隐曲线。由旧到新排列，尾部 u=0，头部 u=1。
            int n = 0;
            float taperLength = Math.max(2f, valid * 0.45f);
            for (int i = valid - 1; i >= 0; i--) {
                int j = (index - i + CAP) % CAP;
                double age = now - birth[j];
                float life = ease(1f - (float) (age / MAX_AGE_TICKS));
                float taper = ease((float) (valid - i) / taperLength);
                float s = life * taper;
                scratchLeft[n] = leftEdge[j];
                scratchRight[n] = rightEdge[j];
                scratchW[n] = 0.18 * (0.35 + 0.65 * s);
                scratchA[n] = 0.78f * s;
                n++;
            }
            if (head.distanceToSqr(lastPoint) > 1e-4) {
                float headLife = ease(1f - (float) ((now - updated) / MAX_AGE_TICKS));
                Vec3 offset = axis.scale(0.48);
                scratchLeft[n] = head.subtract(offset);
                scratchRight[n] = head.add(offset);
                scratchW[n] = 0.16 * headLife;
                scratchA[n] = 0.80f * headLife;
                n++;
            }
            if (n >= 2) {
                flow.trailRibbon(scratchLeft, scratchW, scratchA, n, WIND);
                flow.trailRibbon(scratchRight, scratchW, scratchA, n, WIND);
            }
            return true;
        }
    }

    private static void drawBurst(Minecraft mc, CombatFlow flow, Burst b, float age, float time,
                                  Matrix4f pose, Vec3 eye, float partial) {
        CombatArtsFxPacket p = b.event;
        float t = Mth.clamp(age / b.duration, 0f, 1f);
        float fade = ease(1f - t);
        float easeOut = 1f - (1f - t) * (1f - t);
        Vec3 pos = b.origin;
        Vec3 dir = b.dir;
        Vec3 right = side(dir);
        Vec3 up = right.cross(dir).normalize();
        boolean near = eye.distanceToSqr(pos) < 28.0 * 28.0;

        switch (p.kind()) {
            case KIND_SWITCH -> {
                Entity actor = mc.level.getEntity(p.actorId());
                if (actor == null) return;
                boolean first = actor == mc.player && mc.options.getCameraType().isFirstPerson();
                Vec3 look = first ? new Vec3(mc.gameRenderer.getMainCamera().getLookVector()) : actor.getViewVector(partial);
                Vec3 axis = side(look);
                Vec3 uAxis = axis.cross(look).normalize();
                double hand = (actor instanceof Player pl && pl.getMainArm() == HumanoidArm.LEFT) ? -1.0 : 1.0;
                double sign = p.extra() < 0 ? -1.0 : 1.0;
                int cue = Math.round(p.scale());
                if (cue == SWITCH_BLUE_MELEE || cue == SWITCH_BLUE_RANGED) return;
                int col = (cue == SWITCH_RED_MELEE || cue == SWITCH_RED_BOW || cue == SWITCH_RED_GUN) ? RED : STEEL;
                Vec3 anchor = first
                        ? eye.add(look.scale(0.86)).add(axis.scale(hand * 0.34)).subtract(uAxis.scale(0.28))
                        : actor.getPosition(partial).add(0, 1.05, 0).add(axis.scale(hand * 0.38));
                Vec3 start = anchor.subtract(uAxis.scale(0.24)).subtract(axis.scale(sign * 0.16));
                Vec3 end = anchor.add(uAxis.scale(0.32)).add(axis.scale(sign * (0.24 + 0.22 * easeOut)));
                flow.arcRibbon(start, end, axis.scale(sign * 0.14).add(look.scale(0.08)),
                        axis.scale(0.085 * fade), col, fade * (first ? 0.65f : 0.85f), 10);
            }

            case KIND_XYS_RED_WINDUP -> {
                Entity actor = mc.level.getEntity(p.actorId());
                if (actor == null) return;
                boolean first = actor == mc.player && mc.options.getCameraType().isFirstPerson();
                Vec3 look = first ? new Vec3(mc.gameRenderer.getMainCamera().getLookVector()) : actor.getViewVector(partial);
                Vec3 rAxis = side(look);
                Vec3 uAxis = rAxis.cross(look).normalize();
                double hand = (actor instanceof Player pl && pl.getMainArm() == HumanoidArm.LEFT) ? -1.0 : 1.0;
                int subtype = Math.round(p.extra());
                Vec3 center = first
                        ? switch (subtype) {
                            case XYS_WINDUP_BOW -> eye.add(look.scale(1.18)).add(rAxis.scale(hand * 0.10)).subtract(uAxis.scale(0.14));
                            case XYS_WINDUP_GUN -> eye.add(look.scale(1.12)).add(rAxis.scale(hand * 0.14)).subtract(uAxis.scale(0.14));
                            default -> eye.add(look.scale(1.06)).add(rAxis.scale(hand * 0.36)).add(uAxis.scale(0.06));
                        }
                        : actor.getPosition(partial).add(0, 1.08, 0).add(look.scale(0.55)).add(rAxis.scale(hand * 0.24));
                float ringR = first ? (subtype == XYS_WINDUP_BOW ? 0.56f : 0.48f) : 0.82f;
                int col = subtype == XYS_WINDUP_BOW ? RED_HOT : RED;
                drawSigilPlane(flow, pose, eye, center, rAxis, uAxis,
                        ringR, SIG_RING, -t, time, 1.28f, col, (first ? 0.62f : 0.86f) * (0.35f + 0.65f * t));
            }

            case KIND_RONIN_POWER_PERFECT_PING -> {
                Entity actor = mc.level.getEntity(p.actorId());
                if (actor == null) return;
                boolean first = actor == mc.player && mc.options.getCameraType().isFirstPerson();
                Vec3 look = first ? new Vec3(mc.gameRenderer.getMainCamera().getLookVector()) : actor.getViewVector(partial);
                Vec3 rAxis = side(look);
                Vec3 uAxis = rAxis.cross(look).normalize();
                Vec3 center = first
                        ? eye.add(look.scale(1.18)).subtract(uAxis.scale(0.24))
                        : actor.getPosition(partial).add(0, 1.08, 0).add(look.scale(0.55));
                // 向心聚焦金白锋环（负 progress = 收缩汇聚，彻底替换两个生硬黄十字叉）
                drawSigilPlane(flow, pose, eye, center, rAxis, uAxis,
                        first ? 0.72f : 1.05f, SIG_RING, -t, time, 1.32f, GOLD, first ? 0.76f : 0.92f);
            }

            case KIND_RONIN_STANCE_BREAK -> {
                Entity actor = mc.level.getEntity(p.actorId());
                Vec3 center = actor != null ? actor.getPosition(partial).add(0, 1.0, 0) : pos;
                float r = 0.68f + 1.05f * easeOut;
                drawRuptureSphere(flow, pose, eye, center, r, 0xFF6A48, fade * 0.86f, time, t, 1.18f,
                        near ? 18 : 12, near ? 10 : 7);
                drawSigilPlane(flow, pose, eye, center.subtract(0, 0.88, 0),
                        new Vec3(1, 0, 0), new Vec3(0, 0, 1),
                        1.15f + 1.45f * easeOut, SIG_SHOCK, t, time, 1.15f, 0xFF6A48, fade * 0.85f);
            }

            case KIND_XYS_RED_MELEE_WAVE -> {
                // 严格对齐服务端推进速度：1.2 格/tick = 24 格/秒
                double maxDist = p.scale() <= 0.1f ? 10.8 : p.scale();
                double travel = Math.min(maxDist, age * 24.0);
                Vec3 head = pos.add(dir.scale(travel));
                float alpha = ease((b.duration - age) / 0.14f) * ease(age / 0.035f);

                int step = (int) (age / 0.09f);
                if (step > b.sparkStep && near) {
                    b.sparkStep = step;
                    Vector3f fwd = dir.toVector3f();
                    ElementGpuParticles.spawnBladeSwingSparks(head, computeRight(fwd), fwd, 0, 0.95f);
                }

                Vector3f fwd = dir.toVector3f();
                Vector3f r = computeRight(fwd);
                Vector3f u = new Vector3f(r).cross(fwd).normalize();

                // 饱满双层 3D 弯曲哥特厚刃（前沿对齐推进命中点 head）
                drawCurvedArcSlash(flow, pose, eye, head.subtract(dir.scale(2.05)), fwd, r, u,
                        2.45f, 1.04f, 134f, 13f, PAL_CRIMSON, t * 0.88f, time, 1.32f, alpha * 0.96f);
                drawCurvedArcSlash(flow, pose, eye, head.subtract(dir.scale(2.22)), fwd, r, u,
                        2.08f, 0.82f, 114f, -18f, PAL_CRIMSON, t * 0.92f, time + 0.55f, 1.14f, alpha * 0.78f);

                // 单道克制的中心绯红风噪拖尾
                Vec3 tail = pos.add(dir.scale(Math.max(0.0, travel - 3.6)));
                flow.straightRibbon(tail, head.subtract(dir.scale(0.18)), 0.24 * alpha, RED, alpha * 0.68f);
            }

            case KIND_XYS_RED_BOW_BEAM -> {
                float len = p.scale() <= 0.5f ? 16.0f : p.scale();
                Vec3 start = pos.add(right.scale(0.16 * fade)).subtract(up.scale(0.10));
                float shrink = 1f - 0.55f * t;

                // 内外双层 3D 流体锥管（对标季沧癸贯刺焰枪：暗绯外焰鞘 + 炽白金高能内芯）
                drawFluidTube(flow, pose, eye, start, dir, right, up,
                        len, 0.25f * shrink, 0.05f * shrink,
                        RED, fade * 0.90f, time, t * 0.90f, 1.32f, near ? 16 : 10, 6);
                drawFluidTube(flow, pose, eye, start.add(dir.scale(0.05)), dir, right, up,
                        len * 0.98, 0.11f * shrink, 0.02f * shrink,
                        RED_HOT, fade * 0.98f, time * 1.35f, t * 0.82f, 1.48f, near ? 12 : 8, 5);

                // 沿弹道 3 道错峰扩张的极坐标音爆压缩环
                for (int i = 0; i < 3; i++) {
                    float localT = Mth.clamp((t - i * 0.07f) / 0.78f, 0f, 1f);
                    if (localT <= 0.005f || localT >= 0.995f) continue;
                    Vec3 ringPos = pos.add(dir.scale(len * (0.20 + i * 0.27)));
                    float ringR = 0.62f + 1.15f * (1f - (1f - localT) * (1f - localT));
                    drawSigilPlane(flow, pose, eye, ringPos, right, up,
                            ringR, SIG_RING, localT, time, 1.25f, RED, (1f - localT) * 0.88f);
                }
            }

            case KIND_XYS_RED_GUN_LAUNCH -> {
                double speed = p.scale() <= 1f ? 33.0 : p.scale();
                double dist = Math.min(age, 0.58) * speed;
                Vec3 head = pos.add(dir.scale(dist));
                double tailLen = Math.min(3.4, dist + 0.45);
                float glow = ease((b.duration - age) / 0.12f);

                // 紧实 3D 有机暗绯裂核球
                drawRuptureSphere(flow, pose, eye, head, 0.25f, RED, glow * 0.96f, time * 1.8f, 0.18f, 1.38f,
                        near ? 14 : 10, near ? 8 : 6);
                // 向后喷涌的 3D 流体锥尾焰
                drawFluidTube(flow, pose, eye, head, dir.reverse(), right, up,
                        tailLen, 0.22f, 0.04f, RED, glow * 0.92f, time * 1.4f, 0.12f, 1.35f, near ? 12 : 8, 5);
                flow.straightRibbon(head.subtract(dir.scale(tailLen)), head, 0.14 * glow, RED_HOT, glow * 0.78f);
            }

            case KIND_XYS_RED_GUN_EXPLODE -> {
                float maxR = p.scale() <= 0.5f ? 3.8f : p.scale();
                // 阶段一（0..0.075s）：极短向心吸能压暗，拉开爆发反差
                if (age < 0.075f) {
                    float inT = Mth.clamp(age / 0.075f, 0f, 1f);
                    drawSigilPlane(flow, pose, eye, pos, right, up,
                            1.15f, SIG_RING, -inT, time, 1.38f, RED_HOT, 0.92f);
                }
                // 阶段二（0.03s 起）：360° 双层域扭曲有机黑红裂解爆裂穹壳（彻底替代 13 片红纸花）
                float blastT = Mth.clamp((age - 0.03f) / (b.duration - 0.03f), 0f, 1f);
                if (blastT > 0f) {
                    float spread = 1f - (1f - blastT) * (1f - blastT);
                    float outerR = 0.48f + maxR * 0.84f * spread;
                    float innerR = 0.30f + maxR * 0.54f * spread;
                    drawRuptureSphere(flow, pose, eye, pos, outerR, RED, (1f - blastT * 0.35f) * 0.94f,
                            time, blastT, 1.24f, near ? 22 : 14, near ? 12 : 8);
                    drawRuptureSphere(flow, pose, eye, pos, innerR, RED_HOT, (1f - blastT * 0.55f) * 0.88f,
                            time * 1.4f + 1.1f, Math.min(1f, blastT * 1.22f), 1.38f, near ? 16 : 10, near ? 10 : 6);

                    // 贴合碰撞面法线 dir 的主冲击撕裂波 + 一道正交立体波
                    drawSigilPlane(flow, pose, eye, pos.add(dir.scale(0.06)), right, up,
                            maxR * 1.26f, SIG_SHOCK, blastT, time, 1.28f, RED, 0.94f);
                    drawSigilPlane(flow, pose, eye, pos, dir, right,
                            maxR * 0.96f, SIG_SHOCK, Math.min(1f, blastT * 1.12f), time + 0.4f, 1.16f, RED_HOT, 0.72f);
                }
            }

            case KIND_XYS_BLUE_PARRY_SUCCESS -> {
                Vector3f fwd = dir.toVector3f();
                Vector3f r = computeRight(fwd);
                Vector3f u = new Vector3f(r).cross(fwd).normalize();
                float heavy = (float) Math.pow(Math.max(t, 0.0001f), 0.62) * 0.72f
                        + (1f - (1f - t) * (1f - t)) * 0.28f;
                float swell = 0.58f + 0.56f * heavy;

                // 第一/第三人称统一厚重 3D 羽化爆裂大气浪穹壳（随重推曲线动态膨大）+ 苍蓝反击刃浪
                drawParryWaveDome(flow, pose, eye, pos.subtract(dir.scale(0.18)), right, up, dir,
                        2.95f * swell, 0.98f * (0.65f + 0.35f * heavy) * (1f - 0.28f * t),
                        1f, t, time, 1.44f, 0.98f);
                drawParryWaveDome(flow, pose, eye, pos.add(dir.scale(0.32 * heavy)), right, up, dir,
                        3.25f * swell, 0.42f, 1f, Math.max(0f, t * 0.90f), time + 0.3f, 1.18f, 0.66f * fade);
                drawCurvedArcSlash(flow, pose, eye, pos.subtract(dir.scale(1.12)), fwd, r, u,
                        2.04f, 0.72f, 132f, -20f, PAL_ICE, t, time, 1.36f, 0.96f);
            }

            case KIND_XYS_BLUE_DR_HIT -> {
                // 减伤生效：在攻击来袭方向显现紧凑的局部菲涅尔防御弧波
                drawFresnelArcShield(flow, pose, eye, pos.subtract(dir.scale(0.32)), dir, right, up,
                        0.74f + 0.16f * easeOut, 88f, 62f, ICE, fade * 0.88f, time, t, 1.24f, near ? 14 : 8, 6);
            }

            case KIND_COUNTER -> {
                double dist = Math.max(0.6, p.scale());
                Vec3 targetPos = pos.add(dir.scale(dist));
                if (p.extra() > 0.5f) {
                    // 远程弹反：3D 苍蓝流体反击光矛
                    float shrink = 1f - 0.55f * t;
                    drawFluidTube(flow, pose, eye, pos, dir, right, up,
                            dist, 0.20f * shrink, 0.04f * shrink, ICE, fade * 0.94f, time * 1.2f, t, 1.32f, near ? 14 : 8, 5);
                } else {
                    // 近战反击：短促凌厉苍蓝斜斩弧
                    Vector3f fwd = dir.toVector3f();
                    Vector3f r = computeRight(fwd);
                    Vector3f u = new Vector3f(r).cross(fwd).normalize();
                    drawCurvedArcSlash(flow, pose, eye, targetPos.subtract(dir.scale(1.05)), fwd, r, u,
                            1.55f, 0.52f, 118f, 24f, PAL_ICE, t, time, 1.28f, 0.92f);
                }
                drawCameraSigil(flow, pose, eye, targetPos, 1.25f, SIG_CUT, t, time, 1.32f, ICE, 0.94f);
            }

            case KIND_XYS_HIT -> {
                if (Math.round(p.extra()) == XYS_HIT_BOW) {
                    // 一线贯星穿刺爆散：垂直裂波 + 后向扩散贯穿环 + 高速绯红穿刺射流 + 紧凑裂解核
                    Vec3 exitPos = pos.add(dir.scale(0.30));
                    drawSigilPlane(flow, pose, eye, exitPos, right, up,
                            1.90f, SIG_SHOCK, t, time, 1.36f, RED, 0.95f);
                    drawSigilPlane(flow, pose, eye, pos.add(dir.scale(0.55 + 0.95 * easeOut)), right, up,
                            0.58f + 1.22f * easeOut, SIG_RING, t, time, 1.34f, RED_HOT, (1f - t) * 0.92f);
                    float shrink = 1f - 0.50f * t;
                    drawFluidTube(flow, pose, eye, exitPos, dir, right, up,
                            1.55 + 2.35 * easeOut, 0.34f * shrink, 0.04f * shrink,
                            RED, fade * 0.94f, time * 1.4f, t * 0.88f, 1.38f, near ? 14 : 8, 5);
                    drawFluidTube(flow, pose, eye, exitPos.add(dir.scale(0.06)), dir, right, up,
                            1.25 + 1.90 * easeOut, 0.14f * shrink, 0.02f * shrink,
                            RED_HOT, fade * 0.96f, time * 1.8f, t * 0.82f, 1.48f, near ? 10 : 6, 4);
                    drawRuptureSphere(flow, pose, eye, pos.add(dir.scale(0.18)),
                            0.22f + 0.72f * easeOut, RED, (1f - t * 0.42f) * 0.90f, time, t, 1.32f,
                            near ? 14 : 10, near ? 8 : 6);
                    drawCameraSigil(flow, pose, eye, pos, 1.36f, SIG_CUT, t, time, 1.38f, RED_HOT, 0.96f);
                } else {
                    // 绯色断潮斩爆：交叉黑红厚刃 + 局部双层裂解核 + 倾斜冲击波 + 精准切痕
                    int seg = Math.max(1, Math.min(3, Math.round(p.scale())));
                    float segBoost = 0.94f + 0.14f * seg;
                    Vector3f fwd = dir.toVector3f();
                    Vector3f r = computeRight(fwd);
                    Vector3f u = new Vector3f(r).cross(fwd).normalize();
                    float tiltA = (seg % 2 == 0) ? -34f : 32f;

                    drawCurvedArcSlash(flow, pose, eye, pos.subtract(dir.scale(0.88 * segBoost)), fwd, r, u,
                            1.56f * segBoost, 0.62f * segBoost, 134f, tiltA, PAL_CRIMSON, t, time, 1.38f, 0.96f);
                    drawCurvedArcSlash(flow, pose, eye, pos.subtract(dir.scale(0.76 * segBoost)), fwd, r, u,
                            1.30f * segBoost, 0.48f * segBoost, 118f, -tiltA * 0.88f, PAL_CRIMSON, t, time + 0.35f, 1.24f, 0.84f);

                    drawRuptureSphere(flow, pose, eye, pos, 0.24f + 0.86f * segBoost * easeOut,
                            RED, (1f - t * 0.38f) * 0.92f, time, t, 1.28f, near ? 16 : 10, near ? 9 : 6);
                    drawRuptureSphere(flow, pose, eye, pos, 0.16f + 0.52f * segBoost * easeOut,
                            RED_HOT, (1f - t * 0.55f) * 0.86f, time * 1.4f + 0.8f, Math.min(1f, t * 1.2f), 1.40f,
                            near ? 12 : 8, near ? 7 : 5);

                    Vec3 tiltAxis = up.scale(0.72).add(dir.scale(0.69)).normalize();
                    drawSigilPlane(flow, pose, eye, pos, right, tiltAxis,
                            1.68f * segBoost, SIG_SHOCK, t, time, 1.32f, RED, 0.92f);
                    drawCameraSigil(flow, pose, eye, pos, 1.42f * segBoost, SIG_CUT, t, time, 1.38f, RED_HOT, 0.96f);
                }
            }

            case KIND_RONIN_HIT, KIND_XYS_RED_BUFF_HIT -> {
                boolean isPerfect = p.kind() == KIND_RONIN_HIT && p.extra() == 1;
                boolean isSwiftHit = p.kind() == KIND_RONIN_HIT && p.extra() == 2;
                int col = p.kind() != KIND_RONIN_HIT ? RED : isPerfect ? GOLD : isSwiftHit ? WIND : STEEL;
                float cutScale = isPerfect ? 1.65f : (p.kind() == KIND_XYS_RED_BUFF_HIT ? 1.25f : 1.05f);

                // 精准斜斩切痕（面向相机，彻底替代粗糙放射直线与塑料菱块）
                drawCameraSigil(flow, pose, eye, pos, cutScale, SIG_CUT, t, time, isPerfect ? 1.42f : 1.22f, col, 0.96f);
                if (isPerfect) {
                    drawCameraSigil(flow, pose, eye, pos, 1.95f, SIG_SHOCK, t, time, 1.32f, GOLD, 0.88f);
                } else if (p.kind() == KIND_XYS_RED_BUFF_HIT) {
                    Vector3f fwd = dir.toVector3f();
                    Vector3f r = computeRight(fwd);
                    Vector3f u = new Vector3f(r).cross(fwd).normalize();
                    drawCurvedArcSlash(flow, pose, eye, pos.subtract(dir.scale(0.85)), fwd, r, u,
                            1.32f, 0.48f, 128f, 26f, PAL_CRIMSON, t, time, 1.24f, 0.88f);
                }
            }

            case KIND_RONIN_POWER_SLASH, KIND_RONIN_SWIFT_SLASH -> {
                Vector3f fwd = dir.toVector3f();
                Vector3f r = computeRight(fwd);
                Vector3f u = new Vector3f(r).cross(fwd).normalize();

                if (p.kind() == KIND_RONIN_SWIFT_SLASH) {
                    double dist = Math.max(2.0, p.scale());
                    Vec3 end = pos.add(dir.scale(dist));
                    // 恢复 578058d 饱满迅击苍青主斩击
                    drawCurvedArcSlash(flow, pose, eye, end, fwd, r, u,
                            3.8f, 1.15f, 190f, 3f, PAL_SWIFT, t, time, 1.32f, 0.96f);
                    // 起跳瞬间的清脆风压音爆环 + 双道干净连续疾风残带
                    drawSigilPlane(flow, pose, eye, pos.add(dir.scale(0.45)), right, up,
                            1.45f, SIG_RING, t, time, 1.22f, WIND, 0.84f);
                    for (int sign = -1; sign <= 1; sign += 2) {
                        Vec3 off = right.scale(sign * 0.54);
                        flow.arcRibbon(pos.add(off), end.add(off), off.scale(0.22),
                                UP.scale(0.26 * fade), WIND, fade * 0.86f, 12);
                    }
                } else if (p.extra() > 0) {
                    // 恢复 578058d 史诗双层交错熔金厚刃巨弧
                    drawCurvedArcSlash(flow, pose, eye, pos, fwd, r, u,
                            5.1f, 1.65f, 198f, 9f, PAL_GOLD, t, time, 1.40f, 0.98f);
                    drawCurvedArcSlash(flow, pose, eye, pos.add(0, 0.25, 0), fwd, r, u,
                            4.45f, 1.32f, 178f, -15f, PAL_GOLD, t, time + 0.5f, 1.25f, 0.88f);
                    // 地面 3D 熔金撕裂冲击波（彻底替换脚底 5 根扁纸条）
                    Vec3 ground = pos.subtract(0, 1.02, 0);
                    drawSigilPlane(flow, pose, eye, ground, new Vec3(1, 0, 0), new Vec3(0, 0, 1),
                            5.6f, SIG_SHOCK, t, time, 1.34f, GOLD, 0.94f);
                    drawSigilPlane(flow, pose, eye, ground.add(0, 0.05, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1),
                            3.5f, SIG_RING, t, time, 1.26f, 0xFFF2B8, 0.78f);
                } else {
                    // 恢复 578058d 普通力击幽钢厚刃
                    drawCurvedArcSlash(flow, pose, eye, pos, fwd, r, u,
                            3.85f, 1.24f, 170f, 8f, PAL_STEEL, t, time, 1.22f, 0.94f);
                }
            }
        }
    }

    // ==================== 1. 饱满 3D 弯曲厚刃（恢复 578058d 基线） ====================

    private static void drawCurvedArcSlash(CombatFlow flow, Matrix4f pose, Vec3 cam, Vec3 center,
                                           Vector3f fwd, Vector3f right, Vector3f up,
                                           float radius, float thickness, float arcSpanDeg, float tiltDeg,
                                           float palette, float prog, float time, float intensity, float alpha) {
        ShaderInstance shader = XuYuShiShaders.slash();
        if (shader == null || alpha < 0.008f) return;
        flow.finish(time);

        float tilt = (float) Math.toRadians(tiltDeg);
        float ct = (float) Math.cos(tilt), st = (float) Math.sin(tilt);
        Vector3f rT = new Vector3f(right).mul(ct).add(new Vector3f(up).mul(st));
        Vector3f uT = new Vector3f(right).mul(-st).add(new Vector3f(up).mul(ct));

        int segs = center.distanceToSqr(cam) < 28.0 * 28.0 ? 36 : 20;
        CombatMesh arc = CombatMesh.slash(segs, arcSpanDeg);
        float rIn = Math.max(0.25f, radius - thickness);
        float rOut = radius;

        RenderSystem.setShader(() -> shader);
        setUniform(shader, "CsTime", time);
        setUniform(shader, "CsProgress", prog);
        setUniform(shader, "CsPalette", palette);
        setUniform(shader, "CsIntensity", intensity);

        float cx = (float) (center.x - cam.x);
        float cy = (float) (center.y - cam.y);
        float cz = (float) (center.z - cam.z);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_STRIP,
                DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int i = 0; i <= segs; i++) {
            CombatMesh.Point p = arc.point(i);
            float u = p.u();
            float ca = (float) p.x(), sa = (float) p.y();
            float arch = (float) p.z() * thickness * 0.22f;
            float dirX = fwd.x * ca + rT.x * sa;
            float dirY = fwd.y * ca + rT.y * sa;
            float dirZ = fwd.z * ca + rT.z * sa;

            buf.addVertex(pose,
                            cx + dirX * rOut + uT.x * arch,
                            cy + dirY * rOut + uT.y * arch,
                            cz + dirZ * rOut + uT.z * arch)
                    .setUv(u, 1.0f).setColor(1f, 1f, 1f, alpha);
            buf.addVertex(pose,
                            cx + dirX * rIn - uT.x * (arch * 0.5f),
                            cy + dirY * rIn - uT.y * (arch * 0.5f),
                            cz + dirZ * rIn - uT.z * (arch * 0.5f))
                    .setUv(u, 0.0f).setColor(1f, 1f, 1f, alpha);
        }
        drawMesh(buf);
    }

    // ==================== 2. 3D 体积着色器原语（combat_volume） ====================

    private static ShaderInstance bindVolume(CombatFlow flow, float time, float progress, float mode, float intensity) {
        ShaderInstance shader = XuYuShiShaders.volume();
        if (shader == null) return null;
        flow.finish(time);
        RenderSystem.setShader(() -> shader);
        setUniform(shader, "CvTime", time);
        setUniform(shader, "CvProgress", progress);
        setUniform(shader, "CvMode", mode);
        setUniform(shader, "CvIntensity", intensity);
        return shader;
    }

    /** 3D 锥管流体喷射鞘（穿透龙矢 / 飞弹尾焰 / 远程苍蓝反击光矛）。 */
    private static void drawFluidTube(CombatFlow flow, Matrix4f pose, Vec3 cam, Vec3 origin,
                                      Vec3 fwd, Vec3 right, Vec3 up,
                                      double length, float rStart, float rEnd,
                                      int rgb, float alpha, float time, float progress, float intensity,
                                      int radialSegs, int lenSegs) {
        if (alpha < 0.008f || length < 0.05) return;
        if (bindVolume(flow, time, progress, VOL_TUBE, intensity) == null) return;

        float cr = ((rgb >> 16) & 255) / 255f;
        float cg = ((rgb >> 8) & 255) / 255f;
        float cb = (rgb & 255) / 255f;
        float ox = (float) (origin.x - cam.x);
        float oy = (float) (origin.y - cam.y);
        float oz = (float) (origin.z - cam.z);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
                DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
        CombatMesh tube = CombatMesh.tube(radialSegs, lenSegs);
        for (int i = 0; i < tube.size(); i++) {
            CombatMesh.Point p = tube.point(i);
            float rad = Mth.lerp(p.v(), rStart, rEnd);
            double d = length * p.v();
            float nx = (float) (right.x * p.x() + up.x * p.y());
            float ny = (float) (right.y * p.x() + up.y * p.y());
            float nz = (float) (right.z * p.x() + up.z * p.y());
            buf.addVertex(pose, (float) (ox + fwd.x * d + nx * rad),
                            (float) (oy + fwd.y * d + ny * rad),
                            (float) (oz + fwd.z * d + nz * rad))
                    .setUv(p.u(), p.v()).setColor(cr, cg, cb, alpha).setNormal(nx, ny, nz);
        }
        drawMesh(buf);
    }

    /** 真视角菲涅尔 3D 前凸薄晶弧盾（中心高度通透不挡视野，边缘晶棱流光）。 */
    private static void drawFresnelArcShield(CombatFlow flow, Matrix4f pose, Vec3 cam, Vec3 center,
                                             Vec3 fwd, Vec3 right, Vec3 up,
                                             float radius, float hSpanDeg, float vSpanDeg,
                                             int rgb, float alpha, float time, float hitRipple, float intensity,
                                             int uSegs, int vSegs) {
        if (alpha < 0.008f) return;
        if (bindVolume(flow, time, hitRipple, VOL_SHIELD, intensity) == null) return;

        float cr = ((rgb >> 16) & 255) / 255f;
        float cg = ((rgb >> 8) & 255) / 255f;
        float cb = (rgb & 255) / 255f;
        float cx = (float) (center.x - cam.x);
        float cy = (float) (center.y - cam.y);
        float cz = (float) (center.z - cam.z);

        CombatMesh shield = CombatMesh.shield(uSegs, vSegs, hSpanDeg, vSpanDeg);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
                DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
        for (int i = 0; i < shield.size(); i++) {
            CombatMesh.Point p = shield.point(i);
            float nx = (float) (fwd.x * p.z() + right.x * p.x() + up.x * p.y());
            float ny = (float) (fwd.y * p.z() + right.y * p.x() + up.y * p.y());
            float nz = (float) (fwd.z * p.z() + right.z * p.x() + up.z * p.y());
            buf.addVertex(pose, cx + nx * radius, cy + ny * radius, cz + nz * radius)
                    .setUv(p.u(), p.v()).setColor(cr, cg, cb, alpha).setNormal(nx, ny, nz);
        }
        drawMesh(buf);
    }

    /** 第三人称蓝槽常驻：闭合 3D 菲涅尔冰蓝护膜（u 位于 2..3 区间触发 closed 分支）。 */
    private static void drawClosedFresnelShell(CombatFlow flow, Matrix4f pose, Vec3 cam, Vec3 center,
                                               float rx, float ry, int rgb, float alpha, float time,
                                               float intensity, int uSegs, int vSegs) {
        if (alpha < 0.008f) return;
        if (bindVolume(flow, time, 0f, VOL_SHIELD, intensity) == null) return;

        drawEllipsoid(CombatMesh.shell(uSegs, vSegs), pose, cam, center, rx, ry, rgb, alpha);
    }

    /** 360° 域扭曲有机裂解爆裂球壳（爆裂飞弹赤蚀崩裂 / 飞弹能量核 / 架势破散）。 */
    private static void drawRuptureSphere(CombatFlow flow, Matrix4f pose, Vec3 cam, Vec3 center,
                                          float radius, int rgb, float alpha, float time, float progress,
                                          float intensity, int uSegs, int vSegs) {
        if (alpha < 0.008f || radius < 0.02f) return;
        if (bindVolume(flow, time, progress, VOL_RUPTURE, intensity) == null) return;

        drawEllipsoid(CombatMesh.sphere(uSegs, vSegs), pose, cam, center, radius, radius, rgb, alpha);
    }

    private static void drawEllipsoid(CombatMesh mesh, Matrix4f pose, Vec3 cam, Vec3 center,
                                      float rx, float ry, int rgb, float alpha) {
        float cr = ((rgb >> 16) & 255) / 255f;
        float cg = ((rgb >> 8) & 255) / 255f;
        float cb = (rgb & 255) / 255f;
        float cx = (float) (center.x - cam.x);
        float cy = (float) (center.y - cam.y);
        float cz = (float) (center.z - cam.z);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
                DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
        for (int i = 0; i < mesh.size(); i++) {
            CombatMesh.Point p = mesh.point(i);
            buf.addVertex(pose, (float) (cx + p.x() * rx), (float) (cy + p.y() * ry), (float) (cz + p.z() * rx))
                    .setUv(p.u(), p.v()).setColor(cr, cg, cb, alpha)
                    .setNormal((float) p.x(), (float) p.y(), (float) p.z());
        }
        drawMesh(buf);
    }

    /** 贴身 360° 柔和环流气膜（第三人称红槽常驻 / 力击蓄压上升气膜）。 */
    private static void drawFlowVeil(CombatFlow flow, Matrix4f pose, Vec3 cam, Vec3 base,
                                     float rBot, float rTop, float height,
                                     int rgb, float alpha, float time, float intensity, int segs) {
        if (alpha < 0.008f) return;
        if (bindVolume(flow, time, 0f, VOL_VEIL, intensity) == null) return;

        float cr = ((rgb >> 16) & 255) / 255f;
        float cg = ((rgb >> 8) & 255) / 255f;
        float cb = (rgb & 255) / 255f;
        float bx = (float) (base.x - cam.x);
        float by = (float) (base.y - cam.y);
        float bz = (float) (base.z - cam.z);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
                DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
        CombatMesh veil = CombatMesh.veil(segs);
        for (int i = 0; i < segs; i++) {
            CombatMesh.Point p0 = veil.point(i), p1 = veil.point(i + 1);
            float u0 = p0.u(), u1 = p1.u();
            float c0 = (float) p0.x(), s0 = (float) p0.y();
            float c1 = (float) p1.x(), s1 = (float) p1.y();

            buf.addVertex(pose, bx + c0 * rBot, by, bz + s0 * rBot)
                    .setUv(u0, 0f).setColor(cr, cg, cb, alpha).setNormal(c0, 0f, s0);
            buf.addVertex(pose, bx + c1 * rBot, by, bz + s1 * rBot)
                    .setUv(u1, 0f).setColor(cr, cg, cb, alpha).setNormal(c1, 0f, s1);
            buf.addVertex(pose, bx + c1 * rTop, by + height, bz + s1 * rTop)
                    .setUv(u1, 1f).setColor(cr, cg, cb, alpha).setNormal(c1, 0f, s1);
            buf.addVertex(pose, bx + c0 * rTop, by + height, bz + s0 * rTop)
                    .setUv(u0, 1f).setColor(cr, cg, cb, alpha).setNormal(c0, 0f, s0);
        }
        drawMesh(buf);
    }

    // ==================== 3. 极坐标 SDF 冲击 / 气旋 / 音爆 / 切痕（combat_sigil） ====================

    private static void drawCameraSigil(CombatFlow flow, Matrix4f pose, Vec3 cam, Vec3 center,
                                        float radius, float mode, float progress, float time,
                                        float intensity, int rgb, float alpha) {
        Vec3 toCam = cam.subtract(center);
        if (toCam.lengthSqr() < 1e-4) toCam = new Vec3(0, 0, 1);
        else toCam = toCam.normalize();
        Vec3 rAxis = side(toCam);
        Vec3 uAxis = rAxis.cross(toCam).normalize();
        drawSigilPlane(flow, pose, cam, center, rAxis, uAxis, radius, mode, progress, time, intensity, rgb, alpha);
    }

    private static void drawSigilPlane(CombatFlow flow, Matrix4f pose, Vec3 cam, Vec3 center,
                                       Vec3 axisU, Vec3 axisV, float radius,
                                       float mode, float progress, float time, float intensity,
                                       int rgb, float alpha) {
        ShaderInstance shader = XuYuShiShaders.sigil();
        if (shader == null || alpha < 0.008f || radius < 0.02f) return;
        flow.finish(time);

        RenderSystem.setShader(() -> shader);
        setUniform(shader, "SgTime", time);
        setUniform(shader, "SgProgress", progress);
        setUniform(shader, "SgMode", mode);
        setUniform(shader, "SgIntensity", intensity);

        float cr = ((rgb >> 16) & 255) / 255f;
        float cg = ((rgb >> 8) & 255) / 255f;
        float cb = (rgb & 255) / 255f;
        double cx = center.x - cam.x;
        double cy = center.y - cam.y;
        double cz = center.z - cam.z;
        Vec3 u = axisU.scale(radius);
        Vec3 v = axisV.scale(radius);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
                DefaultVertexFormat.POSITION_TEX_COLOR);
        buf.addVertex(pose, (float) (cx - u.x - v.x), (float) (cy - u.y - v.y), (float) (cz - u.z - v.z))
                .setUv(-1f, -1f).setColor(cr, cg, cb, alpha);
        buf.addVertex(pose, (float) (cx + u.x - v.x), (float) (cy + u.y - v.y), (float) (cz + u.z - v.z))
                .setUv(1f, -1f).setColor(cr, cg, cb, alpha);
        buf.addVertex(pose, (float) (cx + u.x + v.x), (float) (cy + u.y + v.y), (float) (cz + u.z + v.z))
                .setUv(1f, 1f).setColor(cr, cg, cb, alpha);
        buf.addVertex(pose, (float) (cx - u.x + v.x), (float) (cy - u.y + v.y), (float) (cz - u.z + v.z))
                .setUv(-1f, 1f).setColor(cr, cg, cb, alpha);
        drawMesh(buf);
    }

    /** 3D 前凸半球羽化气浪穹壳（第一/第三人称统一使用，侧面观察仍有真实厚度与弧度）。 */
    private static void drawParryWaveDome(CombatFlow flow, Matrix4f pose, Vec3 cam, Vec3 baseCenter,
                                          Vec3 axisU, Vec3 axisV, Vec3 bulgeFwd,
                                          float radius, float depth,
                                          float mode, float progress, float time, float intensity, float alpha) {
        ShaderInstance shader = XuYuShiShaders.parryWave();
        if (shader == null || alpha < 0.008f || radius < 0.02f) return;
        flow.finish(time);

        RenderSystem.setShader(() -> shader);
        setUniform(shader, "PwTime", time);
        setUniform(shader, "PwMode", mode);
        setUniform(shader, "PwProgress", progress);
        setUniform(shader, "PwIntensity", intensity);

        double cx = baseCenter.x - cam.x;
        double cy = baseCenter.y - cam.y;
        double cz = baseCenter.z - cam.z;
        CombatMesh dome = CombatMesh.dome();
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
                DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int i = 0; i < dome.size(); i++) {
            CombatMesh.Point p = dome.point(i);
            float x = p.u() * radius, y = p.v() * radius, z = depth * (float) p.z();
            float px = (float) (cx + axisU.x * x + axisV.x * y + bulgeFwd.x * z);
            float py = (float) (cy + axisU.y * x + axisV.y * y + bulgeFwd.y * z);
            float pz = (float) (cz + axisU.z * x + axisV.z * y + bulgeFwd.z * z);
            buf.addVertex(pose, px, py, pz).setUv(p.u(), p.v()).setColor(1f, 1f, 1f, alpha);
        }
        drawMesh(buf);
    }

    private static void setUniform(ShaderInstance shader, String name, float val) {
        var u = shader.getUniform(name);
        if (u != null) u.set(val);
    }

    private static void drawMesh(BufferBuilder buf) {
        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }

    private static Vector3f computeRight(Vector3f fwd) {
        Vector3f r = new Vector3f(fwd).cross(new Vector3f(0f, 1f, 0f));
        if (r.lengthSquared() < 1e-4f) {
            r.set(1f, 0f, 0f);
        } else {
            r.normalize();
        }
        return r;
    }
}


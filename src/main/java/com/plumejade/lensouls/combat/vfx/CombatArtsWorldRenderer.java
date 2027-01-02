package com.plumejade.lensouls.combat.vfx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.plumejade.lensouls.client.fx.CameraShake;
import com.plumejade.lensouls.client.fx.ElementGpuParticles;
import com.plumejade.lensouls.combat.ronin.RoninArtMode;
import com.plumejade.lensouls.combat.ronin.client.RoninClientHud;
import com.plumejade.lensouls.combat.xuyushi.XuYuShiShaders;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;

/**
 * 「虚与实 / 浪人剑技」真 3D 体积世界特效渲染器（挂 {@code WorldFxPass}，Iris 光影兼容，零原版粒子）。
 * <p>
 * 视觉语言：黑暗幻想 / 哥特晶棱 / 厚重有分量的多层 3D 弯曲刃弧、锥柱光矛、双螺旋光带、
 * 棱晶穹壳护盾与多面体冲击壳，杜绝平面 2D 纸片感与单薄细线。
 */
@OnlyIn(Dist.CLIENT)
public final class CombatArtsWorldRenderer {

    private static final float PAL_CRIMSON = 0.0f;
    private static final float PAL_ICE = 1.0f;
    private static final float PAL_GOLD = 2.0f;
    private static final float PAL_SWIFT = 3.0f;
    private static final float PAL_STEEL = 4.0f;

    private static final class ActiveFx {
        final int kind;
        final int actorId;
        final Vec3 origin;
        final Vec3 dir;
        final float scale;
        final float extra;
        final float duration;
        float t;
        final Deque<Vec3> trail = new ArrayDeque<>();
        int sparkAccum;

        ActiveFx(CombatArtsFxPacket p, float duration) {
            this.kind = p.kind();
            this.actorId = p.actorId();
            this.origin = new Vec3(p.x(), p.y(), p.z());
            Vec3 d = new Vec3(p.dx(), p.dy(), p.dz());
            this.dir = d.lengthSqr() > 1e-6 ? d.normalize() : new Vec3(0, 0, 1);
            this.scale = p.scale() <= 0f ? 1.0f : p.scale();
            this.extra = p.extra();
            this.duration = Math.max(0.12f, duration);
        }
    }

    private static final class RibbonSample {
        final Vec3 pos;
        final long bornNanos;

        RibbonSample(Vec3 pos, long bornNanos) {
            this.pos = pos;
            this.bornNanos = bornNanos;
        }
    }

    private static final List<ActiveFx> EFFECTS = new ArrayList<>();
    private static final Deque<RibbonSample> SWIFT_LEFT = new ArrayDeque<>();
    private static final Deque<RibbonSample> SWIFT_RIGHT = new ArrayDeque<>();
    private static long lastSwiftSampleNanos = 0L;

    private CombatArtsWorldRenderer() {}

    public static void clear() {
        EFFECTS.clear();
        SWIFT_LEFT.clear();
        SWIFT_RIGHT.clear();
        lastSwiftSampleNanos = 0L;
    }

    public static boolean wantsRender() {
        if (!EFFECTS.isEmpty() || !SWIFT_LEFT.isEmpty() || !SWIFT_RIGHT.isEmpty()) return true;
        return RoninClientHud.isInStance()
                && RoninClientHud.currentMode() == RoninArtMode.SWIFT_STRIKE
                && RoninClientHud.chargeProgress() > 0.18f;
    }

    public static void accept(CombatArtsFxPacket p) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 pos = new Vec3(p.x(), p.y(), p.z());
        Vec3 rawDir = new Vec3(p.dx(), p.dy(), p.dz());
        Vec3 dir = rawDir.lengthSqr() > 1e-6 ? rawDir.normalize() : new Vec3(0, 0, 1);
        Vector3f fwd = new Vector3f((float) dir.x, (float) dir.y, (float) dir.z);
        Vector3f right = computeRight(fwd);
        Vector3f up = new Vector3f(right).cross(fwd).normalize();

        switch (p.kind()) {
            case CombatArtsFxPacket.KIND_XYS_RED_MELEE_WAVE -> {
                EFFECTS.add(new ActiveFx(p, 0.48f));
                ElementGpuParticles.spawnBladeSwingSparks(pos, right, fwd, 0, 1.35f);
            }
            case CombatArtsFxPacket.KIND_XYS_RED_BOW_BEAM -> {
                EFFECTS.add(new ActiveFx(p, 0.60f));
                ElementGpuParticles.spawnHitSplash(pos.add(dir.scale(1.6)), fwd, up, 0, 1.4f);
            }
            case CombatArtsFxPacket.KIND_XYS_RED_GUN_LAUNCH -> {
                EFFECTS.add(new ActiveFx(p, 0.56f));
                ElementGpuParticles.spawnHitSplash(pos, fwd, up, 0, 1.15f);
            }
            case CombatArtsFxPacket.KIND_XYS_RED_GUN_EXPLODE -> {
                // 终止同施法者的飞行中飞弹
                EFFECTS.removeIf(e -> e.kind == CombatArtsFxPacket.KIND_XYS_RED_GUN_LAUNCH && e.actorId == p.actorId());
                EFFECTS.add(new ActiveFx(p, 0.55f));
                ElementGpuParticles.spawnHitSplash(pos, right, up, 0, 2.2f);
                if (mc.player != null && p.actorId() == mc.player.getId()) {
                    CameraShake.trigger(false);
                }
            }
            case CombatArtsFxPacket.KIND_XYS_BLUE_PARRY_STANCE -> {
                EFFECTS.removeIf(e -> e.kind == CombatArtsFxPacket.KIND_XYS_BLUE_PARRY_STANCE && e.actorId == p.actorId());
                EFFECTS.add(new ActiveFx(p, Math.max(0.25f, p.scale())));
            }
            case CombatArtsFxPacket.KIND_XYS_BLUE_PARRY_SUCCESS -> {
                EFFECTS.removeIf(e -> e.kind == CombatArtsFxPacket.KIND_XYS_BLUE_PARRY_STANCE && e.actorId == p.actorId());
                EFFECTS.add(new ActiveFx(p, 0.48f));
                ElementGpuParticles.spawnHitSplash(pos, right, up, 1, 2.1f);
                if (mc.player != null && p.actorId() == mc.player.getId()) {
                    CameraShake.trigger(false);
                }
            }
            case CombatArtsFxPacket.KIND_XYS_BLUE_RANGED_GUARD ->
                    EFFECTS.add(new ActiveFx(p, 0.40f));
            case CombatArtsFxPacket.KIND_XYS_RED_BUFF_ACTIVATE ->
                    EFFECTS.add(new ActiveFx(p, 0.48f));
            case CombatArtsFxPacket.KIND_XYS_RED_BUFF_HIT -> {
                EFFECTS.add(new ActiveFx(p, 0.26f));
                ElementGpuParticles.spawnHitSplash(pos, right, up, 0, 1.0f);
            }
            case CombatArtsFxPacket.KIND_XYS_BLUE_DR_HIT -> {
                EFFECTS.add(new ActiveFx(p, 0.26f));
                ElementGpuParticles.spawnHitSplash(pos, right, up, 1, 0.9f);
            }
            case CombatArtsFxPacket.KIND_RONIN_STANCE_ENTER ->
                    EFFECTS.add(new ActiveFx(p, 0.46f));
            case CombatArtsFxPacket.KIND_RONIN_POWER_PERFECT_PING -> {
                EFFECTS.add(new ActiveFx(p, 0.38f));
                ElementGpuParticles.spawnHitSplash(pos, right, up, 2, 1.3f);
            }
            case CombatArtsFxPacket.KIND_RONIN_POWER_SLASH -> {
                EFFECTS.add(new ActiveFx(p, 0.46f));
                boolean perfect = p.extra() > 0.5f;
                ElementGpuParticles.spawnBladeSwingSparks(pos, right, fwd, perfect ? 2 : 1, perfect ? 1.8f : 1.15f);
                if (perfect && mc.player != null && p.actorId() == mc.player.getId()) {
                    CameraShake.trigger(false);
                }
            }
            case CombatArtsFxPacket.KIND_RONIN_SWIFT_SLASH -> {
                EFFECTS.add(new ActiveFx(p, 0.38f));
                ElementGpuParticles.spawnBladeSwingSparks(pos, right, fwd, 1, 1.5f);
            }
            case CombatArtsFxPacket.KIND_RONIN_STANCE_BREAK -> {
                EFFECTS.add(new ActiveFx(p, 0.42f));
                ElementGpuParticles.spawnHitSplash(pos, right, up, 3, 1.3f);
            }
        }
    }

    public static void render(Minecraft mc, Vec3 cam, Matrix4f pose, float time, float dt) {
        render(mc, cam, pose, time, dt, 1.0f);
    }

    public static void render(Minecraft mc, Vec3 cam, Matrix4f pose, float time, float dt, float partialTick) {
        long now = System.nanoTime();
        sampleSwiftRibbons(mc, now, partialTick);

        Iterator<ActiveFx> it = EFFECTS.iterator();
        while (it.hasNext()) {
            ActiveFx fx = it.next();
            fx.t += dt;
            float prog = fx.t / fx.duration;
            if (prog >= 1.0f) {
                it.remove();
                continue;
            }
            renderOne(mc, cam, pose, fx, prog, time, partialTick);
        }

        renderSwiftRibbons(mc, cam, pose, now, partialTick);
    }

    private static Vec3 interpolatedCenter(Entity actor, float partialTick, double yOffset) {
        return actor.getPosition(partialTick).add(0.0, yOffset, 0.0);
    }

    private static void renderOne(Minecraft mc, Vec3 cam, Matrix4f pose, ActiveFx fx, float prog, float time, float partialTick) {
        Vector3f fwd = new Vector3f((float) fx.dir.x, (float) fx.dir.y, (float) fx.dir.z).normalize();
        Vector3f right = computeRight(fwd);
        Vector3f up = new Vector3f(right).cross(fwd).normalize();
        float easeOut = 1.0f - (1.0f - prog) * (1.0f - prog);

        switch (fx.kind) {
            case CombatArtsFxPacket.KIND_XYS_RED_MELEE_WAVE -> {
                double travel = (fx.scale <= 0.1f ? 10.8 : fx.scale) * easeOut;
                Vec3 center = fx.origin.add(fx.dir.scale(travel));
                if (fx.trail.isEmpty() || fx.trail.peekLast().distanceToSqr(center) > 0.08) {
                    fx.trail.addLast(center);
                    while (fx.trail.size() > 14) fx.trail.pollFirst();
                }
                if (fx.sparkAccum++ % 5 == 0) {
                    ElementGpuParticles.spawnBladeSwingSparks(center, right, fwd, 0, 0.9f);
                }
                // 3 层交错饱满 3D 弯曲月牙刃弧 + 纵脊斩刃 + 尾迹丝带
                drawCurvedArcSlash(pose, cam, center, fwd, right, up, 2.55f, 1.12f, 134f, 11f, PAL_CRIMSON, prog, time, 1.35f, 0.96f);
                drawCurvedArcSlash(pose, cam, center.add(fx.dir.scale(-0.35)), fwd, right, up, 2.15f, 0.88f, 118f, -18f, PAL_CRIMSON, prog, time + 0.6f, 1.15f, 0.82f);
                drawCurvedArcSlash(pose, cam, center.add(fx.dir.scale(-0.15)), fwd, up, right, 1.85f, 0.72f, 92f, 0f, PAL_CRIMSON, prog, time + 1.2f, 1.10f, 0.74f);
                drawTrailRibbon(pose, cam, fx.trail, up, 0.52f * (1f - prog * 0.4f), 0xE62848, 0xFFE6A0, 0.72f * (1f - prog));
            }
            case CombatArtsFxPacket.KIND_XYS_RED_BOW_BEAM -> {
                float len = fx.scale <= 0.5f ? 16.0f : fx.scale;
                float fade = 1.0f - prog * prog;
                // 8 面 3D 锥柱光矛（外绯红能鞘 + 内香槟金核）
                drawEnergyCylinder(pose, cam, fx.origin, fx.dir, len, 0.36f * (1.0f - prog * 0.65f), 0.16f * (1.0f - prog * 0.65f), 0xE82648, 0x520718, fade * 0.84f);
                drawEnergyCylinder(pose, cam, fx.origin, fx.dir, len, 0.15f * (1.0f - prog * 0.6f), 0.06f * (1.0f - prog * 0.6f), 0xFFE8A8, 0xF04462, fade * 0.96f);
                // 双螺旋 3D 光带
                drawHelicalRibbon(pose, cam, fx.origin, fx.dir, right, up, len, 0.62f + prog * 0.45f, 0.22f * fade, 2.8f, time * 5.0f, 0xF03252, 0xFFE6A2, fade * 0.78f);
                drawHelicalRibbon(pose, cam, fx.origin, fx.dir, right, up, len, 0.62f + prog * 0.45f, 0.18f * fade, 2.8f, time * 5.0f + (float) Math.PI, 0xFFE296, 0xE82648, fade * 0.70f);
                // 沿途 3 道扩张 3D 菱形音爆锥环
                for (int i = 0; i < 3; i++) {
                    float dAt = 3.2f + i * 4.2f;
                    float localP = Mth.clamp((prog - i * 0.08f) / 0.80f, 0f, 1f);
                    if (localP <= 0f || localP >= 1f) continue;
                    Vec3 rp = fx.origin.add(fx.dir.scale(dAt));
                    float rr = 0.55f + localP * 1.65f;
                    drawDiamondRing3D(pose, cam, rp, fwd, right, up, rr, 0.24f * (1f - localP * 0.45f), 0.35f, 0x4E0818, 0xF23656, 0xFFE4A0, (1f - localP) * 0.90f);
                }
            }
            case CombatArtsFxPacket.KIND_XYS_RED_GUN_LAUNCH -> {
                double speed = fx.scale <= 1f ? 32.0 : fx.scale;
                Vec3 pos = fx.origin.add(fx.dir.scale(fx.t * speed));
                fx.trail.addLast(pos);
                while (fx.trail.size() > 18) fx.trail.pollFirst();
                drawSpinningOctahedron(pose, cam, pos, fwd, right, up, 0.42f, 0.92f, time * 11.0f, 0x520818, 0xFF3456, 0xFFEAA8, 0.96f);
                drawTrailRibbon(pose, cam, fx.trail, up, 0.34f, 0xE82648, 0xFFE8A4, 0.90f);
                drawTrailRibbon(pose, cam, fx.trail, right, 0.34f, 0x5A0A1A, 0xFF5670, 0.72f);
            }
            case CombatArtsFxPacket.KIND_XYS_RED_GUN_EXPLODE -> {
                float maxR = fx.scale <= 0.5f ? 3.8f : fx.scale;
                float r = 0.55f + maxR * easeOut;
                float fade = 1.0f - prog;
                // 3D 多面体扩张冲击穹壳
                drawFacetedSphereShell(pose, cam, fx.origin, r, 0x4E0818, 0xEE2B4D, 0xFFE6A2, fade * 0.68f);
                // 双道正交倾斜 3D 菱形冲击环
                drawDiamondRing3D(pose, cam, fx.origin, new Vector3f(0, 1, 0), new Vector3f(1, 0, 0), new Vector3f(0, 0, 1), r * 1.18f, 0.48f * fade + 0.12f, 0.42f, 0x4E0818, 0xF03252, 0xFFE296, fade * 0.92f);
                drawDiamondRing3D(pose, cam, fx.origin, fwd, right, up, r * 1.05f, 0.38f * fade + 0.10f, 0.34f, 0x4A0817, 0xFF6076, 0xFFF0C2, fade * 0.85f);
                drawCrystalStar3D(pose, cam, fx.origin, 1.35f + maxR * 0.45f * easeOut, 0.24f * fade, 0xF03252, 0xFFE9A8, fade * 0.92f);
            }
            case CombatArtsFxPacket.KIND_XYS_BLUE_PARRY_STANCE -> {
                Vec3 center = fx.origin.add(fx.dir.scale(1.22));
                Vector3f sFwd = fwd, sRight = right, sUp = up;
                Entity actor = mc.level != null ? mc.level.getEntity(fx.actorId) : null;
                if (actor != null) {
                    Vec3 look = actor.getViewVector(partialTick).normalize();
                    sFwd = new Vector3f((float) look.x, (float) look.y, (float) look.z);
                    sRight = computeRight(sFwd);
                    sUp = new Vector3f(sRight).cross(sFwd).normalize();
                    center = actor.getEyePosition(partialTick).add(look.scale(1.18)).subtract(0, 0.14, 0);
                }
                float open = Math.min(1f, fx.t / 0.09f);
                float out = prog > 0.82f ? (1f - prog) / 0.18f : 1f;
                float env = open * out;
                // 真 3D 前凸 8 面棱晶穹壳护盾 + 外圈慢转香槟金菱环
                drawCrystalShieldDome(pose, cam, center, sFwd, sRight, sUp, 1.28f * (0.75f + 0.25f * open), 0.34f, time, env);
                float ang = time * 1.8f;
                Vector3f rRot = new Vector3f(sRight).mul((float) Math.cos(ang)).add(new Vector3f(sUp).mul((float) Math.sin(ang)));
                Vector3f uRot = new Vector3f(sRight).mul((float) -Math.sin(ang)).add(new Vector3f(sUp).mul((float) Math.cos(ang)));
                drawDiamondRing3D(pose, cam, center.add(new Vec3(sFwd.x, sFwd.y, sFwd.z).scale(0.18)), sFwd, rRot, uRot, 1.38f * (0.8f + 0.2f * open), 0.13f, 0.22f, 0x204258, 0x4AD6FF, 0xE6D3A2, env * 0.90f);
            }
            case CombatArtsFxPacket.KIND_XYS_BLUE_PARRY_SUCCESS -> {
                float r1 = 0.8f + 3.4f * easeOut;
                float r2 = 0.5f + 2.4f * easeOut;
                float fade = 1f - prog;
                drawDiamondRing3D(pose, cam, fx.origin, fwd, right, up, r1, 0.42f * fade + 0.10f, 0.40f, 0x0C2A42, 0x44DCFF, 0xF2FAFF, fade * 0.96f);
                drawDiamondRing3D(pose, cam, fx.origin, new Vector3f(0, 1, 0), new Vector3f(1, 0, 0), new Vector3f(0, 0, 1), r2, 0.32f * fade + 0.08f, 0.32f, 0x0D2C44, 0x7AEBFF, 0xE6D5A6, fade * 0.88f);
                drawCrystalStar3D(pose, cam, fx.origin, 1.1f + 2.6f * easeOut, 0.22f * fade + 0.04f, 0x4AD8FF, 0xF4FBFF, fade * 0.96f);
            }
            case CombatArtsFxPacket.KIND_XYS_BLUE_RANGED_GUARD -> {
                float r = 1.65f - 0.65f * easeOut;
                float fade = 1f - prog;
                Entity actor = mc.level != null ? mc.level.getEntity(fx.actorId) : null;
                Vec3 center = actor != null ? interpolatedCenter(actor, partialTick, 1.0) : fx.origin;
                drawDiamondRing3D(pose, cam, center, new Vector3f(0, 1, 0), new Vector3f(1, 0, 0), new Vector3f(0, 0, 1), r, 0.28f, 0.36f, 0x0E2F4C, 0x42D8FF, 0xF0FAFF, fade * 0.90f);
            }
            case CombatArtsFxPacket.KIND_XYS_RED_BUFF_ACTIVATE -> {
                float fade = 1f - prog;
                Entity actor = mc.level != null ? mc.level.getEntity(fx.actorId) : null;
                Vec3 feet = actor != null ? actor.getPosition(partialTick) : fx.origin.subtract(0, 0.95, 0);
                drawHelicalRibbon(pose, cam, feet, new Vec3(0, 1, 0), new Vector3f(1, 0, 0), new Vector3f(0, 0, 1), 2.15f * easeOut + 0.4f, 1.05f, 0.26f * fade, 1.8f, time * 6.0f, 0xE8244A, 0xFFE6A2, fade * 0.88f);
                drawHelicalRibbon(pose, cam, feet, new Vec3(0, 1, 0), new Vector3f(1, 0, 0), new Vector3f(0, 0, 1), 2.15f * easeOut + 0.4f, 1.05f, 0.24f * fade, 1.8f, time * 6.0f + (float) Math.PI, 0x56091B, 0xFF6076, fade * 0.80f);
            }
            case CombatArtsFxPacket.KIND_XYS_RED_BUFF_HIT ->
                    drawCurvedArcSlash(pose, cam, fx.origin, fwd, right, up, 1.38f, 0.54f, 140f, 28f, PAL_CRIMSON, prog, time, 1.25f, 0.94f);
            case CombatArtsFxPacket.KIND_XYS_BLUE_DR_HIT ->
                    drawCrystalShieldDome(pose, cam, fx.origin, fwd, right, up, 1.05f + 0.35f * easeOut, 0.26f, time * 2f, 1f - prog);
            case CombatArtsFxPacket.KIND_RONIN_STANCE_ENTER -> {
                float pal = fx.extra > 0.5f ? PAL_SWIFT : PAL_GOLD;
                Entity actor = mc.level != null ? mc.level.getEntity(fx.actorId) : null;
                Vec3 center = actor != null ? interpolatedCenter(actor, partialTick, 0.9) : fx.origin;
                drawCurvedArcSlash(pose, cam, center, new Vector3f(0, 0, 1), new Vector3f(1, 0, 0), new Vector3f(0, 1, 0), 2.1f - 0.5f * easeOut, 0.65f, 260f, 0f, pal, prog, time, 1.05f, 0.84f);
            }
            case CombatArtsFxPacket.KIND_RONIN_POWER_PERFECT_PING -> {
                float fade = 1f - prog;
                Entity actor = mc.level != null ? mc.level.getEntity(fx.actorId) : null;
                Vec3 center = fx.origin;
                Vector3f pFwd = fwd, pRight = right, pUp = up;
                if (actor != null) {
                    Vec3 look = actor.getViewVector(partialTick).normalize();
                    pFwd = new Vector3f((float) look.x, (float) look.y, (float) look.z);
                    pRight = computeRight(pFwd);
                    pUp = new Vector3f(pRight).cross(pFwd).normalize();
                    center = actor.getEyePosition(partialTick).add(look.scale(1.25)).subtract(0, 0.15, 0);
                }
                drawCrystalStar3D(pose, cam, center, 0.55f + 1.15f * easeOut, 0.16f * fade + 0.03f, 0xFFB81C, 0xFFF8D6, fade * 0.98f);
                drawDiamondRing3D(pose, cam, center, pFwd, pRight, pUp, 1.25f - 0.62f * easeOut, 0.18f, 0.22f, 0x5A2704, 0xFFBC1F, 0xFFF6CF, fade * 0.94f);
            }
            case CombatArtsFxPacket.KIND_RONIN_POWER_SLASH -> {
                boolean perfect = fx.extra > 0.5f;
                if (perfect) {
                    // 史诗双层交错熔金巨弧 + 地面冲击锥环
                    drawCurvedArcSlash(pose, cam, fx.origin, fwd, right, up, 5.1f, 1.65f, 198f, 9f, PAL_GOLD, prog, time, 1.40f, 0.98f);
                    drawCurvedArcSlash(pose, cam, fx.origin.add(0, 0.25, 0), fwd, right, up, 4.4f, 1.32f, 178f, -15f, PAL_GOLD, prog, time + 0.5f, 1.25f, 0.88f);
                    float gr = 1.2f + 4.8f * easeOut;
                    drawDiamondRing3D(pose, cam, fx.origin.subtract(0, 1.0, 0), new Vector3f(0, 1, 0), new Vector3f(1, 0, 0), new Vector3f(0, 0, 1), gr, 0.62f * (1f - prog) + 0.12f, 0.45f, 0x5E2804, 0xFFB81C, 0xFFF7D4, (1f - prog) * 0.90f);
                } else {
                    drawCurvedArcSlash(pose, cam, fx.origin, fwd, right, up, 3.85f, 1.24f, 170f, 8f, PAL_STEEL, prog, time, 1.22f, 0.94f);
                }
            }
            case CombatArtsFxPacket.KIND_RONIN_SWIFT_SLASH -> {
                float dist = Math.max(2.0f, fx.scale);
                Vec3 end = fx.origin.add(fx.dir.scale(dist));
                drawCurvedArcSlash(pose, cam, end, fwd, right, up, 3.8f, 1.15f, 190f, 3f, PAL_SWIFT, prog, time, 1.32f, 0.96f);
                // 沿突进位移的双道疾风 3D 残影带
                Deque<Vec3> pathL = new ArrayDeque<>();
                Deque<Vec3> pathR = new ArrayDeque<>();
                Vec3 rOff = new Vec3(right.x, right.y, right.z).scale(0.65);
                for (int i = 0; i <= 8; i++) {
                    Vec3 p = fx.origin.lerp(end, i / 8.0).add(0, 0.9, 0);
                    pathL.addLast(p.subtract(rOff));
                    pathR.addLast(p.add(rOff));
                }
                float fade = 1f - prog;
                drawTrailRibbon(pose, cam, pathL, new Vector3f(0, 1, 0), 0.42f * fade, 0x38E4F0, 0xF0FFFF, fade * 0.85f);
                drawTrailRibbon(pose, cam, pathR, new Vector3f(0, 1, 0), 0.42f * fade, 0x0B3E4C, 0x7FF6FF, fade * 0.80f);
            }
            case CombatArtsFxPacket.KIND_RONIN_STANCE_BREAK -> {
                float fade = 1f - prog;
                Entity actor = mc.level != null ? mc.level.getEntity(fx.actorId) : null;
                Vec3 center = actor != null ? interpolatedCenter(actor, partialTick, 1.0) : fx.origin;
                drawDiamondRing3D(pose, cam, center, new Vector3f(0, 1, 0), new Vector3f(1, 0, 0), new Vector3f(0, 0, 1), 1.0f + 1.9f * easeOut, 0.28f * fade + 0.06f, 0.35f, 0x4E1A0C, 0xFF5648, 0xFFE6C8, fade * 0.92f);
            }
        }
    }

    private static void sampleSwiftRibbons(Minecraft mc, long now, float partialTick) {
        long maxAge = 280_000_000L;
        while (!SWIFT_LEFT.isEmpty() && now - SWIFT_LEFT.peekFirst().bornNanos > maxAge) SWIFT_LEFT.pollFirst();
        while (!SWIFT_RIGHT.isEmpty() && now - SWIFT_RIGHT.peekFirst().bornNanos > maxAge) SWIFT_RIGHT.pollFirst();

        Player p = mc.player;
        if (p == null || !RoninClientHud.isInStance()
                || RoninClientHud.currentMode() != RoninArtMode.SWIFT_STRIKE
                || RoninClientHud.smoothChargeProgress() <= 0.18f) {
            return;
        }
        Vec3 look = p.getViewVector(partialTick);
        Vector3f fwd = new Vector3f((float) look.x, 0f, (float) look.z);
        if (fwd.lengthSquared() < 1e-4f) fwd.set(0f, 0f, 1f);
        else fwd.normalize();
        Vector3f r = computeRight(fwd);
        Vec3 waist = p.getPosition(partialTick).add(0, 0.95, 0);
        Vec3 leftPos = waist.subtract(r.x * 0.58, 0, r.z * 0.58);
        Vec3 rightPos = waist.add(r.x * 0.58, 0, r.z * 0.58);

        // 传送断链保护：位移异常直接清空历史节点
        if (!SWIFT_LEFT.isEmpty() && SWIFT_LEFT.peekLast().pos.distanceToSqr(leftPos) > 16.0) {
            SWIFT_LEFT.clear();
            SWIFT_RIGHT.clear();
        }
        boolean timeDue = (now - lastSwiftSampleNanos >= 12_000_000L);
        boolean distDue = SWIFT_LEFT.isEmpty() || SWIFT_LEFT.peekLast().pos.distanceToSqr(leftPos) > 0.0064;
        if (!timeDue && !distDue) return;
        lastSwiftSampleNanos = now;

        SWIFT_LEFT.addLast(new RibbonSample(leftPos, now));
        SWIFT_RIGHT.addLast(new RibbonSample(rightPos, now));
        while (SWIFT_LEFT.size() > 22) SWIFT_LEFT.pollFirst();
        while (SWIFT_RIGHT.size() > 22) SWIFT_RIGHT.pollFirst();
    }

    private static void renderSwiftRibbons(Minecraft mc, Vec3 cam, Matrix4f pose, long now, float partialTick) {
        long maxAge = 280_000_000L;
        // 头部锚点实时读取当前帧插值腰位，消除 20Hz / 55Hz 拍频轻颤
        Vec3 liveL = null, liveR = null;
        Player p = mc.player;
        if (p != null && RoninClientHud.isInStance()
                && RoninClientHud.currentMode() == RoninArtMode.SWIFT_STRIKE
                && RoninClientHud.smoothChargeProgress() > 0.18f) {
            Vec3 look = p.getViewVector(partialTick);
            Vector3f fwd = new Vector3f((float) look.x, 0f, (float) look.z);
            if (fwd.lengthSquared() < 1e-4f) fwd.set(0f, 0f, 1f);
            else fwd.normalize();
            Vector3f r = computeRight(fwd);
            Vec3 waist = p.getPosition(partialTick).add(0, 0.95, 0);
            liveL = waist.subtract(r.x * 0.58, 0, r.z * 0.58);
            liveR = waist.add(r.x * 0.58, 0, r.z * 0.58);
        }

        if (!SWIFT_LEFT.isEmpty()) {
            drawAgeTrailRibbon(pose, cam, SWIFT_LEFT, liveL, now, maxAge, new Vector3f(0, 1, 0), 0.24f, 0x38E4F0, 0xEFFFFF, 0.72f);
        }
        if (!SWIFT_RIGHT.isEmpty()) {
            drawAgeTrailRibbon(pose, cam, SWIFT_RIGHT, liveR, now, maxAge, new Vector3f(0, 1, 0), 0.24f, 0x0C3C4A, 0x80F5FF, 0.68f);
        }
    }

    /** 按节点真实存活年龄（ms）连续插值宽度与颜色，彻底消除出队时的跳阶与轻颤。 */
    private static void drawAgeTrailRibbon(Matrix4f pose, Vec3 cam, Deque<RibbonSample> samples,
                                           Vec3 liveHead, long now, long maxAgeNanos,
                                           Vector3f sideAxis, float maxWidth,
                                           int tailCol, int headCol, float alpha) {
        int total = samples.size() + (liveHead != null ? 1 : 0);
        if (total < 2) return;
        float tr = ((tailCol >>> 16) & 0xFF) / 255f;
        float tg = ((tailCol >>> 8) & 0xFF) / 255f;
        float tb = (tailCol & 0xFF) / 255f;
        float hr = ((headCol >>> 16) & 0xFF) / 255f;
        float hg = ((headCol >>> 8) & 0xFF) / 255f;
        float hb = (headCol & 0xFF) / 255f;

        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        for (RibbonSample s : samples) {
            float life = 1.0f - Mth.clamp((now - s.bornNanos) / (float) maxAgeNanos, 0f, 1f);
            float hw = maxWidth * 0.5f * life;
            float a = Mth.clamp(alpha * life * life, 0f, 1f);
            float mr = Mth.lerp(life, tr, hr) * a;
            float mg = Mth.lerp(life, tg, hg) * a;
            float mb = Mth.lerp(life, tb, hb) * a;
            float x = (float) (s.pos.x - cam.x);
            float y = (float) (s.pos.y - cam.y);
            float z = (float) (s.pos.z - cam.z);
            buf.addVertex(pose, x + sideAxis.x * hw, y + sideAxis.y * hw, z + sideAxis.z * hw).setColor(mr, mg, mb, a);
            buf.addVertex(pose, x - sideAxis.x * hw, y - sideAxis.y * hw, z - sideAxis.z * hw).setColor(mr, mg, mb, a);
        }
        if (liveHead != null) {
            float hw = maxWidth * 0.5f;
            float a = Mth.clamp(alpha, 0f, 1f);
            float mr = hr * a, mg = hg * a, mb = hb * a;
            float x = (float) (liveHead.x - cam.x);
            float y = (float) (liveHead.y - cam.y);
            float z = (float) (liveHead.z - cam.z);
            buf.addVertex(pose, x + sideAxis.x * hw, y + sideAxis.y * hw, z + sideAxis.z * hw).setColor(mr, mg, mb, a);
            buf.addVertex(pose, x - sideAxis.x * hw, y - sideAxis.y * hw, z - sideAxis.z * hw).setColor(mr, mg, mb, a);
        }
        BufferUploader.drawWithShader(buf.buildOrThrow());
    }

    // =========================================================================
    //  3D 立体网格原语（全部支持深度测试与预乘 Alpha，无 2D 纸片感）
    // =========================================================================

    private static void drawCurvedArcSlash(Matrix4f pose, Vec3 cam, Vec3 center,
                                           Vector3f fwd, Vector3f right, Vector3f up,
                                           float radius, float thickness, float arcSpanDeg, float tiltDeg,
                                           float palette, float prog, float time, float intensity, float alpha) {
        ShaderInstance shader = XuYuShiShaders.slash();
        if (shader == null) return;

        float tilt = (float) Math.toRadians(tiltDeg);
        float ct = (float) Math.cos(tilt), st = (float) Math.sin(tilt);
        Vector3f rT = new Vector3f(right).mul(ct).add(new Vector3f(up).mul(st));
        Vector3f uT = new Vector3f(right).mul(-st).add(new Vector3f(up).mul(ct));

        int segs = 26;
        float halfSpan = (float) Math.toRadians(arcSpanDeg * 0.5f);
        float rIn = Math.max(0.25f, radius - thickness);
        float rOut = radius;

        RenderSystem.setShader(() -> shader);
        var uTime = shader.getUniform("CsTime");
        if (uTime != null) uTime.set(time);
        var uProg = shader.getUniform("CsProgress");
        if (uProg != null) uProg.set(prog);
        var uPal = shader.getUniform("CsPalette");
        if (uPal != null) uPal.set(palette);
        var uInt = shader.getUniform("CsIntensity");
        if (uInt != null) uInt.set(intensity);

        float cx = (float) (center.x - cam.x);
        float cy = (float) (center.y - cam.y);
        float cz = (float) (center.z - cam.z);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int i = 0; i <= segs; i++) {
            float u = i / (float) segs;
            float a = -halfSpan + 2.0f * halfSpan * u;
            float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
            // 沿弧微微拱起，形成真正有纵深的 3D 弧壳而非平板扇环
            float arch = (float) Math.sin(u * Math.PI) * thickness * 0.22f;
            float dirX = fwd.x * ca + rT.x * sa;
            float dirY = fwd.y * ca + rT.y * sa;
            float dirZ = fwd.z * ca + rT.z * sa;

            buf.addVertex(pose, cx + dirX * rOut + uT.x * arch, cy + dirY * rOut + uT.y * arch, cz + dirZ * rOut + uT.z * arch)
                    .setUv(u, 1.0f).setColor(1f, 1f, 1f, alpha);
            buf.addVertex(pose, cx + dirX * rIn - uT.x * (arch * 0.5f), cy + dirY * rIn - uT.y * (arch * 0.5f), cz + dirZ * rIn - uT.z * (arch * 0.5f))
                    .setUv(u, 0.0f).setColor(1f, 1f, 1f, alpha);
        }
        BufferUploader.drawWithShader(buf.buildOrThrow());
    }

    private static void drawEnergyCylinder(Matrix4f pose, Vec3 cam, Vec3 start, Vec3 dir,
                                           float len, float rStart, float rEnd,
                                           int colStart, int colEnd, float alpha) {
        Vector3f fwd = new Vector3f((float) dir.x, (float) dir.y, (float) dir.z).normalize();
        Vector3f right = computeRight(fwd);
        Vector3f up = new Vector3f(right).cross(fwd).normalize();

        Vec3 end = start.add(dir.scale(len));
        int sides = 8;
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i <= sides; i++) {
            double a = (Math.PI * 2.0 * i) / sides;
            float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
            float nx = right.x * ca + up.x * sa;
            float ny = right.y * ca + up.y * sa;
            float nz = right.z * ca + up.z * sa;

            addPremulVertex(buf, pose,
                    (float) (start.x - cam.x) + nx * rStart,
                    (float) (start.y - cam.y) + ny * rStart,
                    (float) (start.z - cam.z) + nz * rStart, colStart, alpha);
            addPremulVertex(buf, pose,
                    (float) (end.x - cam.x) + nx * rEnd,
                    (float) (end.y - cam.y) + ny * rEnd,
                    (float) (end.z - cam.z) + nz * rEnd, colEnd, alpha * 0.65f);
        }
        BufferUploader.drawWithShader(buf.buildOrThrow());
    }

    private static void drawHelicalRibbon(Matrix4f pose, Vec3 cam, Vec3 start, Vec3 axisDir,
                                          Vector3f right, Vector3f up, float len, float radius,
                                          float width, float turns, float phase,
                                          int colA, int colB, float alpha) {
        int steps = 32;
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i <= steps; i++) {
            float t = i / (float) steps;
            float a = phase + t * turns * (float) (Math.PI * 2.0);
            float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
            float fade = (float) Math.sin(t * Math.PI);
            float r = radius * (0.75f + 0.25f * fade);
            Vec3 p = start.add(axisDir.scale(t * len));
            float ox = right.x * ca + up.x * sa;
            float oy = right.y * ca + up.y * sa;
            float oz = right.z * ca + up.z * sa;
            float bx = (float) (p.x - cam.x) + ox * r;
            float by = (float) (p.y - cam.y) + oy * r;
            float bz = (float) (p.z - cam.z) + oz * r;
            int col = t < 0.5f ? colA : colB;
            addPremulVertex(buf, pose, bx + ox * width * 0.5f, by + oy * width * 0.5f, bz + oz * width * 0.5f, col, alpha * fade);
            addPremulVertex(buf, pose, bx - ox * width * 0.5f, by - oy * width * 0.5f, bz - oz * width * 0.5f, colB, alpha * fade * 0.6f);
        }
        BufferUploader.drawWithShader(buf.buildOrThrow());
    }

    private static void drawDiamondRing3D(Matrix4f pose, Vec3 cam, Vec3 center,
                                          Vector3f fwd, Vector3f right, Vector3f up,
                                          float radius, float bandWidth, float depth,
                                          int rimCol, int bodyCol, int coreCol, float alpha) {
        float cx = (float) (center.x - cam.x);
        float cy = (float) (center.y - cam.y);
        float cz = (float) (center.z - cam.z);

        float[][] pts = {{0f, 1f}, {1f, 0f}, {0f, -1f}, {-1f, 0f}, {0f, 1f}};
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        // 外缘深暗立体斜带
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        for (float[] p : pts) {
            float rx = right.x * p[0] + up.x * p[1];
            float ry = right.y * p[0] + up.y * p[1];
            float rz = right.z * p[0] + up.z * p[1];
            addPremulVertex(buf, pose, cx + rx * (radius + bandWidth * 0.55f) - fwd.x * depth * 0.35f,
                    cy + ry * (radius + bandWidth * 0.55f) - fwd.y * depth * 0.35f,
                    cz + rz * (radius + bandWidth * 0.55f) - fwd.z * depth * 0.35f, rimCol, alpha * 0.85f);
            addPremulVertex(buf, pose, cx + rx * Math.max(0.05f, radius - bandWidth * 0.45f) + fwd.x * depth * 0.55f,
                    cy + ry * Math.max(0.05f, radius - bandWidth * 0.45f) + fwd.y * depth * 0.55f,
                    cz + rz * Math.max(0.05f, radius - bandWidth * 0.45f) + fwd.z * depth * 0.55f, bodyCol, alpha);
        }
        BufferUploader.drawWithShader(buf.buildOrThrow());

        // 内亮棱芯
        BufferBuilder core = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        float cIn = Math.max(0.05f, radius - bandWidth * 0.18f);
        float cOut = radius + bandWidth * 0.14f;
        for (float[] p : pts) {
            float rx = right.x * p[0] + up.x * p[1];
            float ry = right.y * p[0] + up.y * p[1];
            float rz = right.z * p[0] + up.z * p[1];
            addPremulVertex(core, pose, cx + rx * cOut + fwd.x * depth * 0.30f, cy + ry * cOut + fwd.y * depth * 0.30f, cz + rz * cOut + fwd.z * depth * 0.30f, bodyCol, alpha * 0.90f);
            addPremulVertex(core, pose, cx + rx * cIn + fwd.x * depth * 0.60f, cy + ry * cIn + fwd.y * depth * 0.60f, cz + rz * cIn + fwd.z * depth * 0.60f, coreCol, alpha);
        }
        BufferUploader.drawWithShader(core.buildOrThrow());
    }

    private static void drawCrystalShieldDome(Matrix4f pose, Vec3 cam, Vec3 center,
                                              Vector3f fwd, Vector3f right, Vector3f up,
                                              float radius, float bulge, float time, float alpha) {
        float cx = (float) (center.x - cam.x);
        float cy = (float) (center.y - cam.y);
        float cz = (float) (center.z - cam.z);

        float ax = cx + fwd.x * bulge;
        float ay = cy + fwd.y * bulge;
        float az = cz + fwd.z * bulge;

        float[][] corners = {{0f, 1f}, {1f, 0f}, {0f, -1f}, {-1f, 0f}, {0f, 1f}};
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        // 半透前凸 3D 棱晶穹面（中心克制透明不挡视线，外棱饱满清晰）
        BufferBuilder faces = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < 4; i++) {
            float[] a = corners[i];
            float[] b = corners[i + 1];
            float pulse = 0.85f + 0.15f * (float) Math.sin(time * 4.0f + i * 1.57f);
            addPremulVertex(faces, pose, ax, ay, az, 0x3AD6FF, alpha * 0.16f * pulse);
            addPremulVertex(faces, pose, cx + (right.x * a[0] + up.x * a[1]) * radius, cy + (right.y * a[0] + up.y * a[1]) * radius, cz + (right.z * a[0] + up.z * a[1]) * radius, 0x0C2D46, alpha * 0.52f);
            addPremulVertex(faces, pose, cx + (right.x * b[0] + up.x * b[1]) * radius, cy + (right.y * b[0] + up.y * b[1]) * radius, cz + (right.z * b[0] + up.z * b[1]) * radius, 0x38D4FF, alpha * 0.46f);
        }
        BufferUploader.drawWithShader(faces.buildOrThrow());

        // 厚重外菱棱边
        drawDiamondRing3D(pose, cam, center, fwd, right, up, radius, 0.22f, 0.20f, 0x0C2840, 0x42D8FF, 0xF0FAFF, alpha * 0.94f);
    }

    private static void drawFacetedSphereShell(Matrix4f pose, Vec3 cam, Vec3 center,
                                               float radius, int rimCol, int bodyCol, int coreCol, float alpha) {
        float cx = (float) (center.x - cam.x);
        float cy = (float) (center.y - cam.y);
        float cz = (float) (center.z - cam.z);

        int lat = 6;
        int lon = 12;
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < lat; i++) {
            float t0 = (float) (Math.PI * i / lat);
            float t1 = (float) (Math.PI * (i + 1) / lat);
            for (int j = 0; j < lon; j++) {
                float p0 = (float) (Math.PI * 2.0 * j / lon);
                float p1 = (float) (Math.PI * 2.0 * (j + 1) / lon);
                int cTop = i < 2 ? coreCol : (i < 4 ? bodyCol : rimCol);
                int cBot = i + 1 < 2 ? coreCol : (i + 1 < 4 ? bodyCol : rimCol);

                float x00 = cx + (float) (Math.sin(t0) * Math.cos(p0)) * radius;
                float y00 = cy + (float) Math.cos(t0) * radius;
                float z00 = cz + (float) (Math.sin(t0) * Math.sin(p0)) * radius;
                float x01 = cx + (float) (Math.sin(t0) * Math.cos(p1)) * radius;
                float y01 = cy + (float) Math.cos(t0) * radius;
                float z01 = cz + (float) (Math.sin(t0) * Math.sin(p1)) * radius;
                float x10 = cx + (float) (Math.sin(t1) * Math.cos(p0)) * radius;
                float y10 = cy + (float) Math.cos(t1) * radius;
                float z10 = cz + (float) (Math.sin(t1) * Math.sin(p0)) * radius;
                float x11 = cx + (float) (Math.sin(t1) * Math.cos(p1)) * radius;
                float y11 = cy + (float) Math.cos(t1) * radius;
                float z11 = cz + (float) (Math.sin(t1) * Math.sin(p1)) * radius;

                addPremulVertex(buf, pose, x00, y00, z00, cTop, alpha * 0.45f);
                addPremulVertex(buf, pose, x10, y10, z10, cBot, alpha * 0.35f);
                addPremulVertex(buf, pose, x11, y11, z11, cBot, alpha * 0.35f);
                addPremulVertex(buf, pose, x00, y00, z00, cTop, alpha * 0.45f);
                addPremulVertex(buf, pose, x11, y11, z11, cBot, alpha * 0.35f);
                addPremulVertex(buf, pose, x01, y01, z01, cTop, alpha * 0.45f);
            }
        }
        BufferUploader.drawWithShader(buf.buildOrThrow());
    }

    private static void drawSpinningOctahedron(Matrix4f pose, Vec3 cam, Vec3 center,
                                               Vector3f fwd, Vector3f right, Vector3f up,
                                               float width, float length, float spinRad,
                                               int rimCol, int bodyCol, int coreCol, float alpha) {
        float cx = (float) (center.x - cam.x);
        float cy = (float) (center.y - cam.y);
        float cz = (float) (center.z - cam.z);

        Vector3f front = new Vector3f(cx + fwd.x * length * 0.65f, cy + fwd.y * length * 0.65f, cz + fwd.z * length * 0.65f);
        Vector3f back = new Vector3f(cx - fwd.x * length * 0.55f, cy - fwd.y * length * 0.55f, cz - fwd.z * length * 0.55f);

        Vector3f[] ring = new Vector3f[4];
        for (int i = 0; i < 4; i++) {
            float a = spinRad + i * (float) (Math.PI * 0.5);
            float ca = (float) Math.cos(a) * width;
            float sa = (float) Math.sin(a) * width;
            ring[i] = new Vector3f(cx + right.x * ca + up.x * sa, cy + right.y * ca + up.y * sa, cz + right.z * ca + up.z * sa);
        }

        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < 4; i++) {
            Vector3f a = ring[i];
            Vector3f b = ring[(i + 1) % 4];
            addPremulVertex(buf, pose, front.x, front.y, front.z, coreCol, alpha);
            addPremulVertex(buf, pose, a.x, a.y, a.z, bodyCol, alpha * 0.92f);
            addPremulVertex(buf, pose, b.x, b.y, b.z, bodyCol, alpha * 0.92f);

            addPremulVertex(buf, pose, back.x, back.y, back.z, rimCol, alpha * 0.85f);
            addPremulVertex(buf, pose, b.x, b.y, b.z, bodyCol, alpha * 0.85f);
            addPremulVertex(buf, pose, a.x, a.y, a.z, bodyCol, alpha * 0.85f);
        }
        BufferUploader.drawWithShader(buf.buildOrThrow());
    }

    private static void drawCrystalStar3D(Matrix4f pose, Vec3 cam, Vec3 center,
                                          float len, float width, int outerCol, int coreCol, float alpha) {
        Vector3f[] axes = {
                new Vector3f(1, 0, 0), new Vector3f(-1, 0, 0),
                new Vector3f(0, 1, 0), new Vector3f(0, -1, 0),
                new Vector3f(0, 0, 1), new Vector3f(0, 0, -1)
        };
        float cx = (float) (center.x - cam.x);
        float cy = (float) (center.y - cam.y);
        float cz = (float) (center.z - cam.z);

        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        for (Vector3f ax : axes) {
            Vector3f r = computeRight(ax);
            Vector3f u = new Vector3f(r).cross(ax).normalize();
            float tx = cx + ax.x * len, ty = cy + ax.y * len, tz = cz + ax.z * len;
            Vector3f[] base = {
                    new Vector3f(cx + r.x * width, cy + r.y * width, cz + r.z * width),
                    new Vector3f(cx + u.x * width, cy + u.y * width, cz + u.z * width),
                    new Vector3f(cx - r.x * width, cy - r.y * width, cz - r.z * width),
                    new Vector3f(cx - u.x * width, cy - u.y * width, cz - u.z * width)
            };
            for (int i = 0; i < 4; i++) {
                Vector3f a = base[i];
                Vector3f b = base[(i + 1) % 4];
                addPremulVertex(buf, pose, tx, ty, tz, outerCol, alpha * 0.90f);
                addPremulVertex(buf, pose, a.x, a.y, a.z, coreCol, alpha);
                addPremulVertex(buf, pose, b.x, b.y, b.z, coreCol, alpha);
            }
        }
        BufferUploader.drawWithShader(buf.buildOrThrow());
    }

    private static void drawTrailRibbon(Matrix4f pose, Vec3 cam, Deque<Vec3> pts,
                                        Vector3f sideAxis, float maxWidth,
                                        int tailCol, int headCol, float alpha) {
        if (pts.size() < 2) return;
        int n = pts.size();
        int idx = 0;
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        for (Vec3 p : pts) {
            float t = idx / (float) (n - 1);
            float hw = maxWidth * 0.5f * t;
            int col = t > 0.65f ? headCol : tailCol;
            float a = alpha * t;
            float x = (float) (p.x - cam.x);
            float y = (float) (p.y - cam.y);
            float z = (float) (p.z - cam.z);
            addPremulVertex(buf, pose, x + sideAxis.x * hw, y + sideAxis.y * hw, z + sideAxis.z * hw, col, a);
            addPremulVertex(buf, pose, x - sideAxis.x * hw, y - sideAxis.y * hw, z - sideAxis.z * hw, col, a);
            idx++;
        }
        BufferUploader.drawWithShader(buf.buildOrThrow());
    }

    private static void addPremulVertex(BufferBuilder buf, Matrix4f pose,
                                        float x, float y, float z, int rgb, float alpha) {
        float a = Mth.clamp(alpha, 0f, 1f);
        float r = ((rgb >>> 16) & 0xFF) / 255f * a;
        float g = ((rgb >>> 8) & 0xFF) / 255f * a;
        float b = (rgb & 0xFF) / 255f * a;
        buf.addVertex(pose, x, y, z).setColor(r, g, b, a);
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

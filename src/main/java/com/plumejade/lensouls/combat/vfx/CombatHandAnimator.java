package com.plumejade.lensouls.combat.vfx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.plumejade.lensouls.ability.CameraStacks;
import com.plumejade.lensouls.combat.ronin.RoninArtMode;
import com.plumejade.lensouls.combat.ronin.client.RoninClientHud;
import net.minecraft.Util;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * 「虚与实」与「浪人剑技」统一第一人称手部动作控制器 + 迅击极速 FOV 反馈。
 * <p>
 * 走 NeoForge 官方 {@link RenderHandEvent}，零 Mixin 侵入，天然兼容 Better Combat / TaCZ / Iron 枪械。
 */
@OnlyIn(Dist.CLIENT)
public final class CombatHandAnimator {

    private static long swapStart, confirmedAt, poseTime, impactStart;
    private static float swapSide, hitStrength, hitDuration, hitRoll;
    private static int holdMs;
    private static final Vector3f offset = new Vector3f();
    private static final Quaternionf rotation = new Quaternionf();
    private static final Vector3f targetOffset = new Vector3f();
    private static final Quaternionf targetRotation = new Quaternionf();
    private static final PoseStack desired = new PoseStack();

    public static void prepareSwitch() {
        swapSide = 1;
        swapStart = Util.getMillis();
        confirmedAt = 0;
    }

    private static void impact(long start, float strength, int duration, float roll) {
        if (Math.abs(start-impactStart) < 85 && Math.abs(strength) <= Math.abs(hitStrength)) return;
        impactStart = start;
        hitStrength = strength;
        hitDuration = duration;
        hitRoll = roll;
    }

    @SubscribeEvent
    public static void onAngles(ViewportEvent.ComputeCameraAngles event) {
        if (hitDuration <= 0) return;
        float t = (Util.getMillis()-impactStart)/hitDuration;
        if (t < 0 || t >= 1) return;
        // Short recoil followed by a weaker off-axis oscillation. Never move the player's aim.
        float decay = (1-t)*(1-t)*hitStrength;
        float wave = t*Mth.TWO_PI;
        float kick = Mth.sin(wave)*decay;
        float shake = hitDuration >= 120 ? 1 : 0.28f;
        float yaw = (0.30f*Mth.sin(wave*2.35f) + 0.14f*Mth.sin(wave*3.8f))*decay*shake;
        event.setPitch(event.getPitch()+kick+0.23f*Mth.sin(wave*2.8f)*decay*shake);
        event.setYaw(event.getYaw()+yaw);
        event.setRoll(event.getRoll()+(kick-0.62f*yaw)*hitRoll);
    }

    private static int activeKind = -1;
    private static long startMs = 0L;
    private static float durationSec = 0.25f;
    private static boolean extraFlag = false;

    private static long perfectPulseMs = 0L;
    private static boolean lastInPerfect = false;
    private static float fovBonus = 1.0f;
    private static long lastFovMs = 0L;

    private CombatHandAnimator() {}

    public static void clear() {
        swapStart = confirmedAt = poseTime = impactStart = 0;
        hitDuration = 0;
        rotation.identity();
        offset.zero();
        activeKind = -1;
        extraFlag = false;
        perfectPulseMs = 0L;
        lastInPerfect = false;
        fovBonus = 1.0f;
        lastFovMs = 0L;
    }

    public static void onAction(CombatArtsFxPacket p) {
        long now = Util.getMillis();
        switch (p.kind()) {
            case CombatArtsFxPacket.KIND_RONIN_STANCE_ENTER -> impact(now,0.32f,100,0.08f);
            case CombatArtsFxPacket.KIND_RONIN_EXIT -> lastInPerfect = false;
            case CombatArtsFxPacket.KIND_SWITCH -> {
                if (swapStart == 0 || confirmedAt != 0 || now-swapStart > 250) swapStart = now;
                confirmedAt = Math.max(now,swapStart+42);
                swapSide = p.extra() < 0 ? -1 : 1;
                activeKind = -1;
            }
            case CombatArtsFxPacket.KIND_RONIN_HIT -> {
                boolean perfect = p.extra() == 1;
                boolean swift = p.extra() == 2;
                holdMs = perfect ? 36 : swift ? 12 : 19;
                impact(Math.max(now,startMs+(swift ? 55 : 74)),perfect ? 2.45f : 0.85f,
                        perfect ? 205 : swift ? 105 : 90,swift ? -0.64f : 0.39f);
            }
            case CombatArtsFxPacket.KIND_XYS_HIT -> {
                if (Math.round(p.extra()) == CombatArtsFxPacket.XYS_HIT_BOW) {
                    impact(now, -1.08f, 118, 0.12f);
                } else {
                    int seg = Math.max(1, Math.min(3, Math.round(p.scale())));
                    impact(now, 1.02f + 0.16f * seg, 130 + 12 * seg, (seg % 2 == 0 ? -0.44f : 0.44f));
                }
            }
            case CombatArtsFxPacket.KIND_XYS_BLUE_DR_HIT -> impact(now,-0.54f,98,-0.24f);
            case CombatArtsFxPacket.KIND_XYS_RED_GUN_EXPLODE -> {
                if (p.extra() > 0) impact(now,1.1f,135,0.31f);
            }
            case CombatArtsFxPacket.KIND_XYS_RED_MELEE_WAVE -> trigger(p.kind(), 0.28f, false, now);
            case CombatArtsFxPacket.KIND_XYS_RED_BOW_BEAM -> {
                impact(now, -0.78f, 95, 0.08f);
                trigger(p.kind(), 0.24f, false, now);
            }
            case CombatArtsFxPacket.KIND_XYS_RED_GUN_LAUNCH -> trigger(p.kind(), 0.22f, false, now);
            case CombatArtsFxPacket.KIND_XYS_BLUE_PARRY_STANCE -> trigger(p.kind(), Math.max(0.30f, p.scale()), false, now);
            case CombatArtsFxPacket.KIND_XYS_BLUE_PARRY_SUCCESS -> {
                impact(now,-2.10f,175,-0.48f);
                trigger(p.kind(),0.28f,true,now);
            }
            case CombatArtsFxPacket.KIND_XYS_BLUE_RANGED_GUARD -> trigger(p.kind(), 0.22f, false, now);
            case CombatArtsFxPacket.KIND_RONIN_POWER_PERFECT_PING -> {
                perfectPulseMs = now;
                impact(now,0.19f,55,0.12f);
            }
            case CombatArtsFxPacket.KIND_RONIN_POWER_SLASH -> trigger(p.kind(), 0.34f, p.extra() > 0.5f, now);
            case CombatArtsFxPacket.KIND_RONIN_SWIFT_SLASH -> trigger(p.kind(), 0.28f, false, now);
            case CombatArtsFxPacket.KIND_RONIN_STANCE_BREAK -> {
                impact(now,-0.91f,100,0.55f);
                trigger(p.kind(),0.26f,false,now);
            }
        }
    }

    private static void trigger(int kind, float durSec, boolean flag, long now) {
        holdMs = 0;
        activeKind = kind;
        durationSec = durSec;
        extraFlag = flag;
        startMs = now;
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        if (Minecraft.getInstance().player == null || CameraStacks.isCamera(event.getItemStack())) return;

        long now = Util.getMillis();
        if (activeKind < 0 && !RoninClientHud.isInStance() && swapStart == 0
                && offset.lengthSquared() < 1e-7f && Math.abs(rotation.w) > 0.999999f) {
            poseTime = 0;
            return;
        }
        desired.setIdentity();
        if (swapStart != 0) {
            float pull = Mth.clamp((now-swapStart)/42f,0,1);
            float p = Mth.clamp((now-(confirmedAt == 0 ? swapStart+115 : confirmedAt))/185f,0,1);
            float latch = Mth.sin(p*Mth.PI)*(1-p);
            float drop = pull*(1-p)*(1-p)-0.46f*latch;
            desired.translate(0.08f*swapSide*latch,-0.21f*drop,0.10f*drop);
            desired.mulPose(Axis.ZP.rotationDegrees(swapSide*(24*drop-12*latch)));
            if (p >= 1) swapStart = 0;
        }
        animate(desired,now);
        var matrix = desired.last().pose();
        float dt = poseTime == 0 ? 0.016f : Mth.clamp((now-poseTime)/1000f,0,0.06f);
        poseTime = now;
        float weight = 1-(float)Math.exp(-dt*(activeKind >= 0 ? 82 : 39));
        offset.lerp(matrix.getTranslation(targetOffset),weight);
        rotation.slerp(matrix.getUnnormalizedRotation(targetRotation),weight);
        PoseStack pose = event.getPoseStack();
        float hand = Minecraft.getInstance().player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT ? -1 : 1;
        pose.translate(offset.x*hand,offset.y,offset.z);
        pose.mulPose(targetRotation.set(rotation.x,rotation.y*hand,rotation.z*hand,rotation.w));
    }

    private static void animate(PoseStack pose, long now) {
        // 1) 一次性切换技 / 出招 / 弹反动作优先
        if (activeKind >= 0) {
            long elapsed = now-startMs;
            if (holdMs > 0) elapsed -= Mth.clamp(elapsed-(activeKind == CombatArtsFxPacket.KIND_RONIN_SWIFT_SLASH ? 56 : 75),0L,(long)holdMs);
            float prog = elapsed / 1000.0f / durationSec;
            if (prog >= 1.0f) {
                activeKind = -1;
            } else {
                applyOneShot(pose, activeKind, Mth.clamp(prog, 0f, 1f), extraFlag);
                return;
            }
        }

        // 2) 浪人剑技持续架势姿态
        if (!RoninClientHud.isInStance()) {
            lastInPerfect = false;
            return;
        }
        float charge = Mth.clamp(RoninClientHud.smoothChargeProgress(), 0f, 1f);
        boolean inPerfect = RoninClientHud.inPerfectWindow();
        if (inPerfect && !lastInPerfect) {
            perfectPulseMs = now;
        }
        lastInPerfect = inPerfect;

        if (RoninClientHud.currentMode() == RoninArtMode.POWER_STRIKE) {
            float tremor = (float) Math.sin(now * 0.017) * 0.004f * charge * (inPerfect ? 0 : 1);
            float pulse = 0f;
            if (perfectPulseMs > 0L) {
                float pp = (now - perfectPulseMs) / 140.0f;
                if (pp >= 0f && pp < 1f) pulse = (float) Math.sin(pp * Math.PI);
            }
            pose.translate(0.14f * charge + tremor + pulse * 0.04f,
                    -0.10f * charge - pulse * 0.026f,
                    0.12f * charge + pulse * 0.05f);
            pose.mulPose(Axis.XP.rotationDegrees(28f * charge + pulse * 4f));
            pose.mulPose(Axis.ZP.rotationDegrees(-22f * charge));
            pose.mulPose(Axis.YP.rotationDegrees(-12f * charge));
        } else {
            // 迅击：压低武器斜收右侧居合蓄势（静止时关闭 runBob 高频轻颤）
            float speedDip = Math.min(1f, charge * 1.25f);
            float moveFactor = 0f;
            var p = net.minecraft.client.Minecraft.getInstance().player;
            if (p != null) {
                moveFactor = Mth.clamp((float) p.getDeltaMovement().horizontalDistance() * 6.0f, 0f, 1f);
            }
            float runBob = (float) Math.sin(now * 0.018) * 0.010f * speedDip * moveFactor;
            pose.translate(0.12f * speedDip, -0.20f * speedDip + runBob, -0.09f * speedDip);
            pose.mulPose(Axis.XP.rotationDegrees(-34f * speedDip));
            pose.mulPose(Axis.YP.rotationDegrees(-24f * speedDip));
            pose.mulPose(Axis.ZP.rotationDegrees(-30f * speedDip));
        }
    }

    private static void applyOneShot(PoseStack pose, int kind, float p, boolean flag) {
        float bell = (float) Math.sin(p * Math.PI);
        float easeOut = 1f - (1f - p) * (1f - p) * (1f - p);

        switch (kind) {
            case CombatArtsFxPacket.KIND_XYS_RED_MELEE_WAVE -> {
                // 迅猛斜斩挥出
                float swing = p < 0.28f ? p / 0.28f : 1f - (p - 0.28f) / 0.72f;
                pose.translate(-0.34f * swing, -0.14f * swing, -0.22f * bell);
                pose.mulPose(Axis.YP.rotationDegrees(48f * swing));
                pose.mulPose(Axis.ZP.rotationDegrees(42f * swing));
                pose.mulPose(Axis.XP.rotationDegrees(-24f * bell));
            }
            case CombatArtsFxPacket.KIND_XYS_RED_BOW_BEAM -> {
                // 弓箭瞬射回震
                pose.translate(0.03f * bell, 0.04f * bell, 0.22f * bell);
                pose.mulPose(Axis.XP.rotationDegrees(14f * bell));
                pose.mulPose(Axis.ZP.rotationDegrees(-8f * bell));
            }
            case CombatArtsFxPacket.KIND_XYS_RED_GUN_LAUNCH -> {
                // 枪械抬枪后坐力
                float kick = p < 0.18f ? p / 0.18f : 1f - (p - 0.18f) / 0.82f;
                pose.translate(0f, 0.05f * kick, 0.24f * kick);
                pose.mulPose(Axis.XP.rotationDegrees(16f * kick));
            }
            case CombatArtsFxPacket.KIND_XYS_BLUE_PARRY_STANCE -> {
                // 0.7s 横持护胸格挡架势（快进快出，期间带微颤蓄势）
                float env;
                if (p < 0.11f) env = p / 0.11f;
                else if (p > 0.82f) env = (1f - p) / 0.18f;
                else env = 1f;
                float tremor = (float) Math.sin(p * 8f) * 0.002f * env;
                pose.translate(-0.34f * env + tremor, -0.05f * env, -0.11f * env);
                pose.mulPose(Axis.YP.rotationDegrees(54f * env));
                pose.mulPose(Axis.ZP.rotationDegrees(46f * env));
                pose.mulPose(Axis.XP.rotationDegrees(-14f * env));
            }
            case CombatArtsFxPacket.KIND_XYS_BLUE_PARRY_SUCCESS -> {
                // 弹反成功：向前猛推震反
                float shove = p < 0.14f ? -p*1.8f : p < 0.44f
                        ? -0.252f+1.252f*(p-0.14f)/0.30f : (1f-p)/0.56f;
                pose.translate(-0.18f * shove, 0.10f * shove, -0.34f * shove);
                pose.mulPose(Axis.XP.rotationDegrees(-26f * shove));
                pose.mulPose(Axis.YP.rotationDegrees(32f * shove));
                pose.mulPose(Axis.ZP.rotationDegrees(26f * (1f - easeOut)));
            }
            case CombatArtsFxPacket.KIND_XYS_BLUE_RANGED_GUARD -> {
                pose.translate(-0.16f * bell, -0.06f * bell, -0.08f * bell);
                pose.mulPose(Axis.YP.rotationDegrees(20f * bell));
                pose.mulPose(Axis.ZP.rotationDegrees(14f * bell));
            }
            case CombatArtsFxPacket.KIND_RONIN_POWER_SLASH -> {
                // 大幅斜劈重斩（完美窗更沉、更透）
                float depth = flag ? 1.28f : 1.0f;
                float cleave = p < 0.22f ? p / 0.22f : 1f - (p - 0.22f) / 0.78f;
                pose.translate(-0.42f * cleave * depth, -0.26f * cleave * depth, -0.24f * bell);
                pose.mulPose(Axis.XP.rotationDegrees(-46f * cleave * depth));
                pose.mulPose(Axis.YP.rotationDegrees(42f * cleave));
                pose.mulPose(Axis.ZP.rotationDegrees(38f * cleave));
            }
            case CombatArtsFxPacket.KIND_RONIN_SWIFT_SLASH -> {
                // 闪电般水平拔刀横斩
                float cut = p < 0.20f ? p / 0.20f : 1f - (p - 0.20f) / 0.80f;
                pose.translate(-0.46f * cut, -0.08f * cut, -0.28f * bell);
                pose.mulPose(Axis.YP.rotationDegrees(72f * cut));
                pose.mulPose(Axis.ZP.rotationDegrees(62f * cut));
            }
            case CombatArtsFxPacket.KIND_RONIN_STANCE_BREAK -> {
                pose.translate(0.10f * bell, -0.14f * bell, 0.16f * bell);
                pose.mulPose(Axis.XP.rotationDegrees(24f * bell));
                pose.mulPose(Axis.ZP.rotationDegrees(-18f * bell));
            }
        }
    }

    @SubscribeEvent
    public static void onComputeFov(ViewportEvent.ComputeFov event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        long now = Util.getMillis();
        float dt = lastFovMs == 0L ? 0.016f : Math.min(0.1f, (now - lastFovMs) / 1000.0f);
        lastFovMs = now;

        float target = 1.0f;
        if (RoninClientHud.isInStance() && RoninClientHud.currentMode() == RoninArtMode.SWIFT_STRIKE) {
            float c = RoninClientHud.smoothChargeProgress();
            if (c > 0.22f) {
                target = 1.0f + 0.07f * Mth.clamp((c - 0.22f) / 0.45f, 0f, 1f);
            }
        }
        if (RoninClientHud.isInStance() && RoninClientHud.currentMode() == RoninArtMode.POWER_STRIKE)
            target = 1-0.02f*Math.min(1,RoninClientHud.smoothChargeProgress()*2);
        fovBonus += (target - fovBonus) * (1-(float)Math.exp(-dt*11));
        if (Math.abs(fovBonus - 1.0f) > 0.0005f) {
            event.setFOV(event.getFOV() * fovBonus);
        }
    }
}

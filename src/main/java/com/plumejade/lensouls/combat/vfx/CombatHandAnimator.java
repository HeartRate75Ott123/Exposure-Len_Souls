package com.plumejade.lensouls.combat.vfx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.plumejade.lensouls.ability.CameraStacks;
import com.plumejade.lensouls.combat.ronin.RoninArtMode;
import com.plumejade.lensouls.combat.ronin.client.RoninClientHud;
import net.minecraft.Util;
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
            case CombatArtsFxPacket.KIND_XYS_RED_MELEE_WAVE -> trigger(p.kind(), 0.28f, false, now);
            case CombatArtsFxPacket.KIND_XYS_RED_BOW_BEAM -> trigger(p.kind(), 0.24f, false, now);
            case CombatArtsFxPacket.KIND_XYS_RED_GUN_LAUNCH -> trigger(p.kind(), 0.22f, false, now);
            case CombatArtsFxPacket.KIND_XYS_BLUE_PARRY_STANCE -> trigger(p.kind(), Math.max(0.30f, p.scale()), false, now);
            case CombatArtsFxPacket.KIND_XYS_BLUE_PARRY_SUCCESS -> trigger(p.kind(), 0.28f, true, now);
            case CombatArtsFxPacket.KIND_XYS_BLUE_RANGED_GUARD -> trigger(p.kind(), 0.22f, false, now);
            case CombatArtsFxPacket.KIND_RONIN_POWER_PERFECT_PING -> perfectPulseMs = now;
            case CombatArtsFxPacket.KIND_RONIN_POWER_SLASH -> trigger(p.kind(), 0.34f, p.extra() > 0.5f, now);
            case CombatArtsFxPacket.KIND_RONIN_SWIFT_SLASH -> trigger(p.kind(), 0.28f, false, now);
            case CombatArtsFxPacket.KIND_RONIN_STANCE_BREAK -> trigger(p.kind(), 0.26f, false, now);
        }
    }

    private static void trigger(int kind, float durSec, boolean flag, long now) {
        activeKind = kind;
        durationSec = durSec;
        extraFlag = flag;
        startMs = now;
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        if (CameraStacks.isCamera(event.getItemStack())) return;

        PoseStack pose = event.getPoseStack();
        long now = Util.getMillis();

        // 1) 一次性切换技 / 出招 / 弹反动作优先
        if (activeKind >= 0) {
            float prog = (now - startMs) / 1000.0f / durationSec;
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
            float tremor = (float) Math.sin(now * 0.055) * 0.012f * charge;
            float pulse = 0f;
            if (perfectPulseMs > 0L) {
                float pp = (now - perfectPulseMs) / 140.0f;
                if (pp >= 0f && pp < 1f) pulse = (float) Math.sin(pp * Math.PI);
            }
            pose.translate(0.14f * charge + tremor + pulse * 0.04f,
                    0.18f * charge - pulse * 0.04f,
                    0.12f * charge + pulse * 0.05f);
            pose.mulPose(Axis.XP.rotationDegrees(28f * charge + pulse * 10f));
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
                float tremor = (float) Math.sin(p * 42f) * 0.006f * env;
                pose.translate(-0.34f * env + tremor, -0.05f * env, -0.11f * env);
                pose.mulPose(Axis.YP.rotationDegrees(54f * env));
                pose.mulPose(Axis.ZP.rotationDegrees(46f * env));
                pose.mulPose(Axis.XP.rotationDegrees(-14f * env));
            }
            case CombatArtsFxPacket.KIND_XYS_BLUE_PARRY_SUCCESS -> {
                // 弹反成功：向前猛推震反
                float shove = p < 0.25f ? p / 0.25f : 1f - (p - 0.25f) / 0.75f;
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
            float c = RoninClientHud.chargeProgress();
            if (c > 0.22f) {
                target = 1.0f + 0.07f * Mth.clamp((c - 0.22f) / 0.45f, 0f, 1f);
            }
        }
        fovBonus += (target - fovBonus) * Math.min(1f, dt * 8.0f);
        if (Math.abs(fovBonus - 1.0f) > 0.0005f) {
            event.setFOV(event.getFOV() * fovBonus);
        }
    }
}

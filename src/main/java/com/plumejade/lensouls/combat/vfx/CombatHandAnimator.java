package com.plumejade.lensouls.combat.vfx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.plumejade.lensouls.ability.CameraStacks;
import com.plumejade.lensouls.combat.ronin.RoninArtMode;
import com.plumejade.lensouls.combat.ronin.client.RoninClientHud;
import com.plumejade.lensouls.combat.xuyushi.XuYuShiItem;
import com.plumejade.lensouls.config.ItemElementActivityLoader;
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

    private static long swapStart, confirmedAt, poseTime, impactStart, lastAngleMs;
    private static float swapSide, hitStrength, hitDuration, hitRoll;
    private static float anticPitch, anticRoll;
    private static int holdMs;
    private static final Vector3f offset = new Vector3f();
    private static final Quaternionf rotation = new Quaternionf();
    private static final Vector3f targetOffset = new Vector3f();
    private static final Quaternionf targetRotation = new Quaternionf();
    private static final Quaternionf appliedRotation = new Quaternionf();
    private static final PoseStack desired = new PoseStack();

    private static int redWindupType = 0;
    private static long redWindupStartMs = 0L;
    private static long redActionOriginMs = 0L;
    private static long blueActionOriginMs = 0L;
    private static float redWindupDurSec = 0.15f;
    private static int redWindupSlot = -1;
    private static boolean redHitHeld = false;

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
        long now = Util.getMillis();
        float dt = lastAngleMs == 0L ? 0.016f : Mth.clamp((now - lastAngleMs) / 1000f, 0f, 0.06f);
        lastAngleMs = now;

        // Subtle windup anticipation lean (visual camera tilt only; never moves player aim).
        float targetPitch = 0f;
        float targetRoll = 0f;
        if (redWindupType != 0) {
            float p = Mth.clamp((now - redWindupStartMs) / 1000f / Math.max(0.05f, redWindupDurSec), 0f, 1f);
            float coil = 1f - (1f - p) * (1f - p) * (1f - p);
            Minecraft mc = Minecraft.getInstance();
            float hand = (mc.player != null && mc.player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT) ? -1f : 1f;
            switch (redWindupType) {
                case CombatArtsFxPacket.XYS_WINDUP_BOW -> {
                    targetPitch = -0.85f * coil;
                    targetRoll = 1.15f * coil * hand;
                }
                case CombatArtsFxPacket.XYS_WINDUP_GUN -> {
                    targetPitch = -0.70f * coil;
                    targetRoll = 0.65f * coil * hand;
                }
                default -> {
                    targetPitch = -1.35f * coil;
                    targetRoll = -1.95f * coil * hand;
                }
            }
        }
        float leanK = 1f - (float) Math.exp(-dt * (redWindupType != 0 ? 22f : 28f));
        anticPitch += (targetPitch - anticPitch) * leanK;
        anticRoll += (targetRoll - anticRoll) * leanK;
        if (Math.abs(anticPitch) > 0.002f || Math.abs(anticRoll) > 0.002f) {
            event.setPitch(event.getPitch() + anticPitch);
            event.setRoll(event.getRoll() + anticRoll);
        }

        if (hitDuration <= 0) return;
        float t = (now - impactStart) / hitDuration;
        if (t < 0 || t >= 1) return;
        // Short recoil followed by a weaker off-axis oscillation. Never move the player's aim.
        float decay = (1 - t) * (1 - t) * hitStrength;
        float wave = t * Mth.TWO_PI;
        float kick = Mth.sin(wave) * decay;
        float shake = hitDuration >= 120 ? 1 : 0.28f;
        float yaw = (0.30f * Mth.sin(wave * 2.35f) + 0.14f * Mth.sin(wave * 3.8f)) * decay * shake;
        event.setPitch(event.getPitch() + kick + 0.23f * Mth.sin(wave * 2.8f) * decay * shake);
        event.setYaw(event.getYaw() + yaw);
        event.setRoll(event.getRoll() + (kick - 0.62f * yaw) * hitRoll);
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
        swapStart = confirmedAt = poseTime = impactStart = lastAngleMs = 0;
        hitDuration = 0;
        anticPitch = anticRoll = 0f;
        rotation.identity();
        offset.zero();
        activeKind = -1;
        extraFlag = false;
        redWindupType = 0;
        redWindupStartMs = 0L;
        redActionOriginMs = 0L;
        blueActionOriginMs = 0L;
        redWindupSlot = -1;
        redHitHeld = false;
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
                redWindupType = 0;
                activeKind = -1;
            }
            case CombatArtsFxPacket.KIND_XYS_RED_WINDUP -> {
                if (p.scale() <= 0.01f) {
                    redWindupType = 0;
                    return;
                }
                swapStart = 0;
                activeKind = -1;
                holdMs = 0;
                redHitHeld = false;
                redWindupType = Math.round(p.extra());
                redWindupStartMs = now;
                redActionOriginMs = now;
                redWindupDurSec = Mth.clamp(p.scale(), 0.08f, 0.45f);
                Minecraft mc = Minecraft.getInstance();
                redWindupSlot = mc.player != null ? mc.player.getInventory().selected : -1;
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
                    impact(now, -1.18f, 125, 0.16f);
                } else {
                    int seg = Math.max(1, Math.min(3, Math.round(p.scale())));
                    impact(now, 1.08f + 0.16f * seg, 135 + 12 * seg, (seg % 2 == 0 ? -0.48f : 0.48f));
                    if (!redHitHeld && activeKind == CombatArtsFxPacket.KIND_XYS_RED_MELEE_WAVE) {
                        redHitHeld = true;
                        holdMs = 28;
                    }
                }
            }
            case CombatArtsFxPacket.KIND_XYS_BLUE_DR_HIT -> impact(now,-0.54f,98,-0.24f);
            case CombatArtsFxPacket.KIND_XYS_RED_GUN_EXPLODE -> {
                if (p.extra() > 0) impact(now, 1.42f, 145, 0.34f);
                else impact(now, 0.58f, 95, 0.12f);
            }
            case CombatArtsFxPacket.KIND_XYS_RED_MELEE_WAVE -> {
                if (redWindupType == 0) redActionOriginMs = now;
                redWindupType = 0;
                swapStart = 0;
                redHitHeld = false;
                impact(now, 0.88f, 115, 0.42f);
                trigger(p.kind(), 0.33f, false, now);
            }
            case CombatArtsFxPacket.KIND_XYS_RED_BOW_BEAM -> {
                if (redWindupType == 0) redActionOriginMs = now;
                redWindupType = 0;
                swapStart = 0;
                impact(now, -0.82f, 100, 0.12f);
                trigger(p.kind(), 0.31f, false, now);
            }
            case CombatArtsFxPacket.KIND_XYS_RED_GUN_LAUNCH -> {
                if (redWindupType == 0) redActionOriginMs = now;
                redWindupType = 0;
                swapStart = 0;
                impact(now, -1.12f, 130, 0.26f);
                trigger(p.kind(), 0.31f, false, now);
            }
            case CombatArtsFxPacket.KIND_XYS_BLUE_PARRY_STANCE -> {
                swapStart = 0;
                blueActionOriginMs = now;
                trigger(p.kind(), Math.max(0.30f, p.scale()), false, now);
            }
            case CombatArtsFxPacket.KIND_XYS_BLUE_PARRY_SUCCESS -> {
                swapStart = 0;
                if (activeKind != CombatArtsFxPacket.KIND_XYS_BLUE_PARRY_STANCE) {
                    blueActionOriginMs = now;
                }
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
        var player = Minecraft.getInstance().player;
        if (player == null || CameraStacks.isCamera(event.getItemStack())) return;

        long now = Util.getMillis();
        if (redWindupType != 0) {
            boolean timedOut = (now - redWindupStartMs) > (long) ((redWindupDurSec + 0.30f) * 1000f);
            boolean slotChanged = redWindupSlot >= 0 && player.getInventory().selected != redWindupSlot;
            if (timedOut || slotChanged) {
                redWindupType = 0;
            }
        }

        if (activeKind < 0 && redWindupType == 0 && !RoninClientHud.isInStance() && swapStart == 0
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
        boolean isXuYuShiBody = event.getItemStack().getItem() instanceof XuYuShiItem;
        animate(desired, now, isXuYuShiBody);
        var matrix = desired.last().pose();
        float dt = poseTime == 0 ? 0.016f : Mth.clamp((now - poseTime) / 1000f, 0, 0.06f);
        poseTime = now;
        float stiffness = computeStiffness(now);
        float weight = 1 - (float) Math.exp(-dt * stiffness);
        offset.lerp(matrix.getTranslation(targetOffset), weight);
        rotation.slerp(matrix.getUnnormalizedRotation(targetRotation), weight);
        PoseStack pose = event.getPoseStack();
        boolean isRedAction = redWindupType != 0 || isRedBurstKind(activeKind);
        boolean isBlueParryAction = activeKind == CombatArtsFxPacket.KIND_XYS_BLUE_PARRY_STANCE
                || activeKind == CombatArtsFxPacket.KIND_XYS_BLUE_PARRY_SUCCESS;
        boolean isTacz = isRedAction && ItemElementActivityLoader.resolveGunId(event.getItemStack()) != null;
        if (isRedAction && !isTacz && event.getEquipProgress() > 0.001f) {
            // 抵消原版换物抬手下沉（equipProgress * -0.6），让前摇蓄势完整露脸
            float liftBlend = Mth.clamp((now - redActionOriginMs) / 35.0f, 0f, 1f);
            pose.translate(0f, 0.54f * event.getEquipProgress() * liftBlend, 0f);
        } else if (isBlueParryAction && !isXuYuShiBody && event.getEquipProgress() > 0.001f) {
            // 抵消普通武器切入蓝槽时的原版下沉，避免格挡架势从底部慢慢往上爬
            float liftBlend = Mth.clamp((now - blueActionOriginMs) / 35.0f, 0f, 1f);
            pose.translate(0f, 0.54f * event.getEquipProgress() * liftBlend, 0f);
        }
        float hand = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT ? -1 : 1;
        if (isTacz) {
            pose.translate(offset.x * hand * 0.45f, offset.y * 0.45f, offset.z * 0.45f);
            appliedRotation.identity().slerp(rotation, 0.50f);
            pose.mulPose(targetRotation.set(appliedRotation.x, appliedRotation.y * hand, appliedRotation.z * hand, appliedRotation.w));
        } else {
            pose.translate(offset.x * hand, offset.y, offset.z);
            pose.mulPose(targetRotation.set(rotation.x, rotation.y * hand, rotation.z * hand, rotation.w));
        }
    }

    private static boolean isRedBurstKind(int kind) {
        return kind == CombatArtsFxPacket.KIND_XYS_RED_MELEE_WAVE
                || kind == CombatArtsFxPacket.KIND_XYS_RED_BOW_BEAM
                || kind == CombatArtsFxPacket.KIND_XYS_RED_GUN_LAUNCH;
    }

    private static float computeStiffness(long now) {
        if (isRedBurstKind(activeKind)) {
            long elapsed = now - startMs;
            if (elapsed < 105L) return 165f; // 爆发段高刚度，防抹平加速尖峰
            return 54f;                      // 收势段柔和阻尼回正
        }
        if (redWindupType != 0) return 96f;
        return activeKind >= 0 ? 82f : 39f;
    }

    private static void animate(PoseStack pose, long now, boolean isXuYuShiBody) {
        // 0) 红槽攻态前摇蓄势（快拉到位 + 紧绷等待服务端发招帧）
        if (redWindupType != 0) {
            float rawP = (now - redWindupStartMs) / 1000.0f / Math.max(0.05f, redWindupDurSec);
            applyRedWindup(pose, redWindupType, rawP, now);
            return;
        }

        // 1) 一次性切换技 / 出招 / 弹反动作优先
        if (activeKind >= 0) {
            long elapsed = now - startMs;
            if (holdMs > 0) {
                long anchor = activeKind == CombatArtsFxPacket.KIND_RONIN_SWIFT_SLASH ? 56L
                        : activeKind == CombatArtsFxPacket.KIND_XYS_RED_MELEE_WAVE ? 80L : 75L;
                elapsed -= Mth.clamp(elapsed - anchor, 0L, (long) holdMs);
            }
            float prog = elapsed / 1000.0f / durationSec;
            if (prog >= 1.0f) {
                activeKind = -1;
            } else {
                applyOneShot(pose, activeKind, Mth.clamp(prog, 0f, 1f), extraFlag, isXuYuShiBody);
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

    private static float smoothstep(float u) {
        float t = Mth.clamp(u, 0f, 1f);
        return t * t * (3f - 2f * t);
    }

    private static void applyRedWindup(PoseStack pose, int type, float rawP, long now) {
        float p = Mth.clamp(rawP, 0f, 1f);
        // 快拉到位 + 后段紧绷停顿（rawP > 1 时保持紧绷等待服务端发招帧）
        float coil = 1f - (1f - p) * (1f - p) * (1f - p);
        float taut = rawP >= 1f ? 1f : Mth.clamp((p - 0.55f) / 0.45f, 0f, 1f);

        switch (type) {
            case CombatArtsFxPacket.XYS_WINDUP_BOW -> {
                float tremor = Mth.sin(now * 0.085f) * 0.0055f * taut;
                pose.translate(-0.14f * coil + tremor, 0.06f * coil + tremor * 0.5f, 0.19f * coil);
                pose.mulPose(Axis.XP.rotationDegrees(8f * coil));
                pose.mulPose(Axis.YP.rotationDegrees(16f * coil));
                pose.mulPose(Axis.ZP.rotationDegrees(24f * coil));
            }
            case CombatArtsFxPacket.XYS_WINDUP_GUN -> {
                pose.translate(-0.10f * coil, 0.07f * coil, -0.05f * coil);
                pose.mulPose(Axis.XP.rotationDegrees(5f * coil));
                pose.mulPose(Axis.YP.rotationDegrees(8f * coil));
                pose.mulPose(Axis.ZP.rotationDegrees(9f * coil));
            }
            default -> {
                float micro = Mth.sin(now * 0.06f) * 0.003f * taut;
                pose.translate(0.20f * coil + micro, 0.13f * coil, 0.16f * coil);
                pose.mulPose(Axis.XP.rotationDegrees(26f * coil));
                pose.mulPose(Axis.YP.rotationDegrees(-34f * coil));
                pose.mulPose(Axis.ZP.rotationDegrees(-30f * coil));
            }
        }
    }

    private static void applyOneShot(PoseStack pose, int kind, float p, boolean flag, boolean isXuYuShiBody) {
        float bell = (float) Math.sin(p * Math.PI);
        float easeOut = 1f - (1f - p) * (1f - p) * (1f - p);

        switch (kind) {
            case CombatArtsFxPacket.KIND_XYS_RED_MELEE_WAVE -> {
                // 爆发斜劈（含前送弧线）-> 末端过冲刹停顿挫 -> 沉稳回正
                float tx, ty, tz, rx, ry, rz;
                if (p < 0.24f) {
                    float u = p / 0.24f;
                    float e = 1f - (1f - u) * (1f - u) * (1f - u) * (1f - u);
                    float surge = Mth.sin(u * Mth.PI);
                    tx = Mth.lerp(e, 0.20f, -0.46f);
                    ty = Mth.lerp(e, 0.13f, -0.22f);
                    tz = Mth.lerp(e, 0.16f, -0.14f) - 0.24f * surge;
                    rx = Mth.lerp(e, 26f, -34f);
                    ry = Mth.lerp(e, -34f, 62f);
                    rz = Mth.lerp(e, -30f, 52f);
                } else if (p < 0.41f) {
                    float u = (p - 0.24f) / 0.17f;
                    float s = smoothstep(u);
                    float ring = Mth.sin(u * Mth.PI * 2.5f) * (1f - u);
                    tx = Mth.lerp(s, -0.46f, -0.40f) + 0.008f * ring;
                    ty = Mth.lerp(s, -0.22f, -0.19f);
                    tz = Mth.lerp(s, -0.14f, -0.11f);
                    rx = Mth.lerp(s, -34f, -28f);
                    ry = Mth.lerp(s, 62f, 55f);
                    rz = Mth.lerp(s, 52f, 46f) + 1.8f * ring;
                } else {
                    float s = smoothstep((p - 0.41f) / 0.59f);
                    tx = Mth.lerp(s, -0.40f, 0f);
                    ty = Mth.lerp(s, -0.19f, 0f);
                    tz = Mth.lerp(s, -0.11f, 0f);
                    rx = Mth.lerp(s, -28f, 0f);
                    ry = Mth.lerp(s, 55f, 0f);
                    rz = Mth.lerp(s, 46f, 0f);
                }
                pose.translate(tx, ty, tz);
                pose.mulPose(Axis.XP.rotationDegrees(rx));
                pose.mulPose(Axis.YP.rotationDegrees(ry));
                pose.mulPose(Axis.ZP.rotationDegrees(rz));
            }
            case CombatArtsFxPacket.KIND_XYS_RED_BOW_BEAM -> {
                // 放弦瞬前弹 -> 外甩卸力反震 -> 弦震顿停 -> 平稳回正
                float tx, ty, tz, rx, ry, rz;
                if (p < 0.08f) {
                    float u = p / 0.08f;
                    float e = 1f - (1f - u) * (1f - u);
                    tx = Mth.lerp(e, -0.14f, -0.08f);
                    ty = Mth.lerp(e, 0.06f, 0.05f);
                    tz = Mth.lerp(e, 0.19f, -0.06f);
                    rx = Mth.lerp(e, 8f, 2f);
                    ry = Mth.lerp(e, 16f, 6f);
                    rz = Mth.lerp(e, 24f, 10f);
                } else if (p < 0.22f) {
                    float u = (p - 0.08f) / 0.14f;
                    float e = 1f - (1f - u) * (1f - u) * (1f - u);
                    tx = Mth.lerp(e, -0.08f, 0.12f);
                    ty = Mth.lerp(e, 0.05f, 0.10f);
                    tz = Mth.lerp(e, -0.06f, 0.26f);
                    rx = Mth.lerp(e, 2f, 20f);
                    ry = Mth.lerp(e, 6f, -18f);
                    rz = Mth.lerp(e, 10f, -22f);
                } else if (p < 0.38f) {
                    float u = (p - 0.22f) / 0.16f;
                    float s = smoothstep(u);
                    float twang = Mth.sin(u * Mth.PI * 3.0f) * (1f - u);
                    tx = Mth.lerp(s, 0.12f, 0.09f) + 0.009f * twang;
                    ty = Mth.lerp(s, 0.10f, 0.08f);
                    tz = Mth.lerp(s, 0.26f, 0.21f) + 0.012f * twang;
                    rx = Mth.lerp(s, 20f, 16f);
                    ry = Mth.lerp(s, -18f, -14f);
                    rz = Mth.lerp(s, -22f, -17f) - 2.4f * twang;
                } else {
                    float s = smoothstep((p - 0.38f) / 0.62f);
                    tx = Mth.lerp(s, 0.09f, 0f);
                    ty = Mth.lerp(s, 0.08f, 0f);
                    tz = Mth.lerp(s, 0.21f, 0f);
                    rx = Mth.lerp(s, 16f, 0f);
                    ry = Mth.lerp(s, -14f, 0f);
                    rz = Mth.lerp(s, -17f, 0f);
                }
                pose.translate(tx, ty, tz);
                pose.mulPose(Axis.XP.rotationDegrees(rx));
                pose.mulPose(Axis.YP.rotationDegrees(ry));
                pose.mulPose(Axis.ZP.rotationDegrees(rz));
            }
            case CombatArtsFxPacket.KIND_XYS_RED_GUN_LAUNCH -> {
                // 深度后坐上扬 + 扭力 -> 峰值压停 -> 带轻微压枪下压的阻尼回正
                float tx, ty, tz, rx, ry, rz;
                if (p < 0.22f) {
                    float u = p / 0.22f;
                    float e = 1f - (1f - u) * (1f - u) * (1f - u);
                    tx = Mth.lerp(e, -0.10f, 0.03f);
                    ty = Mth.lerp(e, 0.07f, 0.11f);
                    tz = Mth.lerp(e, -0.05f, 0.34f);
                    rx = Mth.lerp(e, 5f, 26f);
                    ry = Mth.lerp(e, 8f, -6f);
                    rz = Mth.lerp(e, 9f, -12f);
                } else if (p < 0.38f) {
                    float u = (p - 0.22f) / 0.16f;
                    float s = smoothstep(u);
                    tx = Mth.lerp(s, 0.03f, 0.02f);
                    ty = Mth.lerp(s, 0.11f, 0.09f);
                    tz = Mth.lerp(s, 0.34f, 0.28f);
                    rx = Mth.lerp(s, 26f, 21f);
                    ry = Mth.lerp(s, -6f, -5f);
                    rz = Mth.lerp(s, -12f, -10f);
                } else {
                    float u = (p - 0.38f) / 0.62f;
                    float s = smoothstep(u);
                    float dip = Mth.sin(u * Mth.PI) * (1f - u);
                    tx = Mth.lerp(s, 0.02f, 0f);
                    ty = Mth.lerp(s, 0.09f, 0f) - 0.032f * dip;
                    tz = Mth.lerp(s, 0.28f, 0f);
                    rx = Mth.lerp(s, 21f, 0f) - 4.2f * dip;
                    ry = Mth.lerp(s, -5f, 0f);
                    rz = Mth.lerp(s, -10f, 0f);
                }
                pose.translate(tx, ty, tz);
                pose.mulPose(Axis.XP.rotationDegrees(rx));
                pose.mulPose(Axis.YP.rotationDegrees(ry));
                pose.mulPose(Axis.ZP.rotationDegrees(rz));
            }
            case CombatArtsFxPacket.KIND_XYS_BLUE_PARRY_STANCE -> {
                // 0.7s 横持护胸格挡架势（快进快出，期间带微颤蓄势）
                float env;
                if (p < 0.11f) env = p / 0.11f;
                else if (p > 0.82f) env = (1f - p) / 0.18f;
                else env = 1f;
                float tremor = (float) Math.sin(p * 8f) * 0.002f * env;
                if (isXuYuShiBody) {
                    pose.translate(-0.34f * env + tremor, -0.05f * env, -0.11f * env);
                    pose.mulPose(Axis.YP.rotationDegrees(54f * env));
                    pose.mulPose(Axis.ZP.rotationDegrees(46f * env));
                    pose.mulPose(Axis.XP.rotationDegrees(-14f * env));
                } else {
                    // 普通手持武器默认斜向右：加大向左横转并收回剑柄贴近右手，消除悬空斜插感
                    pose.translate(-0.18f * env + tremor, 0.02f * env, 0.02f * env);
                    pose.mulPose(Axis.YP.rotationDegrees(68f * env));
                    pose.mulPose(Axis.ZP.rotationDegrees(72f * env));
                    pose.mulPose(Axis.XP.rotationDegrees(4f * env));
                }
            }
            case CombatArtsFxPacket.KIND_XYS_BLUE_PARRY_SUCCESS -> {
                // 弹反成功：向前猛推震反 / 普通武器顺横刃向左上外侧格开
                float shove = p < 0.14f ? -p*1.8f : p < 0.44f
                        ? -0.252f+1.252f*(p-0.14f)/0.30f : (1f-p)/0.56f;
                if (isXuYuShiBody) {
                    pose.translate(-0.18f * shove, 0.10f * shove, -0.34f * shove);
                    pose.mulPose(Axis.XP.rotationDegrees(-26f * shove));
                    pose.mulPose(Axis.YP.rotationDegrees(32f * shove));
                    pose.mulPose(Axis.ZP.rotationDegrees(26f * (1f - easeOut)));
                } else {
                    float carry = 1f - easeOut;
                    pose.translate(-0.18f * carry - 0.10f * shove,
                            0.02f * carry + 0.12f * shove,
                            0.02f * carry - 0.22f * shove);
                    pose.mulPose(Axis.YP.rotationDegrees(68f * carry + 28f * shove));
                    pose.mulPose(Axis.ZP.rotationDegrees(72f * carry + 18f * shove));
                    pose.mulPose(Axis.XP.rotationDegrees(4f * carry + 16f * shove));
                }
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
        float chaseRate = 11.0f;
        if (redWindupType != 0) {
            switch (redWindupType) {
                case CombatArtsFxPacket.XYS_WINDUP_BOW -> {
                    target = 0.962f;
                    chaseRate = 16.0f;
                }
                case CombatArtsFxPacket.XYS_WINDUP_GUN -> {
                    target = 0.980f;
                    chaseRate = 22.0f;
                }
                default -> {
                    target = 0.978f;
                    chaseRate = 18.0f;
                }
            }
        } else if (isRedBurstKind(activeKind)) {
            long elapsed = now - startMs;
            if (elapsed >= 0L && elapsed < 110L) {
                target = switch (activeKind) {
                    case CombatArtsFxPacket.KIND_XYS_RED_BOW_BEAM -> 1.032f;
                    case CombatArtsFxPacket.KIND_XYS_RED_GUN_LAUNCH -> 1.024f;
                    default -> 1.028f;
                };
                chaseRate = 46.0f;
            } else {
                target = 1.0f;
                chaseRate = 10.0f;
            }
        } else if (RoninClientHud.isInStance() && RoninClientHud.currentMode() == RoninArtMode.SWIFT_STRIKE) {
            float c = RoninClientHud.smoothChargeProgress();
            if (c > 0.22f) {
                target = 1.0f + 0.07f * Mth.clamp((c - 0.22f) / 0.45f, 0f, 1f);
            }
        } else if (RoninClientHud.isInStance() && RoninClientHud.currentMode() == RoninArtMode.POWER_STRIKE) {
            target = 1 - 0.02f * Math.min(1, RoninClientHud.smoothChargeProgress() * 2);
        }
        fovBonus += (target - fovBonus) * (1 - (float) Math.exp(-dt * chaseRate));
        if (Math.abs(fovBonus - 1.0f) > 0.0005f) {
            event.setFOV(event.getFOV() * fovBonus);
        }
    }
}

package com.plumejade.lensouls.client.fx;

import com.plumejade.lensouls.boss.ToughnessFeedbackPacket;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * 屏幕抖动（纯客户端）：直接抖相机角度。
 * <p>
 * 黄金窗口延迟中震、要害打击即时中震、破定延迟重震；白态、紫态与定身中受拍不抖；
 * {@link #trigger(boolean)} 的 {@code false} 分支保留给非韧性演出的轻量通用震动。
 */
@OnlyIn(Dist.CLIENT)
public final class CameraShake {

    private static final long HIT_GROUP_NANOS = 50_000_000L;
    private static boolean toughnessHit;
    private static boolean active;
    private static boolean goldKick;
    private static long startNanos;
    private static float durationSeconds;
    private static float ampPitch;
    private static float ampYaw;
    private static float ampRoll;

    private static float delaySeconds;

    private CameraShake() {
    }

    public static void trigger(boolean stun) {
        if (stun) heavy(false);
        else start(false, 0.0F, 0.26F, 1.0F, 0.7F, 0.45F);
    }

    public static void trigger(byte hitKind, float power) {
        float p = Math.max(0.5F, Math.min(1.8F, power));
        switch (hitKind) {
            case ToughnessFeedbackPacket.KIND_BREAK -> heavy(true);
            case ToughnessFeedbackPacket.KIND_GOLD ->
                    start(true, GoldImpactMotion.SHAKE_START, GoldImpactMotion.SHAKE_DURATION,
                            Math.min(2.75F, 2.00F * p), 1.13F * p, 0.60F * p, true);
            case ToughnessFeedbackPacket.KIND_VITAL ->
                    start(true, 0.0F, 0.34F, 1.55F * p, 1.15F * p, 0.72F * p);
        }
    }

    private static void heavy(boolean hit) {
        start(hit, 0.085F, 0.46F, 3.15F, 2.25F, 1.48F);
    }

    private static void start(boolean hit, float delay, float duration, float pitch, float yaw, float roll) {
        start(hit, delay, duration, pitch, yaw, roll, false);
    }

    private static void start(boolean hit, float delay, float duration, float pitch, float yaw, float roll,
                              boolean gold) {
        // 反馈包没有拍摄序号。一个游戏刻内按俯仰振幅择强，等强命中不重置起震延迟。
        long now = System.nanoTime();
        if (hit && active && toughnessHit && now - startNanos < HIT_GROUP_NANOS && pitch <= ampPitch) return;
        goldKick = gold;
        toughnessHit = hit;
        active = true;
        startNanos = now;
        ampPitch = pitch;
        ampYaw = yaw;
        ampRoll = roll;
        delaySeconds = delay;
        durationSeconds = duration;
    }

    public static void reset() {
        active = false;
    }

    public static boolean isActive() {
        return active;
    }

    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        float shot = StaffShutter.elapsed();
        if (shot < 0.5F) {
            // The normal heavy shake starts after 85 ms, inside the hold window.
            active = false;
            if (shot < 0.06F) {
                float pulse = Mth.sin(shot * Mth.PI / 0.06F);
                event.setPitch(event.getPitch() + 0.85F * pulse);
            }
            return;
        }
        if (!active) return;

        float elapsed = (System.nanoTime() - startNanos) / 1.0E9F;
        if (elapsed < delaySeconds) return;
        float t = elapsed - delaySeconds;
        if (t >= durationSeconds) {
            active = false;
            return;
        }

        if (goldKick) {
            float kick = GoldImpactMotion.kick(t);
            // 归一到原复合波形的首峰量级，破定仍保留最强震幅。
            event.setPitch(event.getPitch() + ampPitch * 0.625F * kick);
            event.setYaw(event.getYaw() - ampYaw * 0.80F * kick);
            event.setRoll(event.getRoll() - ampRoll * 0.54F * kick);
            return;
        }

        float decay = 1.0F - t / durationSeconds;
        decay *= decay;

        float pitch = ampPitch * decay
                * (Mth.sin(t * 63.0F) * 0.70F + Mth.sin(t * 117.0F + 1.7F) * 0.30F);
        float yaw = ampYaw * decay
                * (Mth.sin(t * 71.0F + 0.9F) * 0.70F + Mth.sin(t * 143.0F + 2.3F) * 0.30F);
        float roll = ampRoll * decay
                * (Mth.sin(t * 57.0F + 2.1F) * 0.60F + Mth.sin(t * 101.0F + 0.4F) * 0.40F);

        event.setPitch(event.getPitch() + pitch);
        event.setYaw(event.getYaw() + yaw);
        event.setRoll(event.getRoll() + roll);
    }
}

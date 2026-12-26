package com.plumejade.lensouls.client.fx;

import com.plumejade.lensouls.boss.ToughnessFeedbackPacket;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * 屏幕抖动（纯客户端）：直接抖相机角度。
 * <p>
 * 黄金窗口/要害打击中震、破定延迟重震；白态、紫态与定身中受拍不抖；
 * {@link #trigger(boolean)} 的 {@code false} 分支保留给非韧性演出的轻量通用震动。
 */
@OnlyIn(Dist.CLIENT)
public final class CameraShake {

    private static boolean active;
    private static long startNanos;
    private static float durationSeconds;
    private static float ampPitch;
    private static float ampYaw;
    private static float ampRoll;

    private static float delaySeconds;

    private CameraShake() {
    }

    public static void trigger(boolean stun) {
        if (stun) {
            trigger(ToughnessFeedbackPacket.KIND_BREAK, 1.45F);
            return;
        }
        active = true;
        startNanos = System.nanoTime();
        delaySeconds = 0.0F;
        durationSeconds = 0.26F;
        ampPitch = 1.0F;
        ampYaw = 0.7F;
        ampRoll = 0.45F;
    }

    public static void trigger(byte hitKind, float power) {
        if (hitKind == ToughnessFeedbackPacket.KIND_GRAY
                || hitKind == ToughnessFeedbackPacket.KIND_IMMUNE
                || hitKind == ToughnessFeedbackPacket.KIND_STUNNED_HIT) {
            return;
        }
        float p = Math.max(0.5F, Math.min(1.8F, power));
        active = true;
        startNanos = System.nanoTime();
        delaySeconds = 0.0F;
        switch (hitKind) {
            case ToughnessFeedbackPacket.KIND_BREAK -> {
                delaySeconds = 0.085F;
                durationSeconds = 0.46F;
                ampPitch = 3.15F;
                ampYaw = 2.25F;
                ampRoll = 1.48F;
            }
            case ToughnessFeedbackPacket.KIND_GOLD -> {
                durationSeconds = 0.34F;
                ampPitch = 1.38F * p;
                ampYaw = 0.98F * p;
                ampRoll = 0.60F * p;
            }
            case ToughnessFeedbackPacket.KIND_VITAL -> {
                durationSeconds = 0.34F;
                ampPitch = 1.55F * p;
                ampYaw = 1.15F * p;
                ampRoll = 0.72F * p;
            }
            default -> active = false;
        }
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

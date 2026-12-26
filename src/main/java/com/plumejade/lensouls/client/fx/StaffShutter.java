package com.plumejade.lensouls.client.fx;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/** Combat shots only. The labyrinth shares the overlay but owns its own camera. */
public final class StaffShutter {
    private static LocalPlayer target;
    private static long start;

    private StaffShutter() {}

    public static void hit() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !mc.player.isAlive() || mc.getCameraEntity() != mc.player) return;
        target = mc.player;
        start = System.nanoTime();
    }

    public static void clear() {
        target = null;
    }

    public static float elapsed() {
        if (target == null) return 0.5F;
        Minecraft mc = Minecraft.getInstance();
        float t = (System.nanoTime() - start) * 1.0e-9F;
        if (t >= 0.5F || target != mc.player || target.level() != mc.level
                || !target.isAlive() || mc.getCameraEntity() != target) {
            clear();
            return 0.5F;
        }
        return t;
    }

    public static double inputScale(float elapsed) {
        if (elapsed <= 0.35F) return 0.0;
        if (elapsed >= 0.50F) return 1.0;
        double u = (elapsed - 0.35) / 0.15;
        return u * u * (3.0 - 2.0 * u);
    }
}

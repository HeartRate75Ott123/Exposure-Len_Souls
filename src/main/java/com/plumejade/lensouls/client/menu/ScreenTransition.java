package com.plumejade.lensouls.client.menu;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * Global non-blocking cross-screen ink-wash curtain transition.
 * Eliminates abrupt brightness cuts when moving between Main Menu, Info, Archives, and Loading screens,
 * without ever blocking user clicks or keyboard input.
 */
// UI overhaul temporarily silenced; keep class for later reference.
public final class ScreenTransition {

    private static final float DURATION_MS = 320f;
    private static long startMillis = -10_000L;
    private static int veilRgb = 0x0c192b;

    private ScreenTransition() {
    }

    private static boolean participates(Screen s) {
        return s instanceof WandererTitle || s instanceof JournalScreen || MenuArt.themed(s);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onScreenOpen(ScreenEvent.Opening event) {
        Screen current = event.getCurrentScreen();
        Screen next = event.getNewScreen();
        if (next == null && current == null) return;
        if (current != null && next != null && current.getClass() == next.getClass()) return;
        if (participates(current) || participates(next)) {
            startMillis = Util.getMillis();
            // Always bridge through deep twilight ink-blue so light<->dark transitions feel like an ink-wash shutter.
            veilRgb = 0x0b182a;
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onScreenRenderPost(ScreenEvent.Render.Post event) {
        if (MenuArt.motion() <= 0f) return;
        long elapsed = Util.getMillis() - startMillis;
        if (elapsed < 0L || elapsed >= (long) DURATION_MS) return;

        float t = Mth.clamp(elapsed / DURATION_MS, 0f, 1f);
        // Smooth cubic ease-out: soft ink veil gently lifts away
        float remain = 1f - t;
        float alpha = remain * remain * (0.86f - 0.12f * t);
        if (alpha <= 0.004f) return;

        GuiGraphics g = event.getGuiGraphics();
        int w = event.getScreen().width;
        int h = event.getScreen().height;
        g.pose().pushPose();
        g.pose().translate(0f, 0f, 400f);
        g.fill(0, 0, w, h, MenuArt.withAlpha(veilRgb, alpha));
        // Subtle vertical ink-bloom edge wipe
        int band = Math.round(w * 0.14f * remain);
        if (band > 2) {
            g.fill(0, 0, band, h, MenuArt.withAlpha(0x07111f, alpha * 0.5f));
            g.fill(w - band, 0, w, h, MenuArt.withAlpha(0x07111f, alpha * 0.5f));
        }
        g.pose().popPose();
    }
}

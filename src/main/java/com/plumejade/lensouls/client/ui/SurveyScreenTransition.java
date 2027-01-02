package com.plumejade.lensouls.client.ui;

import com.plumejade.lensouls.client.photogallery.PhotoGalleryScreen;
import com.plumejade.lensouls.combat.origin.client.OriginSelectScreen;
import com.plumejade.lensouls.gacha.client.GachaSurveyScreen;
import com.plumejade.lensouls.training.client.TrainingCatalogScreen;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * 白雾测绘全屏界面（图鉴 / 出身 / 教学 / 补给）之间的无缝底板承接器。
 * <p>
 * 通过 O/U/K 或快捷菜单跨页跳转时，保持浅雾纯色底板不透出 3D 游戏画面，
 * 消除旧页关闭到服务端回包开新页之间的闪烁空窗；若服务端未在超时内回包，则自动柔和淡出。
 */
@OnlyIn(Dist.CLIENT)
public final class SurveyScreenTransition {

    public static final int PAGE_GALLERY = 0;
    public static final int PAGE_ORIGIN = 1;
    public static final int PAGE_TRAINING = 2;
    public static final int PAGE_GACHA = 3;

    private static final long HOLD_TIMEOUT_MS = 900L;
    private static final float FALLBACK_FADE_MS = 160f;

    private static int pendingDir = 0;
    private static long holdStartMs = 0L;
    private static boolean holding = false;
    private static boolean fadingOutFallback = false;
    private static long fallbackFadeStartMs = 0L;

    private SurveyScreenTransition() {}

    public static int directionBetween(int fromPage, int toPage) {
        return toPage >= fromPage ? 1 : -1;
    }

    public static void beginSwitch(int direction) {
        pendingDir = direction >= 0 ? 1 : -1;
        holding = true;
        fadingOutFallback = false;
        holdStartMs = Util.getMillis();
    }

    public static int consumeIncomingDirection() {
        long now = Util.getMillis();
        if (pendingDir != 0 && (holding || fadingOutFallback || now - holdStartMs <= HOLD_TIMEOUT_MS)) {
            int dir = pendingDir;
            reset();
            return dir;
        }
        if (holding || fadingOutFallback) {
            reset();
        }
        return 0;
    }

    public static void reset() {
        pendingDir = 0;
        holdStartMs = 0L;
        holding = false;
        fadingOutFallback = false;
        fallbackFadeStartMs = 0L;
    }

    private static boolean isSurveyScreen(Screen screen) {
        return screen instanceof PhotoGalleryScreen
                || screen instanceof OriginSelectScreen
                || screen instanceof TrainingCatalogScreen
                || screen instanceof GachaSurveyScreen;
    }

    @SubscribeEvent
    public static void onRenderGuiPost(RenderGuiEvent.Post event) {
        if (!holding && !fadingOutFallback) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.screen != null) return;

        long now = Util.getMillis();
        GuiGraphics g = event.getGuiGraphics();
        if (holding) {
            if (now - holdStartMs > HOLD_TIMEOUT_MS) {
                holding = false;
                pendingDir = 0;
                fadingOutFallback = true;
                fallbackFadeStartMs = now;
            } else {
                g.fill(0, 0, g.guiWidth(), g.guiHeight(), SurveyUiKit.MIST_BG);
                return;
            }
        }
        if (fadingOutFallback) {
            float t = SurveyUiKit.clamp01((now - fallbackFadeStartMs) / FALLBACK_FADE_MS);
            float alpha = 1f - SurveyUiKit.easeOutCubic(t);
            if (t >= 1f || alpha <= 0.005f) {
                reset();
                return;
            }
            g.fill(0, 0, g.guiWidth(), g.guiHeight(), SurveyUiKit.withAlpha(SurveyUiKit.MIST_BG, alpha));
        }
    }

    @SubscribeEvent
    public static void onScreenOpen(ScreenEvent.Opening event) {
        Screen next = event.getNewScreen();
        if (next != null && !isSurveyScreen(next)) {
            reset();
        }
    }
}

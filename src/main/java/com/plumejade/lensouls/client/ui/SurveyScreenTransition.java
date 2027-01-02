package com.plumejade.lensouls.client.ui;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/** 等待服务端回包期间使用独立界面承接浅雾底色，覆盖 HUD 和第三方小地图。 */
@OnlyIn(Dist.CLIENT)
public final class SurveyScreenTransition extends Screen {
    public static final int PAGE_GALLERY = 0;
    public static final int PAGE_ORIGIN = 1;
    public static final int PAGE_TRAINING = 2;
    public static final int PAGE_GACHA = 3;

    private static final long HOLD_TIMEOUT_MS = 900L;
    private static final float FALLBACK_FADE_MS = 160f;

    private final int direction;
    private final long started = Util.getMillis();

    public SurveyScreenTransition(int direction) {
        super(Component.empty());
        this.direction = direction;
    }

    public static int directionBetween(int fromPage, int toPage) {
        return toPage >= fromPage ? 1 : -1;
    }

    public static int incomingDirection() {
        return Minecraft.getInstance().screen instanceof SurveyScreenTransition bridge ? bridge.direction : 0;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float elapsed = Util.getMillis() - started - HOLD_TIMEOUT_MS;
        if (elapsed >= FALLBACK_FADE_MS) {
            onClose();
            return;
        }
        float alpha = 1f - SurveyUiKit.easeOutCubic(elapsed / FALLBACK_FADE_MS);
        g.fill(0, 0, width, height, SurveyUiKit.withAlpha(SurveyUiKit.MIST_BG, alpha));
    }
}

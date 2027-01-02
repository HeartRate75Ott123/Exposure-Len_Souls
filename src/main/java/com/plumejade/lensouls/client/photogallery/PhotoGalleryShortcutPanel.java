package com.plumejade.lensouls.client.photogallery;

import com.plumejade.lensouls.client.ui.SurveyUiKit;
import com.plumejade.lensouls.client.ui.SurveyUiKit.Spring;
import com.plumejade.lensouls.client.ui.SurveyUiSounds;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.Arrays;
import java.util.List;

/**
 * 「快捷功能」弹出列表（顶边锚定裁剪展开 + 淡入 + 悬停高亮条连续滑移 + 微音效）。
 */
public final class PhotoGalleryShortcutPanel {

    /** 底板上方额外外扩的像素：只放大底板矩形，三行内容与行高亮位置一律不动 */
    private static final int PANEL_EXTEND_TOP = 2;

    public static final int ROW_CLEAR = 0;
    public static final int ROW_DEDUPE = 1;
    public static final int ROW_RULE = 2;
    public static final int ROW_ORIGIN = 3;
    private static final int ROW_COUNT = 4;

    private int x;
    private int y;
    private int width;
    private final int rowHeight;

    private boolean open;
    private float openAnim = 0f;
    private final Spring hoverRowY = Spring.snappy(0f);
    private float hoverRowAlpha = 0f;
    private final float[] textHover = new float[ROW_COUNT];
    private int lastHoveredRow = -1;
    private boolean hoverInit = false;
    private long lastFrameMs = 0L;

    public PhotoGalleryShortcutPanel(int x, int y, int width, int rowHeight) {
        setBounds(x, y, width);
        this.rowHeight = rowHeight;
    }

    public void setBounds(int x, int y, int width) {
        this.x = x;
        this.y = y;
        this.width = width;
    }

    public boolean isOpen() {
        return open;
    }

    public void toggle() {
        open = !open;
        SurveyUiSounds.playToggle(open);
    }

    public void close() {
        if (open) {
            open = false;
        }
    }

    public int height() {
        return rowHeight * ROW_COUNT;
    }

    public boolean isOver(double mouseX, double mouseY) {
        return open && mouseX >= x && mouseX < x + width
                && mouseY >= y - PANEL_EXTEND_TOP && mouseY < y + height();
    }

    private int rowAt(double mouseX, double mouseY) {
        if (!isOver(mouseX, mouseY)) return -1;
        int row = (int) ((mouseY - y) / rowHeight);
        return row >= 0 && row < ROW_COUNT ? row : -1;
    }

    public void render(GuiGraphics graphics, int mouseX, int mouseY, Component ruleLabel) {
        long now = Util.getMillis();
        float dt = lastFrameMs == 0L ? 0.016f : Math.min(0.05f, Math.max(0.001f, (now - lastFrameMs) / 1000f));
        lastFrameMs = now;

        float target = open ? 1f : 0f;
        openAnim = SurveyUiKit.approach(openAnim, target, open ? 20f : 24f, dt);
        if (!open && openAnim <= 0.02f) {
            openAnim = 0f;
            lastHoveredRow = -1;
            hoverRowAlpha = 0f;
            Arrays.fill(textHover, 0f);
            return;
        }

        float ease = SurveyUiKit.easeOutCubic(openAnim);
        int topY = y - PANEL_EXTEND_TOP;
        int totalH = height() + PANEL_EXTEND_TOP;
        int clipH = Math.max(1, Math.round(totalH * ease));

        int hovered = open ? rowAt(mouseX, mouseY) : -1;
        if (hovered != lastHoveredRow) {
            if (hovered >= 0) SurveyUiSounds.playHover(-0.02f + hovered * 0.02f);
            lastHoveredRow = hovered;
        }
        if (hovered >= 0) {
            float targetY = y + hovered * rowHeight + 1;
            if (!hoverInit || hoverRowAlpha < 0.05f) {
                hoverRowY.snap(targetY);
                hoverInit = true;
            } else {
                hoverRowY.setTarget(targetY);
            }
        }
        hoverRowY.step(dt);
        hoverRowAlpha = SurveyUiKit.approach(hoverRowAlpha, hovered >= 0 ? 1f : 0f, 18f, dt);

        SurveyUiKit.enableScissor(graphics, x, topY, x + width, topY + clipH);
        graphics.fill(x, topY, x + width, topY + totalH, SurveyUiKit.withAlpha(SurveyUiKit.MATTE, ease));
        graphics.renderOutline(x, topY, width, totalH, SurveyUiKit.withAlpha(SurveyUiKit.INK, ease));

        // 连续滑移的群青高亮条
        if (hoverRowAlpha > 0.01f) {
            float hy = hoverRowY.displayValue();
            int baseY = (int) Math.floor(hy);
            float frac = hy - baseY;
            SurveyUiKit.withTranslate(graphics, 0f, frac, () ->
                    graphics.fill(x + 1, baseY, x + width - 1, baseY + rowHeight - 2,
                            SurveyUiKit.withAlpha(SurveyUiKit.COBALT, ease * hoverRowAlpha)));
        }

        List<Component> rows = List.of(
                Component.translatable("gui.lensouls.photos.shortcut.clear"),
                Component.translatable("gui.lensouls.photos.shortcut.dedupe"),
                ruleLabel,
                Component.translatable("gui.lensouls.photos.shortcut.origin"));

        for (int i = 0; i < rows.size(); i++) {
            int rowY = y + i * rowHeight;
            textHover[i] = SurveyUiKit.approach(textHover[i], i == hovered ? 1f : 0f, 17f, dt);
            int baseCol = (i == ROW_RULE) ? SurveyUiKit.COBALT : SurveyUiKit.INK;
            int textColor = SurveyUiKit.lerpColor(baseCol, SurveyUiKit.WHITE, textHover[i]);
            drawFitted(graphics, rows.get(i), x + 8, rowY + (rowHeight - 8) / 2,
                    SurveyUiKit.withAlpha(textColor, ease));
        }
        graphics.disableScissor();
    }

    private void drawFitted(GuiGraphics graphics, Component text, int textX, int textY, int color) {
        if (((color >>> 24) & 0xFF) < 8) return;
        var font = Minecraft.getInstance().font;
        String s = text.getString();
        int textWidth = font.width(s);
        int maxWidth = width - 10;
        if (textWidth <= maxWidth) {
            graphics.drawString(font, s, textX, textY, color, false);
            return;
        }
        var pose = graphics.pose();
        pose.pushPose();
        float scale = Math.max(0.55F, maxWidth / (float) textWidth);
        pose.translate(textX, textY, 0.0F);
        pose.scale(scale, scale, 1.0F);
        pose.translate(-textX, -textY, 0.0F);
        graphics.drawString(font, s, textX, textY, color, false);
        pose.popPose();
    }

    public boolean mouseClicked(double mouseX, double mouseY, java.util.function.IntConsumer onRow) {
        if (!open) return false;
        int row = rowAt(mouseX, mouseY);
        if (row < 0) {
            return isOver(mouseX, mouseY);
        }
        if (row == ROW_RULE) {
            SurveyUiSounds.playTap();
        } else {
            SurveyUiSounds.playConfirm();
            open = false;
        }
        onRow.accept(row);
        return true;
    }
}

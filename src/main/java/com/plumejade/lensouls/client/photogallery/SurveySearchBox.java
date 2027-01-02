package com.plumejade.lensouls.client.photogallery;

import com.plumejade.lensouls.client.ui.SurveyUiKit;
import com.plumejade.lensouls.client.ui.SurveyUiKit.Spring;
import com.plumejade.lensouls.client.ui.SurveyUiSounds;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.function.Consumer;

/**
 * 图鉴搜索框专用的无阴影 EditBox + 补全候选弹窗。
 * <p>
 * ModernUI 会覆盖 {@code EditBox.renderWidget} 并在文字绘制里写死 {@code shadow=true}，
 * 使 {@code setTextShadow(false)} 失效，聚焦输入时文字下方出现一层错位阴影。
 * 这里直接接管输入渲染，只保留输入、选区与光标，文字始终用无阴影方式绘制；
 * 同时承载候选补全下拉弹窗（顶边锚定展开、群青高亮滑移、细窄滚动条与键盘导航）。
 */
public final class SurveySearchBox extends EditBox {

    private static final int ROW_HEIGHT = 14;
    private static final int MAX_ROWS = 11;
    private static final int MIN_PANEL_WIDTH = 196;
    private static final int SCROLLBAR_GUTTER = 6;

    public record Suggestion(String label, String payload, boolean action, boolean keepOpen) {
        public static Suggestion text(String label, String payload) {
            return new Suggestion(label, payload, false, false);
        }

        public static Suggestion prefix(String label, String payload) {
            return new Suggestion(label, payload, false, true);
        }

        public static Suggestion action(String label) {
            return new Suggestion(label, "", true, false);
        }
    }

    private final Font searchFont;
    private int textColor = 0xFFE0E0E0;
    private int textColorUneditable = 0xFF707070;
    private boolean editable = true;
    private long focusStartMs;

    private List<Suggestion> suggestions = List.of();
    private List<Suggestion> lastRenderedSuggestions = List.of();
    private int lastRenderedScroll = 0;
    private int selected = -1;
    private int lastSelectedRow = -1;
    private int scroll;
    private boolean applyingSuggestion;
    private int panelAnchorX = Integer.MIN_VALUE;
    private int panelAnchorY = Integer.MIN_VALUE;
    private int panelAnchorW;
    private int maxBottomY = Integer.MAX_VALUE;
    private int maxRightX = Integer.MAX_VALUE;
    private boolean sbDragging = false;
    private double sbGrabOffset = 0;
    private int lastMouseX = Integer.MIN_VALUE;
    private int lastMouseY = Integer.MIN_VALUE;
    private float sbHoverAnim = 0f;
    private Consumer<Suggestion> onAccept = suggestion -> {};

    private float openAnim = 0f;
    private final Spring selRowY = Spring.snappy(0f);
    private boolean selRowInit = false;
    private long lastFrameMs = 0L;

    public SurveySearchBox(Font font, int x, int y, int width, int height, Component title) {
        super(font, x, y, width, height, title);
        this.searchFont = font;
    }

    @Override
    public void setTextColor(int color) {
        super.setTextColor(color);
        this.textColor = color;
    }

    @Override
    public void setTextColorUneditable(int color) {
        super.setTextColorUneditable(color);
        this.textColorUneditable = color;
    }

    @Override
    public void setEditable(boolean editable) {
        super.setEditable(editable);
        this.editable = editable;
    }

    @Override
    public void setFocused(boolean focused) {
        if (focused && !isFocused()) {
            this.focusStartMs = Util.getMillis();
        }
        super.setFocused(focused);
    }

    @Override
    public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (!isVisible()) return;

        String value = getValue();
        int cursor = Math.max(0, Math.min(getCursorPosition(), value.length()));
        int innerWidth = Math.max(1, getInnerWidth());
        int start = scrollStart(value, cursor, innerWidth);
        String visible = searchFont.plainSubstrByWidth(value.substring(start), innerWidth);
        int color = editable ? textColor : textColorUneditable;
        int x = getX();
        int y = getY();

        drawSelection(g, value, start, start + visible.length(), cursor, color);
        if (!visible.isEmpty() && ((color >>> 24) & 0xFF) >= 8) {
            g.drawString(searchFont, visible, x, y, color, false);
        }

        if (isFocused() && ((color >>> 24) & 0xFF) >= 8
                && ((Util.getMillis() - focusStartMs) / 300L) % 2L == 0L) {
            int cursorX = x + searchFont.width(value.substring(start, cursor));
            cursorX = Math.min(x + innerWidth, Math.max(x, cursorX));
            g.fill(RenderType.gui(), cursorX, y - 1, cursorX + 1, y + 8, color);
        }
    }

    private int scrollStart(String value, int cursor, int innerWidth) {
        int start = 0;
        while (start < cursor && searchFont.width(value.substring(start, cursor)) > innerWidth) {
            start++;
        }
        return start;
    }

    private void drawSelection(GuiGraphics g, String value, int visibleStart, int visibleEnd,
                               int cursor, int color) {
        String highlighted = getHighlighted();
        if (highlighted.isEmpty()) return;

        int selStart = -1;
        int selEnd = -1;
        int len = highlighted.length();
        if (cursor >= len && value.regionMatches(cursor - len, highlighted, 0, len)) {
            selStart = cursor - len;
            selEnd = cursor;
        } else if (cursor + len <= value.length() && value.regionMatches(cursor, highlighted, 0, len)) {
            selStart = cursor;
            selEnd = cursor + len;
        }
        if (selStart < 0) return;

        int from = Math.max(selStart, visibleStart);
        int to = Math.min(selEnd, visibleEnd);
        if (to <= from) return;

        int x1 = getX() + searchFont.width(value.substring(visibleStart, from));
        int x2 = getX() + searchFont.width(value.substring(visibleStart, to));
        int selColor = (color & 0xFF000000) | 0x0000FF;
        g.fill(RenderType.gui(), x1, getY() - 1, x2, getY() + 8, selColor);
    }

    // ========== 候选补全弹窗 ==========

    public void setSuggestionAnchor(int x, int y, int width) {
        this.panelAnchorX = x;
        this.panelAnchorY = y;
        this.panelAnchorW = width;
    }

    public void setSuggestionBounds(int maxRightX, int maxBottomY) {
        this.maxRightX = maxRightX;
        this.maxBottomY = maxBottomY;
    }

    public void setOnAccept(Consumer<Suggestion> consumer) {
        this.onAccept = consumer == null ? suggestion -> {} : consumer;
    }

    public void setSuggestions(List<Suggestion> list) {
        List<Suggestion> next = list == null ? List.of() : list;
        boolean same = next.equals(this.suggestions);
        this.suggestions = next;
        if (!this.suggestions.isEmpty()) {
            this.lastRenderedSuggestions = this.suggestions;
            if (!same) {
                this.selected = 0;
                this.scroll = 0;
                this.lastRenderedScroll = 0;
                this.selRowInit = false;
            } else {
                int vis = visibleRows(this.suggestions.size());
                int maxScr = Math.max(0, this.suggestions.size() - vis);
                this.scroll = Math.max(0, Math.min(maxScr, this.scroll));
                this.selected = Math.max(0, Math.min(this.suggestions.size() - 1, this.selected));
            }
        } else {
            this.selected = -1;
            this.sbDragging = false;
        }
    }

    public boolean hasSuggestions() {
        return !this.suggestions.isEmpty();
    }

    public boolean isSuggestionsVisible() {
        return isFocused() && !this.suggestions.isEmpty();
    }

    private int panelWidth() {
        int base = panelAnchorX == Integer.MIN_VALUE ? getWidth() : panelAnchorW;
        int target = Math.max(base, MIN_PANEL_WIDTH);
        if (maxRightX != Integer.MAX_VALUE) {
            int maxAvail = maxRightX - Math.min(maxRightX - 80, panelAnchorX == Integer.MIN_VALUE ? getX() : panelAnchorX);
            target = Math.min(target, Math.max(base, maxAvail));
        }
        return target;
    }

    private int panelX() {
        int rawX = panelAnchorX == Integer.MIN_VALUE ? getX() : panelAnchorX;
        if (maxRightX != Integer.MAX_VALUE) {
            int w = panelWidth();
            if (rawX + w > maxRightX) {
                rawX = Math.max(8, maxRightX - w);
            }
        }
        return rawX;
    }

    private int panelY() {
        return panelAnchorY == Integer.MIN_VALUE ? getY() + getHeight() + 2 : panelAnchorY;
    }

    private int visibleRows(int count) {
        int rows = Math.min(count, MAX_ROWS);
        if (maxBottomY != Integer.MAX_VALUE) {
            int avail = Math.max(ROW_HEIGHT, maxBottomY - panelY());
            rows = Math.min(rows, Math.max(1, avail / ROW_HEIGHT));
        }
        return Math.max(1, rows);
    }

    private int panelHeight(int count) {
        return visibleRows(count) * ROW_HEIGHT;
    }

    private int indexAt(double mouseX, double mouseY) {
        if (!isFocused() || suggestions.isEmpty()) return -1;
        int x = panelX();
        int y = panelY();
        int w = panelWidth();
        int vis = visibleRows(suggestions.size());
        int textRight = suggestions.size() > vis ? x + w - SCROLLBAR_GUTTER : x + w;
        if (mouseX < x || mouseX >= textRight) return -1;
        if (mouseY < y || mouseY >= y + panelHeight(suggestions.size())) return -1;
        int row = (int) ((mouseY - y) / ROW_HEIGHT);
        int index = scroll + row;
        return index >= 0 && index < suggestions.size() ? index : -1;
    }

    private boolean isOverScrollbar(double mouseX, double mouseY) {
        if (!isFocused() || suggestions.isEmpty()) return false;
        int vis = visibleRows(suggestions.size());
        if (suggestions.size() <= vis) return false;
        int x = panelX();
        int y = panelY();
        int w = panelWidth();
        int h = panelHeight(suggestions.size());
        return mouseX >= x + w - SCROLLBAR_GUTTER - 3 && mouseX <= x + w + 2 && mouseY >= y && mouseY < y + h;
    }

    public boolean mouseOverSuggestions(double mouseX, double mouseY) {
        if (!isFocused() || suggestions.isEmpty()) return false;
        return mouseX >= panelX() && mouseX < panelX() + panelWidth()
                && mouseY >= panelY() && mouseY < panelY() + panelHeight(suggestions.size());
    }

    public void renderSuggestions(GuiGraphics graphics, int mouseX, int mouseY) {
        renderSuggestions(graphics, mouseX, mouseY, 1.0f);
    }

    public void renderSuggestions(GuiGraphics graphics, int mouseX, int mouseY, float screenAlpha) {
        long now = Util.getMillis();
        float dt = lastFrameMs == 0L ? 0.016f : Math.min(0.05f, Math.max(0.001f, (now - lastFrameMs) / 1000f));
        lastFrameMs = now;

        boolean visible = isFocused() && !suggestions.isEmpty();
        openAnim = SurveyUiKit.approach(openAnim, visible ? 1f : 0f, visible ? 20f : 24f, dt);

        if (visible) {
            lastRenderedSuggestions = suggestions;
            boolean mouseMoved = (mouseX != lastMouseX || mouseY != lastMouseY);
            lastMouseX = mouseX;
            lastMouseY = mouseY;
            if (mouseMoved && !sbDragging) {
                int hovered = indexAt(mouseX, mouseY);
                if (hovered >= 0 && hovered != selected) {
                    selected = hovered;
                    SurveyUiSounds.playHover();
                }
            }
            keepSelectionVisible();
            lastRenderedScroll = scroll;
        }

        if (!visible && openAnim <= 0.02f) {
            openAnim = 0f;
            lastSelectedRow = -1;
            return;
        }

        List<Suggestion> drawList = visible ? suggestions : lastRenderedSuggestions;
        if (drawList.isEmpty()) return;
        int drawScroll = visible ? scroll : lastRenderedScroll;

        int x = panelX();
        int y = panelY();
        int w = panelWidth();
        int vis = visibleRows(drawList.size());
        int maxScr = Math.max(0, drawList.size() - vis);
        drawScroll = Math.max(0, Math.min(maxScr, drawScroll));
        boolean hasSb = drawList.size() > vis;
        int fullH = vis * ROW_HEIGHT;
        float ease = SurveyUiKit.easeOutCubic(openAnim) * SurveyUiKit.clamp01(screenAlpha);
        if (ease <= 0.02f) return;
        int clipH = Math.max(1, Math.round(fullH * SurveyUiKit.easeOutCubic(openAnim)));

        int activeRow = -1;
        if (selected >= drawScroll && selected < drawScroll + vis && selected < drawList.size()) {
            activeRow = selected - drawScroll;
        }
        if (activeRow >= 0) {
            float targetY = y + activeRow * ROW_HEIGHT + 1;
            if (!selRowInit) {
                selRowY.snap(targetY);
                selRowInit = true;
            } else {
                selRowY.setTarget(targetY);
            }
            if (visible && activeRow != lastSelectedRow) {
                lastSelectedRow = activeRow;
            }
        }
        selRowY.step(dt);

        int contentRight = hasSb ? x + w - SCROLLBAR_GUTTER : x + w;

        SurveyUiKit.enableScissor(graphics, x, y, x + w, y + clipH);
        try {
            graphics.fill(x, y, x + w, y + fullH, SurveyUiKit.withAlpha(SurveyUiKit.MATTE, ease));
            graphics.renderOutline(x, y, w, fullH, SurveyUiKit.withAlpha(SurveyUiKit.INK, ease));

            if (activeRow >= 0) {
                float sy = selRowY.displayValue();
                int baseY = (int) Math.floor(sy);
                float frac = sy - baseY;
                SurveyUiKit.withTranslate(graphics, 0f, frac, () ->
                        graphics.fill(x + 1, baseY, contentRight - 1, baseY + ROW_HEIGHT - 2,
                                SurveyUiKit.withAlpha(SurveyUiKit.COBALT, ease)));
            }

            var font = Minecraft.getInstance().font;
            int maxLabelW = Math.max(24, contentRight - x - 12);
            for (int row = 0; row < vis; row++) {
                int index = drawScroll + row;
                if (index >= drawList.size()) break;
                int rowY = y + row * ROW_HEIGHT;
                boolean isSel = index == selected;
                Suggestion suggestion = drawList.get(index);
                int color = isSel ? SurveyUiKit.WHITE : SurveyUiKit.INK;
                String label = SurveyUiKit.ellipsize(font, suggestion.label(), maxLabelW);
                SurveyUiKit.drawTextAlpha(graphics, font, label,
                        x + 6, rowY + 3, SurveyUiKit.withAlpha(color, ease));
            }

            if (hasSb) {
                boolean sbHot = visible && isOverScrollbar(mouseX, mouseY);
                sbHoverAnim = SurveyUiKit.approach(sbHoverAnim, (sbHot || sbDragging) ? 1f : 0f, 16f, dt);
                int trackX = x + w - 5;
                int trackTop = y + 2;
                int trackH = Math.max(8, fullH - 4);
                graphics.fill(trackX, trackTop, trackX + 4, trackTop + trackH,
                        SurveyUiKit.withAlpha(SurveyUiKit.RECESS, ease));
                int thumbH = Math.max(16, Math.round(trackH * (vis / (float) drawList.size())));
                int travel = Math.max(1, trackH - thumbH);
                int thumbY = trackTop + Math.round(travel * (drawScroll / (float) maxScr));
                int thumbCol = SurveyUiKit.lerpColor(SurveyUiKit.SOFT, SurveyUiKit.COBALT, sbHoverAnim);
                graphics.fill(trackX, thumbY, trackX + 4, thumbY + thumbH,
                        SurveyUiKit.withAlpha(thumbCol, ease));
            }
        } finally {
            graphics.disableScissor();
        }
    }

    public boolean mouseClickedSuggestions(double mouseX, double mouseY) {
        if (isOverScrollbar(mouseX, mouseY)) {
            int vis = visibleRows(suggestions.size());
            int maxScr = Math.max(1, suggestions.size() - vis);
            int trackTop = panelY() + 2;
            int trackH = Math.max(8, vis * ROW_HEIGHT - 4);
            int thumbH = Math.max(16, Math.round(trackH * (vis / (float) suggestions.size())));
            int travel = Math.max(1, trackH - thumbH);
            int thumbY = trackTop + Math.round(travel * (scroll / (float) maxScr));
            sbDragging = true;
            if (mouseY >= thumbY && mouseY <= thumbY + thumbH) {
                sbGrabOffset = mouseY - thumbY;
            } else {
                sbGrabOffset = thumbH * 0.5;
                float ratio = (float) ((mouseY - trackTop - sbGrabOffset) / travel);
                scroll = Math.max(0, Math.min(maxScr, Math.round(ratio * maxScr)));
            }
            return true;
        }
        int index = indexAt(mouseX, mouseY);
        if (index < 0) return false;
        selected = index;
        accept(suggestions.get(index));
        return true;
    }

    public boolean mouseDraggedSuggestions(double mouseY) {
        if (!sbDragging || suggestions.isEmpty()) return false;
        int vis = visibleRows(suggestions.size());
        int maxScr = Math.max(0, suggestions.size() - vis);
        if (maxScr <= 0) return false;
        int trackTop = panelY() + 2;
        int trackH = Math.max(8, vis * ROW_HEIGHT - 4);
        int thumbH = Math.max(16, Math.round(trackH * (vis / (float) suggestions.size())));
        int travel = Math.max(1, trackH - thumbH);
        float ratio = (float) ((mouseY - trackTop - sbGrabOffset) / travel);
        scroll = Math.max(0, Math.min(maxScr, Math.round(ratio * maxScr)));
        return true;
    }

    public void mouseReleasedSuggestions() {
        sbDragging = false;
    }

    public boolean mouseScrolledSuggestions(double mouseX, double mouseY, double delta) {
        int vis = visibleRows(suggestions.size());
        if (!isFocused() || suggestions.size() <= vis) return false;
        boolean overPanel = mouseOverSuggestions(mouseX, mouseY);
        boolean overBox = mouseX >= getX() - 14 && mouseX < getX() + getWidth() + 4
                && mouseY >= getY() - 6 && mouseY < getY() + getHeight() + 6;
        if (!overPanel && !overBox) return false;
        int maxScroll = Math.max(0, suggestions.size() - vis);
        int step = (int) Math.signum(delta);
        if (step == 0) return false;
        scroll = Math.max(0, Math.min(maxScroll, scroll - step * 2));
        return true;
    }

    private String compose(String payload) {
        String current = getValue() == null ? "" : getValue();
        String add = payload == null ? "" : payload;
        int tokenStart = current.lastIndexOf(' ') + 1;
        String head = current.substring(0, tokenStart);
        String token = current.substring(tokenStart);
        if (add.endsWith(":")) {
            int colon = token.indexOf(':');
            boolean tokenComplete = colon >= 0 && colon < token.length() - 1;
            return tokenComplete ? head + token + " " + add : head + add + token;
        }
        String prefix = "";
        int colon = token.indexOf(':');
        if (colon >= 0) prefix = token.substring(0, colon + 1);
        return head + prefix + add + " ";
    }

    private void keepSelectionVisible() {
        if (selected < 0) return;
        int vis = visibleRows(suggestions.size());
        if (selected < scroll) scroll = selected;
        int maxScroll = Math.max(0, suggestions.size() - vis);
        if (selected >= scroll + vis) scroll = Math.min(maxScroll, selected - vis + 1);
    }

    private void accept(Suggestion suggestion) {
        SurveyUiSounds.playTap();
        applyingSuggestion = true;
        try {
            if (suggestion.action()) {
                setValue("");
                onAccept.accept(suggestion);
                setSuggestions(List.of());
                return;
            }
            setValue(compose(suggestion.payload()));
            setCursorPosition(getValue().length());
            onAccept.accept(suggestion);
            if (!suggestion.keepOpen()) setSuggestions(List.of());
        } finally {
            applyingSuggestion = false;
        }
    }

    public boolean isApplyingSuggestion() {
        return applyingSuggestion;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (isFocused() && !suggestions.isEmpty()) {
            switch (keyCode) {
                case GLFW.GLFW_KEY_DOWN -> {
                    selected = selected < 0 ? 0 : (selected + 1) % suggestions.size();
                    SurveyUiSounds.playHover();
                    keepSelectionVisible();
                    return true;
                }
                case GLFW.GLFW_KEY_UP -> {
                    selected = selected < 0 ? suggestions.size() - 1
                            : (selected - 1 + suggestions.size()) % suggestions.size();
                    SurveyUiSounds.playHover();
                    keepSelectionVisible();
                    return true;
                }
                case GLFW.GLFW_KEY_PAGE_DOWN -> {
                    selected = Math.min(suggestions.size() - 1, selected + visibleRows(suggestions.size()));
                    SurveyUiSounds.playHover();
                    keepSelectionVisible();
                    return true;
                }
                case GLFW.GLFW_KEY_PAGE_UP -> {
                    selected = Math.max(0, selected - visibleRows(suggestions.size()));
                    SurveyUiSounds.playHover();
                    keepSelectionVisible();
                    return true;
                }
                case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                    if (selected >= 0 && selected < suggestions.size()) {
                        accept(suggestions.get(selected));
                        return true;
                    }
                }
                case GLFW.GLFW_KEY_ESCAPE -> {
                    if (isFocused()) {
                        setSuggestions(List.of());
                        return true;
                    }
                }
                default -> {
                }
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void setValue(@NotNull String text) {
        super.setValue(text);
        if (selected >= suggestions.size()) selected = suggestions.isEmpty() ? -1 : 0;
    }
}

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
    private static final int SCROLLBAR_GUTTER = 8;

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
    private float scroll;
    private float targetScroll;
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
                this.scroll = this.targetScroll = 0;
                this.sbDragging = false;
                this.lastRenderedScroll = 0;
                this.selRowInit = false;
            } else {
                clampScroll();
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
        int index = (int) ((mouseY - y + Math.round(scroll)) / ROW_HEIGHT);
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
        return mouseX >= x + w - SCROLLBAR_GUTTER && mouseX < x + w && mouseY >= y && mouseY < y + h;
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
            clampScroll();
            scroll = SurveyUiKit.approach(scroll, targetScroll, 18f, dt);
            if (Math.abs(scroll - targetScroll) < 0.05f) scroll = targetScroll;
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
            lastRenderedScroll = Math.round(scroll);
        }

        if (!visible && openAnim <= 0.02f) {
            openAnim = 0f;
            selRowInit = false;
            sbHoverAnim = 0f;
            return;
        }

        List<Suggestion> drawList = visible ? suggestions : lastRenderedSuggestions;
        if (drawList.isEmpty()) return;
        int drawScroll = lastRenderedScroll;

        int x = panelX();
        int y = panelY();
        int w = panelWidth();
        int vis = visibleRows(drawList.size());
        int maxScr = (drawList.size() - vis) * ROW_HEIGHT;
        drawScroll = Math.max(0, Math.min(maxScr, drawScroll));
        boolean hasSb = drawList.size() > vis;
        int fullH = vis * ROW_HEIGHT;
        float ease = SurveyUiKit.easeOutCubic(openAnim) * SurveyUiKit.clamp01(screenAlpha);
        if (ease <= 0.02f) return;
        int clipH = Math.max(1, Math.round(fullH * SurveyUiKit.easeOutCubic(openAnim)));

        int first = drawScroll / ROW_HEIGHT;
        int end = Math.min(drawList.size(), (drawScroll + fullH + ROW_HEIGHT - 1) / ROW_HEIGHT);
        boolean showSelection = selected >= first && selected < end;
        if (showSelection) {
            float rowTop = selected * ROW_HEIGHT;
            if (!selRowInit) selRowY.snap(rowTop);
            else selRowY.setTarget(rowTop);
            selRowY.step(dt);
        }
        selRowInit = showSelection;

        int contentRight = hasSb ? x + w - SCROLLBAR_GUTTER : x + w;

        SurveyUiKit.enableScissor(graphics, x, y, x + w, y + clipH);
        try {
            graphics.fill(x, y, x + w, y + fullH, SurveyUiKit.withAlpha(SurveyUiKit.MATTE, ease));

            if (showSelection) {
                float sy = y + 1 + selRowY.displayValue() - drawScroll;
                int baseY = (int) Math.floor(sy);
                float frac = sy - baseY;
                SurveyUiKit.withTranslate(graphics, 0f, frac, () ->
                        graphics.fill(x + 1, baseY, contentRight - 1, baseY + ROW_HEIGHT - 2,
                                SurveyUiKit.withAlpha(SurveyUiKit.COBALT, ease)));
            }

            var font = Minecraft.getInstance().font;
            int maxLabelW = Math.max(24, contentRight - x - 12);
            for (int index = first; index < end; index++) {
                int rowY = y + index * ROW_HEIGHT - drawScroll;
                boolean isSel = index == selected;
                Suggestion suggestion = drawList.get(index);
                int color = isSel ? SurveyUiKit.WHITE : SurveyUiKit.INK;
                String label = SurveyUiKit.ellipsize(font, suggestion.label(), maxLabelW);
                SurveyUiKit.drawTextAlpha(graphics, font, label,
                        x + 6, rowY + 3, SurveyUiKit.withAlpha(color, ease));
            }

            graphics.renderOutline(x, y, w, fullH, SurveyUiKit.withAlpha(SurveyUiKit.INK, ease));
            if (hasSb) {
                boolean sbHot = visible && isOverScrollbar(mouseX, mouseY);
                sbHoverAnim = SurveyUiKit.approach(sbHoverAnim, (sbHot || sbDragging) ? 1f : 0f, 16f, dt);
                SurveyUiKit.drawScrollbarSmooth(graphics, x + w - 5, y + 2, fullH - 4, 4f,
                        sbHoverAnim, visible ? scroll : drawScroll, maxScr, 0f, vis / (float) drawList.size(), ease);
            }
        } finally {
            graphics.disableScissor();
        }
    }

    private int maxScroll() {
        return Math.max(0, suggestions.size() * ROW_HEIGHT - panelHeight(suggestions.size()));
    }

    private void clampScroll() {
        int max = maxScroll();
        targetScroll = Math.max(0, Math.min(max, targetScroll));
        scroll = Math.max(0, Math.min(max, scroll));
    }

    private SurveyUiKit.ScrollbarMetrics thumb() {
        int rows = visibleRows(suggestions.size());
        return SurveyUiKit.scrollbarMetrics(panelY() + 2, rows * ROW_HEIGHT - 4, scroll, maxScroll(),
                0f, rows / (float) suggestions.size());
    }

    public boolean mouseClickedSuggestions(double mouseX, double mouseY) {
        if (isOverScrollbar(mouseX, mouseY)) {
            var m = thumb();
            if (m.travel() <= 0f) return true;
            sbDragging = true;
            targetScroll = scroll;
            if (mouseY >= m.thumbY() && mouseY < m.thumbY() + m.thumbH()) {
                sbGrabOffset = mouseY - m.thumbY();
            } else {
                sbGrabOffset = m.thumbH() * 0.5;
                mouseDraggedSuggestions(mouseY);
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
        float travel = thumb().travel();
        if (travel > 0f) {
            float ratio = (float) ((mouseY - panelY() - 2 - sbGrabOffset) / travel);
            scroll = targetScroll = SurveyUiKit.clamp01(ratio) * maxScroll();
        }
        return true;
    }

    public void mouseReleasedSuggestions() {
        if (sbDragging) scroll = targetScroll = Math.round(scroll);
        sbDragging = false;
    }

    public boolean mouseScrolledSuggestions(double mouseX, double mouseY, double delta) {
        if (!isSuggestionsVisible()) return false;
        if (sbDragging) return true;
        boolean overPanel = mouseOverSuggestions(mouseX, mouseY);
        boolean overBox = mouseX >= getX() - 14 && mouseX < getX() + getWidth() + 4
                && mouseY >= getY() - 6 && mouseY < getY() + getHeight() + 6;
        if (!overPanel && !overBox) return false;
        if (maxScroll() == 0) return overPanel;
        targetScroll = Math.round(targetScroll - (float) delta * 2 * ROW_HEIGHT);
        clampScroll();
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
        sbDragging = false;
        int top = selected * ROW_HEIGHT;
        int bottom = top + ROW_HEIGHT;
        int height = panelHeight(suggestions.size());
        float next = Math.max(bottom - height, Math.min(top, Math.round(scroll)));
        if (scroll != next) selRowInit = false;
        scroll = targetScroll = next;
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
                        int offset = selected * ROW_HEIGHT - Math.round(scroll);
                        if (offset <= -ROW_HEIGHT || offset >= panelHeight(suggestions.size())) return true;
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

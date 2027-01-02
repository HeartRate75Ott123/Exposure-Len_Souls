package com.plumejade.lensouls.client.photogallery;

import com.plumejade.lensouls.client.ui.SurveyUiKit;
import com.plumejade.lensouls.client.ui.SurveyUiKit.Spring;
import com.plumejade.lensouls.client.ui.SurveyUiSounds;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.function.Consumer;

/**
 * 搜索框 + 补全弹窗（顶边锚定裁剪展开/收起 + 选中高亮条连续滑移 + 微音效）。
 */
public class PhotoGallerySearchWidget extends EditBox {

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

    private List<Suggestion> suggestions = List.of();
    private List<Suggestion> lastRenderedSuggestions = List.of();
    private int lastRenderedScroll = 0;
    private int selected = -1;
    private int lastSelectedRow = -1;
    private int scroll;
    private boolean applyingSuggestion;
    private int cornerRadius = 3;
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

    // 动效状态
    private float openAnim = 0f;
    private final Spring selRowY = Spring.snappy(0f);
    private boolean selRowInit = false;
    private long lastFrameMs = 0L;

    public PhotoGallerySearchWidget(int x, int y, int width, int height) {
        super(Minecraft.getInstance().font, x, y, width, height, Component.empty());
        setBordered(false);
        setMaxLength(48);
    }

    public void setCornerRadius(int radius) {
        this.cornerRadius = Math.max(2, radius);
    }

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

    public boolean isSuggestionsVisible() {
        return isFocused() && !suggestions.isEmpty();
    }

    public int[] suggestionPanelRect() {
        return new int[]{panelX(), panelY(), panelWidth(), panelHeight(suggestions.size())};
    }

    public boolean mouseOverSuggestions(double mouseX, double mouseY) {
        if (!isFocused() || suggestions.isEmpty()) return false;
        return mouseX >= panelX() && mouseX < panelX() + panelWidth()
                && mouseY >= panelY() && mouseY < panelY() + panelHeight(suggestions.size());
    }

    public void renderSuggestions(GuiGraphics graphics, int mouseX, int mouseY) {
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
        float ease = SurveyUiKit.easeOutCubic(openAnim);
        int clipH = Math.max(1, Math.round(fullH * ease));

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

        // 右侧 4px 平面滚动轨道与可拖拽扶手（Thumb）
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

        graphics.disableScissor();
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

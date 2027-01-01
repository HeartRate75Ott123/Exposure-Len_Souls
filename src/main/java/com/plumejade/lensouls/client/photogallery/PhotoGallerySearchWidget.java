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
    private static final int MAX_ROWS = 6;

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

    public void setOnAccept(Consumer<Suggestion> consumer) {
        this.onAccept = consumer == null ? suggestion -> {} : consumer;
    }

    public void setSuggestions(List<Suggestion> list) {
        this.suggestions = list == null ? List.of() : list;
        if (!this.suggestions.isEmpty()) {
            this.lastRenderedSuggestions = this.suggestions;
            this.selected = 0;
            this.scroll = 0;
            this.lastRenderedScroll = 0;
            this.selRowInit = false;
        } else {
            this.selected = -1;
        }
    }

    public boolean hasSuggestions() {
        return !this.suggestions.isEmpty();
    }

    private int panelX() {
        return panelAnchorX == Integer.MIN_VALUE ? getX() : panelAnchorX;
    }

    private int panelWidth() {
        return panelAnchorX == Integer.MIN_VALUE ? getWidth() : panelAnchorW;
    }

    private int panelY() {
        return panelAnchorY == Integer.MIN_VALUE ? getY() + getHeight() + 2 : panelAnchorY;
    }

    private int panelHeight(int count) {
        return Math.min(count, MAX_ROWS) * ROW_HEIGHT;
    }

    private int indexAt(double mouseX, double mouseY) {
        if (!isFocused() || suggestions.isEmpty()) return -1;
        int x = panelX();
        int y = panelY();
        if (mouseX < x || mouseX >= x + panelWidth()) return -1;
        if (mouseY < y || mouseY >= y + panelHeight(suggestions.size())) return -1;
        int row = (int) ((mouseY - y) / ROW_HEIGHT);
        int index = scroll + row;
        return index >= 0 && index < suggestions.size() ? index : -1;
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
            int hovered = indexAt(mouseX, mouseY);
            if (hovered >= 0 && hovered != selected) {
                selected = hovered;
                SurveyUiSounds.playHover();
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
        int fullH = panelHeight(drawList.size());
        float ease = SurveyUiKit.easeOutCubic(openAnim);
        int clipH = Math.max(1, Math.round(fullH * ease));

        int activeRow = -1;
        if (selected >= drawScroll && selected < drawScroll + MAX_ROWS && selected < drawList.size()) {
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

        graphics.enableScissor(x, y, x + w, y + clipH);
        graphics.fill(x, y, x + w, y + fullH, SurveyUiKit.withAlpha(SurveyUiKit.MATTE, ease));
        graphics.renderOutline(x, y, w, fullH, SurveyUiKit.withAlpha(SurveyUiKit.INK, ease));

        if (activeRow >= 0) {
            float sy = selRowY.displayValue();
            int baseY = (int) Math.floor(sy);
            float frac = sy - baseY;
            SurveyUiKit.withTranslate(graphics, 0f, frac, () ->
                    graphics.fill(x + 1, baseY, x + w - 1, baseY + ROW_HEIGHT - 2,
                            SurveyUiKit.withAlpha(SurveyUiKit.COBALT, ease)));
        }

        var font = Minecraft.getInstance().font;
        for (int row = 0; row < MAX_ROWS; row++) {
            int index = drawScroll + row;
            if (index >= drawList.size()) break;
            int rowY = y + row * ROW_HEIGHT;
            boolean isSel = index == selected;
            Suggestion suggestion = drawList.get(index);
            int color = isSel ? SurveyUiKit.WHITE : SurveyUiKit.INK;
            SurveyUiKit.drawTextAlpha(graphics, font, suggestion.label(),
                    x + 6, rowY + 3, SurveyUiKit.withAlpha(color, ease));
        }
        graphics.disableScissor();
    }

    public boolean mouseClickedSuggestions(double mouseX, double mouseY) {
        int index = indexAt(mouseX, mouseY);
        if (index < 0) return false;
        selected = index;
        accept(suggestions.get(index));
        return true;
    }

    public boolean mouseScrolledSuggestions(double mouseX, double mouseY, double delta) {
        if (!isFocused() || suggestions.size() <= MAX_ROWS) return false;
        if (mouseX < panelX() || mouseX >= panelX() + panelWidth()) return false;
        if (mouseY < panelY() || mouseY >= panelY() + panelHeight(suggestions.size())) return false;
        int maxScroll = Math.max(0, suggestions.size() - MAX_ROWS);
        scroll = (int) Math.max(0, Math.min(maxScroll, scroll - Math.signum(delta)));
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
        if (selected < scroll) scroll = selected;
        int maxScroll = Math.max(0, suggestions.size() - MAX_ROWS);
        if (selected >= scroll + MAX_ROWS) scroll = Math.min(maxScroll, selected - MAX_ROWS + 1);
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
                    selected = Math.min(suggestions.size() - 1, selected + MAX_ROWS);
                    SurveyUiSounds.playHover();
                    keepSelectionVisible();
                    return true;
                }
                case GLFW.GLFW_KEY_PAGE_UP -> {
                    selected = Math.max(0, selected - MAX_ROWS);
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

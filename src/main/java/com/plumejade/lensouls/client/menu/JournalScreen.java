package com.plumejade.lensouls.client.menu;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.options.AccessibilityOptionsScreen;
import net.minecraft.client.gui.screens.options.LanguageSelectScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.fml.loading.FMLPaths;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

final class JournalScreen extends Screen {
    private static final Path FILE = FMLPaths.CONFIGDIR.get().resolve("photo_wanderer/info.txt");
    private record Line(FormattedCharSequence text, boolean heading) {}
    private final List<Line> lines = new ArrayList<>();
    private final Screen parent;
    private Journal journal = Journal.parse(Journal.DEFAULT);
    private String lastText;
    private boolean error;
    private int x, w, top, bottom, max;
    private long frame;
    private float scroll, target;

    JournalScreen(Screen parent) {
        super(Component.literal("手记 · 摄影奇境"));
        this.parent = parent;
    }

    @Override protected void init() {
        w = Math.min(width - 28, Math.max(284, (int) (width * .54)));
        x = width - ((width - w) / 5) - w;
        top = 56;
        bottom = height - 72;
        int third = w / 3, quarter = w / 4;
        String[] labels = {"BBSMC ↗", "XYEBBS ↗", "爱发电 ↗"};
        for (int k = 0; k < 3; k++) {
            int index = k;
            link(x + k * third, bottom + 10, third - 4, labels[k],
                    () -> ConfirmLinkScreen.confirmLinkNow(this, journal.sites().get(index), false));
        }
        link(x, bottom + 36, quarter - 4, "语言",
                () -> minecraft.setScreen(new LanguageSelectScreen(this, minecraft.options, minecraft.getLanguageManager())));
        link(x + quarter, bottom + 36, quarter - 4, "辅助功能",
                () -> minecraft.setScreen(new AccessibilityOptionsScreen(this, minecraft.options)));
        link(x + quarter * 2, bottom + 36, quarter - 4, "鸣谢",
                () -> minecraft.setScreen(new CreditsAndAttributionScreen(this)));
        link(x + quarter * 3, bottom + 36, quarter - 4, "返回", this::onClose);
        refresh();
        wrap();
    }

    private void link(int left, int y, int width, String label, Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(label), b -> action.run()).bounds(left, y, width, 20).build());
    }

    private void wrap() {
        lines.clear();
        for (String row : journal.body().lines().toList()) {
            boolean heading = row.startsWith("# ");
            if (row.isBlank()) lines.add(new Line(FormattedCharSequence.EMPTY, false));
            else for (var part : font.split(Component.literal(heading ? row.substring(2) : row), w - 16))
                lines.add(new Line(part, heading));
        }
        max = Math.max(0, lines.size() * 14 - (bottom - top));
        target = Mth.clamp(target, 0, max);
        scroll = Mth.clamp(scroll, 0, max);
    }

    private void refresh() {
        try {
            String raw = Journal.read(FILE);
            if (!raw.equals(lastText)) {
                journal = Journal.parse(raw);
                lastText = raw;
                wrap();
            }
            error = false;
        } catch (IOException | IllegalArgumentException | SecurityException ex) {
            error = true;
        }
    }

    private int ticks;
    @Override public void tick() { if (++ticks % 10 == 0) refresh(); }
    @Override public void onClose() { minecraft.setScreen(parent); }

    @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        target = Mth.clamp(target - (float) dy * 35, 0, max);
        return true;
    }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        switch (key) {
            case GLFW.GLFW_KEY_PAGE_UP -> target = Math.max(0, target - (bottom - top));
            case GLFW.GLFW_KEY_PAGE_DOWN -> target = Math.min(max, target + (bottom - top));
            case GLFW.GLFW_KEY_HOME -> target = 0;
            case GLFW.GLFW_KEY_END -> target = max;
            default -> { return super.keyPressed(key, scan, mods); }
        }
        return true;
    }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float tick) {
        MenuArt.updateMouse(mx, my, width, height);
        MenuArt.water(g, width, height);
        // Translucent ink page with slender left vertical hairline instead of heavy opaque block
        g.fill(x - 16, 0, width, height, 0xa8091627);
        MenuArt.verticalHairline(g, x - 16, 20, height - 20, MenuArt.ICE, 0.45f);
        MenuArt.leftText(g, Component.literal("摄影奇境   /   " + journal.version()), x + 2, 22, 1.3f, w - 8, MenuArt.IVORY);
        MenuArt.horizontalHairline(g, x, x + w, 44, MenuArt.ICE, 0.42f, true);
        MenuArt.horizontalHairline(g, x, x + w, bottom + 3, MenuArt.ICE, 0.25f, true);

        long now = Util.getMillis();
        scroll += (target - scroll) * (MenuArt.motion() == 0 ? 1 : 1 - (float) Math.exp((frame - now) / 100.0));
        frame = now;

        g.enableScissor(x, top, x + w, bottom);
        for (int k = (int) (scroll / 14); k < lines.size(); k++) {
            float y = top + 14 * k - scroll;
            if (y >= bottom) break;
            Line line = lines.get(k);
            g.drawString(font, line.text(), x + 2, Math.round(y), line.heading() ? MenuArt.ICE : MenuArt.MIST_TEXT, false);
        }
        if (max > 0) {
            int size = bottom - top;
            int thumb = Math.max(10, size * size / (size + max));
            int y = top + (int) (scroll * (size - thumb) / max);
            g.fill(x + w - 2, y, x + w - 1, y + thumb, MenuArt.withAlpha(MenuArt.ICE, 0.78f));
        }
        g.disableScissor();
        if (error) g.drawString(font, "info.txt 读取失败，保留上次内容", x, height - 14, 0xffffccae, false);
    }
}

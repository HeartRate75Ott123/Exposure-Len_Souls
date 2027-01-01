package com.plumejade.lensouls.client.menu;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.ModListScreen;

// UI overhaul temporarily silenced; keep class for later reference.
public final class WandererTitle extends Screen {
    private float dx, dy, unit, step;
    private long frame, openedAt;
    private Camera camera;
    private int left, span;

    private WandererTitle() { super(Component.translatable("narrator.screen.title")); }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void open(ScreenEvent.Opening event) {
        if (event.getNewScreen() instanceof TitleScreen s && s.getClass() == TitleScreen.class
                && !Minecraft.getInstance().isDemo()) {
            event.setNewScreen(new WandererTitle());
        }
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean shouldCloseOnEsc() { return false; }

    @Override protected void init() {
        if (openedAt == 0L) openedAt = Util.getMillis();
        unit = Math.min(width / 480f, height / 270f);
        left = Math.round(width * .068f);
        span = Math.max(118, Math.round(unit * 147));
        int row = (int) (height * .607f), h = Math.max(20, Math.round(23 * unit));
        int half = span / 2;
        addRenderableWidget(new Entry(left, row, half, h, "单人模式", -1,
                b -> minecraft.setScreen(new SelectWorldScreen(this))));
        var multi = addRenderableWidget(new Entry(left + half, row, half, h, "多人模式", -1,
                b -> minecraft.setScreen(minecraft.options.skipMultiplayerWarning
                        ? new JoinMultiplayerScreen(this) : new SafetyScreen(this))));
        multi.active = minecraft.allowsMultiplayer();
        if (!multi.active) {
            var ban = minecraft.multiplayerBan();
            String reason = minecraft.isNameBanned() ? ".banned.name"
                    : ban == null ? "" : ban.expires() != null ? ".banned.temporary" : ".banned.permanent";
            multi.setTooltip(Tooltip.create(Component.translatable("title.multiplayer.disabled" + reason)));
        }
        int shelf = row + h + Math.round(unit * 10), cell = span / 4;
        addRenderableWidget(new Entry(left, shelf, cell, h, "模组", 0,
                b -> minecraft.setScreen(new ModListScreen(this))));
        addRenderableWidget(new Entry(left + cell, shelf, cell, h, "选项", 1,
                b -> minecraft.setScreen(new net.minecraft.client.gui.screens.options.OptionsScreen(this, minecraft.options))));
        addRenderableWidget(new Entry(left + cell * 2, shelf, cell, h, "Info · 版本与日志", 2,
                b -> minecraft.setScreen(new JournalScreen(this))));
        addRenderableWidget(new Entry(left + cell * 3, shelf, cell, h, "退出游戏", 3,
                b -> minecraft.stop()));
        camera = addRenderableWidget(new Camera());
    }

    @Override public void render(GuiGraphics g, int mx, int my, float tick) {
        long now = Util.getMillis();
        float dt = frame == 0L ? 16f : Math.min(80f, Math.max(0f, now - frame));
        frame = now;
        float motion = MenuArt.motion();
        step = motion == 0 ? 1 : 1 - (float) Math.exp(-dt / 120.0);
        dx += ((2f * mx / Math.max(1, width) - 1) * motion - dx) * step;
        dy += ((2f * my / Math.max(1, height) - 1) * motion - dy) * step;
        MenuArt.updateMouse(mx, my, width, height);
        camera.position(now, motion);
        super.render(g, mx, my, tick);
        if (motion > 0f && openedAt > 0L) {
            float fade = 1f - Mth.clamp((now - openedAt) / 320f, 0f, 1f);
            if (fade > 0.01f) g.fill(0, 0, width, height, MenuArt.withAlpha(0xf5f4ed, fade * fade * 0.65f));
        }
    }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float tick) {
        MenuArt.wind(g, width, height, -dx * width * .009f, -dy * height * .009f);
        float logo = span * 1.025f;
        MenuArt.image(g, MenuArt.TITLE, left, height * .223f, logo, logo * .3125f, MenuArt.INK, 0);
        int x = left + span / 2, y = (int) (height * .607f) + Math.max(20, Math.round(23 * unit)) / 2;
        g.fill(x, y - 5, x + 1, y + 5, 0x88395672);
    }

    private final class Entry extends Button {
        private final int icon;
        private float hover;

        Entry(int x, int y, int w, int h, String label, int icon, OnPress action) {
            super(x, y, w, h, Component.literal(label), action, DEFAULT_NARRATION);
            this.icon = icon;
            if (icon >= 0) setTooltip(Tooltip.create(getMessage()));
        }

        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float tick) {
            hover += ((active && isHoveredOrFocused() ? 1 : 0) - hover) * step;
            float x = getX() + getWidth() / 2f, y = getY() + getHeight() / 2f;
            int c = !active ? 0xff738599 : hover > .35f ? 0xff126893 : MenuArt.INK;
            if (icon < 0) {
                MenuArt.text(g, getMessage(), x, y, Math.max(1, unit * 1.315f), getWidth() - 8, c);
            } else {
                float size = Math.max(13, unit * 15) * (1 + .115f * hover);
                MenuArt.image(g, MenuArt.ICONS, x - size / 2, y - size / 2, size, size, c, icon);
            }
            if (hover > .03f) {
                int d = (int) (getWidth() * .38 * hover), b = getY() + getHeight() - 1;
                g.fill((int) x - d, b, (int) x + d, b + 1, ((int) (238 * hover) << 24) | 0x148fad);
            }
        }
    }

    private final class Camera extends Button {
        private float focus, yaw, pitch, dragX, dragY;
        private long click = -1000;

        Camera() {
            super(0, 0, 1, 1, Component.literal("相机 · 点击快门，拖动旋转"), b -> {}, DEFAULT_NARRATION);
            setTooltip(Tooltip.create(getMessage()));
            setTooltipDelay(java.time.Duration.ofMillis(850));
        }

        @Override public void onPress() {
            click = Util.getMillis();
            Minecraft.getInstance().getSoundManager().play(
                    SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.65f, 0.25f));
        }

        @Override protected void onDrag(double x, double y, double sx, double sy) {
            dragX = Mth.clamp(dragX + (float) sx / getWidth(), -.85f, .85f);
            dragY = Mth.clamp(dragY + (float) sy / getWidth(), -.6f, .6f);
        }

        void position(long now, float motion) {
            float u = unit, bob = motion * (float) Math.sin(now / 1450.0);
            int size = Math.max(38, Math.round(52 * u));
            int x = Math.max(left + span + size / 2 + 4, (int) (WandererTitle.this.width * .435f + dx * 6 * u));
            int y = (int) (WandererTitle.this.height * .43f + dy * 4 * u + bob * 2 * u);
            setRectangle(size, size * 4 / 5, x - size / 2, y - size * 2 / 5);
        }

        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float tick) {
            float x = getX() + getWidth() / 2f, y = getY() + getHeight() / 2f;
            float kick = Mth.clamp((frame - click) / 380f, 0, 1);
            float shutter = (float) Math.pow(Math.sin(Math.PI * kick), 4);
            focus += ((isHoveredOrFocused() ? 1 : 0) - focus) * step;
            float motion = MenuArt.motion();
            yaw += (Mth.clamp((mx - x) / getWidth(), -1, 1) * .34f * motion - .14f + dragX - yaw) * step;
            pitch += (Mth.clamp((my - y) / getWidth(), -1, 1) * .23f * motion + .13f + dragY - pitch) * step;
            if (!WandererTitle.this.isDragging()) { dragX *= 1 - step; dragY *= 1 - step; }
            float scale = getWidth() / 120f * (1 + focus * .075f);
            g.flush();
            g.pose().pushPose();
            g.pose().translate(x, y + shutter * 2 * motion, 0);
            g.pose().mulPose(Axis.ZP.rotationDegrees(-9 + dx * 4 + shutter * 3 * motion));
            g.pose().scale(scale, scale, 1);
            var matrix = g.pose().last().pose();
            RenderSystem.disableCull();
            try {
                RenderSystem.setShader(GameRenderer::getPositionColorShader);
                var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
                new CameraModel((a, b, c) -> buffer.addVertex(matrix, a, b, 0).setColor(c), yaw, pitch).draw(focus, shutter);
                BufferUploader.drawWithShader(buffer.buildOrThrow());
            } finally {
                RenderSystem.enableCull();
                g.pose().popPose();
            }
        }
    }
}

package com.plumejade.lensouls.client.menu;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Unified visual primitives for Photo Wanderer's UI:
 * - Real-time GLSL 150 water-reflection & luminous watercolor shader canvas (with clean fallback)
 * - Frameless Skyrim/GRIS minimalist typographic controls (zero sci-fi boxes or HUD brackets)
 * - Skyrim-inspired split-column Archive layout metrics
 * - Clean dimension-localized loading screen without raw color tints
 */
public final class MenuArt {
    public static final int INK = 0xff142e48;
    public static final int BLUE = 0xff294da0;
    public static final int MINERAL = 0xff408cb1;
    public static final int ICE = 0xffcdefff;
    public static final int IVORY = 0xfff4f3ec;
    public static final int MIST_TEXT = 0xffd7e5ef;
    public static final int MUTED_TEXT = 0xff6e8499;

    static final ResourceLocation WIND = image("wind");
    static final ResourceLocation WATER = image("reflection");
    static final ResourceLocation TITLE = image("title");
    static final ResourceLocation ICONS = image("icons");

    private static float smoothedMouseX, smoothedMouseY;
    private static long lastMouseFrame;

    private static ResourceLocation image(String name) {
        return ResourceLocation.fromNamespaceAndPath("lensouls", "textures/gui/wanderer/" + name + ".png");
    }

    public static float motion() {
        var options = Minecraft.getInstance().options;
        return Math.min(options.panoramaSpeed().get().floatValue(), options.screenEffectScale().get().floatValue());
    }

    /** Tracks normalized mouse coordinates (-1..1) with gentle exponential smoothing for shader parallax. */
    public static void updateMouse(int mx, int my, int w, int h) {
        long now = Util.getMillis();
        long dt = lastMouseFrame == 0L ? 16L : Math.min(80L, Math.max(0L, now - lastMouseFrame));
        lastMouseFrame = now;
        float tx = w > 0 ? Mth.clamp(2f * mx / w - 1f, -1f, 1f) : 0f;
        float ty = h > 0 ? Mth.clamp(2f * my / h - 1f, -1f, 1f) : 0f;
        float m = motion();
        float step = m <= 0f ? 1f : 1f - (float) Math.exp(-dt / 140.0);
        smoothedMouseX += (tx * m - smoothedMouseX) * step;
        smoothedMouseY += (ty * m - smoothedMouseY) * step;
    }

    public static int withAlpha(int rgb, float alpha) {
        int a = Mth.clamp(Math.round(alpha * 255f), 0, 255);
        return (a << 24) | (rgb & 0x00ffffff);
    }

    static void image(GuiGraphics g, ResourceLocation texture, float x, float y, float w, float h, int rgb, int index) {
        image(g, texture, x, y, w, h, rgb, 1f, index);
    }

    static void image(GuiGraphics g, ResourceLocation texture, float x, float y, float w, float h, int rgb, float alpha, int index) {
        if (alpha <= 0.004f) return;
        int count = texture == ICONS ? 4 : 1;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(w / 256f, h / 256f, 1f);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.setColor((rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f, Mth.clamp(alpha, 0f, 1f));
        g.blit(texture, 0, 0, 256, 256, index * 256f, 0f, 256, 256, 256 * count, 256);
        g.setColor(1, 1, 1, 1);
        g.pose().popPose();
    }

    /** Renders a texture through the live GLSL 150 water/watercolor shader; falls back to normal blit if unloaded. */
    static void shaderCanvas(GuiGraphics g, ResourceLocation texture, float x, float y, float w, float h, float mode, float alpha) {
        if (alpha <= 0.004f) return;
        ShaderInstance shader = WandererShaders.water();
        if (shader == null) {
            image(g, texture, x, y, w, h, 0xffffff, alpha, 0);
            return;
        }
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShader(() -> shader);

        float sec = (Util.getMillis() % 3_600_000L) / 1000.0f;
        var uTime = shader.getUniform("WandererTime");
        if (uTime != null) uTime.set(sec);
        var uMouse = shader.getUniform("WandererMouse");
        if (uMouse != null) uMouse.set(smoothedMouseX, smoothedMouseY);
        var uMotion = shader.getUniform("WandererMotion");
        if (uMotion != null) uMotion.set(motion());
        var uMode = shader.getUniform("WandererMode");
        if (uMode != null) uMode.set(mode);
        var uAlpha = shader.getUniform("WandererAlpha");
        if (uAlpha != null) uAlpha.set(Mth.clamp(alpha, 0f, 1f));

        Matrix4f mat = g.pose().last().pose();
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        buf.addVertex(mat, x, y + h, 0).setUv(0f, 1f);
        buf.addVertex(mat, x + w, y + h, 0).setUv(1f, 1f);
        buf.addVertex(mat, x + w, y, 0).setUv(1f, 0f);
        buf.addVertex(mat, x, y, 0).setUv(0f, 0f);
        BufferUploader.drawWithShader(buf.buildOrThrow());
    }

    static void wind(GuiGraphics g, int w, int h, float dx, float dy) {
        g.fill(0, 0, w, h, 0xffffffff);
        // Anchor the eye near the top. On narrow windows crop the white margin first.
        float width = Math.min(w * 1.14f, Math.max(w * 1.028f, h * 1.777f));
        float height = width * 941 / 1672;
        image(g, WIND, w - width + dx + w * .014f, dy - h * .012f, width, height, 0xffffff, 1f, 0);
    }

    static void water(GuiGraphics g, int w, int h) {
        water(g, w, h, 1f);
    }

    static void water(GuiGraphics g, int w, int h, float alpha) {
        float width = Math.max(w, h * 1672f / 941f) * 1.032f;
        float height = width * 941f / 1672f;
        shaderCanvas(g, WATER, (w - width) * 0.5f, (h - height) * 0.5f, width, height, 0.0f, alpha);
    }

    static void text(GuiGraphics g, Component label, float x, float y, float scale, float max, int color) {
        Font font = Minecraft.getInstance().font;
        int width = font.width(label);
        scale = Math.min(scale, max / Math.max(1, width));
        g.pose().pushPose();
        g.pose().translate(x - width * scale / 2f, y - (font.lineHeight - 1) * scale / 2f, 0);
        g.pose().scale(scale, scale, 1f);
        g.drawString(font, label, 0, 0, color, false);
        g.pose().popPose();
    }

    public static void leftText(GuiGraphics g, Component label, float x, float y, float scale, float max, int color) {
        Font font = Minecraft.getInstance().font;
        int width = font.width(label);
        scale = Math.min(scale, max / Math.max(1, width));
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1f);
        g.drawString(font, label, 0, 0, color, false);
        g.pose().popPose();
    }

    /** Soft horizontal gradient wash without hard rectangular borders. */
    public static void softMistRow(GuiGraphics g, int x, int y, int w, int h, int rgb, float maxAlpha, boolean leftToRight) {
        if (maxAlpha <= 0.004f || w <= 2) return;
        int bands = 10;
        for (int i = 0; i < bands; i++) {
            float t0 = (float) i / bands;
            float t1 = (float) (i + 1) / bands;
            float mid = (t0 + t1) * 0.5f;
            float falloff = leftToRight ? (1f - mid) * (1f - mid) : (float) Math.sin(Math.PI * mid);
            int bx0 = x + Math.round(w * t0);
            int bx1 = x + Math.round(w * t1);
            if (bx1 > bx0) {
                g.fill(bx0, y, bx1, y + h, withAlpha(rgb, maxAlpha * falloff));
            }
        }
    }

    /** Hairline vertical gradient divider that fades softly at top and bottom. */
    public static void verticalHairline(GuiGraphics g, int x, int y0, int y1, int rgb, float peakAlpha) {
        int segs = 14;
        int span = y1 - y0;
        if (span <= 4) return;
        for (int i = 0; i < segs; i++) {
            float mid = (i + 0.5f) / segs;
            float a = peakAlpha * (float) Math.sin(Math.PI * mid);
            int sy0 = y0 + Math.round(span * i / (float) segs);
            int sy1 = y0 + Math.round(span * (i + 1) / (float) segs);
            g.fill(x, sy0, x + 1, sy1, withAlpha(rgb, a));
        }
    }

    /** Hairline horizontal rule that fades softly toward its right end (or both ends). */
    public static void horizontalHairline(GuiGraphics g, int x0, int x1, int y, int rgb, float peakAlpha, boolean fadeRightOnly) {
        int segs = 12;
        int span = x1 - x0;
        if (span <= 4) return;
        for (int i = 0; i < segs; i++) {
            float mid = (i + 0.5f) / segs;
            float a = fadeRightOnly ? peakAlpha * (1f - mid * 0.88f) : peakAlpha * (float) Math.sin(Math.PI * mid);
            int sx0 = x0 + Math.round(span * i / (float) segs);
            int sx1 = x0 + Math.round(span * (i + 1) / (float) segs);
            g.fill(sx0, y, sx1, y + 1, withAlpha(rgb, a));
        }
    }

    /** Tiny 3x3 diamond accent used as Skyrim/GRIS pointer mark. */
    public static void diamond(GuiGraphics g, int cx, int cy, int argb) {
        g.fill(cx, cy - 1, cx + 1, cy + 2, argb);
        g.fill(cx - 1, cy, cx + 2, cy + 1, argb);
    }

    // ---- Shared Skyrim Archive Split Geometry ----
    public static int archiveMarginX(int screenW) {
        return Math.max(16, Math.round(screenW * 0.048f));
    }

    public static int archiveSplitX(int screenW) {
        int desired = Math.round(screenW * 0.625f);
        return Mth.clamp(desired, Math.min(screenW - 120, 220), screenW - 136);
    }

    public static boolean archive(Screen s) {
        return s instanceof SelectWorldScreen || s instanceof JoinMultiplayerScreen;
    }

    public static boolean themed(Screen s) {
        return archive(s) || s instanceof ConnectScreen || s instanceof ProgressScreen
                || s instanceof GenericMessageScreen || s instanceof DisconnectedScreen;
    }

    public static boolean usesThemedButton(Screen s) {
        return themed(s) || s instanceof JournalScreen || s instanceof PauseScreen;
    }

    public static boolean isPauseMenu(Screen s) {
        return s instanceof PauseScreen;
    }

    public static void pauseBackdrop(GuiGraphics g, Screen s) {
        g.fillGradient(0, 0, s.width, s.height, 0x7e0a1626, 0xb20c1c30);
        horizontalHairline(g, s.width / 2 - 74, s.width / 2 + 74, 34, ICE, 0.42f, false);
    }

    public static void backdrop(GuiGraphics g, Screen s) {
        water(g, s.width, s.height);
        if (archive(s)) {
            // Left reading wash darker for list clarity; right keeps water reflection breathing clearly.
            int split = archiveSplitX(s.width);
            g.fill(0, 0, split, s.height, 0x86091627);
            g.fill(split, 0, s.width, s.height, 0x620a182a);
            verticalHairline(g, split, 22, s.height - 22, ICE, 0.42f);
            diamond(g, split, 52, withAlpha(ICE, 0.65f));
        } else {
            g.fill(0, 0, s.width, s.height, 0xa8081729);
        }
    }

    public static void listBackground(GuiGraphics g, int x0, int y0, int x1, int y1) {
        g.fill(x0, y0, x1, y1, 0x26071221);
    }

    public static void listSeparators(GuiGraphics g, int x0, int y0, int x1, int y1) {
        horizontalHairline(g, x0, x1, y0 - 1, ICE, 0.36f, true);
        horizontalHairline(g, x0, x1, y1, ICE, 0.28f, true);
    }

    public static void listSelection(GuiGraphics g, int x0, int y0, int x1, int y1, boolean focused) {
        softMistRow(g, x0, y0 - 1, x1 - x0, y1 - y0 + 2, 0x4ca6ce, focused ? 0.24f : 0.14f, true);
        g.fill(x0, y0, x0 + 2, y1, withAlpha(ICE, focused ? 0.92f : 0.55f));
        diamond(g, x0 - 4, (y0 + y1) / 2, withAlpha(ICE, focused ? 0.85f : 0.42f));
        horizontalHairline(g, x0 + 2, x1, y1, ICE, focused ? 0.38f : 0.18f, true);
    }

    /**
     * Frameless Skyrim / GRIS minimalist typographic button.
     * On Archive screens (Skyrim right column), renders left-aligned with sliding silver needle.
     * On centered screens (Info / Pause / Connect), renders centered with soft mist wash & hairline.
     */
    public static void button(GuiGraphics g, AbstractButton b, float hover, float alpha, boolean skyrimLeftAlign) {
        int x = b.getX(), y = b.getY(), w = b.getWidth(), h = b.getHeight();
        float a = Mth.clamp(alpha, 0f, 1f);
        Font font = Minecraft.getInstance().font;
        boolean active = b.active;
        float hEff = active ? hover : 0f;

        if (skyrimLeftAlign) {
            // Soft fading mist wash behind hovered menu option (zero hard rectangle!)
            if (hEff > 0.01f) {
                softMistRow(g, x, y + 1, w, h - 2, 0x56aed4, 0.18f * hEff * a, true);
                int needleH = Math.max(8, Math.round((h - 8) * (0.45f + 0.55f * hEff)));
                int ny = y + (h - needleH) / 2;
                g.fill(x, ny, x + 2, ny + needleH, withAlpha(ICE, 0.92f * hEff * a));
                horizontalHairline(g, x + 2, x + Math.round(w * (0.4f + 0.55f * hEff)), y + h - 1, ICE, 0.42f * hEff * a, true);
            } else if (active) {
                // Whisper-quiet idle marker dot
                g.fill(x, y + h / 2, x + 1, y + h / 2 + 1, withAlpha(ICE, 0.30f * a));
            }
            int shift = Math.round(6f * hEff);
            int rgb = !active ? MUTED_TEXT : blendRgb(MIST_TEXT, IVORY, hEff);
            float scale = h >= 23 ? 1.12f : 1.0f;
            float textY = y + (h - (font.lineHeight - 1) * scale) / 2f;
            leftText(g, b.getMessage(), x + 8 + shift, textY, scale, Math.max(20, w - 16), withAlpha(rgb, (active ? 1f : 0.65f) * a));
        } else {
            // Centered frameless button (Info / Pause / Disconnect)
            if (hEff > 0.01f) {
                softMistRow(g, x, y + 1, w, h - 2, 0x56aed4, 0.17f * hEff * a, false);
                int halfLine = Math.round(w * 0.42f * hEff);
                horizontalHairline(g, x + w / 2 - halfLine, x + w / 2 + halfLine, y + h - 1, ICE, 0.72f * hEff * a, false);
                diamond(g, x + w / 2, y + h - 1, withAlpha(IVORY, 0.85f * hEff * a));
            } else if (active) {
                horizontalHairline(g, x + w / 4, x + w * 3 / 4, y + h - 1, ICE, 0.18f * a, false);
            }
            int rgb = !active ? MUTED_TEXT : blendRgb(MIST_TEXT, IVORY, hEff);
            text(g, b.getMessage(), x + w / 2f, y + h / 2f, 1.0f, Math.max(20, w - 8), withAlpha(rgb, (active ? 1f : 0.65f) * a));
        }
    }

    static int blendRgb(int c1, int c2, float t) {
        t = Mth.clamp(t, 0f, 1f);
        int r = Math.round(((c1 >> 16) & 255) * (1f - t) + ((c2 >> 16) & 255) * t);
        int gr = Math.round(((c1 >> 8) & 255) * (1f - t) + ((c2 >> 8) & 255) * t);
        int b = Math.round((c1 & 255) * (1f - t) + (c2 & 255) * t);
        return (r << 16) | (gr << 8) | b;
    }

    /** World generation & dimension transfer screen — NO raw color tints, always live water shader + localized dimension name. */
    public static void loading(GuiGraphics g, int w, int h, int progress) {
        water(g, w, h);
        // Subtle right-side depth scrim so typography reads effortlessly over live water
        g.fill(0, 0, w, h, 0x260a1728);
        float unit = Math.max(.82f, Math.min(w / 480f, h / 270f));
        int x = Math.round(w * .747f), y = h / 2, half = Math.round(72 * unit);
        drawAperture(g, x, y - 20f * unit, unit, 1f);

        Component label = progress >= 0
                ? Component.literal("加载中  ·  " + Mth.clamp(progress, 0, 100) + "%")
                : DimensionNames.loadingLabel();
        text(g, label, x, y + 9 * unit, unit * 1.12f, 2 * half + 24, 0xfff3fcff);

        if (progress >= 0) {
            drawExposureScale(g, x, y + Math.round(unit * 26), half, Mth.clamp(progress, 0, 100) / 100f, 1f);
        } else {
            horizontalHairline(g, x - half / 2, x + half / 2, y + Math.round(unit * 23), ICE, 0.42f, false);
        }
    }

    /** Game startup & resource reload overlay: deep ink base that develops into the live water mirror as resources load. */
    public static void splash(GuiGraphics g, int w, int h, float progress, float alpha) {
        if (alpha <= 0.004f) return;
        float a = Mth.clamp(alpha, 0f, 1f);
        g.fillGradient(0, 0, w, h, withAlpha(0x0a1525, a), withAlpha(0x12243b, a));
        float develop = Mth.clamp((progress - 0.16f) / 0.44f, 0f, 1f);
        if (develop > 0.01f) {
            water(g, w, h, develop * a);
            g.fill(0, 0, w, h, withAlpha(0x0d1b2e, 0.28f * a));
        }
        float unit = Math.max(.82f, Math.min(w / 480f, h / 270f));
        int x = Math.round(w * .747f), y = h / 2, half = Math.round(68 * unit);
        drawAperture(g, x, y - 22f * unit, unit, a);
        int pct = Mth.clamp(Math.round(progress * 100f), 0, 100);
        text(g, Component.literal("摄影奇境  ·  " + pct + "%"), x, y + 6 * unit, unit * 1.12f, 2 * half, withAlpha(0xf3fcff, a));
        drawExposureScale(g, x, y + Math.round(unit * 24), half, Mth.clamp(progress, 0f, 1f), a);
    }

    private static void drawAperture(GuiGraphics g, float x, float y, float unit, float alpha) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(unit, unit, 1);
        float t = motion() == 0 ? 0 : (Util.getMillis() % 9000) * .04f;
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(t));
        for (int k = 0; k < 6; k++) {
            g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(60));
            float bladeAlpha = ((105 + k * 25) / 255f) * alpha;
            g.fill(-9, -11, 6, -10, withAlpha(0xcbefff, bladeAlpha));
        }
        g.pose().popPose();
    }

    private static void drawExposureScale(GuiGraphics g, int x, int baseline, int half, float ratio, float alpha) {
        g.fill(x - half, baseline, x + half, baseline + 1, withAlpha(0x82b5c7, 0.40f * alpha));
        int end = x - half + Math.round(2 * half * ratio);
        g.fill(x - half, baseline, end, baseline + 1, withAlpha(ICE, alpha));
        for (int k = 0; k <= 20; k++) {
            int tick = x - half + half * k / 10;
            g.fill(tick, baseline + 3, tick + 1, baseline + (k % 5 == 0 ? 7 : 5),
                    tick <= end ? withAlpha(ICE, alpha) : withAlpha(0x678799, 0.45f * alpha));
        }
    }
}

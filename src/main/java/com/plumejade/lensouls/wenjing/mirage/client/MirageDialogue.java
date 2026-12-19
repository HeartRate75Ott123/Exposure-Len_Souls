package com.plumejade.lensouls.wenjing.mirage.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.plumejade.lensouls.wenjing.client.shader.WenJingShaders;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.network.chat.Component;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;
import java.util.ArrayList;
import static java.lang.Math.*;
import static com.plumejade.lensouls.wenjing.mirage.Mirage.*;
import static com.plumejade.lensouls.wenjing.mirage.client.MirageClient.*;
import static com.plumejade.lensouls.wenjing.mirage.client.MirageStory.PAGES;

/**
 * AAA Arknights: Endfield Tactical FUI × Arc Resonance Silver-Ice Dialogue & Cinema Overlay:
 * - True GPU 45-degree asymmetric chamfered polygons (left-solid frosted dark-graphite -> right-open fade).
 * - Crisp 3px glowing ice-cyan (#4CEBFF) left status bar with additive edge bloom halo.
 * - Open-style speaker header, monospace telemetry tags, live animated 24-bar bottom micro-spectrum, and pulsing "// ◆".
 * - Fixed geometry across ALL pages (zero box jumping); fades out completely on CHOICE leaving only the
 *   chamfered parallelogram tactical choice bar with smooth cyan hover sweep + tactical slide.
 * - Continuous damped cinema letterbox bars with subtle FUI sequence telemetry & glowing climax typography.
 */
final class MirageDialogue extends Screen {
    private static final int ICE_CYAN = 0x4cebff;
    private static final int SILVER_LINE = 0xd2edf7;
    private static final int GRAPHITE_L = 0x091019;
    private static final int GRAPHITE_M = 0x0b1420;
    private static final int GRAPHITE_R = 0x08101a;

    private int page, prevPage = -1;
    private boolean waiting, closed, held, complete;
    private double start, second, opened, pageChangedAt;
    private double choiceHoverSmooth = 0.0, retryHoverSmooth = 0.0, lastScreenSession = 0.0;

    private static int fading = -1;
    private static double fadeStart;
    private static double battleFlashStart = -10.0;
    private static double barFraction = 0.0;
    private static double lastBarSession = 0.0;
    private static double speakerMixSmooth = 0.0;

    MirageDialogue(int page) {
        super(Component.translatable("entity.lensouls.wen_jing_guide"));
        opened = session;
        lastScreenSession = session;
        turn(page);
    }

    static void triggerBattleTransitionFlash() {
        battleFlashStart = session;
    }

    void turn(int next) {
        prevPage = page;
        page = next;
        waiting = complete = false;
        start = session;
        pageChangedAt = session;
        second = start + duration(PAGES[page][0]) + 1.3;
        fading = -1;
    }

    private static double duration(String line) { return (line.length() - 1) * 0.046 + 0.13; }

    private static final int PARALLEL_PAGE = 4;
    private static double parallelSecondStart() { return duration(PAGES[PARALLEL_PAGE][0]) + 1.05; }

    private double end() {
        if (page == REPLY) return second + duration(PAGES[page][1]);
        if (page == PARALLEL_PAGE) {
            double t = start + parallelSecondStart();
            for (int i = 1; i < PAGES[PARALLEL_PAGE].length; i++) t += duration(PAGES[PARALLEL_PAGE][i]);
            return t;
        }
        double t = start;
        for (String line : PAGES[page]) t += duration(line);
        return t;
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int x, int y, float partial) {}
    @Override public void onClose() { finish(); }

    static void clear() {
        if (mc().screen instanceof MirageDialogue dialog) dialog.finish();
        fading = -1;
        battleFlashStart = -10.0;
        barFraction = 0.0;
        lastBarSession = 0.0;
        speakerMixSmooth = 0.0;
    }

    @Override
    public void removed() {
        if (!closed && stage() == TALK) {
            closed = true;
            input(CLOSE);
        }
    }

    void finish() {
        if (closed) return;
        if (stage() == TALK) input(CLOSE);
        if (stage() == INTRO || stage() == TALK) {
            fading = page;
            fadeStart = session;
        }
        closed = true;
        mc().setScreen(null);
    }

    private void advancePage() {
        if (waiting || closed || page == CHOICE) return;
        if (page == REPLY) {
            if (session < second - 1.3) { second = session + 1.3; return; }
            if (session < second) return;
        }
        if (!complete && session < end()) { complete = true; return; }
        waiting = true;
        input(NEXT);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_ENTER) {
            if (!held) advancePage();
            held = true;
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean keyReleased(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_ENTER) held = false;
        return super.keyReleased(key, scan, modifiers);
    }

    private boolean retry() { return state != null && state.viewed() && page == 0; }

    private static int boxW(int screenW) { return Math.min(410, screenW - 36); }
    private static int boxBottom(int screenH) { return screenH - 16; }
    private static int boxTop(int screenH) { return boxBottom(screenH) - 92; }

    private boolean hit(double x, double y, int cx, int cy, int halfW, int halfH) {
        return abs(x - cx) <= halfW && abs(y - cy) <= halfH;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button != 0 || closed || waiting) return false;
        if (page == CHOICE) {
            if (hit(x, y, width / 2, height - 56, 92, 16)) {
                waiting = true;
                input(NEXT);
            }
        } else if (retry()) {
            int right = (width + boxW(width)) / 2;
            int ry = boxTop(height) - 16;
            if (hit(x, y, right - 48, ry, 48, 10)) {
                waiting = true;
                input(RETRY);
                return true;
            }
            advancePage();
        } else {
            advancePage();
        }
        return true;
    }

    static int ink(int rgb, double a) {
        return (int) round(Math.clamp(a, 0, 1) * 255) << 24 | (rgb & 0xffffff);
    }

    /** Horizontal left-to-right gradient quad via GPU PositionColor shader. */
    private static void fillHGradient(GuiGraphics g, float x1, float y1, float x2, float y2, int colL, int colR) {
        Matrix4f mat = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        bb.addVertex(mat, x1, y2, 0).setColor(colL);
        bb.addVertex(mat, x2, y2, 0).setColor(colR);
        bb.addVertex(mat, x2, y1, 0).setColor(colR);
        bb.addVertex(mat, x1, y1, 0).setColor(colL);
        BufferUploader.drawWithShader(bb.buildOrThrow());
    }

    /** True GPU 45-degree asymmetric chamfered Endfield panel (top-right cut `tr`, bottom-left cut `bl`). */
    private static void fillChamferPanel(GuiGraphics g, float x1, float y1, float x2, float y2, float tr, float bl,
                                         int colL, int colM, int colR) {
        Matrix4f mat = g.pose().last().pose();
        float xm = x1 + (x2 - x1) * 0.68f;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        // Left-to-mid section (bottom-left chamfered)
        // Tri 1: (x1, y1) -> (x1, y2-bl) -> (x1+bl, y2)
        tri(bb, mat, x1, y1, colL, x1, y2 - bl, colL, x1 + bl, y2, colL);
        // Tri 2: (x1, y1) -> (x1+bl, y2) -> (xm, y2)
        tri(bb, mat, x1, y1, colL, x1 + bl, y2, colL, xm, y2, colM);
        // Tri 3: (x1, y1) -> (xm, y2) -> (xm, y1)
        tri(bb, mat, x1, y1, colL, xm, y2, colM, xm, y1, colM);
        // Mid-to-right section (top-right chamfered, fading open to the right!)
        // Tri 4: (xm, y1) -> (xm, y2) -> (x2-tr, y1)
        tri(bb, mat, xm, y1, colM, xm, y2, colM, x2 - tr, y1, colR);
        // Tri 5: (x2-tr, y1) -> (xm, y2) -> (x2, y1+tr)
        tri(bb, mat, x2 - tr, y1, colR, xm, y2, colM, x2, y1 + tr, colR);
        // Tri 6: (x2, y1+tr) -> (xm, y2) -> (x2, y2)
        tri(bb, mat, x2, y1 + tr, colR, xm, y2, colM, x2, y2, colR);
        BufferUploader.drawWithShader(bb.buildOrThrow());
    }

    /** True GPU slanted parallelogram tactical bar for Endfield choice/action buttons. */
    private static void fillSlantedBar(GuiGraphics g, float x1, float y1, float x2, float y2, float slant, int colL, int colR) {
        Matrix4f mat = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        bb.addVertex(mat, x1, y2, 0).setColor(colL);
        bb.addVertex(mat, x2 - slant, y2, 0).setColor(colR);
        bb.addVertex(mat, x2, y1, 0).setColor(colR);
        bb.addVertex(mat, x1 + slant, y1, 0).setColor(colL);
        BufferUploader.drawWithShader(bb.buildOrThrow());
    }

    /** Smooth 24-segment vector circle with soft outer glow halo (no chunky pixel cross!). */
    private static void drawSmoothCircle(GuiGraphics g, float cx, float cy, float radius, int rgb, double alpha) {
        if (alpha < 0.02) return;
        Matrix4f mat = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        int segs = 24;
        // Soft outer halo ring
        int haloCenter = ink(rgb, alpha * 0.38);
        int haloEdge = ink(rgb, 0.0);
        float haloR = radius * 1.95f;
        for (int i = 0; i < segs; i++) {
            double a0 = -2.0 * PI * i / segs, a1 = -2.0 * PI * (i + 1) / segs;
            tri(bb, mat, cx, cy, haloCenter,
                    cx + (float) cos(a0) * haloR, cy + (float) sin(a0) * haloR, haloEdge,
                    cx + (float) cos(a1) * haloR, cy + (float) sin(a1) * haloR, haloEdge);
        }
        // Crisp solid vector circle core
        int coreCol = ink(rgb, alpha);
        for (int i = 0; i < segs; i++) {
            double a0 = -2.0 * PI * i / segs, a1 = -2.0 * PI * (i + 1) / segs;
            tri(bb, mat, cx, cy, coreCol,
                    cx + (float) cos(a0) * radius, cy + (float) sin(a0) * radius, coreCol,
                    cx + (float) cos(a1) * radius, cy + (float) sin(a1) * radius, coreCol);
        }
        BufferUploader.drawWithShader(bb.buildOrThrow());
    }

    private static void tri(BufferBuilder bb, Matrix4f mat,
                            float ax, float ay, int ca,
                            float bx, float by, int cb,
                            float cx, float cy, int cc) {
        bb.addVertex(mat, ax, ay, 0).setColor(ca);
        bb.addVertex(mat, bx, by, 0).setColor(cb);
        bb.addVertex(mat, cx, cy, 0).setColor(cc);
    }

    /** Draws a quad using the AAA monochrome ink-wash × watercolor × silver-ice FUI shader (`wenjing_mirage_ui`). */
    private static boolean drawInkShaderQuad(GuiGraphics g, float x1, float y1, float x2, float y2,
                                             float mode, float hover, float speakerMix, double alpha) {
        ShaderInstance sh = MirageArt.uiShader();
        if (sh == null) return false;
        Matrix4f mat = g.pose().last().pose();
        float aspect = (x2 - x1) / Math.max(1f, y2 - y1);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        WenJingShaders.setUniform(sh, "Time", (float) session);
        WenJingShaders.setUniform(sh, "Aspect", aspect);
        WenJingShaders.setUniform(sh, "Mode", mode);
        WenJingShaders.setUniform(sh, "Hover", hover);
        WenJingShaders.setUniform(sh, "SpeakerMix", speakerMix);
        RenderSystem.setShader(() -> sh);
        int col = ink(0xffffff, alpha);
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        bb.addVertex(mat, x1, y2, 0).setUv(0f, 1f).setColor(col);
        bb.addVertex(mat, x2, y2, 0).setUv(1f, 1f).setColor(col);
        bb.addVertex(mat, x2, y1, 0).setUv(1f, 0f).setColor(col);
        bb.addVertex(mat, x1, y1, 0).setUv(0f, 0f).setColor(col);
        BufferUploader.drawWithShader(bb.buildOrThrow());
        return true;
    }

    /** Sleek Endfield chamfered tactical choice button with real-time watercolor cyan ink-wave hover sweep! */
    private static void drawTacticalButton(GuiGraphics g, String text, int cx, int cy, int halfW, int halfH, double hover, double a, boolean showSub) {
        if (a < 0.02) return;
        float x1 = cx - halfW, y1 = cy - halfH, x2 = cx + halfW, y2 = cy + halfH;
        float slant = 9f;

        if (!drawInkShaderQuad(g, x1, y1, x2, y2, 1.0f, (float) hover, 0.0f, a)) {
            // Fallback GPU slanted polygon if custom shader unavailable
            fillSlantedBar(g, x1, y1, x2, y2, slant,
                    ink(0x09131f, (0.86 + 0.08 * hover) * a),
                    ink(0x0b1826, (0.76 + 0.14 * hover) * a));
            if (hover > 0.01) {
                float sweepX = x1 + slant + (x2 - x1 - slant) * (float) hover;
                fillSlantedBar(g, x1, y1, sweepX, y2, slant,
                        ink(ICE_CYAN, 0.28 * hover * a),
                        ink(ICE_CYAN, 0.10 * hover * a));
            }
            int border = ink(hover > 0.2 ? ICE_CYAN : 0x86bacf, (0.55 + 0.38 * hover) * a);
            fillHGradient(g, x1 + slant, y1, x2, y1 + 1, border, ink(SILVER_LINE, 0.35 * a));
            fillHGradient(g, x1, y2 - 1, x2 - slant, y2, ink(SILVER_LINE, 0.35 * a), border);
            fillSlantedBar(g, x1, y1, x1 + 3.5f + slant, y2, slant,
                    ink(ICE_CYAN, 0.95 * a), ink(ICE_CYAN, 0.95 * a));
        }

        // Text with subtle +4px tactical slide on hover
        float slideX = (float) (hover * 4.0);
        int textCol = hover > 0.35 ? 0xf6fdff : 0xdfeff5;
        g.pose().pushPose();
        g.pose().translate(cx + slideX, cy - 4, 0);
        g.drawCenteredString(mc().font, text, 0, 0, ink(textCol, a));
        g.pose().popPose();

        if (showSub) {
            g.pose().pushPose();
            g.pose().translate(cx, y2 + 6, 0);
            g.pose().scale(0.72f, 0.72f, 1f);
            g.drawCenteredString(mc().font, "[ SELECT RESPONSE ]", 0, 0, ink(0x8ec8dc, 0.52 * a));
            g.pose().popPose();
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        double dt = Math.clamp(session - lastScreenSession, 0.0, 0.1);
        lastScreenSession = session;
        double targetSpeakerMix = (page == REPLY) ? 1.0 : 0.0;
        if (page == REPLY && prevPage == CHOICE) {
            speakerMixSmooth = 1.0;
        } else {
            speakerMixSmooth += (targetSpeakerMix - speakerMixSmooth) * (1.0 - Math.exp(-5.5 * dt));
        }
        double openAlpha = smooth(0, 0.28, session - opened);

        if (page == CHOICE) {
            // Smoothly fade out the previous dialogue box completely over 0.20s -> ONLY the choice bar remains!
            double prevFade = 1.0 - smooth(0, 0.20, session - pageChangedAt);
            if (prevFade > 0.02 && prevPage >= 0 && prevPage != CHOICE) {
                drawPage(g, prevPage, openAlpha * prevFade, 999, 0, false);
            }
            int cy = height - 56;
            boolean hovered = hit(mx, my, width / 2, cy, 92, 16);
            choiceHoverSmooth += ((hovered ? 1.0 : 0.0) - choiceHoverSmooth) * (1.0 - Math.exp(-14.0 * dt));
            double choiceAlpha = openAlpha * smooth(0.10, 0.34, session - pageChangedAt);
            drawTacticalButton(g, PAGES[CHOICE][0], width / 2, cy, 92, 15, choiceHoverSmooth, choiceAlpha, true);
        } else {
            choiceHoverSmooth = 0.0;
            double boxAlpha = openAlpha * (page == REPLY ? smooth(0, 0.26, session - pageChangedAt) : 1.0);
            boolean done = complete || session >= end();
            drawPage(g, page, boxAlpha, complete ? 999 : session - start, second - start, done);
            if (retry()) {
                int right = (width + boxW(width)) / 2;
                int ry = boxTop(height) - 16;
                boolean hovered = hit(mx, my, right - 48, ry, 48, 10);
                retryHoverSmooth += ((hovered ? 1.0 : 0.0) - retryHoverSmooth) * (1.0 - Math.exp(-14.0 * dt));
                drawTacticalButton(g, Component.translatable("mirage.lensouls.retry").getString(),
                        right - 48, ry, 48, 10, retryHoverSmooth, boxAlpha, false);
            }
        }
    }

    private record Line(String text, int offset, int index) {}

    private static ArrayList<Line> wrap(String[] lines, int limit) {
        Font f = mc().font;
        var rows = new ArrayList<Line>();
        for (int k = 0; k < lines.length; k++) {
            String line = lines[k];
            int start = 0, n = 0;
            for (int i = 0; i < line.length(); i++) {
                int glyph = f.width(line.substring(i, i + 1));
                if (i > start && n + glyph > limit) {
                    rows.add(new Line(line.substring(start, i), start, k));
                    start = i;
                    n = 0;
                }
                n += glyph;
            }
            rows.add(new Line(line.substring(start), start, k));
        }
        return rows;
    }

    /** Fixed-geometry AAA Endfield FUI × Silver-Ice dialogue panel (constant top/bottom/width across ALL pages). */
    private static void drawPage(GuiGraphics g, int page, double opacity, double local, double secondStart, boolean done) {
        if (opacity < 0.02 || page == CHOICE) return;
        Font f = mc().font;
        int w = g.guiWidth(), h = g.guiHeight();
        int bw = boxW(w);
        int left = (w - bw) / 2, right = left + bw;
        int bottom = boxBottom(h);
        int top = boxTop(h);

        // Soft cinematic bottom vignette
        g.fillGradient(0, top - 38, w, h, 0, ink(0x02060d, 0.74 * opacity));

        // 1. AAA Real-Time GLSL Watercolor-Ink × Silver-Ice × 45-deg Chamfered FUI Panel!
        boolean isYou = (page == REPLY);
        if (!drawInkShaderQuad(g, left, top, right, bottom, 0.0f, 0.0f, (float) speakerMixSmooth, opacity)) {
            fillChamferPanel(g, left, top, right, bottom, 14f, 10f,
                    ink(GRAPHITE_L, 0.92 * opacity),
                    ink(GRAPHITE_M, 0.80 * opacity),
                    ink(GRAPHITE_R, 0.48 * opacity));
            fillHGradient(g, left + 3, top + 1, left + 28, bottom - 10,
                    ink(ICE_CYAN, 0.14 * opacity), ink(ICE_CYAN, 0.0));
            g.fill(left, top, left + 3, bottom - 10, ink(ICE_CYAN, 0.96 * opacity));
            fillHGradient(g, left + 3, top, right - 14, top + 1,
                    ink(SILVER_LINE, 0.82 * opacity), ink(SILVER_LINE, 0.12 * opacity));
            fillHGradient(g, left + 10, bottom - 1, right, bottom,
                    ink(SILVER_LINE, 0.26 * opacity), ink(SILVER_LINE, 0.04 * opacity));
        }

        // 5. Open-style Endfield Speaker Header: diamond marker + crisp speaker name + frosted code tag
        String speaker = Component.translatable(isYou ? "mirage.lensouls.you" : "entity.lensouls.wen_jing_guide").getString();
        String code = isYou ? "UNKNOWN // ???" : "WENJING // ECHO";
        int sx = left + 14, sy = top + 9;
        // Smooth anti-aliased vector circle indicator with subtle cyan halo
        drawSmoothCircle(g, sx + 3.5f, sy + 4.0f, 2.35f, ICE_CYAN, 0.96 * opacity);
        g.drawString(f, speaker, sx + 10, sy, ink(0xf4fbff, opacity), true);

        int tagX = sx + 14 + f.width(speaker);
        int tagW = (int) (f.width(code) * 0.72f) + 10;
        g.fill(tagX, sy, tagX + tagW, sy + 9, ink(ICE_CYAN, 0.11 * opacity));
        g.fill(tagX, sy, tagX + 2, sy + 9, ink(ICE_CYAN, 0.72 * opacity));
        g.pose().pushPose();
        g.pose().translate(tagX + 5, sy + 1.5f, 0);
        g.pose().scale(0.72f, 0.72f, 1f);
        g.drawString(f, code, 0, 0, ink(0x9ceeff, 0.88 * opacity), false);
        g.pose().popPose();

        // 6. Upper-right FUI telemetry index ("ARCHIVE // MIRAGE  [01/08]")
        int displayNum = page < CHOICE ? page + 1 : page;
        String meta = String.format("ARCHIVE // MIRAGE  [0%d/08]", displayNum);
        g.pose().pushPose();
        float metaScale = 0.70f;
        int metaW = (int) (f.width(meta) * metaScale);
        g.pose().translate(right - 18 - metaW, sy + 1.5f, 0);
        g.pose().scale(metaScale, metaScale, 1f);
        g.drawString(f, meta, 0, 0, ink(0x9fc6d8, 0.48 * opacity), false);
        g.pose().popPose();

        // 7. Dialogue lines (Page 4 auto-splits: Line 0 plays -> pauses 0.85s -> fades out -> Lines 1..3 play cleanly!)
        int lineStep = f.lineHeight + 3;
        int rowY = top + 22;
        if (page == PARALLEL_PAGE) {
            double holdAt = duration(PAGES[PARALLEL_PAGE][0]) + 0.82;
            double switchAt = parallelSecondStart();
            if (local < switchAt) {
                double leadAlpha = opacity * (1.0 - smooth(holdAt, switchAt, local));
                var leadRows = wrap(new String[]{PAGES[PARALLEL_PAGE][0]}, bw - 34);
                for (Line row : leadRows) {
                    drawLine(g, row, left + 16, rowY + 4f, leadAlpha, local, 0.046, 0.13, 0, 0xedf6fa);
                    rowY += lineStep;
                }
            } else {
                String[] tail = {PAGES[PARALLEL_PAGE][1], PAGES[PARALLEL_PAGE][2], PAGES[PARALLEL_PAGE][3]};
                var tailRows = wrap(tail, bw - 34);
                double tailLocal = local - switchAt;
                for (Line row : tailRows) {
                    double t = tailLocal;
                    for (int i = 0; i < row.index; i++) t -= duration(tail[i]);
                    drawLine(g, row, left + 16, rowY, opacity, t, 0.046, 0.13, 0, 0xedf6fa);
                    rowY += lineStep;
                }
            }
        } else {
            var rows = wrap(PAGES[page], bw - 34);
            for (Line row : rows) {
                double t = local;
                for (int i = 0; i < row.index; i++) t -= duration(PAGES[page][i]);
                if (page == REPLY) t = row.index == 1 ? local - secondStart : local >= secondStart - 1.3 ? 999 : local;
                float dy = page == REPLY && row.index == 1 ? (float) (3.5 * (1.0 - smooth(0, 0.48, t))) : 0f;
                drawLine(g, row, left + 16, rowY + dy, opacity, t, 0.046, 0.13, 0, 0xedf6fa);
                rowY += lineStep;
            }
        }

        // 8. Live animated bottom micro-spectrum equalizer bars (compact & strictly clear of line 4!)
        int barBaseY = bottom - 3;
        for (int i = 0; i < 22; i++) {
            int bh = 1 + (int) round(abs(sin(session * 3.1 + i * 0.48)) * 2.5);
            int bx = left + 16 + i * 4;
            g.fill(bx, barBaseY - bh, bx + 2, barBaseY, ink(ICE_CYAN, (0.28 + 0.25 * (bh / 3.5)) * opacity));
        }

        // 9. Pulsing Endfield "// ◆" continue indicator on bottom-right
        if (done) {
            double pulse = 0.45 + 0.55 * (0.5 + 0.5 * sin(session * 4.4));
            float shift = (float) (sin(session * 4.4) * 1.5);
            g.pose().pushPose();
            g.pose().translate(right - 26 + shift, bottom - 13, 0);
            g.drawString(f, "// ◆", 0, 0, ink(ICE_CYAN, opacity * pulse), false);
            g.pose().popPose();
        }
    }

    static int measure(String line, int spacing) {
        int n = 0;
        for (int i = 0; i < line.length(); i++) n += mc().font.width(line.substring(i, i + 1)) + spacing;
        return Math.max(0, n - spacing);
    }

    private static void drawLine(GuiGraphics g, Line row, float x, float y, double opacity, double t, double delay, double fade, int spacing, int rgb) {
        Font f = mc().font;
        for (int i = 0; i < row.text.length(); i++) {
            String ch = row.text.substring(i, i + 1);
            double u = smooth(0, fade, t - (i + row.offset) * delay);
            double a = opacity * u;
            // Minecraft Font.adjustColor() wraps alphaByte <= 3 straight to opaque 0xFF!
            if (a >= 0.024) {
                float lift = (float) ((1.0 - u) * 2.0);
                g.pose().pushPose();
                g.pose().translate(x, y + lift, 0);
                g.drawString(f, ch, 0, 0, ink(rgb, a), true);
                g.pose().popPose();
            }
            x += f.width(ch) + spacing;
        }
    }

    static void overlay(GuiGraphics g) {
        int w = g.guiWidth(), h = g.guiHeight();
        if (fading >= 0 && session >= fadeStart && session - fadeStart < 0.32) {
            double fa = 1 - smooth(0, 0.32, session - fadeStart);
            if (fading == CHOICE) drawTacticalButton(g, PAGES[CHOICE][0], w / 2, h - 56, 92, 15, 0, fa, false);
            else drawPage(g, fading, fa, 999, 0, false);
        } else {
            fading = -1;
        }
        if (stage() == LEAVE) {
            double prog = smooth(0.0, 0.92, time);
            if (!drawInkShaderQuad(g, 0, 0, w, h, 2.0f, (float) prog, 0.0f, 1.0f)) {
                g.fill(0, 0, w, h, ink(0x05080f, prog));
            }
        }

        // Crisp cold ice-cyan energy transition bloom when snapping from INTRO cutscene into FIGHT!
        double flashAge = session - battleFlashStart;
        if (flashAge >= 0.0 && flashAge < 0.65) {
            double peak = flashAge < 0.14 ? smooth(0.0, 0.14, flashAge) : (1.0 - smooth(0.14, 0.65, flashAge));
            g.fill(0, 0, w, h, ink(0xd6f7ff, 0.32 * peak));
            int band = (int) (h * 0.25);
            g.fillGradient(0, 0, w, band, ink(ICE_CYAN, 0.28 * peak), 0);
            g.fillGradient(0, h - band, w, h, 0, ink(ICE_CYAN, 0.28 * peak));
        }

        // Smooth continuous cinema letterbox bars across ALL stages (graceful ~0.75s slide-in, ~0.60s slide-out!)
        double dt = Math.clamp(session - lastBarSession, 0.0, 0.1);
        lastBarSession = session;
        double targetBar = (stage() == INTRO && time < INTRO_SECONDS - 0.60) ? 0.115
                : (stage() == POEM && time < OPEN_SECONDS - 0.70) ? 0.075 : 0.0;
        double speed = targetBar > barFraction ? 3.8 : 5.2;
        barFraction += (targetBar - barFraction) * (1.0 - Math.exp(-speed * dt));
        if (Math.abs(barFraction - targetBar) < 0.0005) barFraction = targetBar;

        float barHf = (float) (h * barFraction);
        int barH = (int) round(barHf);
        if (barHf > 0.25f) {
            double barAlpha = Math.clamp(barFraction / 0.04, 0.0, 1.0);
            // Sub-pixel floating-point letterbox bars (true 144Hz silky slide, ZERO integer-pixel stepping!)
            fillFloatRect(g, 0f, 0f, w, barHf, 0xFF020408);
            fillFloatRect(g, 0f, h - barHf, w, h, 0xFF020408);
            // Calm constant hairline edges on top & bottom letterbox bars (top bar NEVER flashes!)
            fillFloatRect(g, 0f, barHf, w, barHf + 1.0f, ink(ICE_CYAN, 0.30 * barAlpha));
            fillFloatRect(g, 0f, h - barHf - 1.0f, w, h - barHf, ink(ICE_CYAN, 0.30 * barAlpha));

            // Subtle Endfield FUI sequence telemetry inside top letterbox bar during INTRO
            if (stage() == INTRO && barHf >= 14.0f) {
                Font f = mc().font;
                String seq = time < 4.55 ? "SEQ.01 // MATERIALIZE"
                        : time < 8.12 ? "SEQ.02 // BLINK_INTERCEPT"
                        : time < 12.55 ? "SEQ.03 // ARCANE_VOLLEY"
                        : time < 15.05 ? "SEQ.04 // TEMPORAL_STASIS"
                        : "SEQ.05 // CAUSAL_CONVERGENCE";
                String stamp = String.format("%05.2f / %.2f", min(time, INTRO_SECONDS), INTRO_SECONDS);
                float telY = barHf - 11.0f;
                g.pose().pushPose();
                g.pose().translate(14f, telY, 0);
                g.pose().scale(0.72f, 0.72f, 1f);
                g.drawString(f, seq, 0, 0, ink(0x9ed4e6, 0.38 * barAlpha), false);
                g.pose().popPose();

                g.pose().pushPose();
                float sw = f.width(stamp) * 0.72f;
                g.pose().translate(w - 14f - sw, telY, 0);
                g.pose().scale(0.72f, 0.72f, 1f);
                g.drawString(f, stamp, 0, 0, ink(0x9ed4e6, 0.38 * barAlpha), false);
                g.pose().popPose();
            }
        }

        if (stage() != INTRO && stage() != POEM) return;

        // Crisp cinematic subtitles with Scene-1 staggered jelly motion, Z-ordered halo,
        // and high-visibility line-change transition sweep so fast cuts stay 100% readable!
        Font f = mc().font;
        for (var cue : stage() == INTRO ? MirageStory.INTRO : MirageStory.EPILOGUE) {
            if (time < cue.start() || time >= cue.end()) continue;
            double local = time - cue.start();
            double remain = cue.end() - time;
            boolean isIntro = (stage() == INTRO);
            double fadeOutDur = ((isIntro && cue.end() > 22.5) || (!isIntro && cue.end() > 29.8)) ? 0.28 : 0.18;
            double a = smooth(0.0, 0.24, local) * smooth(0.0, fadeOutDur, remain);
            boolean accent = (isIntro && abs(cue.start() - 13.25) < 0.15);
            int space = accent ? 6 : 1;
            float scale = accent ? 1.78f : (isIntro ? 1.14f : 1.10f);
            var rows = wrap(new String[]{cue.text()}, (int) ((w - 56) / scale));
            int totalH = rows.size() * (f.lineHeight + 3);
            // Smooth floating-point center locked to target letterbox center (NEVER steps on integer barH/2!)
            float stableBarH = (float) (h * (isIntro ? 0.115 : 0.075));
            float centerY = h - stableBarH * 0.5f;

            // Compute widest visual row for perfectly centered transition beam & backing band
            int maxRowW = 0;
            for (Line row : rows) maxRowW = Math.max(maxRowW, measure(row.text, space));
            float halfBandW = (maxRowW * scale) * 0.5f + 34f;
            float exitDriftY = (float) (-3.5 * (1.0 - smooth(0.0, 0.18, remain)));

            // 1. Gentle center-only cue-switch illumination (0.10s soft fade-in -> 0.46s smooth fade-out, ZERO abrupt pop!)
            double changePulse = smooth(0.0, 0.10, local) * (1.0 - smooth(0.10, 0.56, local));
            float bandTop = centerY - totalH * scale * 0.5f - 6f + exitDriftY;
            float bandBot = centerY + totalH * scale * 0.5f + 6f + exitDriftY;
            float bandCenterX = w * 0.5f;
            if (a > 0.02) {
                // Soft 4-way bilinear center glow behind the subtitle (0.00 alpha on all 4 edges)
                if (changePulse > 0.015) {
                    float flashW = halfBandW * (float) (0.72 + 0.36 * smooth(0.0, 0.42, local));
                    float flashH = (bandBot - bandTop) * 0.68f + 3f;
                    double fp = (accent ? 0.22 : 0.14) * changePulse;
                    fillSoftGlowRect(g, bandCenterX, (bandTop + bandBot) * 0.5f, flashW, flashH, ICE_CYAN, fp);

                    // Center-only localized highlight along the TOP edge of the bottom black bar (mirrors lower line!)
                    if (barH > 0) {
                        float topEdgeY = h - barH - 1.0f;
                        float topHalf = halfBandW * (float) (0.35 + 0.65 * smooth(0.0, 0.36, local));
                        fillHGradient(g, bandCenterX - topHalf, topEdgeY, bandCenterX, topEdgeY + 1.2f, 0, ink(0xd8faff, 0.72 * changePulse));
                        fillHGradient(g, bandCenterX, topEdgeY, bandCenterX + topHalf, topEdgeY + 1.2f, ink(0xd8faff, 0.72 * changePulse), 0);
                        // Gentle localized upward feather right above center of the bottom bar's top edge
                        fillSoftGlowRect(g, bandCenterX, topEdgeY - 1.5f, topHalf * 0.85f, 4.5f, ICE_CYAN, 0.18 * changePulse);
                    }
                }

                // Expanding center-outward subtle hairline beneath the subtitle
                double sweepU = 1.0 - Math.pow(1.0 - Math.clamp(local / 0.38, 0.0, 1.0), 3.0);
                float lineHalf = halfBandW * (float) (0.16 + 0.84 * sweepU);
                float lineY = bandBot - 1.5f;
                int lineCol = changePulse > 0.12 ? ICE_CYAN : SILVER_LINE;
                double lineA = a * (0.24 + 0.44 * changePulse);
                fillHGradient(g, bandCenterX - lineHalf, lineY, bandCenterX, lineY + 1.0f, 0, ink(lineCol, lineA));
                fillHGradient(g, bandCenterX, lineY, bandCenterX + lineHalf, lineY + 1.0f, ink(lineCol, lineA), 0);
                if (changePulse > 0.05) {
                    float flareW = Math.max(8f, lineHalf * 0.24f);
                    fillHGradient(g, bandCenterX - flareW, lineY - 0.4f, bandCenterX, lineY + 1.4f, 0, ink(0xf8feff, changePulse * 0.48));
                    fillHGradient(g, bandCenterX, lineY - 0.4f, bandCenterX + flareW, lineY + 1.4f, ink(0xf8feff, changePulse * 0.48), 0);
                }
            }

            // Ultra-delicate wide-spaced English subtitle watermark above bottom bar on climax ("吾名文镜")
            // Smooth independent fade-in & fade-out with Font.adjustColor alpha >= 0.024 guard (ZERO pop-out!)
            if (accent && barH > 12) {
                double wmA = 0.54 * smooth(0.06, 0.32, local) * smooth(0.0, 0.34, remain);
                if (wmA >= 0.024) {
                    float wmDrift = (float) (-3.0 * (1.0 - smooth(0.0, 0.34, remain)));
                    g.pose().pushPose();
                    g.pose().translate(w * 0.5f, h - barH - 14 + wmDrift, 0);
                    g.pose().scale(0.72f, 0.72f, 1f);
                    g.drawCenteredString(f, "A W A K E N I N G   M I R A G E", 0, 0, ink(0xd8f2fc, wmA));
                    g.pose().popPose();
                }
            }

            // 2. Scene-1-style per-character jelly + elastic pop-in + Z-ordered glow halo strictly BEHIND core text!
            g.pose().pushPose();
            float tremorX = accent && !reduced() ? (float) (sin(time * 52.0) * 0.72 * (1 - smooth(13.25, 14.00, time))) : 0f;
            float enterSlideY = (float) ((1.0 - smooth(0.0, 0.20, local)) * 3.5);
            g.pose().translate(w * 0.5f + tremorX, centerY - totalH * scale * 0.5f + enterSlideY + exitDriftY, 0);
            g.pose().scale(scale, scale, 1f);
            int ry = 0;
            int textColor = accent ? 0xfaffff : 0xf1f8fc;
            int haloColor = accent ? ICE_CYAN : (isIntro ? 0x62dcf5 : 0xaad8ec);
            double waveAmp = isIntro ? 0.055 : 0.075;
            double charDelay = Math.min(0.030, 0.24 / Math.max(1, cue.text().length()));
            for (Line row : rows) {
                int lineW = measure(row.text, space);
                drawMirageLine(g, f, row, -lineW * 0.5f, ry, a, local, charDelay, 0.11, space, textColor, haloColor, waveAmp, accent);
                ry += f.lineHeight + 3;
            }
            g.pose().popPose();
        }
    }

    /** Sub-pixel floating-point solid quad (true 144Hz silky letterbox animation, zero integer-pixel stepping!). */
    private static void fillFloatRect(GuiGraphics g, float x1, float y1, float x2, float y2, int argb) {
        if ((argb >>> 24) == 0 || x2 <= x1 || y2 <= y1) return;
        Matrix4f mat = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        tri(bb, mat, x1, y1, argb, x1, y2, argb, x2, y2, argb);
        tri(bb, mat, x1, y1, argb, x2, y2, argb, x2, y1, argb);
        BufferUploader.drawWithShader(bb.buildOrThrow());
    }

    /** 4-quad diamond/bilinear glow rectangle: peaks at center, fades to exact 0.0 on ALL 4 edges (zero hard edges!). */
    private static void fillSoftGlowRect(GuiGraphics g, float cx, float cy, float halfW, float halfH, int rgb, double alpha) {
        if (alpha < 0.01) return;
        Matrix4f mat = g.pose().last().pose();
        int cCenter = ink(rgb, alpha);
        int cZero = ink(rgb, 0.0);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        float xL = cx - halfW, xR = cx + halfW, yT = cy - halfH, yB = cy + halfH;
        // GUI Y points down. Wind the fan like fillFloatRect so back-face culling keeps it.
        tri(bb, mat, cx, cy, cCenter, cx, yT, cZero, xL, yT, cZero);
        tri(bb, mat, cx, cy, cCenter, xR, yT, cZero, cx, yT, cZero);
        tri(bb, mat, cx, cy, cCenter, xR, cy, cZero, xR, yT, cZero);
        tri(bb, mat, cx, cy, cCenter, xR, yB, cZero, xR, cy, cZero);
        tri(bb, mat, cx, cy, cCenter, cx, yB, cZero, xR, yB, cZero);
        tri(bb, mat, cx, cy, cCenter, xL, yB, cZero, cx, yB, cZero);
        tri(bb, mat, cx, cy, cCenter, xL, cy, cZero, xL, yB, cZero);
        tri(bb, mat, cx, cy, cCenter, xL, yT, cZero, xL, cy, cZero);
        BufferUploader.drawWithShader(bb.buildOrThrow());
    }

    /** Scene-1-matching per-character staggered jelly bounce + elastic pop-in + strict Z-ordered soft halo. */
    private static void drawMirageLine(GuiGraphics g, Font f, Line row, float startX, float baseY,
                                       double opacity, double local, double delay, double fade,
                                       int spacing, int coreRgb, int haloRgb, double waveAmp, boolean accent) {
        if (opacity < 0.024) return;
        var pose = g.pose();
        float cursorX = startX;
        for (int i = 0; i < row.text.length(); i++) {
            String ch = row.text.substring(i, i + 1);
            int cw = f.width(ch);
            int idx = i + row.offset;
            double t = local - idx * delay;
            double u = smooth(0.0, fade, t);
            double a = opacity * u;
            if (a >= 0.024) {
                double strength = reduced() ? 0.0 : ((ch.equals(".") || ch.equals("…") || ch.equals("，") || ch.equals("？")) ? 0.55 : 1.0);
                double phi = 3.2 * session - idx * 0.54;
                double wave = sin(phi);
                // Elastic easeOutBack pop-in + gentle staggered jelly breathing wave!
                double pop = (1.0 - u) * 0.34 - 0.12 * window(t, 0.055, 0.24, 0.085);
                double dy = (pop + waveAmp * wave) * f.lineHeight * strength;
                float scaleY = (float) (1.0 + (accent ? 0.09 : 0.065) * sin(phi + 0.55) * strength + (1.0 - u) * 0.16 * strength);
                float scaleX = (float) (1.0 / sqrt(Math.max(0.5, scaleY)));

                pose.pushPose();
                pose.translate(cursorX + cw * 0.5f, baseY + dy, 0);
                pose.scale(scaleX, scaleY, 1.0f);

                // Strictly behind core text: soft 4-tap halo (ZERO per-char g.flush() GPU stall!)
                double haloWeight = a * a * smooth(0.16, 0.68, a);
                double haloA = haloWeight * (accent ? 0.24 : 0.16);
                if (haloA >= 0.024) {
                    pose.pushPose();
                    pose.translate(0, 0, 1.0f);
                    float rad = accent ? 0.92f : 0.72f;
                    int hc = ink(haloRgb, haloA);
                    g.drawString(f, ch, -cw * 0.5f + rad, 0f, hc, false);
                    g.drawString(f, ch, -cw * 0.5f - rad, 0f, hc, false);
                    g.drawString(f, ch, -cw * 0.5f,  rad, hc, false);
                    g.drawString(f, ch, -cw * 0.5f, -rad, hc, false);
                    pose.popPose();
                }

                // Core legible text strictly in front (z = +3.0f) with crisp dark shadow for instant readability
                pose.pushPose();
                pose.translate(0, 0, 3.0f);
                g.drawString(f, ch, -cw * 0.5f, 0, ink(coreRgb, a), true);
                pose.popPose();

                pose.popPose();
            }
            cursorX += cw + spacing;
        }
    }
}

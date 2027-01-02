package com.plumejade.lensouls.client.ui;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Matrix4f;

/**
 * 「白雾测绘」平面 UI 公共组件库（纯色平涂、零渐变、零光晕、零毛玻璃、Iris 安全）。
 * <p>
 * 遵循 {@code lensouls-survey-ui} 规范与 20 条反 AI 味清单：
 * 所有切角面板、分割线、滚动条、返回锚点、复选框与矢量图标统一从此处复用。
 */
@OnlyIn(Dist.CLIENT)
public final class SurveyUiKit {

    // ===== 平面纯色令牌（无渐变、无光晕） =====
    public static final int MIST_BG = 0xFFF2F5F9;
    public static final int MATTE = 0xFFFAFBFD;
    public static final int RECESS = 0xFFE6ECF3;
    public static final int INK = 0xFF141C2B;
    public static final int MUTED = 0xFF5D6C82;
    public static final int SOFT = 0xFF8C9BB0;
    public static final int HAIRLINE = 0xFFCFD8E6;
    public static final int COBALT = 0xFF1A4ED8;
    public static final int COBALT_HOVER = 0xFF2563EB;
    public static final int COBALT_SOFT = 0xFFE4ECFC;
    public static final int EMERALD = 0xFF159465;
    public static final int CRIMSON = 0xFFDC2638;
    public static final int CRIMSON_SOFT = 0xFFFCE8EA;
    public static final int GOLD = 0xFFC48A1C;
    public static final int WHITE = 0xFFFFFFFF;
    public static final float SCROLLBAR_MIN_THUMB_H = 24.0f;

    public record ScrollbarMetrics(float thumbY, float thumbH, float travel) {}

    private static final float INV_SQRT2 = 0.70710678f;
    private static UiViewport activeViewport = null;

    private SurveyUiKit() {}

    // ===== 自适应高清逻辑视口（脱离原版过粗 GUI Scale，1080p 默认约 768×432） =====

    public static final class UiViewport {
        public final int width;
        public final int height;
        public final float scale;
        public final float pixelScale;
        public final int guiWidth;
        public final int guiHeight;
        public final double guiScale;

        public UiViewport(int width, int height, float scale, float pixelScale,
                          int guiWidth, int guiHeight, double guiScale) {
            this.width = width;
            this.height = height;
            this.scale = scale;
            this.pixelScale = pixelScale;
            this.guiWidth = guiWidth;
            this.guiHeight = guiHeight;
            this.guiScale = guiScale;
        }

        public static UiViewport forScreen(Minecraft mc) {
            return forScreen(mc, 340f);
        }

        public static UiViewport forScreen(Minecraft mc, float targetVirtualHeight) {
            Window win = mc.getWindow();
            int fbW = Math.max(1, win.getWidth());
            int fbH = Math.max(1, win.getHeight());
            int guiW = Math.max(1, win.getGuiScaledWidth());
            int guiH = Math.max(1, win.getGuiScaledHeight());
            double guiScale = Math.max(1.0, win.getGuiScale());

            float targetPixelScale = (float) Math.max(1.0, Math.min(guiScale, fbH / Math.max(180f, targetVirtualHeight)));
            if (fbW / targetPixelScale < 520f && fbW >= 960) {
                targetPixelScale = Math.max(1.0f, Math.min(targetPixelScale, fbW / 520f));
            }
            float scale = targetPixelScale / (float) guiScale;
            if (Math.abs(scale - 1.0f) < 0.002f) {
                scale = 1.0f;
                targetPixelScale = (float) guiScale;
            }
            int vw = Math.max(1, Math.round(guiW / scale));
            int vh = Math.max(1, Math.round(guiH / scale));
            return new UiViewport(vw, vh, scale, targetPixelScale, guiW, guiH, guiScale);
        }

        public boolean matches(Minecraft mc) {
            Window win = mc.getWindow();
            return this.guiWidth == Math.max(1, win.getGuiScaledWidth())
                    && this.guiHeight == Math.max(1, win.getGuiScaledHeight())
                    && Math.abs(this.guiScale - Math.max(1.0, win.getGuiScale())) < 0.001;
        }

        public double toVirtualX(double rawMouseX) {
            return rawMouseX / scale;
        }

        public double toVirtualY(double rawMouseY) {
            return rawMouseY / scale;
        }

        public int toVirtualIntX(double rawMouseX) {
            return (int) Math.floor(rawMouseX / scale);
        }

        public int toVirtualIntY(double rawMouseY) {
            return (int) Math.floor(rawMouseY / scale);
        }

        public void run(GuiGraphics g, Runnable body) {
            UiViewport prev = activeViewport;
            activeViewport = this;
            if (Math.abs(scale - 1.0f) < 0.001f) {
                try {
                    body.run();
                } finally {
                    activeViewport = prev;
                }
                return;
            }
            var pose = g.pose();
            pose.pushPose();
            // 三轴等比缩放，保证 3D 实体裁剪与深度比例不变形
            pose.scale(scale, scale, scale);
            try {
                body.run();
            } finally {
                g.flush();
                pose.popPose();
                activeViewport = prev;
            }
        }
    }

    /** 视口感知裁剪开启：将逻辑坐标换算为 GuiGraphics 真实裁剪区。 */
    public static void enableScissor(GuiGraphics g, int x1, int y1, int x2, int y2) {
        UiViewport vp = activeViewport;
        if (vp == null || Math.abs(vp.scale - 1.0f) < 0.001f) {
            g.enableScissor(x1, y1, x2, y2);
            return;
        }
        float s = vp.scale;
        int gx1 = (int) Math.floor(x1 * s);
        int gy1 = (int) Math.floor(y1 * s);
        int gx2 = (int) Math.ceil(x2 * s);
        int gy2 = (int) Math.ceil(y2 * s);
        g.enableScissor(gx1, gy1, gx2, gy2);
    }

    public static void disableScissor(GuiGraphics g) {
        g.disableScissor();
    }

    /** 当前物理像素对应的逻辑抗锯齿羽化宽度（恰好 1 个物理像素）。 */
    public static float pixelAaWidth() {
        if (activeViewport != null) {
            return 1.0f / Math.max(1.0f, activeViewport.pixelScale);
        }
        Minecraft mc = Minecraft.getInstance();
        double gs = (mc != null && mc.getWindow() != null) ? Math.max(1.0, mc.getWindow().getGuiScale()) : 1.0;
        return 1.0f / (float) gs;
    }

    // ===== GPU 浮点真矢量图元（RenderType.gui()，Iris 安全，零自定义着色器） =====

    private static void putQuad(VertexConsumer vc, Matrix4f mat,
                                float x0, float y0, int c0,
                                float x1, float y1, int c1,
                                float x2, float y2, int c2,
                                float x3, float y3, int c3) {
        float cross = (x1 - x0) * (y2 - y0) - (y1 - y0) * (x2 - x0);
        if (cross > 0f) {
            float tx = x1, ty = y1;
            int tc = c1;
            x1 = x3; y1 = y3; c1 = c3;
            x3 = tx; y3 = ty; c3 = tc;
        }
        vc.addVertex(mat, x0, y0, 0f).setColor((c0 >>> 16) & 0xFF, (c0 >>> 8) & 0xFF, c0 & 0xFF, (c0 >>> 24) & 0xFF);
        vc.addVertex(mat, x1, y1, 0f).setColor((c1 >>> 16) & 0xFF, (c1 >>> 8) & 0xFF, c1 & 0xFF, (c1 >>> 24) & 0xFF);
        vc.addVertex(mat, x2, y2, 0f).setColor((c2 >>> 16) & 0xFF, (c2 >>> 8) & 0xFF, c2 & 0xFF, (c2 >>> 24) & 0xFF);
        vc.addVertex(mat, x3, y3, 0f).setColor((c3 >>> 16) & 0xFF, (c3 >>> 8) & 0xFF, c3 & 0xFF, (c3 >>> 24) & 0xFF);
    }

    private static void putTriangle(VertexConsumer vc, Matrix4f mat,
                                    float x0, float y0, int c0,
                                    float x1, float y1, int c1,
                                    float x2, float y2, int c2) {
        putQuad(vc, mat, x0, y0, c0, x1, y1, c1, x2, y2, c2, x2, y2, c2);
    }

    private static void putRect(VertexConsumer vc, Matrix4f mat, float x0, float y0, float x1, float y1, int color) {
        if (x1 <= x0 || y1 <= y0) return;
        putQuad(vc, mat, x0, y0, color, x0, y1, color, x1, y1, color, x1, y0, color);
    }

    private static void putAaFringe(VertexConsumer vc, Matrix4f mat,
                                    float ax, float ay, float bx, float by,
                                    float nx, float ny, float aa, int color) {
        if (aa <= 0f) return;
        int clear = color & 0x00FFFFFF;
        float ox = nx * aa;
        float oy = ny * aa;
        putQuad(vc, mat,
                ax, ay, color,
                bx, by, color,
                bx + ox, by + oy, clear,
                ax + ox, ay + oy, clear);
    }

    private static void putStrokeAA(VertexConsumer vc, Matrix4f mat,
                                    float x1, float y1, float x2, float y2,
                                    float thickness, float aa, int color) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 1.0E-4f || thickness <= 0f) return;
        float ux = dx / len;
        float uy = dy / len;
        float nx = -uy;
        float ny = ux;
        float hw = thickness * 0.5f;

        float ax = x1 + nx * hw, ay = y1 + ny * hw;
        float bx = x2 + nx * hw, by = y2 + ny * hw;
        float cx = x2 - nx * hw, cy = y2 - ny * hw;
        float ddx = x1 - nx * hw, ddy = y1 - ny * hw;

        putQuad(vc, mat, ax, ay, color, bx, by, color, cx, cy, color, ddx, ddy, color);
        if (aa > 0f) {
            putAaFringe(vc, mat, ax, ay, bx, by, nx, ny, aa, color);
            putAaFringe(vc, mat, cx, cy, ddx, ddy, -nx, -ny, aa, color);
            float cap = aa * 0.5f;
            putAaFringe(vc, mat, ddx, ddy, ax, ay, -ux, -uy, cap, color);
            putAaFringe(vc, mat, bx, by, cx, cy, ux, uy, cap, color);
        }
    }

    /** 浮点抗锯齿矢量线段。 */
    public static void drawStrokeAA(GuiGraphics g, float x1, float y1, float x2, float y2, float thickness, int color) {
        if (((color >>> 24) & 0xFF) == 0) return;
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f mat = g.pose().last().pose();
        putStrokeAA(vc, mat, x1, y1, x2, y2, thickness, pixelAaWidth(), color);
    }

    /** 浮点抗锯齿矢量圆环。 */
    public static void drawRingAA(GuiGraphics g, float cx, float cy, float radius, float thickness, int color, int segments) {
        if (((color >>> 24) & 0xFF) == 0 || radius <= 0f || thickness <= 0f) return;
        int segs = Math.max(8, segments);
        float hw = thickness * 0.5f;
        float rIn = Math.max(0f, radius - hw);
        float rOut = radius + hw;
        float aa = pixelAaWidth();
        int clear = color & 0x00FFFFFF;
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f mat = g.pose().last().pose();
        double step = (Math.PI * 2.0) / segs;
        for (int i = 0; i < segs; i++) {
            double a0 = i * step;
            double a1 = (i + 1) * step;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            putQuad(vc, mat,
                    cx + c0 * rIn, cy + s0 * rIn, color,
                    cx + c0 * rOut, cy + s0 * rOut, color,
                    cx + c1 * rOut, cy + s1 * rOut, color,
                    cx + c1 * rIn, cy + s1 * rIn, color);
            putQuad(vc, mat,
                    cx + c0 * rOut, cy + s0 * rOut, color,
                    cx + c0 * (rOut + aa), cy + s0 * (rOut + aa), clear,
                    cx + c1 * (rOut + aa), cy + s1 * (rOut + aa), clear,
                    cx + c1 * rOut, cy + s1 * rOut, color);
            if (rIn > 0f) {
                float rInFeather = Math.max(0f, rIn - aa);
                putQuad(vc, mat,
                        cx + c0 * rInFeather, cy + s0 * rInFeather, clear,
                        cx + c0 * rIn, cy + s0 * rIn, color,
                        cx + c1 * rIn, cy + s1 * rIn, color,
                        cx + c1 * rInFeather, cy + s1 * rInFeather, clear);
            }
        }
    }

    /** 纯色平涂浅雾底（禁止渐变与伪玻璃模糊）。 */
    public static void fillBackdrop(GuiGraphics g, int w, int h) {
        g.fill(0, 0, w, h, MIST_BG);
    }

    /** 右下 45° 切角实心填充（GPU 浮点多边形 + 1 物理像素斜边抗锯齿）。 */
    public static void fillChamfer(GuiGraphics g, int x, int y, int w, int h, int chamfer, int color) {
        if (w <= 0 || h <= 0 || ((color >>> 24) & 0xFF) == 0) return;
        float c = Math.max(0f, Math.min((float) chamfer, Math.min(w, h) - 0.5f));
        if (c <= 0.01f) {
            g.fill(x, y, x + w, y + h, color);
            return;
        }
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f mat = g.pose().last().pose();
        float fx = x, fy = y, fw = w, fh = h;
        putRect(vc, mat, fx, fy, fx + fw, fy + fh - c, color);
        putRect(vc, mat, fx, fy + fh - c, fx + fw - c, fy + fh, color);
        putTriangle(vc, mat,
                fx + fw - c, fy + fh - c, color,
                fx + fw - c, fy + fh, color,
                fx + fw, fy + fh - c, color);
        putAaFringe(vc, mat,
                fx + fw, fy + fh - c,
                fx + fw - c, fy + fh,
                INV_SQRT2, INV_SQRT2, pixelAaWidth(), color);
    }

    /** 右下 45° 切角边框（GPU 浮点等宽斜接描边 + 斜边内外抗锯齿）。 */
    public static void outlineChamfer(GuiGraphics g, int x, int y, int w, int h, int chamfer, int color, int thickness) {
        if (w <= 0 || h <= 0 || thickness <= 0 || ((color >>> 24) & 0xFF) == 0) return;
        float t = Math.min((float) thickness, Math.min(w, h) * 0.5f);
        float c = Math.max(0f, Math.min((float) chamfer, Math.min(w, h) - t));
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f mat = g.pose().last().pose();
        float fx = x, fy = y, r = x + w, b = y + h;
        if (c <= 0.01f) {
            putRect(vc, mat, fx, fy, r, fy + t, color);
            putRect(vc, mat, fx, b - t, r, b, color);
            putRect(vc, mat, fx, fy + t, fx + t, b - t, color);
            putRect(vc, mat, r - t, fy + t, r, b - t, color);
            return;
        }
        // 等距 45° 斜接偏移：tan(22.5°) = sqrt(2) - 1 ≈ 0.41421356
        float miter = t * 0.41421356f;
        float ox0 = r, oy0 = b - c;
        float ox1 = r - c, oy1 = b;
        float ix0 = r - t, iy0 = b - c - miter;
        float ix1 = r - c - miter, iy1 = b - t;

        putRect(vc, mat, fx, fy, r, fy + t, color);
        putRect(vc, mat, fx, fy + t, fx + t, b - t, color);
        putRect(vc, mat, r - t, fy + t, r, oy0, color);
        putRect(vc, mat, fx, b - t, ox1, b, color);
        // 45° 斜边等宽梯形
        putQuad(vc, mat, ox0, oy0, color, ox1, oy1, color, ix1, iy1, color, ix0, iy0, color);
        float aa = pixelAaWidth();
        putAaFringe(vc, mat, ox0, oy0, ox1, oy1, INV_SQRT2, INV_SQRT2, aa, color);
        putAaFringe(vc, mat, ix1, iy1, ix0, iy0, -INV_SQRT2, -INV_SQRT2, aa, color);
    }

    public static void hLine(GuiGraphics g, int x1, int x2, int y, int color) {
        if (x2 > x1) g.fill(x1, y, x2, y + 1, color);
    }

    public static void vLine(GuiGraphics g, int x, int y1, int y2, int color) {
        if (y2 > y1) g.fill(x, y1, x + 1, y2, color);
    }

    /** 统一版心水平边距与宽度（#9 每个页面保持相同宽度基准）。 */
    public static int contentMarginX(int screenW) {
        return Math.max(16, Math.min(44, Math.round(screenW * 0.0625f)));
    }

    public static int contentWidth(int screenW) {
        return Math.max(260, screenW - contentMarginX(screenW) * 2);
    }

    /** 左上贴角 45° 等腰直角三角标（GPU 浮点多边形 + 斜边抗锯齿）。 */
    public static void fillTopLeftTriangle(GuiGraphics g, int x, int y, int size, int color) {
        if (size <= 0 || ((color >>> 24) & 0xFF) == 0) return;
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f mat = g.pose().last().pose();
        float fx = x, fy = y, s = size;
        putTriangle(vc, mat, fx, fy, color, fx, fy + s, color, fx + s, fy, color);
        putAaFringe(vc, mat, fx + s, fy, fx, fy + s, INV_SQRT2, INV_SQRT2, pixelAaWidth(), color);
    }

    /** 右上贴角 45° 等腰直角三角标（GPU 浮点多边形 + 斜边抗锯齿）。 */
    public static void fillTopRightTriangle(GuiGraphics g, int rightX, int y, int size, int color) {
        if (size <= 0 || ((color >>> 24) & 0xFF) == 0) return;
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f mat = g.pose().last().pose();
        float rx = rightX, fy = y, s = size;
        putTriangle(vc, mat, rx - s, fy, color, rx, fy + s, color, rx, fy, color);
        putAaFringe(vc, mat, rx - s, fy, rx, fy + s, -INV_SQRT2, INV_SQRT2, pixelAaWidth(), color);
    }

    /** 极小猩红校准/缺项点（兼容旧调用；内部改用矢量圆形点）。 */
    public static void drawCrimsonPip(GuiGraphics g, int x, int y, int size) {
        float r = Math.max(1.0f, size * 0.5f);
        drawCircleDot(g, x + r, y + r, r, CRIMSON);
    }

    /** 平面圆形圆点（int 重载）。 */
    public static void drawCircleDot(GuiGraphics g, int cx, int cy, int radius, int color) {
        if (radius <= 0) return;
        drawCircleDot(g, (float) cx, (float) cy, (float) radius, color);
    }

    /** 平面矢量圆形圆点（16 段三角扇 + 1 物理像素外缘抗锯齿，Iris 安全）。 */
    public static void drawCircleDot(GuiGraphics g, float cx, float cy, float radius, int color) {
        if (radius <= 0f || ((color >>> 24) & 0xFF) == 0) return;
        int segs = 16;
        float aa = pixelAaWidth();
        int clear = color & 0x00FFFFFF;
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f mat = g.pose().last().pose();
        double step = (Math.PI * 2.0) / segs;
        for (int i = 0; i < segs; i++) {
            double a0 = i * step;
            double a1 = (i + 1) * step;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            float x0 = cx + c0 * radius, y0 = cy + s0 * radius;
            float x1 = cx + c1 * radius, y1 = cy + s1 * radius;
            putTriangle(vc, mat, cx, cy, color, x0, y0, color, x1, y1, color);
            putQuad(vc, mat,
                    x0, y0, color,
                    cx + c0 * (radius + aa), cy + s0 * (radius + aa), clear,
                    cx + c1 * (radius + aa), cy + s1 * (radius + aa), clear,
                    x1, y1, color);
        }
    }

    /** 矢量勾选符号（代替 Emoji 与像素阶梯）。 */
    public static void drawCheck(GuiGraphics g, int cx, int cy, int color) {
        if (((color >>> 24) & 0xFF) == 0) return;
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f mat = g.pose().last().pose();
        float aa = pixelAaWidth();
        putStrokeAA(vc, mat, cx - 3.1f, cy + 0.1f, cx - 0.8f, cy + 2.5f, 1.35f, aa, color);
        putStrokeAA(vc, mat, cx - 1.15f, cy + 2.65f, cx + 3.4f, cy - 2.3f, 1.35f, aa, color);
    }

    /** 矢量向下三角箭头（下拉提示，平滑抗锯齿）。 */
    public static void drawDownCaret(GuiGraphics g, int cx, int cy, int color) {
        if (((color >>> 24) & 0xFF) == 0) return;
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f mat = g.pose().last().pose();
        float lx = cx - 3.0f, ty = cy - 1.4f;
        float rx = cx + 3.0f;
        float bx = cx, by = cy + 2.0f;
        putTriangle(vc, mat, lx, ty, color, bx, by, color, rx, ty, color);
        float len = (float) Math.hypot(rx - bx, ty - by);
        float nx = (by - ty) / len;
        float ny = (rx - bx) / len;
        float aa = pixelAaWidth();
        putAaFringe(vc, mat, lx, ty, bx, by, -nx, ny, aa, color);
        putAaFringe(vc, mat, bx, by, rx, ty, nx, ny, aa, color);
    }

    /** 矢量关闭叉号（清晰斜线 + 抗锯齿）。 */
    public static void drawCloseX(GuiGraphics g, int cx, int cy, int color) {
        if (((color >>> 24) & 0xFF) == 0) return;
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f mat = g.pose().last().pose();
        float aa = pixelAaWidth();
        float r = 3.2f;
        putStrokeAA(vc, mat, cx - r, cy - r, cx + r, cy + r, 1.25f, aa, color);
        putStrokeAA(vc, mat, cx - r, cy + r, cx + r, cy - r, 1.25f, aa, color);
    }

    /** 矢量左箭头（清晰横杆 + 45° 双斜翼）。 */
    public static void drawLeftArrow(GuiGraphics g, int cx, int cy, int color) {
        if (((color >>> 24) & 0xFF) == 0) return;
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f mat = g.pose().last().pose();
        float aa = pixelAaWidth();
        putStrokeAA(vc, mat, cx - 2.6f, cy, cx + 3.6f, cy, 1.2f, aa, color);
        putStrokeAA(vc, mat, cx - 3.0f, cy, cx + 0.1f, cy - 3.1f, 1.2f, aa, color);
        putStrokeAA(vc, mat, cx - 3.0f, cy, cx + 0.1f, cy + 3.1f, 1.2f, aa, color);
    }

    /** 矢量放大镜图标（24 段平滑圆环 + 45° 手柄）。 */
    public static void drawSearchIcon(GuiGraphics g, int cx, int cy, int color) {
        if (((color >>> 24) & 0xFF) == 0) return;
        float ox = cx - 0.6f;
        float oy = cy - 0.85f;
        drawRingAA(g, ox, oy, 2.45f, 1.05f, color, 24);
        drawStrokeAA(g, ox + 1.75f, oy + 1.75f, ox + 3.65f, oy + 3.65f, 1.15f, color);
    }

    /** 矢量五角星（11×11 crisp 像素星标，代替 Unicode 星号）。 */
    public static void drawStarIcon(GuiGraphics g, int cx, int cy, boolean filled, int color) {
        if (filled) {
            g.fill(cx, cy - 5, cx + 1, cy - 4, color);
            g.fill(cx - 1, cy - 4, cx + 2, cy - 2, color);
            g.fill(cx - 4, cy - 2, cx + 5, cy - 1, color);
            g.fill(cx - 5, cy - 1, cx + 6, cy, color);
            g.fill(cx - 3, cy, cx + 4, cy + 2, color);
            g.fill(cx - 3, cy + 2, cx, cy + 3, color);
            g.fill(cx + 1, cy + 2, cx + 4, cy + 3, color);
            g.fill(cx - 4, cy + 3, cx - 1, cy + 4, color);
            g.fill(cx + 2, cy + 3, cx + 5, cy + 4, color);
            g.fill(cx - 4, cy + 4, cx - 2, cy + 5, color);
            g.fill(cx + 3, cy + 4, cx + 5, cy + 5, color);
            g.fill(cx - 4, cy + 5, cx - 3, cy + 6, color);
            g.fill(cx + 4, cy + 5, cx + 5, cy + 6, color);
        } else {
            g.fill(cx, cy - 5, cx + 1, cy - 4, color);
            g.fill(cx - 1, cy - 4, cx, cy - 3, color);
            g.fill(cx + 1, cy - 4, cx + 2, cy - 3, color);
            g.fill(cx - 2, cy - 3, cx - 1, cy - 2, color);
            g.fill(cx + 2, cy - 3, cx + 3, cy - 2, color);
            g.fill(cx - 5, cy - 2, cx - 1, cy - 1, color);
            g.fill(cx + 2, cy - 2, cx + 6, cy - 1, color);
            g.fill(cx - 4, cy - 1, cx - 3, cy, color);
            g.fill(cx + 4, cy - 1, cx + 5, cy, color);
            g.fill(cx - 3, cy, cx - 2, cy + 2, color);
            g.fill(cx + 3, cy, cx + 4, cy + 2, color);
            g.fill(cx - 3, cy + 2, cx - 2, cy + 3, color);
            g.fill(cx, cy + 2, cx + 1, cy + 3, color);
            g.fill(cx + 3, cy + 2, cx + 4, cy + 3, color);
            g.fill(cx - 4, cy + 3, cx - 3, cy + 4, color);
            g.fill(cx - 1, cy + 3, cx, cy + 4, color);
            g.fill(cx + 1, cy + 3, cx + 2, cy + 4, color);
            g.fill(cx + 4, cy + 3, cx + 5, cy + 4, color);
            g.fill(cx - 4, cy + 4, cx - 3, cy + 5, color);
            g.fill(cx - 2, cy + 4, cx - 1, cy + 5, color);
            g.fill(cx + 2, cy + 4, cx + 3, cy + 5, color);
            g.fill(cx + 4, cy + 4, cx + 5, cy + 5, color);
            g.fill(cx - 4, cy + 5, cx - 2, cy + 6, color);
            g.fill(cx + 3, cy + 5, cx + 5, cy + 6, color);
        }
    }

    /** 左下角固定返回锚点：实心深色方格 [←] + 文字，整块可点击。返回总宽度。 */
    public static int drawBackAnchor(GuiGraphics g, Font font, int x, int y, int h,
                                     Component label, boolean hover, boolean enabled) {
        int sqBg = !enabled ? RECESS : (hover ? COBALT : INK);
        int arrowCol = !enabled ? SOFT : WHITE;
        int textCol = !enabled ? SOFT : (hover ? COBALT : INK);
        g.fill(x, y, x + h, y + h, sqBg);
        drawLeftArrow(g, x + h / 2, y + h / 2, arrowCol);
        int tx = x + h + 8;
        g.drawString(font, label, tx, y + (h - 8) / 2, textCol, false);
        return h + 8 + font.width(label) + 4;
    }

    /** 整行可点击平面复选框。返回总宽度。 */
    public static int drawCheckbox(GuiGraphics g, Font font, int x, int y, int h,
                                   Component label, boolean checked, boolean hover) {
        int boxSize = 10;
        int by = y + (h - boxSize) / 2;
        if (checked) {
            g.fill(x, by, x + boxSize, by + boxSize, hover ? COBALT_HOVER : COBALT);
            drawCheck(g, x + 5, by + 5, WHITE);
        } else {
            g.fill(x, by, x + boxSize, by + boxSize, MATTE);
            g.renderOutline(x, by, boxSize, boxSize, hover ? COBALT : MUTED);
        }
        int tx = x + boxSize + 5;
        g.drawString(font, label, tx, y + (h - 8) / 2, checked || hover ? INK : MUTED, false);
        return boxSize + 5 + font.width(label);
    }

    /** 细窄平面滚动条（默认 4px，滑块群青）。 */
    public static void drawScrollbar(GuiGraphics g, int x, int y, int h,
                                     float scroll, float maxScroll, float viewportRatio, boolean active) {
        drawScrollbar(g, x, y, h, 4, scroll, maxScroll, viewportRatio, active);
    }

    /** 可调宽度的平面滚动条。 */
    public static void drawScrollbar(GuiGraphics g, int x, int y, int h, int width,
                                     float scroll, float maxScroll, float viewportRatio, boolean active) {
        if (h <= 0 || width <= 0 || maxScroll <= 0f) return;
        g.fill(x, y, x + width, y + h, HAIRLINE);
        int thumbH = Math.max(16, Math.min(h, Math.round(h * viewportRatio)));
        int travel = Math.max(0, h - thumbH);
        int thumbY = y + Math.round((Math.max(0f, Math.min(maxScroll, scroll)) / maxScroll) * travel);
        g.fill(x, thumbY, x + width, thumbY + thumbH, active ? COBALT_HOVER : COBALT);
    }

    /** 干净的水平进度条（纯色轨道 + 从左向右填充，无装饰红点）。 */
    public static void drawProgressBar(GuiGraphics g, int x, int y, int w, int h, float ratio) {
        drawProgressBar(g, x, y, w, h, ratio, HAIRLINE, COBALT);
    }

    public static void drawProgressBar(GuiGraphics g, int x, int y, int w, int h, float ratio,
                                       int trackColor, int fillColor) {
        if (w <= 0 || h <= 0) return;
        g.fill(x, y, x + w, y + h, trackColor);
        float clamped = Math.max(0f, Math.min(1f, ratio));
        int fillW = Math.round(w * clamped);
        if (fillW > 0) {
            g.fill(x, y, x + fillW, y + h, fillColor);
        }
    }

    public static void drawScaledString(GuiGraphics g, Font font, Component text, int x, int y, float scale, int color) {
        drawScaledString(g, font, text.getString(), x, y, scale, color);
    }

    public static void drawScaledString(GuiGraphics g, Font font, String text, int x, int y, float scale, int color) {
        if (Math.abs(scale - 1.0f) < 0.01f) {
            g.drawString(font, text, x, y, color, false);
            return;
        }
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x, y, 0.0f);
        pose.scale(scale, scale, 1.0f);
        g.drawString(font, text, 0, 0, color, false);
        pose.popPose();
    }

    public static String ellipsize(Font font, String text, int maxW) {
        if (text == null || maxW <= 4) return "";
        if (font.width(text) <= maxW) return text;
        String s = text;
        while (s.length() > 1 && font.width(s + "…") > maxW) {
            s = s.substring(0, s.length() - 1);
        }
        return s + "…";
    }

    public static boolean isOver(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    public static float approach(float cur, float target, float speed, float dt) {
        if (Math.abs(target - cur) < 0.0005f) return target;
        float k = 1f - (float) Math.exp(-Math.max(0f, speed) * Math.max(0f, dt));
        float next = cur + (target - cur) * k;
        return Math.abs(target - next) < 0.0005f ? target : next;
    }

    // ===== 阻尼弹簧（支持速度继承与随时打断，帧率无关半隐式欧拉子步进） =====

    public static final class Spring {
        private float value;
        private float velocity;
        private float target;
        private final float stiffness;
        private final float damping;

        public Spring(float initial, float stiffness, float damping) {
            this.value = initial;
            this.target = initial;
            this.velocity = 0f;
            this.stiffness = stiffness;
            this.damping = damping;
        }

        /** 游标、滑块、分页胶囊：干脆利落、无多余回摆。 */
        public static Spring snappy(float initial) {
            return new Spring(initial, 380f, 36f);
        }

        /** 面板抬升、卡片浮起、长距离滑移：柔和顺滑。 */
        public static Spring smooth(float initial) {
            return new Spring(initial, 260f, 32f);
        }

        /** 按钮按压回弹、收藏角标轻弹：短促有触感。 */
        public static Spring tactile(float initial) {
            return new Spring(initial, 520f, 38f);
        }

        /** 滚动与顶底橡皮筋回弹。 */
        public static Spring scroll(float initial) {
            return new Spring(initial, 220f, 29.5f);
        }

        public void setTarget(float t) {
            this.target = t;
        }

        public void snap(float v) {
            this.value = v;
            this.target = v;
            this.velocity = 0f;
        }

        public void impulse(float dv) {
            this.velocity += dv;
        }

        public float step(float dt) {
            float rem = Math.max(0f, Math.min(0.05f, dt));
            while (rem > 0f) {
                float h = Math.min(0.004f, rem);
                float acc = stiffness * (target - value) - damping * velocity;
                velocity += acc * h;
                value += velocity * h;
                rem -= h;
            }
            if (Math.abs(target - value) < 0.001f && Math.abs(velocity) < 0.01f) {
                value = target;
                velocity = 0f;
            }
            return value;
        }

        public float value() {
            return value;
        }

        public float target() {
            return target;
        }

        public float velocity() {
            return velocity;
        }

        public boolean isSettled() {
            return value == target && velocity == 0f;
        }

        /** 静止且接近整数时自动对齐整数像素，保证文字锐利不发糊。 */
        public float displayValue() {
            float r = Math.round(value);
            if (isSettled() && Math.abs(value - r) < 0.02f) return r;
            return value;
        }
    }

    // ===== 亚像素变换与平滑控件助手 =====

    public static void withTranslate(GuiGraphics g, float dx, float dy, Runnable draw) {
        if (Math.abs(dx) < 0.001f && Math.abs(dy) < 0.001f) {
            draw.run();
            return;
        }
        var pose = g.pose();
        pose.pushPose();
        pose.translate(dx, dy, 0.0f);
        draw.run();
        pose.popPose();
    }

    public static void withScaleAround(GuiGraphics g, float cx, float cy, float scale, Runnable draw) {
        if (Math.abs(scale - 1.0f) < 0.001f) {
            draw.run();
            return;
        }
        var pose = g.pose();
        pose.pushPose();
        pose.translate(cx, cy, 0.0f);
        pose.scale(scale, scale, 1.0f);
        pose.translate(-cx, -cy, 0.0f);
        draw.run();
        pose.popPose();
    }

    /** 平面动效复选框：平滑底色/描边过渡 + 对勾轻弹缩放。返回总宽度。 */
    public static int drawCheckboxAnimated(GuiGraphics g, Font font, int x, int y, int h,
                                           Component label, float checkAnim, float hoverAnim, float alpha) {
        float c = clamp01(checkAnim);
        float hv = clamp01(hoverAnim);
        int boxSize = 10;
        int by = y + (h - boxSize) / 2;

        int fillCol = lerpColor(MATTE, lerpColor(COBALT, COBALT_HOVER, hv), c);
        g.fill(x, by, x + boxSize, by + boxSize, withAlpha(fillCol, alpha));
        if (c < 0.99f) {
            int outCol = lerpColor(lerpColor(MUTED, COBALT, hv), COBALT, c);
            g.renderOutline(x, by, boxSize, boxSize, withAlpha(outCol, alpha * (1f - c * 0.5f)));
        }
        if (c > 0.05f) {
            float s = 0.6f + 0.4f * easeOutQuart(c);
            withScaleAround(g, x + 5f, by + 5f, s, () ->
                    drawCheck(g, x + 5, by + 5, withAlpha(WHITE, alpha * c)));
        }
        int tx = x + boxSize + 5;
        int textCol = lerpColor(MUTED, INK, Math.max(c, hv));
        drawTextAlpha(g, font, label, tx, y + (h - 8) / 2, withAlpha(textCol, alpha));
        return boxSize + 5 + font.width(label);
    }

    /** 平滑返回锚点：悬停箭头左滑 -2px、方格平滑变色、按下微缩回弹。返回总宽度。 */
    public static int drawBackAnchorAnimated(GuiGraphics g, Font font, int x, int y, int h,
                                             Component label, float hoverAnim, float pressAnim,
                                             float alpha, boolean enabled) {
        float hv = enabled ? clamp01(hoverAnim) : 0f;
        float pr = enabled ? clamp01(pressAnim) : 0f;
        int sqBg = !enabled ? RECESS : lerpColor(INK, COBALT, hv);
        int arrowCol = !enabled ? SOFT : WHITE;
        int textCol = !enabled ? SOFT : lerpColor(INK, COBALT, hv);

        float scale = 1f - 0.05f * pr;
        withScaleAround(g, x + h * 0.5f, y + h * 0.5f, scale, () -> {
            g.fill(x, y, x + h, y + h, withAlpha(sqBg, alpha));
            withTranslate(g, -2.0f * hv, 0f, () ->
                    drawLeftArrow(g, x + h / 2, y + h / 2, withAlpha(arrowCol, alpha)));
        });
        int tx = x + h + 8;
        drawTextAlpha(g, font, label, tx, y + (h - 8) / 2, withAlpha(textCol, alpha));
        return h + 8 + font.width(label) + 4;
    }

    /** 浮点坐标 9 宫格抗锯齿矩形（四边各带 1 物理像素羽化，零自定义着色器）。 */
    public static void fillRectAA(GuiGraphics g, float x0, float y0, float x1, float y1, int color) {
        if (x1 <= x0 || y1 <= y0 || ((color >>> 24) & 0xFF) == 0) return;
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f mat = g.pose().last().pose();
        float aa = pixelAaWidth();
        float halfAa = Math.min(aa * 0.5f, Math.min((x1 - x0) * 0.25f, (y1 - y0) * 0.25f));
        if (halfAa <= 1.0E-4f) {
            putRect(vc, mat, x0, y0, x1, y1, color);
            return;
        }
        float ix0 = x0 + halfAa;
        float iy0 = y0 + halfAa;
        float ix1 = x1 - halfAa;
        float iy1 = y1 - halfAa;
        float ox0 = x0 - halfAa;
        float oy0 = y0 - halfAa;
        float ox1 = x1 + halfAa;
        float oy1 = y1 + halfAa;
        int clear = color & 0x00FFFFFF;
        // 1. Core
        putQuad(vc, mat, ix0, iy0, color, ix0, iy1, color, ix1, iy1, color, ix1, iy0, color);
        // 2. Top edge
        putQuad(vc, mat, ix0, oy0, clear, ix0, iy0, color, ix1, iy0, color, ix1, oy0, clear);
        // 3. Bottom edge
        putQuad(vc, mat, ix0, iy1, color, ix0, oy1, clear, ix1, oy1, clear, ix1, iy1, color);
        // 4. Left edge
        putQuad(vc, mat, ox0, iy0, clear, ox0, iy1, clear, ix0, iy1, color, ix0, iy0, color);
        // 5. Right edge
        putQuad(vc, mat, ix1, iy0, color, ix1, iy1, color, ox1, iy1, clear, ox1, iy0, clear);
        // 6. Top-left corner
        putQuad(vc, mat, ox0, oy0, clear, ox0, iy0, clear, ix0, iy0, color, ix0, oy0, clear);
        // 7. Top-right corner
        putQuad(vc, mat, ix1, oy0, clear, ix1, iy0, color, ox1, iy0, clear, ox1, oy0, clear);
        // 8. Bottom-left corner
        putQuad(vc, mat, ox0, iy1, clear, ox0, oy1, clear, ix0, oy1, clear, ix0, iy1, color);
        // 9. Bottom-right corner
        putQuad(vc, mat, ix1, iy1, color, ix1, oy1, clear, ox1, oy1, clear, ox1, iy1, clear);
    }

    /** 计算全浮点滚动条滑块几何参数（渲染与点击/拖动命中区共用）。 */
    public static ScrollbarMetrics scrollbarMetrics(float trackY, float trackH, float scroll, float maxScroll,
                                                    float overscroll, float viewportRatio) {
        float baseThumbH = Math.max(Math.min(trackH, SCROLLBAR_MIN_THUMB_H), Math.min(trackH, trackH * viewportRatio));
        float absOver = Math.abs(overscroll);
        float compress = Math.max(0.65f, 1f - Math.min(1f, absOver / 36f) * 0.25f);
        float thumbH = Math.max(Math.min(trackH, 14f), baseThumbH * compress);
        float travel = Math.max(0f, trackH - thumbH);
        float ratio = maxScroll > 0f ? clamp01(scroll / maxScroll) : 0f;
        float thumbY;
        if (overscroll < -0.001f && ratio <= 0.001f) {
            thumbY = trackY;
        } else if (overscroll > 0.001f && ratio >= 0.999f) {
            thumbY = trackY + travel;
        } else {
            thumbY = trackY + ratio * travel;
        }
        return new ScrollbarMetrics(thumbY, thumbH, travel);
    }

    /** 自适应平滑滚动条：全浮点坐标 + 四边 1 物理像素羽化，支持悬停加宽、橡皮筋压缩与亚像素滑块。 */
    public static void drawScrollbarSmooth(GuiGraphics g, int x, int y, int h, float baseW,
                                           float hoverAnim, float scroll, float maxScroll,
                                           float overscroll, float viewportRatio, float alpha) {
        if (h <= 0 || baseW <= 0f || maxScroll <= 0f) return;
        float hv = clamp01(hoverAnim);
        float w = baseW + 2.0f * hv;
        float rightEdge = x + baseW;
        float leftEdge = rightEdge - w;
        fillRectAA(g, leftEdge, y, rightEdge, y + h, withAlpha(lerpColor(0xFFDDE4EE, HAIRLINE, hv), alpha));

        ScrollbarMetrics m = scrollbarMetrics(y, h, scroll, maxScroll, overscroll, viewportRatio);
        int thumbCol = lerpColor(0xFFA9BCD8, COBALT_HOVER, Math.max(0.35f, hv));
        fillRectAA(g, leftEdge, m.thumbY(), rightEdge, m.thumbY() + m.thumbH(), withAlpha(thumbCol, alpha));
    }

    // ===== 平面动效缓动与色彩工具（无渐变、无光晕、无模糊） =====

    public static float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }

    public static float easeOutCubic(float t) {
        float u = 1f - clamp01(t);
        return 1f - u * u * u;
    }

    public static float easeOutQuart(float t) {
        float u = 1f - clamp01(t);
        float u2 = u * u;
        return 1f - u2 * u2;
    }

    public static float easeInOutCubic(float t) {
        float x = clamp01(t);
        return x < 0.5f ? 4f * x * x * x : 1f - (float) Math.pow(-2f * x + 2f, 3) / 2f;
    }

    /** 按 alphaMul ∈ [0,1] 缩放 ARGB 顶字节透明度，保留 RGB。 */
    public static int withAlpha(int argb, float alphaMul) {
        int a = (argb >>> 24) & 0xFF;
        int na = Math.round(a * clamp01(alphaMul));
        return (na << 24) | (argb & 0x00FFFFFF);
    }

    /** ARGB 四通道线性插值。 */
    public static int lerpColor(int argbA, int argbB, float t) {
        float k = clamp01(t);
        int a1 = (argbA >>> 24) & 0xFF, r1 = (argbA >>> 16) & 0xFF, g1 = (argbA >>> 8) & 0xFF, b1 = argbA & 0xFF;
        int a2 = (argbB >>> 24) & 0xFF, r2 = (argbB >>> 16) & 0xFF, g2 = (argbB >>> 8) & 0xFF, b2 = argbB & 0xFF;
        int a = Math.round(a1 + (a2 - a1) * k);
        int r = Math.round(r1 + (r2 - r1) * k);
        int g = Math.round(g1 + (g2 - g1) * k);
        int b = Math.round(b1 + (b2 - b1) * k);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    /**
     * 左→右扫色填充，严格贴合右下 45° 切角（GPU 浮点多边形 + 斜边抗锯齿）。
     */
    public static void fillChamferSweep(GuiGraphics g, int x, int y, int w, int h, int chamfer, float sweepProgress, int color) {
        if (w <= 0 || h <= 0) return;
        float s = clamp01(sweepProgress);
        if (s <= 0.001f || ((color >>> 24) & 0xFF) == 0) return;
        if (s >= 0.999f) {
            fillChamfer(g, x, y, w, h, chamfer, color);
            return;
        }
        float c = Math.max(0f, Math.min((float) chamfer, Math.min(w, h) - 0.5f));
        float fx = x, fy = y, fw = w, fh = h;
        float sweepRight = fx + fw * s;
        if (sweepRight <= fx) return;
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f mat = g.pose().last().pose();
        float bevelStart = fx + fw - c;
        if (sweepRight <= bevelStart || c <= 0.01f) {
            putRect(vc, mat, fx, fy, Math.min(sweepRight, fx + fw), fy + fh, color);
            return;
        }
        // 已越过切角起点：上方整块 + 下方左块 + 斜边裁剪梯形
        putRect(vc, mat, fx, fy, sweepRight, fy + fh - c, color);
        putRect(vc, mat, fx, fy + fh - c, bevelStart, fy + fh, color);
        float dx = Math.min(c, sweepRight - bevelStart);
        float bottomEdgeY = fy + fh - dx;
        putQuad(vc, mat,
                bevelStart, fy + fh - c, color,
                bevelStart, fy + fh, color,
                sweepRight, bottomEdgeY, color,
                sweepRight, fy + fh - c, color);
        putAaFringe(vc, mat,
                sweepRight, bottomEdgeY,
                bevelStart, fy + fh,
                INV_SQRT2, INV_SQRT2, pixelAaWidth(), color);
    }

    /** 弹窗背景安静的冷灰平涂遮罩（无模糊、无光晕）。 */
    public static void fillMistScrim(GuiGraphics g, int w, int h, float alpha) {
        int a = Math.round(255f * clamp01(alpha) * 0.30f);
        if (a <= 2) return;
        g.fill(0, 0, w, h, (a << 24) | 0x00141C2B);
    }

    /**
     * 安全的带透明度文字绘制：alpha 字节 {@code < 8} 时跳过绘制，
     * 避免原版 Font 把极低 alpha 回退成不透明 255 造成闪屏。
     */
    public static void drawTextAlpha(GuiGraphics g, Font font, String text, int x, int y, int argb) {
        if (text == null || text.isEmpty() || ((argb >>> 24) & 0xFF) < 8) return;
        g.drawString(font, text, x, y, argb, false);
    }

    public static void drawTextAlpha(GuiGraphics g, Font font, Component text, int x, int y, int argb) {
        if (text == null || ((argb >>> 24) & 0xFF) < 8) return;
        g.drawString(font, text, x, y, argb, false);
    }

    public static void drawScaledStringAlpha(GuiGraphics g, Font font, String text, int x, int y, float scale, int argb) {
        if (text == null || text.isEmpty() || ((argb >>> 24) & 0xFF) < 8) return;
        if (Math.abs(scale - 1.0f) < 0.01f) {
            g.drawString(font, text, x, y, argb, false);
            return;
        }
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x, y, 0.0f);
        pose.scale(scale, scale, 1.0f);
        g.drawString(font, text, 0, 0, argb, false);
        pose.popPose();
    }

    public static void drawScaledStringAlpha(GuiGraphics g, Font font, Component text, int x, int y, float scale, int argb) {
        if (text == null || ((argb >>> 24) & 0xFF) < 8) return;
        drawScaledStringAlpha(g, font, text.getString(), x, y, scale, argb);
    }
}

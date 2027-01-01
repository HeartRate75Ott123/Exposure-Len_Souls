package com.plumejade.lensouls.client.ui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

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

    private SurveyUiKit() {}

    /** 纯色平涂浅雾底（禁止渐变与伪玻璃模糊）。 */
    public static void fillBackdrop(GuiGraphics g, int w, int h) {
        g.fill(0, 0, w, h, MIST_BG);
    }

    /** 右下 45° 切角实心填充（逐行裁剪，无需自定义 shader）。 */
    public static void fillChamfer(GuiGraphics g, int x, int y, int w, int h, int chamfer, int color) {
        if (w <= 0 || h <= 0) return;
        int c = Math.max(0, Math.min(chamfer, Math.min(w, h) - 1));
        if (c == 0) {
            g.fill(x, y, x + w, y + h, color);
            return;
        }
        int solidRows = h - c;
        if (solidRows > 0) {
            g.fill(x, y, x + w, y + solidRows, color);
        }
        for (int row = solidRows; row < h; row++) {
            int cut = row - solidRows + 1;
            g.fill(x, y + row, x + w - cut, y + row + 1, color);
        }
    }

    /** 右下 45° 切角边框（支持 1px / 2px）。 */
    public static void outlineChamfer(GuiGraphics g, int x, int y, int w, int h, int chamfer, int color, int thickness) {
        if (w <= 0 || h <= 0 || thickness <= 0) return;
        int t = Math.min(thickness, Math.min(w, h) / 2);
        int c = Math.max(0, Math.min(chamfer, Math.min(w, h) - t));
        g.fill(x, y, x + w, y + t, color);                        // top
        g.fill(x, y, x + t, y + h, color);                        // left
        g.fill(x + w - t, y, x + w, y + h - c, color);            // right
        g.fill(x, y + h - t, x + w - c, y + h, color);            // bottom
        for (int i = 0; i <= c; i++) {
            int px = x + w - 1 - i;
            int py = y + h - c - 1 + i;
            for (int k = 0; k < t; k++) {
                int dx = px - k;
                int dy = py;
                if (dx >= x && dx < x + w && dy >= y && dy < y + h) {
                    g.fill(dx, dy, dx + 1, dy + 1, color);
                }
            }
        }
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

    /** 左上贴角 45° 等腰直角三角标（呼应右下 45° 切角）。 */
    public static void fillTopLeftTriangle(GuiGraphics g, int x, int y, int size, int color) {
        if (size <= 0 || ((color >>> 24) & 0xFF) == 0) return;
        for (int row = 0; row < size; row++) {
            g.fill(x, y + row, x + size - row, y + row + 1, color);
        }
    }

    /** 右上贴角 45° 等腰直角三角标（呼应右下 45° 切角）。 */
    public static void fillTopRightTriangle(GuiGraphics g, int rightX, int y, int size, int color) {
        if (size <= 0 || ((color >>> 24) & 0xFF) == 0) return;
        for (int row = 0; row < size; row++) {
            g.fill(rightX - (size - row), y + row, rightX, y + row + 1, color);
        }
    }

    /** 极小猩红校准/缺项点（兼容旧调用；内部改用圆形点）。 */
    public static void drawCrimsonPip(GuiGraphics g, int x, int y, int size) {
        int r = Math.max(1, size / 2);
        drawCircleDot(g, x + r, y + r, r, CRIMSON);
    }

    /** 平面圆形圆点（int 重载，委托至 4×4 亚像素抗锯齿绘制）。 */
    public static void drawCircleDot(GuiGraphics g, int cx, int cy, int radius, int color) {
        if (radius <= 0) return;
        drawCircleDot(g, (float) cx, (float) cy, (float) radius, color);
    }

    /** 平面圆形圆点（4×4 亚像素覆盖率抗锯齿，零着色器、Iris 安全，小尺寸也平滑圆润）。 */
    public static void drawCircleDot(GuiGraphics g, float cx, float cy, float radius, int color) {
        if (radius <= 0f || ((color >>> 24) & 0xFF) == 0) return;
        int minX = (int) Math.floor(cx - radius - 0.5f);
        int maxX = (int) Math.ceil(cx + radius + 0.5f);
        int minY = (int) Math.floor(cy - radius - 0.5f);
        int maxY = (int) Math.ceil(cy + radius + 0.5f);
        float r2 = radius * radius;
        for (int py = minY; py <= maxY; py++) {
            for (int px = minX; px <= maxX; px++) {
                int hits = 0;
                for (int sy = 0; sy < 4; sy++) {
                    float dy = (py + (sy + 0.5f) * 0.25f) - cy;
                    for (int sx = 0; sx < 4; sx++) {
                        float dx = (px + (sx + 0.5f) * 0.25f) - cx;
                        if (dx * dx + dy * dy <= r2) hits++;
                    }
                }
                if (hits == 16) {
                    g.fill(px, py, px + 1, py + 1, color);
                } else if (hits > 0) {
                    g.fill(px, py, px + 1, py + 1, withAlpha(color, hits / 16.0f));
                }
            }
        }
    }

    /** 矢量勾选符号（代替 Emoji）。 */
    public static void drawCheck(GuiGraphics g, int cx, int cy, int color) {
        g.fill(cx - 3, cy, cx - 2, cy + 1, color);
        g.fill(cx - 2, cy + 1, cx - 1, cy + 2, color);
        g.fill(cx - 1, cy + 2, cx, cy + 3, color);
        g.fill(cx, cy + 1, cx + 1, cy + 2, color);
        g.fill(cx + 1, cy, cx + 2, cy + 1, color);
        g.fill(cx + 2, cy - 1, cx + 3, cy, color);
        g.fill(cx + 3, cy - 2, cx + 4, cy - 1, color);
    }

    /** 矢量向下三角箭头（下拉提示）。 */
    public static void drawDownCaret(GuiGraphics g, int cx, int cy, int color) {
        g.fill(cx - 2, cy - 1, cx + 3, cy, color);
        g.fill(cx - 1, cy, cx + 2, cy + 1, color);
        g.fill(cx, cy + 1, cx + 1, cy + 2, color);
    }

    /** 矢量关闭叉号。 */
    public static void drawCloseX(GuiGraphics g, int cx, int cy, int color) {
        for (int i = -3; i <= 3; i++) {
            g.fill(cx + i, cy + i, cx + i + 1, cy + i + 1, color);
            g.fill(cx + i, cy - i, cx + i + 1, cy - i + 1, color);
        }
    }

    /** 矢量左箭头。 */
    public static void drawLeftArrow(GuiGraphics g, int cx, int cy, int color) {
        g.fill(cx - 3, cy, cx + 4, cy + 1, color);
        g.fill(cx - 2, cy - 1, cx - 1, cy, color);
        g.fill(cx - 1, cy - 2, cx, cy - 1, color);
        g.fill(cx - 2, cy + 1, cx - 1, cy + 2, color);
        g.fill(cx - 1, cy + 2, cx, cy + 3, color);
    }

    /** 矢量放大镜图标。 */
    public static void drawSearchIcon(GuiGraphics g, int cx, int cy, int color) {
        g.fill(cx - 2, cy - 3, cx + 1, cy - 2, color);
        g.fill(cx - 2, cy + 1, cx + 1, cy + 2, color);
        g.fill(cx - 3, cy - 2, cx - 2, cy + 1, color);
        g.fill(cx + 1, cy - 2, cx + 2, cy + 1, color);
        g.fill(cx + 2, cy + 2, cx + 3, cy + 3, color);
        g.fill(cx + 3, cy + 3, cx + 4, cy + 4, color);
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

    /** 自适应平滑滚动条：常态细窄（baseW），悬停/拖动右缘锚定平滑加宽 +2px，支持橡皮筋压缩与亚像素滑块。 */
    public static void drawScrollbarSmooth(GuiGraphics g, int x, int y, int h, float baseW,
                                           float hoverAnim, float scroll, float maxScroll,
                                           float overscroll, float viewportRatio, float alpha) {
        if (h <= 0 || baseW <= 0f || maxScroll <= 0f) return;
        float hv = clamp01(hoverAnim);
        float w = baseW + 2.0f * hv;
        float rightEdge = x + baseW;
        int ix = Math.round(rightEdge - w);
        int iw = Math.max(2, Math.round(w));
        g.fill(ix, y, ix + iw, y + h, withAlpha(lerpColor(0xFFDDE4EE, HAIRLINE, hv), alpha));

        int baseThumbH = Math.max(16, Math.min(h, Math.round(h * viewportRatio)));
        float absOver = Math.abs(overscroll);
        float compress = Math.max(0.65f, 1f - Math.min(1f, absOver / 36f) * 0.25f);
        int thumbH = Math.max(12, Math.round(baseThumbH * compress));
        float travel = Math.max(0f, h - thumbH);
        float thumbFY;
        if (overscroll < 0f) {
            thumbFY = y;
        } else if (overscroll > 0f) {
            thumbFY = y + travel;
        } else {
            float ratio = Math.max(0f, Math.min(1f, scroll / maxScroll));
            thumbFY = y + ratio * travel;
        }
        int baseY = (int) Math.floor(thumbFY);
        float fracY = thumbFY - baseY;
        int thumbCol = lerpColor(0xFFA9BCD8, COBALT_HOVER, Math.max(0.35f, hv));
        withTranslate(g, 0f, fracY, () ->
                g.fill(ix, baseY, ix + iw, baseY + thumbH, withAlpha(thumbCol, alpha)));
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
     * 左→右扫色填充，严格贴合右下 45° 切角。
     */
    public static void fillChamferSweep(GuiGraphics g, int x, int y, int w, int h, int chamfer, float sweepProgress, int color) {
        if (w <= 0 || h <= 0) return;
        float s = clamp01(sweepProgress);
        if (s <= 0.001f || ((color >>> 24) & 0xFF) == 0) return;
        if (s >= 0.999f) {
            fillChamfer(g, x, y, w, h, chamfer, color);
            return;
        }
        int c = Math.max(0, Math.min(chamfer, Math.min(w, h) - 1));
        int sweepRight = x + Math.round(w * s);
        if (sweepRight <= x) return;
        int solidRows = h - c;
        if (solidRows > 0) {
            int rx = Math.min(sweepRight, x + w);
            if (rx > x) g.fill(x, y, rx, y + solidRows, color);
        }
        for (int row = solidRows; row < h; row++) {
            int cut = row - solidRows + 1;
            int rx = Math.min(sweepRight, x + w - cut);
            if (rx > x) g.fill(x, y + row, rx, y + row + 1, color);
        }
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

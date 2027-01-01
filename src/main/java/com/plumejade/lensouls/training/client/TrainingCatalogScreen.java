package com.plumejade.lensouls.training.client;

import com.plumejade.lensouls.client.ui.SurveyUiKit;
import com.plumejade.lensouls.training.TrainingActionPacket;
import com.plumejade.lensouls.training.TrainingDimension;
import com.plumejade.lensouls.training.TrainingDimension.TrainingModule;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.lwjgl.glfw.GLFW;

/**
 * 实战教学目录界面（白雾测绘风：纯色平涂、错峰落位、左→右群青扫色、游标平滑滑移、焦点交叉淡入）。
 */
@OnlyIn(Dist.CLIENT)
public class TrainingCatalogScreen extends Screen {

    private static final float OPEN_MS = 200f;
    private static final float CLOSE_MS = 140f;
    private static final float STRIP_FADE_MS = 140f;

    private final int completedMask;
    private final boolean inTraining;
    private int focusedModule = 0;

    // 动画状态（帧率无关）
    private final long openMs;
    private long lastFrameMs;
    private boolean closing = false;
    private long closeStartMs = 0L;
    private final float[] cardSweep = new float[8];
    private float stripAnim = 1f;
    private int lastStripModule = -1;
    private float enterBtnHover = 0f;
    private float backHover = 0f;
    private float closeHover = 0f;

    // 布局参数
    private int contentX, contentW;
    private int headerY;
    private int stepperY;
    private int[] nodeX = new int[8];
    private int gridY, cardW, cardH, gapX, gapY;
    private int stripY;
    private int enterBtnX, enterBtnY, enterBtnW, enterBtnH;
    private int footerY, footerH;
    private int backBtnX, backBtnW, closeBtnX, closeBtnW;

    public TrainingCatalogScreen(int completedMask) {
        super(Component.translatable("screen.lensouls.training_catalog"));
        this.completedMask = completedMask;
        Minecraft mc = Minecraft.getInstance();
        this.inTraining = mc.level != null && TrainingDimension.in(mc.level);
        // 默认聚焦到第一个未完成关卡
        for (TrainingModule m : TrainingModule.values()) {
            if ((completedMask & (1 << m.index)) == 0) {
                this.focusedModule = m.index;
                break;
            }
        }
        this.cardSweep[this.focusedModule] = 1f;
        this.lastStripModule = this.focusedModule;
        this.openMs = Util.getMillis();
        this.lastFrameMs = this.openMs;
    }

    @Override
    protected void init() {
        super.init();
        computeLayout();
    }

    private void computeLayout() {
        int margin = SurveyUiKit.contentMarginX(this.width);
        this.contentX = margin;
        this.contentW = SurveyUiKit.contentWidth(this.width);

        this.gapX = 12;
        this.gapY = 12;
        this.cardW = (contentW - gapX * 3) / 4;
        this.cardH = Math.max(46, Math.min(68, Math.round(this.height * 0.19f)));

        int headerH = 18;
        int stepperH = 22;
        int focusH = 38;
        this.footerH = 18;
        int blockGap = 16;

        int gridTotalH = cardH * 2 + gapY;
        int mainBlockH = headerH + blockGap + stepperH + blockGap + gridTotalH + blockGap + focusH;
        this.footerY = this.height - footerH - 12;
        int availMainH = Math.max(mainBlockH, footerY - 12);
        this.headerY = Math.max(14, (availMainH - mainBlockH) / 2);

        this.stepperY = headerY + headerH + blockGap + stepperH / 2;
        // 步进条首末节点外缘严格与 2x4 卡片左右边对齐
        int endInset = 13;
        int stepStart = contentX + endInset;
        int stepEnd = contentX + contentW - endInset;
        for (int i = 0; i < 8; i++) {
            nodeX[i] = stepStart + Math.round((stepEnd - stepStart) * (i / 7.0f));
        }

        this.gridY = stepperY + stepperH / 2 + blockGap;
        this.stripY = gridY + gridTotalH + blockGap;
        this.enterBtnH = 24;
        this.enterBtnW = 68;
        this.enterBtnY = stripY + 10;
        this.enterBtnX = contentX + contentW - enterBtnW;

        this.backBtnX = contentX;
        this.backBtnW = footerH + 8 + this.font.width(Component.translatable("button.lensouls.training.return")) + 4;
        this.closeBtnX = backBtnX + backBtnW + 16;
        this.closeBtnW = footerH + 8 + this.font.width(Component.translatable("gui.lensouls.ui.close")) + 4;
    }

    private int cardX(int idx) {
        return contentX + (idx % 4) * (cardW + gapX);
    }

    private int cardY(int idx) {
        return gridY + (idx / 4) * (cardH + gapY);
    }

    private int completedCount() {
        int c = 0;
        for (TrainingModule m : TrainingModule.values()) {
            if ((completedMask & (1 << m.index)) != 0) c++;
        }
        return c;
    }

    private void setFocus(int idx) {
        int clamped = Math.max(0, Math.min(7, idx));
        if (clamped != focusedModule) {
            focusedModule = clamped;
            if (clamped != lastStripModule) {
                lastStripModule = clamped;
                stripAnim = 0f;
            }
        }
    }

    private void beginClose() {
        if (closing) {
            super.onClose();
            return;
        }
        closing = true;
        closeStartMs = Util.getMillis();
    }

    @Override
    public void onClose() {
        beginClose();
    }

    @Override
    public void render(@NotNull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        long now = Util.getMillis();
        float dt = Math.min(0.05f, Math.max(0.001f, (now - lastFrameMs) / 1000f));
        lastFrameMs = now;

        float openEase = SurveyUiKit.easeOutCubic(SurveyUiKit.clamp01((now - openMs) / OPEN_MS));
        float screenAlpha = openEase;
        if (closing) {
            float closeT = SurveyUiKit.clamp01((now - closeStartMs) / CLOSE_MS);
            screenAlpha = (1f - SurveyUiKit.easeOutCubic(closeT)) * openEase;
            if (closeT >= 1f) {
                super.onClose();
                return;
            }
        }

        // 纯色浅雾底平滑淡入
        g.fill(0, 0, this.width, this.height, SurveyUiKit.withAlpha(SurveyUiKit.MIST_BG, screenAlpha));

        // 悬停卡片或节点实时更新焦点
        if (!closing) {
            for (int i = 0; i < 8; i++) {
                int nx = nodeX[i];
                if (SurveyUiKit.isOver(mouseX, mouseY, nx - 14, stepperY - 14, 28, 28)
                        || SurveyUiKit.isOver(mouseX, mouseY, cardX(i), cardY(i), cardW, cardH)) {
                    setFocus(i);
                    break;
                }
            }
        }

        // 推进所有平滑动画（左→右扫色 150ms、焦点淡入与按钮悬停）
        for (int i = 0; i < 8; i++) {
            float target = (i == focusedModule) ? 1f : 0f;
            float speed = (target > cardSweep[i]) ? 15f : 12f;
            cardSweep[i] = SurveyUiKit.approach(cardSweep[i], target, speed, dt);
        }
        stripAnim = Math.min(1f, stripAnim + (dt * 1000f) / STRIP_FADE_MS);

        boolean hovBtn = !closing && SurveyUiKit.isOver(mouseX, mouseY, enterBtnX, enterBtnY, enterBtnW, enterBtnH);
        boolean hovBack = !closing && inTraining && SurveyUiKit.isOver(mouseX, mouseY, backBtnX, footerY, backBtnW, footerH);
        boolean hovClose = !closing && SurveyUiKit.isOver(mouseX, mouseY, closeBtnX, footerY, closeBtnW, footerH);
        enterBtnHover = SurveyUiKit.approach(enterBtnHover, hovBtn ? 1f : 0f, 15f, dt);
        backHover = SurveyUiKit.approach(backHover, hovBack ? 1f : 0f, 15f, dt);
        closeHover = SurveyUiKit.approach(closeHover, hovClose ? 1f : 0f, 15f, dt);

        // 顶部标题与完成度（#3 统一自然数 X / Y 格式）
        int topY = headerY + Math.round((1f - openEase) * 6f);
        SurveyUiKit.drawScaledStringAlpha(g, this.font, this.title, contentX, topY, 1.3f,
                SurveyUiKit.withAlpha(SurveyUiKit.INK, screenAlpha));
        String countText = completedCount() + " / 8";
        SurveyUiKit.drawScaledStringAlpha(g, this.font, countText,
                contentX + contentW - Math.round(this.font.width(countText) * 1.1f),
                topY + 2, 1.1f, SurveyUiKit.withAlpha(SurveyUiKit.COBALT, screenAlpha));

        // 醒目 8 节点步进条（含平滑滑移群青游标）
        renderStepper(g, screenAlpha);

        // 2x4 极简切角关卡片（错峰落位 + 左→右群青扫色）
        for (TrainingModule m : TrainingModule.values()) {
            float cardT = SurveyUiKit.easeOutQuart(SurveyUiKit.clamp01((now - openMs - m.index * 22f) / 210f));
            int dy = Math.round((1f - cardT) * 8f);
            float cardAlpha = screenAlpha * cardT;
            renderModuleCard(g, m, cardX(m.index), cardY(m.index) + dy, cardAlpha, cardSweep[m.index]);
        }

        // 底部单行焦点详情（交叉淡入）
        renderFocusStrip(g, screenAlpha);

        // 页脚
        renderFooter(g, screenAlpha);
    }

    private void renderStepper(GuiGraphics g, float alpha) {
        // 2px 底轨
        g.fill(nodeX[0], stepperY - 1, nodeX[7], stepperY + 1, SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, alpha));
        for (int i = 0; i < 7; i++) {
            boolean done = (completedMask & (1 << i)) != 0;
            if (done) {
                g.fill(nodeX[i], stepperY - 1, nodeX[i + 1], stepperY + 1, SurveyUiKit.withAlpha(SurveyUiKit.EMERALD, alpha));
            }
        }

        for (int i = 0; i < 8; i++) {
            int cx = nodeX[i];
            float sw = cardSweep[i];
            boolean done = (completedMask & (1 << i)) != 0;
            String num = String.format("%02d", i + 1);
            int w = Math.round(18 + 8 * sw);
            int h = Math.round(14 + 6 * sw);
            int bx = cx - w / 2;
            int by = stepperY - h / 2;
            int baseBg = done ? SurveyUiKit.EMERALD : SurveyUiKit.MATTE;
            int bg = SurveyUiKit.lerpColor(baseBg, SurveyUiKit.INK, sw);

            if (sw > 0.15f) {
                SurveyUiKit.fillChamfer(g, bx, by, w, h, 4, SurveyUiKit.withAlpha(bg, alpha));
            } else {
                g.fill(bx, by, bx + w, by + h, SurveyUiKit.withAlpha(bg, alpha));
            }
            int txtCol = SurveyUiKit.lerpColor(done ? SurveyUiKit.WHITE : SurveyUiKit.MUTED, SurveyUiKit.WHITE, sw);
            SurveyUiKit.drawTextAlpha(g, this.font, num, cx - this.font.width(num) / 2, stepperY - 4,
                    SurveyUiKit.withAlpha(txtCol, alpha));
        }
    }

    private void renderModuleCard(GuiGraphics g, TrainingModule m, int x, int y, float alpha, float sweep) {
        boolean done = (completedMask & (1 << m.index)) != 0;
        String num = String.format("%02d", m.index + 1);
        float easeSw = SurveyUiKit.easeOutQuart(sweep);

        // 哑光浅雾白底（静默无框，#8 少用边框，保留完整左→右实心群青扫色动效）
        SurveyUiKit.fillChamfer(g, x, y, cardW, cardH, 8, SurveyUiKit.withAlpha(SurveyUiKit.MATTE, alpha));

        // 左→右群青实心扫色
        if (easeSw > 0.005f) {
            SurveyUiKit.fillChamferSweep(g, x, y, cardW, cardH, 8, easeSw, SurveyUiKit.withAlpha(SurveyUiKit.COBALT, alpha));
        }

        int numCol = SurveyUiKit.lerpColor(done ? SurveyUiKit.EMERALD : SurveyUiKit.SOFT, 0xFFCDE0FF, easeSw);
        SurveyUiKit.drawScaledStringAlpha(g, this.font, num, x + 9, y + 7, 0.85f, SurveyUiKit.withAlpha(numCol, alpha));

        if (done) {
            int triCol = SurveyUiKit.lerpColor(SurveyUiKit.EMERALD, 0xFF7BE3B6, easeSw);
            SurveyUiKit.fillTopRightTriangle(g, x + cardW, y, 9, SurveyUiKit.withAlpha(triCol, alpha));
        }

        String title = SurveyUiKit.ellipsize(this.font, Component.translatable(m.titleKey()).getString(),
                Math.round((cardW - 18) / 1.22f));
        int titleCol = SurveyUiKit.lerpColor(SurveyUiKit.INK, SurveyUiKit.WHITE, easeSw);
        SurveyUiKit.drawScaledStringAlpha(g, this.font, title, x + 9, y + cardH / 2 - 7, 1.22f,
                SurveyUiKit.withAlpha(titleCol, alpha));

        String shortDesc = SurveyUiKit.ellipsize(this.font,
                Component.translatable("training.lensouls.module." + m.key + ".short").getString(),
                Math.round((cardW - 28) / 0.90f));
        int subCol = SurveyUiKit.lerpColor(SurveyUiKit.MUTED, 0xFFD9E6FF, easeSw);
        SurveyUiKit.drawScaledStringAlpha(g, this.font, shortDesc, x + 9, y + cardH / 2 + 10, 0.90f,
                SurveyUiKit.withAlpha(subCol, alpha));

        // 右下极简箭头 >> 在悬停/选中时向右平移 +3px
        if (easeSw > 0.08f) {
            int ax = x + cardW - 18 + Math.round(easeSw * 3f);
            SurveyUiKit.drawScaledStringAlpha(g, this.font, ">>", ax, y + cardH / 2 + 10, 0.90f,
                    SurveyUiKit.withAlpha(0xFFE6EFFF, alpha * easeSw));
        }
    }

    private void renderFocusStrip(GuiGraphics g, float alpha) {
        TrainingModule m = TrainingModule.byIndex(focusedModule);
        SurveyUiKit.hLine(g, contentX, contentX + contentW, stripY, SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, alpha));
        g.fill(contentX, stripY, contentX + Math.min(80, contentW / 5), stripY + 2, SurveyUiKit.withAlpha(SurveyUiKit.COBALT, alpha));

        float stripEase = SurveyUiKit.easeOutCubic(stripAnim);
        int slideX = Math.round((1f - stripEase) * 5f);
        float textAlpha = alpha * stripEase;

        String num = String.format("%02d", m.index + 1);
        String title = Component.translatable(m.titleKey()).getString();
        String desc = Component.translatable(m.descKey()).getString();
        int maxTextW = Math.max(80, Math.round((enterBtnX - contentX - 16) / 0.95f));

        SurveyUiKit.drawScaledStringAlpha(g, this.font, num + "  " + title, contentX + slideX, stripY + 9, 1.18f,
                SurveyUiKit.withAlpha(SurveyUiKit.INK, textAlpha));
        SurveyUiKit.drawScaledStringAlpha(g, this.font, SurveyUiKit.ellipsize(this.font, desc, maxTextW),
                contentX + slideX, stripY + 25, 0.95f, SurveyUiKit.withAlpha(SurveyUiKit.MUTED, textAlpha));

        int btnCol = SurveyUiKit.lerpColor(SurveyUiKit.COBALT, SurveyUiKit.COBALT_HOVER, enterBtnHover);
        SurveyUiKit.fillChamfer(g, enterBtnX, enterBtnY, enterBtnW, enterBtnH, 6, SurveyUiKit.withAlpha(btnCol, alpha));
        String btnText = Component.translatable("button.lensouls.training.enter").getString();
        float btnScale = 1.15f;
        int tw = Math.round(this.font.width(btnText) * btnScale);
        int th = Math.round(8 * btnScale);
        SurveyUiKit.drawScaledStringAlpha(g, this.font, btnText,
                enterBtnX + (enterBtnW - tw) / 2,
                enterBtnY + (enterBtnH - th) / 2,
                btnScale, SurveyUiKit.withAlpha(SurveyUiKit.WHITE, alpha));
    }

    private void renderFooter(GuiGraphics g, float alpha) {
        int sqBg = !inTraining ? SurveyUiKit.RECESS : SurveyUiKit.lerpColor(SurveyUiKit.INK, SurveyUiKit.COBALT, backHover);
        int arrowCol = !inTraining ? SurveyUiKit.SOFT : SurveyUiKit.WHITE;
        int txtCol = !inTraining ? SurveyUiKit.SOFT : SurveyUiKit.lerpColor(SurveyUiKit.INK, SurveyUiKit.COBALT, backHover);
        g.fill(backBtnX, footerY, backBtnX + footerH, footerY + footerH, SurveyUiKit.withAlpha(sqBg, alpha));
        SurveyUiKit.drawLeftArrow(g, backBtnX + footerH / 2, footerY + footerH / 2, SurveyUiKit.withAlpha(arrowCol, alpha));
        SurveyUiKit.drawTextAlpha(g, this.font, Component.translatable("button.lensouls.training.return"),
                backBtnX + footerH + 8, footerY + (footerH - 8) / 2, SurveyUiKit.withAlpha(txtCol, alpha));

        int closeBg = SurveyUiKit.lerpColor(SurveyUiKit.RECESS, SurveyUiKit.HAIRLINE, closeHover);
        int closeXCol = SurveyUiKit.lerpColor(SurveyUiKit.INK, SurveyUiKit.CRIMSON, closeHover);
        int closeTxtCol = SurveyUiKit.lerpColor(SurveyUiKit.MUTED, SurveyUiKit.INK, closeHover);
        g.fill(closeBtnX, footerY, closeBtnX + footerH, footerY + footerH, SurveyUiKit.withAlpha(closeBg, alpha));
        SurveyUiKit.drawCloseX(g, closeBtnX + footerH / 2, footerY + footerH / 2, SurveyUiKit.withAlpha(closeXCol, alpha));
        SurveyUiKit.drawTextAlpha(g, this.font, Component.translatable("gui.lensouls.ui.close"),
                closeBtnX + footerH + 8, footerY + (footerH - 8) / 2, SurveyUiKit.withAlpha(closeTxtCol, alpha));
    }

    private void enterModule(int index) {
        PacketDistributor.sendToServer(new TrainingActionPacket(TrainingActionPacket.ACTION_ENTER_MODULE, index));
        super.onClose();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);

        if (inTraining && SurveyUiKit.isOver(mouseX, mouseY, backBtnX, footerY, backBtnW, footerH)) {
            PacketDistributor.sendToServer(new TrainingActionPacket(TrainingActionPacket.ACTION_RETURN_ORIGIN, 0));
            super.onClose();
            return true;
        }
        if (SurveyUiKit.isOver(mouseX, mouseY, closeBtnX, footerY, closeBtnW, footerH)) {
            beginClose();
            return true;
        }
        if (SurveyUiKit.isOver(mouseX, mouseY, enterBtnX, enterBtnY, enterBtnW, enterBtnH)) {
            enterModule(focusedModule);
            return true;
        }
        for (int i = 0; i < 8; i++) {
            if (SurveyUiKit.isOver(mouseX, mouseY, cardX(i), cardY(i), cardW, cardH)) {
                enterModule(i);
                return true;
            }
            if (SurveyUiKit.isOver(mouseX, mouseY, nodeX[i] - 14, stepperY - 14, 28, 28)) {
                if (focusedModule == i) {
                    enterModule(i);
                } else {
                    setFocus(i);
                }
                return true;
            }
        }
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            beginClose();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_RIGHT) {
            setFocus((focusedModule + 1) % 8);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_LEFT) {
            setFocus((focusedModule + 7) % 8);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_DOWN) {
            setFocus((focusedModule + 4) % 8);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_UP) {
            setFocus((focusedModule + 4) % 8);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            enterModule(focusedModule);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}

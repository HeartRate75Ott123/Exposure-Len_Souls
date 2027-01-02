package com.plumejade.lensouls.training.client;

import com.plumejade.lensouls.client.ui.SurveyScreenTransition;
import com.plumejade.lensouls.client.ui.SurveyUiKit;
import com.plumejade.lensouls.client.ui.SurveyUiKit.Spring;
import com.plumejade.lensouls.client.ui.SurveyUiSounds;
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
 * 实战教学目录界面（白雾测绘风：纯色平涂、错峰落位、左→右群青扫色、共享滑移游标、双向交叉淡入、微音效）。
 */
@OnlyIn(Dist.CLIENT)
public class TrainingCatalogScreen extends Screen {

    private static final float OPEN_MS = 230f;
    private static final float BACKDROP_OPEN_MS = 175f;
    private static final float CLOSE_MS = 150f;
    private static final float SWITCH_CLOSE_MS = 105f;
    private static final float STRIP_FADE_MS = 150f;

    private static final int PRESS_NONE = -1;
    private static final int PRESS_ENTER = 100;
    private static final int PRESS_BACK = 101;
    private static final int PRESS_CLOSE = 102;

    private final int completedMask;
    private final boolean inTraining;
    private int focusedModule = 0;

    // 动画状态（帧率无关）
    private final int incomingSwitchDir;
    private final long openMs;
    private long lastFrameMs;
    private boolean closing = false;
    private boolean closingForSwitch = false;
    private int switchOutDir = 1;
    private long closeStartMs = 0L;
    private Runnable pendingAfterClose = null;

    private final float[] cardSweep = new float[8];
    private final Spring[] cardLift = new Spring[8];
    private final Spring[] cardPress = new Spring[8];
    private final Spring cursorX = Spring.snappy(0f);
    private boolean cursorInitialized = false;

    private float stripAnim = 1f;
    private int lastStripModule = -1;
    private int prevStripModule = -1;
    private int stripDir = 1;

    private float enterBtnHover = 0f;
    private final Spring enterBtnPress = Spring.tactile(0f);
    private float backHover = 0f;
    private final Spring backPress = Spring.tactile(0f);
    private float closeHover = 0f;
    private final Spring closePress = Spring.tactile(0f);
    private int pressedControl = PRESS_NONE;

    // 自适应高清逻辑视口
    private SurveyUiKit.UiViewport vp;

    // 布局参数
    private int contentX, contentW;
    private int headerY;
    private int stepperY;
    private final int[] nodeX = new int[8];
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
        for (TrainingModule m : TrainingModule.values()) {
            if ((completedMask & (1 << m.index)) == 0) {
                this.focusedModule = m.index;
                break;
            }
        }
        for (int i = 0; i < 8; i++) {
            this.cardLift[i] = Spring.smooth(i == this.focusedModule ? -2.5f : 0f);
            this.cardPress[i] = Spring.tactile(0f);
        }
        this.cardSweep[this.focusedModule] = 1f;
        this.lastStripModule = this.focusedModule;
        this.prevStripModule = this.focusedModule;
        this.incomingSwitchDir = SurveyScreenTransition.incomingDirection();
        this.openMs = Util.getMillis();
        this.lastFrameMs = this.openMs;
        if (this.incomingSwitchDir != 0) {
            SurveyUiSounds.playSwitch();
        } else {
            SurveyUiSounds.playOpen();
        }
    }

    @Override
    protected void init() {
        super.init();
        Minecraft mc = this.minecraft != null ? this.minecraft : Minecraft.getInstance();
        this.vp = SurveyUiKit.UiViewport.forScreen(mc);
        computeLayout();
    }

    private SurveyUiKit.UiViewport ensureViewport() {
        Minecraft mc = this.minecraft != null ? this.minecraft : Minecraft.getInstance();
        if (this.vp == null || !this.vp.matches(mc)) {
            this.vp = SurveyUiKit.UiViewport.forScreen(mc);
            computeLayout();
        }
        return this.vp;
    }

    private void computeLayout() {
        int vw = vp != null ? vp.width : this.width;
        int vh = vp != null ? vp.height : this.height;
        int margin = SurveyUiKit.contentMarginX(vw);
        this.contentX = margin;
        this.contentW = SurveyUiKit.contentWidth(vw);

        this.gapX = 12;
        this.gapY = 12;
        this.cardW = (contentW - gapX * 3) / 4;

        int headerH = 18;
        int stepperH = 24;
        int focusH = 38;
        this.footerH = 18;
        this.footerY = vh - footerH - 12;
        int blockGap = 16;

        int usableH = Math.max(180, footerY - 22);
        int fixedNoCards = headerH + stepperH + focusH + blockGap * 3;
        int maxCardH = Math.max(40, (usableH - fixedNoCards - gapY) / 2);
        this.cardH = Math.max(44, Math.min(72, Math.min(Math.round(vh * 0.19f), maxCardH)));

        int gridTotalH = cardH * 2 + gapY;
        int mainBlockH = headerH + blockGap + stepperH + blockGap + gridTotalH + blockGap + focusH;
        if (mainBlockH > footerY - 20) {
            blockGap = Math.max(8, (footerY - 20 - headerH - stepperH - gridTotalH - focusH) / 3);
            mainBlockH = headerH + blockGap + stepperH + blockGap + gridTotalH + blockGap + focusH;
        }
        this.headerY = Math.max(12, Math.min(footerY - 12 - mainBlockH, (footerY - 12 - mainBlockH) / 2));

        this.stepperY = headerY + headerH + blockGap + stepperH / 2 - 1;
        int endInset = 13;
        int stepStart = contentX + endInset;
        int stepEnd = contentX + contentW - endInset;
        for (int i = 0; i < 8; i++) {
            nodeX[i] = stepStart + Math.round((stepEnd - stepStart) * (i / 7.0f));
        }
        if (!cursorInitialized) {
            cursorX.snap(nodeX[focusedModule]);
            cursorInitialized = true;
        } else {
            cursorX.setTarget(nodeX[focusedModule]);
        }

        this.gridY = stepperY + stepperH / 2 + blockGap + 1;
        this.stripY = Math.min(footerY - focusH - 10, gridY + gridTotalH + blockGap);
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
            prevStripModule = focusedModule;
            stripDir = clamped > focusedModule ? 1 : -1;
            focusedModule = clamped;
            cursorX.setTarget(nodeX[clamped]);
            SurveyUiSounds.playHover(-0.04f + clamped * 0.016f);
            if (clamped != lastStripModule) {
                lastStripModule = clamped;
                stripAnim = 0f;
            }
        }
    }

    private void beginClose() {
        beginClose(false, 0, null);
    }

    private void beginClose(boolean forSwitch, int outDir, Runnable afterClose) {
        if (closing) {
            finishCloseNow(afterClose != null ? afterClose : pendingAfterClose);
            return;
        }
        closing = true;
        closingForSwitch = forSwitch;
        switchOutDir = outDir >= 0 ? 1 : -1;
        closeStartMs = Util.getMillis();
        pendingAfterClose = afterClose;
        if (!forSwitch) {
            SurveyUiSounds.playClose();
        }
    }

    private void finishCloseNow(Runnable after) {
        boolean switching = closingForSwitch;
        closing = false;
        closingForSwitch = false;
        pendingAfterClose = null;
        if (switching) this.minecraft.setScreen(new SurveyScreenTransition(switchOutDir));
        else super.onClose();
        if (after != null) after.run();
    }

    @Override
    public void onClose() {
        beginClose();
    }

    /** 关闭界面后再执行，用于 O/U/K 等界面入口之间的直接跳转。 */
    public void closeThen(Runnable afterClose) {
        beginClose(false, 0, afterClose);
    }

    /** 跨页面无缝切换：浅雾底板常驻，内容沿方向滑出后衔接新页。 */
    public void closeForSwitch(int targetPage, Runnable afterClose) {
        int dir = SurveyScreenTransition.directionBetween(SurveyScreenTransition.PAGE_TRAINING, targetPage);
        beginClose(true, dir, afterClose);
    }

    @Override
    public void render(@NotNull GuiGraphics g, int rawMouseX, int rawMouseY, float partialTick) {
        SurveyUiKit.UiViewport view = ensureViewport();
        int mouseX = view.toVirtualIntX(rawMouseX);
        int mouseY = view.toVirtualIntY(rawMouseY);
        view.run(g, () -> renderInner(g, view, mouseX, mouseY));
    }

    private void renderInner(GuiGraphics g, SurveyUiKit.UiViewport view, int mouseX, int mouseY) {
        long now = Util.getMillis();
        float dt = Math.min(0.05f, Math.max(0.001f, (now - lastFrameMs) / 1000f));
        lastFrameMs = now;

        float openT = SurveyUiKit.clamp01((now - openMs) / OPEN_MS);
        float openEase = SurveyUiKit.easeOutQuart(openT);
        float backdropAlpha = (incomingSwitchDir != 0)
                ? 1f
                : SurveyUiKit.easeOutCubic(SurveyUiKit.clamp01((now - openMs) / BACKDROP_OPEN_MS));
        float contentAlpha = openEase;
        float exitDx = (incomingSwitchDir != 0) ? (1f - openEase) * 18f * incomingSwitchDir : 0f;
        float exitDy = (incomingSwitchDir == 0) ? (1f - openEase) * 10f : 0f;
        float exitScale = (incomingSwitchDir == 0) ? (0.98f + 0.02f * openEase) : (0.992f + 0.008f * openEase);

        if (closing) {
            float dur = closingForSwitch ? SWITCH_CLOSE_MS : CLOSE_MS;
            float closeT = SurveyUiKit.clamp01((now - closeStartMs) / dur);
            float closeEase = SurveyUiKit.easeOutCubic(closeT);
            if (closeT >= 1f) {
                if (closingForSwitch) g.fill(0, 0, view.width, view.height, SurveyUiKit.MIST_BG);
                finishCloseNow(pendingAfterClose);
                return;
            }
            if (closingForSwitch) {
                backdropAlpha = 1f;
                contentAlpha *= (1f - closeEase);
                exitDx += -14f * switchOutDir * closeEase;
                exitScale *= (1f - 0.008f * closeEase);
            } else {
                backdropAlpha *= (1f - closeEase);
                contentAlpha *= (float) Math.pow(1f - closeEase, 1.35);
                exitDy += 9f * closeEase;
                exitScale *= (1f - 0.015f * closeEase);
            }
        }

        // 纯色浅雾底平滑淡入（跨页切换时常驻不闪 3D 世界）
        g.fill(0, 0, view.width, view.height, SurveyUiKit.withAlpha(SurveyUiKit.MIST_BG, backdropAlpha));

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

        // 推进所有帧率无关平滑动画（直接驱动扫色，避免双重缓动导致退场发硬）
        for (int i = 0; i < 8; i++) {
            float target = (i == focusedModule) ? 1f : 0f;
            float speed = (target > cardSweep[i]) ? 16f : 12f;
            cardSweep[i] = SurveyUiKit.approach(cardSweep[i], target, speed, dt);

            cardLift[i].setTarget(i == focusedModule ? -2.5f : 0f);
            cardLift[i].step(dt);

            cardPress[i].setTarget(pressedControl == i ? 1f : 0f);
            cardPress[i].step(dt);
        }
        cursorX.step(dt);
        stripAnim = Math.min(1f, stripAnim + (dt * 1000f) / STRIP_FADE_MS);

        boolean hovBtn = !closing && SurveyUiKit.isOver(mouseX, mouseY, enterBtnX, enterBtnY, enterBtnW, enterBtnH);
        boolean hovBack = !closing && inTraining && SurveyUiKit.isOver(mouseX, mouseY, backBtnX, footerY, backBtnW, footerH);
        boolean hovClose = !closing && SurveyUiKit.isOver(mouseX, mouseY, closeBtnX, footerY, closeBtnW, footerH);
        enterBtnHover = SurveyUiKit.approach(enterBtnHover, hovBtn ? 1f : 0f, 15f, dt);
        backHover = SurveyUiKit.approach(backHover, hovBack ? 1f : 0f, 15f, dt);
        closeHover = SurveyUiKit.approach(closeHover, hovClose ? 1f : 0f, 15f, dt);

        enterBtnPress.setTarget(pressedControl == PRESS_ENTER ? 1f : 0f);
        backPress.setTarget(pressedControl == PRESS_BACK ? 1f : 0f);
        closePress.setTarget(pressedControl == PRESS_CLOSE ? 1f : 0f);
        enterBtnPress.step(dt);
        backPress.step(dt);
        closePress.step(dt);

        float finalContentAlpha = contentAlpha;
        float finalExitDx = exitDx;
        float finalExitDy = exitDy;
        float finalExitScale = exitScale;
        float screenCx = view.width * 0.5f;
        float screenCy = view.height * 0.5f;

        SurveyUiKit.withTranslate(g, finalExitDx, finalExitDy, () ->
                SurveyUiKit.withScaleAround(g, screenCx, screenCy, finalExitScale, () -> {
                    // 顶部标题与完成度
                    float topOffset = (incomingSwitchDir == 0 ? (1f - openEase) * 6f : 0f);
                    SurveyUiKit.withTranslate(g, 0f, topOffset, () -> {
                        SurveyUiKit.drawScaledStringAlpha(g, this.font, this.title, contentX, headerY, 1.3f,
                                SurveyUiKit.withAlpha(SurveyUiKit.INK, finalContentAlpha));
                        String countText = completedCount() + " / 8";
                        SurveyUiKit.drawScaledStringAlpha(g, this.font, countText,
                                contentX + contentW - Math.round(this.font.width(countText) * 1.1f),
                                headerY + 2, 1.1f, SurveyUiKit.withAlpha(SurveyUiKit.COBALT, finalContentAlpha));
                    });

                    // 醒目 8 节点步进条（含共享滑移群青游标 + 翠绿轨展开）
                    renderStepper(g, now, finalContentAlpha);

                    // 2x4 极简切角关卡片（错峰落位 + 左→右群青扫色 + 微抬与按压回弹）
                    for (TrainingModule m : TrainingModule.values()) {
                        int i = m.index;
                        float cardT = SurveyUiKit.easeOutQuart(SurveyUiKit.clamp01((now - openMs - i * 22f) / 210f));
                        float dy = (incomingSwitchDir == 0 ? (1f - cardT) * 8f : 0f) + cardLift[i].displayValue();
                        float cardAlpha = finalContentAlpha * cardT;
                        renderModuleCard(g, m, cardX(i), cardY(i), dy, cardAlpha, cardSweep[i], cardPress[i].value());
                    }

                    // 底部单行焦点详情（双向交叉淡入）
                    renderFocusStrip(g, now, finalContentAlpha);

                    // 页脚
                    renderFooter(g, finalContentAlpha);
                }));
    }

    private void renderStepper(GuiGraphics g, long now, float alpha) {
        // 2px 底轨
        g.fill(nodeX[0], stepperY - 1, nodeX[7], stepperY + 1, SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, alpha));

        // 翠绿已完成段从左向右展开（280ms）
        float railT = SurveyUiKit.easeOutCubic(SurveyUiKit.clamp01((now - openMs - 40f) / 280f));
        int totalRailW = nodeX[7] - nodeX[0];
        int maxRevealX = nodeX[0] + Math.round(totalRailW * railT);
        for (int i = 0; i < 7; i++) {
            boolean done = (completedMask & (1 << i)) != 0;
            if (done && nodeX[i] < maxRevealX) {
                int endX = Math.min(nodeX[i + 1], maxRevealX);
                g.fill(nodeX[i], stepperY - 1, endX, stepperY + 1, SurveyUiKit.withAlpha(SurveyUiKit.EMERALD, alpha));
            }
        }

        // 共享滑移群青游标条（26×3px，随焦点弹簧平滑滑动）
        float curX = cursorX.displayValue();
        int curBaseX = (int) Math.floor(curX) - 13;
        float curFracX = curX - (float) Math.floor(curX);
        SurveyUiKit.withTranslate(g, curFracX, 0f, () ->
                g.fill(curBaseX, stepperY + 12, curBaseX + 26, stepperY + 15,
                        SurveyUiKit.withAlpha(SurveyUiKit.COBALT, alpha)));

        for (int i = 0; i < 8; i++) {
            int cx = nodeX[i];
            float sw = SurveyUiKit.clamp01(cardSweep[i]);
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

    private void renderModuleCard(GuiGraphics g, TrainingModule m, int x, int y, float dy,
                                  float alpha, float sweep, float press) {
        if (alpha <= 0.01f) return;
        boolean done = (completedMask & (1 << m.index)) != 0;
        String num = String.format("%02d", m.index + 1);
        float sw = SurveyUiKit.clamp01(sweep);
        float scale = 1f - 0.03f * press;
        float cx = x + cardW * 0.5f;
        float cy = y + cardH * 0.5f;

        SurveyUiKit.withTranslate(g, 0f, dy, () ->
                SurveyUiKit.withScaleAround(g, cx, cy, scale, () -> {
                    SurveyUiKit.fillChamfer(g, x, y, cardW, cardH, 8, SurveyUiKit.withAlpha(SurveyUiKit.MATTE, alpha));

                    // 左→右群青实心扫色（直接用线性衰减值，进退同样丝滑）
                    if (sw > 0.005f) {
                        SurveyUiKit.fillChamferSweep(g, x, y, cardW, cardH, 8, sw,
                                SurveyUiKit.withAlpha(SurveyUiKit.COBALT, alpha));
                    }

                    int numCol = SurveyUiKit.lerpColor(done ? SurveyUiKit.EMERALD : SurveyUiKit.SOFT, 0xFFCDE0FF, sw);
                    SurveyUiKit.drawScaledStringAlpha(g, this.font, num, x + 9, y + 7, 0.85f,
                            SurveyUiKit.withAlpha(numCol, alpha));

                    if (done) {
                        int triCol = SurveyUiKit.lerpColor(SurveyUiKit.EMERALD, 0xFF7BE3B6, sw);
                        SurveyUiKit.fillTopRightTriangle(g, x + cardW, y, 9, SurveyUiKit.withAlpha(triCol, alpha));
                    }

                    String title = SurveyUiKit.ellipsize(this.font, Component.translatable(m.titleKey()).getString(),
                            Math.round((cardW - 18) / 1.22f));
                    int titleCol = SurveyUiKit.lerpColor(SurveyUiKit.INK, SurveyUiKit.WHITE, sw);
                    SurveyUiKit.drawScaledStringAlpha(g, this.font, title, x + 9, y + cardH / 2 - 7, 1.22f,
                            SurveyUiKit.withAlpha(titleCol, alpha));

                    String shortDesc = SurveyUiKit.ellipsize(this.font,
                            Component.translatable("training.lensouls.module." + m.key + ".short").getString(),
                            Math.round((cardW - 28) / 0.90f));
                    int subCol = SurveyUiKit.lerpColor(SurveyUiKit.MUTED, 0xFFD9E6FF, sw);
                    SurveyUiKit.drawScaledStringAlpha(g, this.font, shortDesc, x + 9, y + cardH / 2 + 10, 0.90f,
                            SurveyUiKit.withAlpha(subCol, alpha));

                    if (sw > 0.08f) {
                        float axShift = sw * 3f;
                        SurveyUiKit.withTranslate(g, axShift, 0f, () ->
                                SurveyUiKit.drawScaledStringAlpha(g, this.font, ">>",
                                        x + cardW - 18, y + cardH / 2 + 10, 0.90f,
                                        SurveyUiKit.withAlpha(0xFFE6EFFF, alpha * sw)));
                    }
                }));
    }

    private void renderFocusStrip(GuiGraphics g, long now, float alpha) {
        SurveyUiKit.hLine(g, contentX, contentX + contentW, stripY, SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, alpha));

        // 群青重点线段随焦点切换做克制呼吸脉冲（64..84px）
        float pulse = (float) Math.sin(SurveyUiKit.clamp01(stripAnim) * Math.PI);
        int baseAccent = Math.min(64, contentW / 5);
        int accentW = Math.min(contentW / 4, Math.round(baseAccent + 20f * pulse));
        g.fill(contentX, stripY, contentX + accentW, stripY + 2, SurveyUiKit.withAlpha(SurveyUiKit.COBALT, alpha));

        int maxTextW = Math.max(80, Math.round((enterBtnX - contentX - 16) / 0.95f));
        float stripEase = SurveyUiKit.easeOutCubic(stripAnim);

        if (stripAnim < 0.99f && prevStripModule >= 0 && prevStripModule != focusedModule) {
            TrainingModule prev = TrainingModule.byIndex(prevStripModule);
            float outDx = -6f * stripDir * stripEase;
            float outAlpha = alpha * (1f - stripEase);
            if (outAlpha > 0.03f) {
                drawFocusStripText(g, prev, outDx, maxTextW, outAlpha);
            }
        }

        TrainingModule cur = TrainingModule.byIndex(focusedModule);
        float inDx = 6f * stripDir * (1f - stripEase);
        drawFocusStripText(g, cur, inDx, maxTextW, alpha * stripEase);

        // 主按钮「进入」平滑悬停 + 按压回弹
        int btnCol = SurveyUiKit.lerpColor(SurveyUiKit.COBALT, SurveyUiKit.COBALT_HOVER, enterBtnHover);
        float btnScale = 1f - 0.03f * enterBtnPress.value();
        SurveyUiKit.withScaleAround(g, enterBtnX + enterBtnW * 0.5f, enterBtnY + enterBtnH * 0.5f, btnScale, () -> {
            SurveyUiKit.fillChamfer(g, enterBtnX, enterBtnY, enterBtnW, enterBtnH, 6,
                    SurveyUiKit.withAlpha(btnCol, alpha));
            String btnText = Component.translatable("button.lensouls.training.enter").getString();
            float textScale = 1.15f;
            int tw = Math.round(this.font.width(btnText) * textScale);
            int th = Math.round(8 * textScale);
            SurveyUiKit.drawScaledStringAlpha(g, this.font, btnText,
                    enterBtnX + (enterBtnW - tw) / 2,
                    enterBtnY + (enterBtnH - th) / 2,
                    textScale, SurveyUiKit.withAlpha(SurveyUiKit.WHITE, alpha));
        });
    }

    private void drawFocusStripText(GuiGraphics g, TrainingModule m, float slideX, int maxTextW, float alpha) {
        if (alpha <= 0.03f) return;
        String num = String.format("%02d", m.index + 1);
        String title = Component.translatable(m.titleKey()).getString();
        String desc = Component.translatable(m.descKey()).getString();
        SurveyUiKit.withTranslate(g, slideX, 0f, () -> {
            SurveyUiKit.drawScaledStringAlpha(g, this.font, num + "  " + title, contentX, stripY + 9, 1.18f,
                    SurveyUiKit.withAlpha(SurveyUiKit.INK, alpha));
            SurveyUiKit.drawScaledStringAlpha(g, this.font, SurveyUiKit.ellipsize(this.font, desc, maxTextW),
                    contentX, stripY + 25, 0.95f, SurveyUiKit.withAlpha(SurveyUiKit.MUTED, alpha));
        });
    }

    private void renderFooter(GuiGraphics g, float alpha) {
        SurveyUiKit.drawBackAnchorAnimated(g, this.font, backBtnX, footerY, footerH,
                Component.translatable("button.lensouls.training.return"),
                backHover, backPress.value(), alpha, inTraining);

        int closeBg = SurveyUiKit.lerpColor(SurveyUiKit.RECESS, SurveyUiKit.HAIRLINE, closeHover);
        int closeXCol = SurveyUiKit.lerpColor(SurveyUiKit.INK, SurveyUiKit.CRIMSON, closeHover);
        int closeTxtCol = SurveyUiKit.lerpColor(SurveyUiKit.MUTED, SurveyUiKit.INK, closeHover);
        float cScale = 1f - 0.05f * closePress.value();
        SurveyUiKit.withScaleAround(g, closeBtnX + footerH * 0.5f, footerY + footerH * 0.5f, cScale, () -> {
            g.fill(closeBtnX, footerY, closeBtnX + footerH, footerY + footerH, SurveyUiKit.withAlpha(closeBg, alpha));
            SurveyUiKit.drawCloseX(g, closeBtnX + footerH / 2, footerY + footerH / 2, SurveyUiKit.withAlpha(closeXCol, alpha));
        });
        SurveyUiKit.drawTextAlpha(g, this.font, Component.translatable("gui.lensouls.ui.close"),
                closeBtnX + footerH + 8, footerY + (footerH - 8) / 2, SurveyUiKit.withAlpha(closeTxtCol, alpha));
    }

    private void enterModule(int index) {
        SurveyUiSounds.playConfirm();
        PacketDistributor.sendToServer(new TrainingActionPacket(TrainingActionPacket.ACTION_ENTER_MODULE, index));
        super.onClose();
    }

    @Override
    public boolean mouseClicked(double rawMouseX, double rawMouseY, int button) {
        if (button != 0) return super.mouseClicked(rawMouseX, rawMouseY, button);
        if (closing) return true;
        SurveyUiKit.UiViewport view = ensureViewport();
        double mouseX = view.toVirtualX(rawMouseX);
        double mouseY = view.toVirtualY(rawMouseY);

        if (inTraining && SurveyUiKit.isOver(mouseX, mouseY, backBtnX, footerY, backBtnW, footerH)) {
            pressedControl = PRESS_BACK;
            backPress.impulse(4.5f);
            SurveyUiSounds.playConfirm();
            PacketDistributor.sendToServer(new TrainingActionPacket(TrainingActionPacket.ACTION_RETURN_ORIGIN, 0));
            super.onClose();
            return true;
        }
        if (SurveyUiKit.isOver(mouseX, mouseY, closeBtnX, footerY, closeBtnW, footerH)) {
            pressedControl = PRESS_CLOSE;
            closePress.impulse(4.5f);
            beginClose();
            return true;
        }
        if (SurveyUiKit.isOver(mouseX, mouseY, enterBtnX, enterBtnY, enterBtnW, enterBtnH)) {
            pressedControl = PRESS_ENTER;
            enterBtnPress.impulse(5.0f);
            enterModule(focusedModule);
            return true;
        }
        for (int i = 0; i < 8; i++) {
            if (SurveyUiKit.isOver(mouseX, mouseY, cardX(i), cardY(i), cardW, cardH)) {
                pressedControl = i;
                cardPress[i].impulse(4.8f);
                enterModule(i);
                return true;
            }
            if (SurveyUiKit.isOver(mouseX, mouseY, nodeX[i] - 14, stepperY - 14, 28, 28)) {
                if (focusedModule == i) {
                    enterModule(i);
                } else {
                    setFocus(i);
                    SurveyUiSounds.playTap();
                }
                return true;
            }
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        pressedControl = PRESS_NONE;
        return super.mouseReleased(mouseX, mouseY, button);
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
        if (keyCode == GLFW.GLFW_KEY_DOWN || keyCode == GLFW.GLFW_KEY_UP) {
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

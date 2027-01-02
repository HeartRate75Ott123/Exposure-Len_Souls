package com.plumejade.lensouls.training.client;

import com.plumejade.lensouls.client.ui.SurveyUiKit;
import com.plumejade.lensouls.client.ui.SurveyUiKit.Spring;
import com.plumejade.lensouls.client.ui.SurveyUiSounds;
import com.plumejade.lensouls.training.TrainingActionPacket;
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
 * 教学维度轻量弹窗（进场要点卡 / 过关结算卡）。
 * <p>
 * 白雾测绘风：纯色平涂、单右下切角、微缩浮起弹簧开闭、复选框与按钮平滑微弹、微音效。
 */
@OnlyIn(Dist.CLIENT)
public class TrainingPopupScreen extends Screen {

    public enum Mode {
        BRIEFING,
        COMPLETE
    }

    private static final float OPEN_DURATION_MS = 220f;
    private static final float CLOSE_DURATION_MS = 145f;
    private static final float SWEEP_DURATION_MS = 240f;

    private static final int PRESS_NONE = 0;
    private static final int PRESS_CTA = 1;
    private static final int PRESS_SEC_A = 2;
    private static final int PRESS_SEC_B = 3;
    private static final int PRESS_BACK = 4;
    private static final int PRESS_CLOSE = 5;

    private final Mode mode;
    private final TrainingModule module;
    private final int completedMask;
    private boolean suppressBriefing;

    private final long openMs;
    private long lastFrameMs;
    private boolean closing = false;
    private long closeStartMs = 0L;
    private Runnable pendingAfterClose = null;

    private float ctaHover = 0f;
    private float secHoverA = 0f;
    private float secHoverB = 0f;
    private float backHover = 0f;
    private float closeHover = 0f;
    private float chkHover = 0f;
    private float chkAnim;

    private final Spring ctaPress = Spring.tactile(0f);
    private final Spring secPressA = Spring.tactile(0f);
    private final Spring secPressB = Spring.tactile(0f);
    private final Spring backPress = Spring.tactile(0f);
    private final Spring closePress = Spring.tactile(0f);
    private final Spring completePop = Spring.tactile(1.0f);
    private boolean completePopped = false;
    private int pressedControl = PRESS_NONE;

    // 自适应高清逻辑视口
    private SurveyUiKit.UiViewport vp;

    // 布局参数
    private int cardW, cardH, cardX, cardY;
    private int closeX, closeY, closeSize;
    private int footerY;
    private int chkX, chkY, chkW, chkH;
    private int resetX, resetY, resetW, resetH;
    private int backX, backY, backW, backH;
    private int replayX, replayY, replayW, replayH;
    private int catalogX, catalogY, catalogW, catalogH;
    private int ctaX, ctaY, ctaW, ctaH;

    public TrainingPopupScreen(Mode mode, int moduleIndex, int completedMask, boolean suppressBriefing) {
        super(Component.translatable(TrainingModule.byIndex(moduleIndex).titleKey()));
        this.mode = mode;
        this.module = TrainingModule.byIndex(moduleIndex);
        this.completedMask = completedMask;
        this.suppressBriefing = suppressBriefing;
        this.chkAnim = suppressBriefing ? 1f : 0f;
        this.openMs = Util.getMillis();
        this.lastFrameMs = this.openMs;
        SurveyUiSounds.playOpen();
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
        this.cardW = Math.max(264, Math.min(352, vw - 40));
        this.cardH = (mode == Mode.BRIEFING) ? 190 : 184;
        this.cardX = (vw - cardW) / 2;
        int centerBias = (mode == Mode.BRIEFING) ? 10 : 0;
        this.cardY = Math.max(18, Math.min(vh - cardH - 18, (vh - cardH) / 2 + centerBias));

        this.closeSize = 18;
        this.closeX = cardX + cardW - closeSize - 10;
        this.closeY = cardY + 9;

        this.footerY = cardY + cardH - 30;
        this.ctaH = 22;
        this.ctaY = footerY;

        if (mode == Mode.BRIEFING) {
            this.ctaW = 84;
            this.ctaX = cardX + cardW - 14 - ctaW;
            this.chkX = cardX + 14;
            this.chkY = footerY + 2;
            this.chkH = 18;
            this.chkW = 10 + 5 + this.font.width(Component.translatable("training.lensouls.brief.no_auto")) + 4;

            Component resetLbl = Component.translatable("button.lensouls.training.reset_dummy");
            this.resetW = this.font.width(resetLbl) + 10;
            this.resetH = 18;
            this.resetX = ctaX - resetW - 8;
            this.resetY = footerY + 2;
        } else {
            boolean hasNext = module.index < TrainingModule.values().length - 1;
            Component ctaLbl = hasNext
                    ? Component.translatable("button.lensouls.training.next_module",
                            Component.translatable(TrainingModule.byIndex(module.index + 1).titleKey()))
                    : Component.translatable("button.lensouls.training.return");
            this.ctaW = Math.max(90, Math.min(136, this.font.width(ctaLbl) + 18));
            this.ctaX = cardX + cardW - 14 - ctaW;

            this.backH = 18;
            this.backX = cardX + 14;
            this.backY = footerY + 2;
            Component backLbl = Component.translatable("button.lensouls.training.return");
            this.backW = backH + 8 + this.font.width(backLbl) + 2;

            Component catLbl = Component.translatable("button.lensouls.training.open_catalog");
            this.catalogW = this.font.width(catLbl) + 8;
            this.catalogH = 18;
            this.catalogX = ctaX - catalogW - 6;
            this.catalogY = footerY + 2;

            Component repLbl = Component.translatable("button.lensouls.training.replay");
            this.replayW = this.font.width(repLbl) + 8;
            this.replayH = 18;
            this.replayX = catalogX - replayW - 4;
            this.replayY = footerY + 2;
        }
    }

    private void startClose(Runnable afterClose, boolean silentClose) {
        if (closing) {
            finishCloseNow(afterClose != null ? afterClose : pendingAfterClose);
            return;
        }
        this.closing = true;
        this.closeStartMs = Util.getMillis();
        this.pendingAfterClose = afterClose;
        if (!silentClose) {
            SurveyUiSounds.playClose();
        }
    }

    private void finishCloseNow(Runnable after) {
        this.closing = false;
        this.pendingAfterClose = null;
        if (after != null) {
            after.run();
        }
        super.onClose();
    }

    @Override
    public void onClose() {
        startClose(null, false);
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

        float openT = SurveyUiKit.clamp01((now - openMs) / OPEN_DURATION_MS);
        float openEase = SurveyUiKit.easeOutQuart(openT);
        float sweepEase = SurveyUiKit.easeOutQuart(SurveyUiKit.clamp01((now - openMs) / SWEEP_DURATION_MS));

        float alpha = openEase;
        float slideY = (1f - openEase) * 8f;
        float cardScale = 0.975f + 0.025f * openEase;

        if (closing) {
            float closeT = SurveyUiKit.clamp01((now - closeStartMs) / CLOSE_DURATION_MS);
            float closeEase = SurveyUiKit.easeOutCubic(closeT);
            alpha = (1f - closeEase) * openEase;
            slideY = closeEase * 6f;
            cardScale = 1f - 0.02f * closeEase;
            if (closeT >= 1f) {
                finishCloseNow(pendingAfterClose);
                return;
            }
        }

        // 推进平滑悬停与按压弹簧
        boolean hovCta = !closing && SurveyUiKit.isOver(mouseX, mouseY, ctaX, ctaY, ctaW, ctaH);
        boolean hovClose = !closing && SurveyUiKit.isOver(mouseX, mouseY, closeX, closeY, closeSize, closeSize);
        ctaHover = SurveyUiKit.approach(ctaHover, hovCta ? 1f : 0f, 15f, dt);
        closeHover = SurveyUiKit.approach(closeHover, hovClose ? 1f : 0f, 15f, dt);
        ctaPress.setTarget(pressedControl == PRESS_CTA ? 1f : 0f);
        closePress.setTarget(pressedControl == PRESS_CLOSE ? 1f : 0f);
        secPressA.setTarget(pressedControl == PRESS_SEC_A ? 1f : 0f);
        secPressB.setTarget(pressedControl == PRESS_SEC_B ? 1f : 0f);
        backPress.setTarget(pressedControl == PRESS_BACK ? 1f : 0f);
        ctaPress.step(dt);
        closePress.step(dt);
        secPressA.step(dt);
        secPressB.step(dt);
        backPress.step(dt);

        if (mode == Mode.BRIEFING) {
            boolean hovReset = !closing && SurveyUiKit.isOver(mouseX, mouseY, resetX, resetY, resetW, resetH);
            boolean hovChk = !closing && SurveyUiKit.isOver(mouseX, mouseY, chkX, chkY, chkW, chkH);
            secHoverA = SurveyUiKit.approach(secHoverA, hovReset ? 1f : 0f, 15f, dt);
            chkHover = SurveyUiKit.approach(chkHover, hovChk ? 1f : 0f, 15f, dt);
            chkAnim = SurveyUiKit.approach(chkAnim, suppressBriefing ? 1f : 0f, 18f, dt);
        } else {
            boolean hovBack = !closing && SurveyUiKit.isOver(mouseX, mouseY, backX, backY, backW, backH);
            boolean hovRep = !closing && SurveyUiKit.isOver(mouseX, mouseY, replayX, replayY, replayW, replayH);
            boolean hovCat = !closing && SurveyUiKit.isOver(mouseX, mouseY, catalogX, catalogY, catalogW, catalogH);
            backHover = SurveyUiKit.approach(backHover, hovBack ? 1f : 0f, 15f, dt);
            secHoverA = SurveyUiKit.approach(secHoverA, hovRep ? 1f : 0f, 15f, dt);
            secHoverB = SurveyUiKit.approach(secHoverB, hovCat ? 1f : 0f, 15f, dt);

            // 结算节点在翠绿轨道抵达时轻弹（1.12 -> 1.0）
            float arriveMs = 70f + 260f * (module.index / 7.0f);
            if (!completePopped && (now - openMs) >= arriveMs) {
                completePopped = true;
                completePop.snap(1.12f);
                completePop.setTarget(1.0f);
            }
            completePop.step(dt);
        }

        // 安静冷灰平涂遮罩
        SurveyUiKit.fillMistScrim(g, view.width, view.height, alpha);

        float finalAlpha = alpha;
        float finalCardScale = cardScale;
        float cx = cardX + cardW * 0.5f;
        float cy = cardY + cardH * 0.5f;
        SurveyUiKit.withTranslate(g, 0f, slideY, () ->
                SurveyUiKit.withScaleAround(g, cx, cy, finalCardScale, () ->
                        renderCard(g, now, finalAlpha, sweepEase)));
    }

    private void renderCard(GuiGraphics g, long now, float alpha, float sweepEase) {
        int cy = cardY;
        int accent = (mode == Mode.COMPLETE) ? SurveyUiKit.EMERALD : SurveyUiKit.COBALT;

        // 单张平涂切角主卡片
        SurveyUiKit.fillChamfer(g, cardX, cy, cardW, cardH, 12, SurveyUiKit.withAlpha(SurveyUiKit.MATTE, alpha));
        SurveyUiKit.outlineChamfer(g, cardX, cy, cardW, cardH, 12, SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, alpha), 1);

        // 顶部 2px 实心扫色进度条
        int topBarW = Math.round(cardW * sweepEase);
        if (topBarW > 0) {
            g.fill(cardX, cy, cardX + topBarW, cy + 2, SurveyUiKit.withAlpha(accent, alpha));
        }

        // 顶栏：序号块 + 标题 + 关闭 [×]
        int badgeX = cardX + 14;
        int badgeY = cy + 12;
        g.fill(badgeX, badgeY, badgeX + 24, badgeY + 18, SurveyUiKit.withAlpha(accent, alpha));
        String numStr = String.format("%02d", module.index + 1);
        SurveyUiKit.drawTextAlpha(g, this.font, numStr,
                badgeX + (24 - this.font.width(numStr)) / 2, badgeY + 5,
                SurveyUiKit.withAlpha(SurveyUiKit.WHITE, alpha));

        int titleX = badgeX + 32;
        if (mode == Mode.COMPLETE) {
            SurveyUiKit.drawCheck(g, titleX + 4, badgeY + 9, SurveyUiKit.withAlpha(SurveyUiKit.EMERALD, alpha));
            titleX += 14;
        }
        String title = SurveyUiKit.ellipsize(this.font, Component.translatable(module.titleKey()).getString(),
                cardW - (titleX - cardX) - 34);
        SurveyUiKit.drawScaledStringAlpha(g, this.font, title, titleX, badgeY + 3, 1.15f,
                SurveyUiKit.withAlpha(SurveyUiKit.INK, alpha));

        if (mode == Mode.BRIEFING) {
            SurveyUiKit.fillTopRightTriangle(g, cardX + cardW, cy, 10, SurveyUiKit.withAlpha(accent, alpha));
        } else {
            SurveyUiKit.fillTopRightTriangle(g, cardX + cardW, cy, 10, SurveyUiKit.withAlpha(SurveyUiKit.EMERALD, alpha));
            Component doneBadge = Component.translatable("training.lensouls.complete.badge");
            int bw = this.font.width(doneBadge);
            SurveyUiKit.drawTextAlpha(g, this.font, doneBadge, closeX - bw - 8, badgeY + 5,
                    SurveyUiKit.withAlpha(SurveyUiKit.EMERALD, alpha));
        }

        float cScale = 1f - 0.06f * closePress.value();
        SurveyUiKit.withScaleAround(g, closeX + closeSize * 0.5f, closeY + closeSize * 0.5f, cScale, () -> {
            if (closeHover > 0.02f) {
                g.fill(closeX, closeY, closeX + closeSize, closeY + closeSize,
                        SurveyUiKit.withAlpha(SurveyUiKit.RECESS, alpha * closeHover));
            }
            SurveyUiKit.drawCloseX(g, closeX + closeSize / 2, closeY + closeSize / 2,
                    SurveyUiKit.withAlpha(SurveyUiKit.lerpColor(SurveyUiKit.MUTED, SurveyUiKit.INK, closeHover), alpha));
        });

        SurveyUiKit.hLine(g, cardX + 14, cardX + cardW - 14, cy + 38, SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, alpha));

        if (mode == Mode.BRIEFING) {
            renderBriefingBody(g, now, cy, alpha);
        } else {
            renderCompleteBody(g, now, cy, alpha);
        }
    }

    private void renderBriefingBody(GuiGraphics g, long now, int cy, float alpha) {
        int contentX = cardX + 14;
        int contentW = cardW - 28;

        float sumA = alpha * SurveyUiKit.easeOutCubic(SurveyUiKit.clamp01((now - openMs - 30f) / 180f));
        Component summary = Component.translatable("training.lensouls.brief." + module.key + ".summary");
        int y = cy + 48;
        for (var line : this.font.split(summary, contentW)) {
            int col = SurveyUiKit.withAlpha(SurveyUiKit.INK, sumA);
            if (((col >>> 24) & 0xFF) >= 8) {
                g.drawString(this.font, line, contentX, y, col, false);
            }
            y += 11;
        }

        y = Math.max(y + 6, cy + 74);
        int steps = Math.min(3, module.totalSteps);
        for (int i = 0; i < steps; i++) {
            float delay = 65f + i * 38f;
            float rowT = SurveyUiKit.easeOutCubic(SurveyUiKit.clamp01((now - openMs - delay) / 180f));
            float rowA = alpha * rowT;
            float rxShift = (1f - rowT) * 6f;
            int rowY = y;
            int finalI = i;
            String stepNum = String.format("%02d", i + 1);
            Component stepText = Component.translatable("training.lensouls.brief." + module.key + ".step" + i);
            int wrappedCount = this.font.split(stepText, contentW - 24).size();
            SurveyUiKit.withTranslate(g, rxShift, 0f, () -> {
                SurveyUiKit.drawTextAlpha(g, this.font, stepNum, contentX, rowY,
                        SurveyUiKit.withAlpha(SurveyUiKit.COBALT, rowA));
                int ty = rowY;
                for (var line : this.font.split(stepText, contentW - 24)) {
                    int col = SurveyUiKit.withAlpha(SurveyUiKit.MUTED, rowA);
                    if (((col >>> 24) & 0xFF) >= 8) {
                        g.drawString(this.font, line, contentX + 22, ty, col, false);
                    }
                    ty += 10;
                }
            });
            y = Math.max(y + 18, y + wrappedCount * 10 + 6);
            if (finalI < steps - 1 && y < footerY - 16) {
                SurveyUiKit.hLine(g, contentX, contentX + contentW, y - 3, SurveyUiKit.withAlpha(SurveyUiKit.RECESS, rowA));
            }
        }

        SurveyUiKit.hLine(g, cardX + 14, cardX + cardW - 14, footerY - 8,
                SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, alpha));

        SurveyUiKit.drawCheckboxAnimated(g, this.font, chkX, chkY, chkH,
                Component.translatable("training.lensouls.brief.no_auto"), chkAnim, chkHover, alpha);

        Component resetLbl = Component.translatable("button.lensouls.training.reset_dummy");
        SurveyUiKit.withScaleAround(g, resetX + resetW * 0.5f, resetY + resetH * 0.5f,
                1f - 0.03f * secPressA.value(), () -> {
                    if (secHoverA > 0.02f) {
                        g.fill(resetX, resetY, resetX + resetW, resetY + resetH,
                                SurveyUiKit.withAlpha(SurveyUiKit.RECESS, alpha * secHoverA));
                    }
                    SurveyUiKit.drawTextAlpha(g, this.font, resetLbl,
                            resetX + (resetW - this.font.width(resetLbl)) / 2, resetY + 5,
                            SurveyUiKit.withAlpha(SurveyUiKit.lerpColor(SurveyUiKit.MUTED, SurveyUiKit.INK, secHoverA), alpha));
                });

        int ctaBg = SurveyUiKit.lerpColor(SurveyUiKit.COBALT, SurveyUiKit.COBALT_HOVER, ctaHover);
        SurveyUiKit.withScaleAround(g, ctaX + ctaW * 0.5f, ctaY + ctaH * 0.5f,
                1f - 0.03f * ctaPress.value(), () -> {
                    SurveyUiKit.fillChamfer(g, ctaX, ctaY, ctaW, ctaH, 6, SurveyUiKit.withAlpha(ctaBg, alpha));
                    Component ctaLbl = Component.translatable("button.lensouls.training.start");
                    SurveyUiKit.drawTextAlpha(g, this.font, ctaLbl,
                            ctaX + (ctaW - this.font.width(ctaLbl)) / 2, ctaY + (ctaH - 8) / 2,
                            SurveyUiKit.withAlpha(SurveyUiKit.WHITE, alpha));
                });
    }

    private void renderCompleteBody(GuiGraphics g, long now, int cy, float alpha) {
        int contentX = cardX + 14;
        int contentW = cardW - 28;

        int completedCount = 0;
        for (TrainingModule m : TrainingModule.values()) {
            if ((completedMask & (1 << m.index)) != 0 || m.index == module.index) completedCount++;
        }

        float sumA = alpha * SurveyUiKit.easeOutCubic(SurveyUiKit.clamp01((now - openMs - 30f) / 180f));
        Component summary = Component.translatable("training.lensouls.complete.summary", completedCount, 8);
        SurveyUiKit.drawTextAlpha(g, this.font, summary, contentX, cy + 52,
                SurveyUiKit.withAlpha(SurveyUiKit.INK, sumA));

        // 8 节点横向进度条 + 抵达轻弹
        int railY = cy + 92;
        int railX1 = contentX + 12;
        int railX2 = contentX + contentW - 12;
        float railT = SurveyUiKit.easeOutCubic(SurveyUiKit.clamp01((now - openMs - 70f) / 260f));
        int revealX = railX1 + Math.round((railX2 - railX1) * railT);
        g.fill(railX1, railY - 1, railX2, railY + 1, SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, alpha));
        for (int i = 0; i < 7; i++) {
            int nx1 = railX1 + Math.round((railX2 - railX1) * (i / 7.0f));
            int nx2 = railX1 + Math.round((railX2 - railX1) * ((i + 1) / 7.0f));
            boolean done = (completedMask & (1 << i)) != 0 || i == module.index;
            if (done && nx1 < revealX) {
                g.fill(nx1, railY - 1, Math.min(nx2, revealX), railY + 1,
                        SurveyUiKit.withAlpha(SurveyUiKit.EMERALD, alpha));
            }
        }
        for (int i = 0; i < 8; i++) {
            int cx = railX1 + Math.round((railX2 - railX1) * (i / 7.0f));
            boolean isCurrent = (i == module.index);
            boolean done = (completedMask & (1 << i)) != 0 || isCurrent;
            String num = String.format("%02d", i + 1);
            int w = isCurrent ? 22 : 16;
            int h = isCurrent ? 18 : 14;
            int bx = cx - w / 2;
            int by = railY - h / 2;
            if (isCurrent) {
                float popScale = completePop.value();
                SurveyUiKit.withScaleAround(g, cx, railY, popScale, () -> {
                    SurveyUiKit.fillChamfer(g, bx, by, w, h, 4, SurveyUiKit.withAlpha(SurveyUiKit.EMERALD, alpha));
                    SurveyUiKit.fillTopRightTriangle(g, bx + w, by, 5, SurveyUiKit.withAlpha(0xFF7BE3B6, alpha));
                    SurveyUiKit.drawTextAlpha(g, this.font, num, cx - this.font.width(num) / 2, railY - 4,
                            SurveyUiKit.withAlpha(SurveyUiKit.WHITE, alpha));
                });
            } else {
                g.fill(bx, by, bx + w, by + h,
                        SurveyUiKit.withAlpha(done ? SurveyUiKit.EMERALD : SurveyUiKit.MATTE, alpha));
                if (!done) g.renderOutline(bx, by, w, h, SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, alpha));
                SurveyUiKit.drawTextAlpha(g, this.font, num, cx - this.font.width(num) / 2, railY - 4,
                        SurveyUiKit.withAlpha(done ? SurveyUiKit.WHITE : SurveyUiKit.MUTED, alpha));
            }
        }

        boolean hasNext = module.index < TrainingModule.values().length - 1;
        if (hasNext) {
            TrainingModule next = TrainingModule.byIndex(module.index + 1);
            String preview = SurveyUiKit.ellipsize(this.font,
                    Component.translatable(next.descKey()).getString(), contentW);
            SurveyUiKit.drawTextAlpha(g, this.font, preview, contentX, cy + 122,
                    SurveyUiKit.withAlpha(SurveyUiKit.MUTED, sumA));
        }

        SurveyUiKit.hLine(g, cardX + 14, cardX + cardW - 14, footerY - 8,
                SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, alpha));

        SurveyUiKit.drawBackAnchorAnimated(g, this.font, backX, backY, backH,
                Component.translatable("button.lensouls.training.return"),
                backHover, backPress.value(), alpha, true);

        Component repLbl = Component.translatable("button.lensouls.training.replay");
        SurveyUiKit.withScaleAround(g, replayX + replayW * 0.5f, replayY + replayH * 0.5f,
                1f - 0.03f * secPressA.value(), () -> {
                    if (secHoverA > 0.02f) {
                        g.fill(replayX, replayY, replayX + replayW, replayY + replayH,
                                SurveyUiKit.withAlpha(SurveyUiKit.RECESS, alpha * secHoverA));
                    }
                    SurveyUiKit.drawTextAlpha(g, this.font, repLbl,
                            replayX + (replayW - this.font.width(repLbl)) / 2, replayY + 5,
                            SurveyUiKit.withAlpha(SurveyUiKit.lerpColor(SurveyUiKit.MUTED, SurveyUiKit.INK, secHoverA), alpha));
                });

        Component catLbl = Component.translatable("button.lensouls.training.open_catalog");
        SurveyUiKit.withScaleAround(g, catalogX + catalogW * 0.5f, catalogY + catalogH * 0.5f,
                1f - 0.03f * secPressB.value(), () -> {
                    if (secHoverB > 0.02f) {
                        g.fill(catalogX, catalogY, catalogX + catalogW, catalogY + catalogH,
                                SurveyUiKit.withAlpha(SurveyUiKit.RECESS, alpha * secHoverB));
                    }
                    SurveyUiKit.drawTextAlpha(g, this.font, catLbl,
                            catalogX + (catalogW - this.font.width(catLbl)) / 2, catalogY + 5,
                            SurveyUiKit.withAlpha(SurveyUiKit.lerpColor(SurveyUiKit.MUTED, SurveyUiKit.INK, secHoverB), alpha));
                });

        int ctaBg = SurveyUiKit.lerpColor(SurveyUiKit.COBALT, SurveyUiKit.COBALT_HOVER, ctaHover);
        SurveyUiKit.withScaleAround(g, ctaX + ctaW * 0.5f, ctaY + ctaH * 0.5f,
                1f - 0.03f * ctaPress.value(), () -> {
                    SurveyUiKit.fillChamfer(g, ctaX, ctaY, ctaW, ctaH, 6, SurveyUiKit.withAlpha(ctaBg, alpha));
                    String ctaText = SurveyUiKit.ellipsize(this.font,
                            (hasNext
                                    ? Component.translatable("button.lensouls.training.next_module",
                                            Component.translatable(TrainingModule.byIndex(module.index + 1).titleKey()))
                                    : Component.translatable("button.lensouls.training.return")).getString(),
                            ctaW - 12);
                    SurveyUiKit.drawTextAlpha(g, this.font, ctaText,
                            ctaX + (ctaW - this.font.width(ctaText)) / 2, ctaY + (ctaH - 8) / 2,
                            SurveyUiKit.withAlpha(SurveyUiKit.WHITE, alpha));
                });
    }

    private void confirmPrimary() {
        SurveyUiSounds.playConfirm();
        if (mode == Mode.BRIEFING) {
            startClose(null, true);
        } else {
            finishCloseNow(() -> PacketDistributor.sendToServer(
                    new TrainingActionPacket(TrainingActionPacket.ACTION_NEXT_MODULE, module.index)));
        }
    }

    @Override
    public boolean mouseClicked(double rawMouseX, double rawMouseY, int button) {
        if (button != 0) return super.mouseClicked(rawMouseX, rawMouseY, button);
        SurveyUiKit.UiViewport view = ensureViewport();
        double mouseX = view.toVirtualX(rawMouseX);
        double mouseY = view.toVirtualY(rawMouseY);
        if (SurveyUiKit.isOver(mouseX, mouseY, closeX, closeY, closeSize, closeSize)) {
            pressedControl = PRESS_CLOSE;
            closePress.impulse(4.5f);
            startClose(null, false);
            return true;
        }
        if (SurveyUiKit.isOver(mouseX, mouseY, ctaX, ctaY, ctaW, ctaH)) {
            pressedControl = PRESS_CTA;
            ctaPress.impulse(5.0f);
            confirmPrimary();
            return true;
        }
        if (mode == Mode.BRIEFING) {
            if (SurveyUiKit.isOver(mouseX, mouseY, chkX, chkY, chkW, chkH)) {
                suppressBriefing = !suppressBriefing;
                SurveyUiSounds.playToggle(suppressBriefing);
                TrainingHudOverlay.setSuppressBriefingLocal(suppressBriefing);
                PacketDistributor.sendToServer(new TrainingActionPacket(
                        TrainingActionPacket.ACTION_SET_SUPPRESS_BRIEFING, suppressBriefing ? 1 : 0));
                return true;
            }
            if (SurveyUiKit.isOver(mouseX, mouseY, resetX, resetY, resetW, resetH)) {
                pressedControl = PRESS_SEC_A;
                secPressA.impulse(4.5f);
                SurveyUiSounds.playConfirm();
                finishCloseNow(() -> PacketDistributor.sendToServer(
                        new TrainingActionPacket(TrainingActionPacket.ACTION_RESET_DUMMY, 0)));
                return true;
            }
        } else {
            if (SurveyUiKit.isOver(mouseX, mouseY, backX, backY, backW, backH)) {
                pressedControl = PRESS_BACK;
                backPress.impulse(4.5f);
                SurveyUiSounds.playConfirm();
                finishCloseNow(() -> PacketDistributor.sendToServer(
                        new TrainingActionPacket(TrainingActionPacket.ACTION_RETURN_ORIGIN, 0)));
                return true;
            }
            if (SurveyUiKit.isOver(mouseX, mouseY, replayX, replayY, replayW, replayH)) {
                pressedControl = PRESS_SEC_A;
                secPressA.impulse(4.5f);
                SurveyUiSounds.playConfirm();
                finishCloseNow(() -> PacketDistributor.sendToServer(
                        new TrainingActionPacket(TrainingActionPacket.ACTION_REPLAY_MODULE, module.index)));
                return true;
            }
            if (SurveyUiKit.isOver(mouseX, mouseY, catalogX, catalogY, catalogW, catalogH)) {
                pressedControl = PRESS_SEC_B;
                secPressB.impulse(4.5f);
                SurveyUiSounds.playConfirm();
                finishCloseNow(() -> PacketDistributor.sendToServer(
                        new TrainingActionPacket(TrainingActionPacket.ACTION_OPEN_CATALOG, 0)));
                return true;
            }
        }
        if (!SurveyUiKit.isOver(mouseX, mouseY, cardX, cardY, cardW, cardH)) {
            startClose(null, false);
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
            startClose(null, false);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER || keyCode == GLFW.GLFW_KEY_SPACE) {
            confirmPrimary();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}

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
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.lwjgl.glfw.GLFW;

import java.util.List;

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
    private static final int PREVIEW_LINE_HEIGHT = 10;

    private static final int PRESS_NONE = 0;
    private static final int PRESS_CTA = 1;
    private static final int PRESS_SEC_A = 2;
    private static final int PRESS_SEC_B = 3;
    private static final int PRESS_BACK = 4;
    private static final int PRESS_CLOSE = 5;

    private final Mode mode;
    private final TrainingModule module;
    private final TrainingModule nextModule;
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
    private Component completeActionLabel;
    private static final int TITLE_OFFSET = 29;
    private static final float TITLE_SCALE = 1.15f;
    private List<FormattedCharSequence> currentTitleLines;
    private List<FormattedCharSequence> nextTitleLines = List.of();
    private List<FormattedCharSequence> nextDescriptionLines = List.of();

    public TrainingPopupScreen(Mode mode, int moduleIndex, int completedMask, boolean suppressBriefing) {
        super(Component.translatable(TrainingModule.byIndex(moduleIndex).titleKey()));
        this.mode = mode;
        this.module = TrainingModule.byIndex(moduleIndex);
        this.nextModule = mode == Mode.COMPLETE && module.index + 1 < TrainingModule.values().length
                ? TrainingModule.byIndex(module.index + 1)
                : null;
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
        this.cardW = Math.max(264, Math.min(mode == Mode.COMPLETE ? 380 : 352, vw - 40));
        if (mode == Mode.COMPLETE) {
            Component returnLabel = Component.translatable("button.lensouls.training.return");
            completeActionLabel = nextModule == null ? returnLabel
                    : Component.translatable("button.lensouls.training.next_module");
            backW = 28 + font.width(returnLabel);
            replayW = font.width(Component.translatable("button.lensouls.training.replay")) + 8;
            catalogW = font.width(Component.translatable("button.lensouls.training.open_catalog")) + 8;
            int contentWidth = cardW - 28;
            int leftWidth = nextModule == null ? contentWidth : (contentWidth - 28) * 46 / 100;
            currentTitleLines = splitTitle(module, leftWidth);
            if (nextModule != null) {
                ctaW = contentWidth - leftWidth - 28;
                nextTitleLines = splitTitle(nextModule, ctaW);
                String description = Component.translatable(nextModule.descKey()).getString()
                        .stripTrailing().replaceFirst("[。．.]+$", "");
                nextDescriptionLines = font.split(Component.literal(description), ctaW);
            } else {
                ctaW = Math.max(90, font.width(returnLabel) + 18);
            }
            int titleRows = Math.max(currentTitleLines.size(), nextTitleLines.size());
            boolean wrapActions = nextModule != null && backW + replayW + catalogW + 10 > leftWidth;
            int bodyHeight = Math.max(nextDescriptionLines.size() * PREVIEW_LINE_HEIGHT, wrapActions ? 32 : 10);
            cardH = 104 + (titleRows - 1) * 12 + bodyHeight;
        } else {
            this.cardH = 190;
        }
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
            this.ctaX = cardX + cardW - 14 - ctaW;

            this.backH = 18;
            this.backX = cardX + 14;
            this.backY = footerY + 2;
            this.catalogH = 18;
            this.catalogY = footerY + 2;
            this.replayH = 18;
            this.replayY = footerY + 2;
            if (nextModule == null) {
                replayX = backX;
                catalogX = replayX + replayW + 4;
            } else {
                catalogX = ctaX - 28 - catalogW;
                replayX = catalogX - replayW - 4;
                if (replayX < backX + backW + 6) {
                    replayX = backX;
                    catalogX = replayX + replayW + 4;
                    catalogY = replayY = footerY - 20;
                }
            }
        }
    }

    private List<FormattedCharSequence> splitTitle(TrainingModule entry, int width) {
        // 目录共用的标题带有圈号或英文数字前缀，结算卡用切角标单独显示关号。
        String title = Component.translatable(entry.titleKey()).getString()
                .replaceFirst("^(?:[①-⑳]|[0-9]+[.]) *", "");
        return font.split(Component.literal(title), (int) ((width - TITLE_OFFSET) / TITLE_SCALE));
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
            boolean hovBack = nextModule != null && !closing && SurveyUiKit.isOver(mouseX, mouseY, backX, backY, backW, backH);
            boolean hovRep = !closing && SurveyUiKit.isOver(mouseX, mouseY, replayX, replayY, replayW, replayH);
            boolean hovCat = !closing && SurveyUiKit.isOver(mouseX, mouseY, catalogX, catalogY, catalogW, catalogH);
            backHover = SurveyUiKit.approach(backHover, hovBack ? 1f : 0f, 15f, dt);
            secHoverA = SurveyUiKit.approach(secHoverA, hovRep ? 1f : 0f, 15f, dt);
            secHoverB = SurveyUiKit.approach(secHoverB, hovCat ? 1f : 0f, 15f, dt);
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

        // 单张平涂切角主卡片
        SurveyUiKit.fillChamfer(g, cardX, cy, cardW, cardH, 12, SurveyUiKit.withAlpha(SurveyUiKit.MATTE, alpha));
        SurveyUiKit.outlineChamfer(g, cardX, cy, cardW, cardH, 12, SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, alpha), 1);

        if (mode == Mode.BRIEFING) {
            int topBarW = Math.round(cardW * sweepEase);
            int titleX = cardX + 14;
            int badgeY = cy + 12;
            int color = SurveyUiKit.withAlpha(SurveyUiKit.COBALT, alpha);
            g.fill(cardX, cy, cardX + topBarW, cy + 2, color);
            g.fill(titleX, badgeY, titleX + 24, badgeY + 18, color);
            String numStr = String.format("%02d", module.index + 1);
            SurveyUiKit.drawTextAlpha(g, font, numStr,
                    titleX + (24 - font.width(numStr)) / 2, badgeY + 5,
                    SurveyUiKit.withAlpha(SurveyUiKit.WHITE, alpha));
            String title = SurveyUiKit.ellipsize(font, getTitle().getString(), cardW - 80);
            SurveyUiKit.drawScaledStringAlpha(g, font, title, titleX + 32, badgeY + 3, 1.15f,
                    SurveyUiKit.withAlpha(SurveyUiKit.INK, alpha));
            SurveyUiKit.fillTopRightTriangle(g, cardX + cardW, cy, 10, color);
            SurveyUiKit.hLine(g, cardX + 14, cardX + cardW - 14, cy + 38,
                    SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, alpha));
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

    private void drawModuleTitle(GuiGraphics g, TrainingModule entry, List<FormattedCharSequence> lines,
                                 int x, int y, float alpha) {
        boolean completed = entry == module;
        int fill = completed ? SurveyUiKit.EMERALD : SurveyUiKit.INK;
        int fold = completed ? 0xFF7BE3B6 : SurveyUiKit.MUTED;
        SurveyUiKit.fillChamfer(g, x, y, 22, 18, 4, SurveyUiKit.withAlpha(fill, alpha));
        SurveyUiKit.fillTopRightTriangle(g, x + 22, y, 5, SurveyUiKit.withAlpha(fold, alpha));
        String number = String.format("%02d", entry.index + 1);
        SurveyUiKit.drawTextAlpha(g, font, number, x + (22 - font.width(number)) / 2, y + 5,
                SurveyUiKit.withAlpha(SurveyUiKit.WHITE, alpha));

        int color = SurveyUiKit.withAlpha(SurveyUiKit.INK, alpha);
        if ((color >>> 24) < 8) return;
        g.pose().pushPose();
        g.pose().translate(x + TITLE_OFFSET, y + 4, 0);
        g.pose().scale(TITLE_SCALE, TITLE_SCALE, 1);
        for (int i = 0; i < lines.size(); i++) {
            g.drawString(font, lines.get(i), 0, i * 10, color, false);
        }
        g.pose().popPose();
    }

    private void renderCompleteBody(GuiGraphics g, long now, int cy, float alpha) {
        int completedCount = 0;
        for (TrainingModule entry : TrainingModule.values()) {
            if ((completedMask & (1 << entry.index)) != 0 || entry == module) {
                completedCount++;
            }
        }
        float sumA = alpha * SurveyUiKit.easeOutCubic(SurveyUiKit.clamp01((now - openMs - 30f) / 180f));
        Component summary = Component.translatable("training.lensouls.complete.summary",
                completedCount, TrainingModule.values().length);
        int bodyY = cy + 60 + (Math.max(currentTitleLines.size(), nextTitleLines.size()) - 1) * 12;
        int muted = SurveyUiKit.withAlpha(SurveyUiKit.MUTED, sumA);
        SurveyUiKit.drawTextAlpha(g, font, Component.translatable("training.lensouls.complete.badge"),
                backX, cy + 14, SurveyUiKit.withAlpha(SurveyUiKit.EMERALD, alpha));
        drawModuleTitle(g, module, currentTitleLines, backX, cy + 32, alpha);
        SurveyUiKit.drawTextAlpha(g, font, summary, backX, bodyY, muted);

        if (nextModule != null) {
            SurveyUiKit.vLine(g, ctaX - 14, cy + 14, ctaY + ctaH,
                    SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, alpha));
            SurveyUiKit.drawTextAlpha(g, font, Component.translatable("training.lensouls.complete.next_title"),
                    ctaX, cy + 14, SurveyUiKit.withAlpha(SurveyUiKit.MUTED, alpha));
            drawModuleTitle(g, nextModule, nextTitleLines, ctaX, cy + 32, alpha);
            if ((muted >>> 24) >= 8) {
                for (var line : nextDescriptionLines) {
                    g.drawString(font, line, ctaX, bodyY, muted, false);
                    bodyY += PREVIEW_LINE_HEIGHT;
                }
            }
            SurveyUiKit.drawBackAnchorAnimated(g, font, backX, backY, backH,
                    Component.translatable("button.lensouls.training.return"),
                    backHover, backPress.value(), alpha, true);
        }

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
                    SurveyUiKit.drawTextAlpha(g, this.font, completeActionLabel,
                            ctaX + (ctaW - this.font.width(completeActionLabel)) / 2, ctaY + (ctaH - 8) / 2,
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
            if (nextModule != null && SurveyUiKit.isOver(mouseX, mouseY, backX, backY, backW, backH)) {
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

package com.plumejade.lensouls.training.client;

import com.plumejade.lensouls.client.ui.SurveyUiKit;
import com.plumejade.lensouls.training.TrainingActionPacket;
import com.plumejade.lensouls.training.TrainingDimension.TrainingModule;
import net.minecraft.Util;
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
 * 严格遵循「白雾测绘」反 AI 味规范：纯色平涂、单右下切角、零框套框、零状态胶囊汤、零渐变光晕，
 * 全套开闭淡入淡出与错峰落位动画均可随时打断，绝不拖住玩家操作。
 */
@OnlyIn(Dist.CLIENT)
public class TrainingPopupScreen extends Screen {

    public enum Mode {
        BRIEFING,
        COMPLETE
    }

    private static final float OPEN_DURATION_MS = 220f;
    private static final float CLOSE_DURATION_MS = 150f;
    private static final float SWEEP_DURATION_MS = 240f;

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
        this.openMs = Util.getMillis();
        this.lastFrameMs = this.openMs;
    }

    @Override
    protected void init() {
        super.init();
        computeLayout();
    }

    private void computeLayout() {
        this.cardW = Math.max(264, Math.min(336, this.width - 40));
        this.cardH = (mode == Mode.BRIEFING) ? 186 : 182;
        this.cardX = (this.width - cardW) / 2;
        int centerBias = (mode == Mode.BRIEFING) ? 12 : 0;
        this.cardY = Math.max(18, Math.min(this.height - cardH - 18, (this.height - cardH) / 2 + centerBias));

        this.closeSize = 18;
        this.closeX = cardX + cardW - closeSize - 8;
        this.closeY = cardY + 7;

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

    private void startClose(Runnable afterClose) {
        if (closing) {
            // 二次触发：立刻跳过收尾动画并执行，绝不锁住玩家
            finishCloseNow(afterClose != null ? afterClose : pendingAfterClose);
            return;
        }
        this.closing = true;
        this.closeStartMs = Util.getMillis();
        this.pendingAfterClose = afterClose;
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
        startClose(null);
    }

    @Override
    public void render(@NotNull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        long now = Util.getMillis();
        float dt = Math.min(0.05f, Math.max(0.001f, (now - lastFrameMs) / 1000f));
        lastFrameMs = now;

        float openT = SurveyUiKit.clamp01((now - openMs) / OPEN_DURATION_MS);
        float openEase = SurveyUiKit.easeOutQuart(openT);
        float sweepEase = SurveyUiKit.easeOutQuart(SurveyUiKit.clamp01((now - openMs) / SWEEP_DURATION_MS));

        float alpha = openEase;
        float slideY = (1f - openEase) * 10f;

        if (closing) {
            float closeT = SurveyUiKit.clamp01((now - closeStartMs) / CLOSE_DURATION_MS);
            float closeEase = SurveyUiKit.easeOutCubic(closeT);
            alpha = (1f - closeEase) * openEase;
            slideY = closeEase * 6f;
            if (closeT >= 1f) {
                finishCloseNow(pendingAfterClose);
                return;
            }
        }

        // 平滑按钮悬停态
        boolean hovCta = !closing && SurveyUiKit.isOver(mouseX, mouseY, ctaX, ctaY, ctaW, ctaH);
        ctaHover = SurveyUiKit.approach(ctaHover, hovCta ? 1f : 0f, 14f, dt);

        if (mode == Mode.BRIEFING) {
            boolean hovReset = !closing && SurveyUiKit.isOver(mouseX, mouseY, resetX, resetY, resetW, resetH);
            secHoverA = SurveyUiKit.approach(secHoverA, hovReset ? 1f : 0f, 14f, dt);
        } else {
            boolean hovBack = !closing && SurveyUiKit.isOver(mouseX, mouseY, backX, backY, backW, backH);
            boolean hovRep = !closing && SurveyUiKit.isOver(mouseX, mouseY, replayX, replayY, replayW, replayH);
            boolean hovCat = !closing && SurveyUiKit.isOver(mouseX, mouseY, catalogX, catalogY, catalogW, catalogH);
            backHover = SurveyUiKit.approach(backHover, hovBack ? 1f : 0f, 14f, dt);
            secHoverA = SurveyUiKit.approach(secHoverA, hovRep ? 1f : 0f, 14f, dt);
            secHoverB = SurveyUiKit.approach(secHoverB, hovCat ? 1f : 0f, 14f, dt);
        }

        // 安静冷灰平涂遮罩
        SurveyUiKit.fillMistScrim(g, this.width, this.height, alpha);

        int dy = Math.round(slideY);
        int cy = cardY + dy;
        int accent = (mode == Mode.COMPLETE) ? SurveyUiKit.EMERALD : SurveyUiKit.COBALT;

        // 单张平涂切角主卡片（零框套框、零阴影光晕）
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
            SurveyUiKit.drawCrimsonPip(g, cardX + cardW - 33, badgeY + 7, 3);
        } else {
            Component doneBadge = Component.translatable("training.lensouls.complete.badge");
            int bw = this.font.width(doneBadge);
            SurveyUiKit.drawTextAlpha(g, this.font, doneBadge, closeX - bw - 8, badgeY + 5,
                    SurveyUiKit.withAlpha(SurveyUiKit.EMERALD, alpha));
        }

        boolean hovClose = !closing && SurveyUiKit.isOver(mouseX, mouseY, closeX, closeY, closeSize, closeSize);
        if (hovClose) {
            g.fill(closeX, closeY + dy, closeX + closeSize, closeY + dy + closeSize,
                    SurveyUiKit.withAlpha(SurveyUiKit.RECESS, alpha));
        }
        SurveyUiKit.drawCloseX(g, closeX + closeSize / 2, closeY + dy + closeSize / 2,
                SurveyUiKit.withAlpha(hovClose ? SurveyUiKit.INK : SurveyUiKit.MUTED, alpha));

        // 细分割线
        SurveyUiKit.hLine(g, cardX + 14, cardX + cardW - 14, cy + 38, SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, alpha));

        if (mode == Mode.BRIEFING) {
            renderBriefingBody(g, now, cy, dy, alpha, mouseX, mouseY);
        } else {
            renderCompleteBody(g, now, cy, dy, alpha, mouseX, mouseY);
        }
    }

    private void renderBriefingBody(GuiGraphics g, long now, int cy, int dy, float alpha, int mouseX, int mouseY) {
        int contentX = cardX + 14;
        int contentW = cardW - 28;

        // 1 句核心原理（错峰淡入）
        float sumA = alpha * SurveyUiKit.easeOutCubic(SurveyUiKit.clamp01((now - openMs - 30f) / 180f));
        Component summary = Component.translatable("training.lensouls.brief." + module.key + ".summary");
        int y = cy + 48;
        for (var line : this.font.split(summary, contentW)) {
            if (((SurveyUiKit.withAlpha(SurveyUiKit.INK, sumA) >>> 24) & 0xFF) >= 8) {
                g.drawString(this.font, line, contentX, y, SurveyUiKit.withAlpha(SurveyUiKit.INK, sumA), false);
            }
            y += 11;
        }

        // 2–3 步编号实操行（无内框，只用间距与 1px 淡线）
        y = Math.max(y + 6, cy + 74);
        int steps = Math.min(3, module.totalSteps);
        for (int i = 0; i < steps; i++) {
            float delay = 65f + i * 38f;
            float rowT = SurveyUiKit.easeOutCubic(SurveyUiKit.clamp01((now - openMs - delay) / 180f));
            float rowA = alpha * rowT;
            int rx = contentX + Math.round((1f - rowT) * 6f);
            String stepNum = String.format("%02d", i + 1);
            SurveyUiKit.drawTextAlpha(g, this.font, stepNum, rx, y, SurveyUiKit.withAlpha(SurveyUiKit.COBALT, rowA));
            Component stepText = Component.translatable("training.lensouls.brief." + module.key + ".step" + i);
            int ty = y;
            for (var line : this.font.split(stepText, contentW - 24)) {
                if (((SurveyUiKit.withAlpha(SurveyUiKit.MUTED, rowA) >>> 24) & 0xFF) >= 8) {
                    g.drawString(this.font, line, rx + 22, ty, SurveyUiKit.withAlpha(SurveyUiKit.MUTED, rowA), false);
                }
                ty += 10;
            }
            y = Math.max(y + 18, ty + 6);
            if (i < steps - 1 && y < footerY + dy - 16) {
                SurveyUiKit.hLine(g, contentX, contentX + contentW, y - 3, SurveyUiKit.withAlpha(SurveyUiKit.RECESS, rowA));
            }
        }

        // 底栏分割线
        SurveyUiKit.hLine(g, cardX + 14, cardX + cardW - 14, footerY + dy - 8,
                SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, alpha));

        // 左侧「不再自动弹出」复选框
        boolean hovChk = !closing && SurveyUiKit.isOver(mouseX, mouseY, chkX, chkY, chkW, chkH);
        int boxCol = suppressBriefing ? SurveyUiKit.COBALT : (hovChk ? SurveyUiKit.COBALT : SurveyUiKit.MUTED);
        int by = chkY + dy + (chkH - 10) / 2;
        if (suppressBriefing) {
            g.fill(chkX, by, chkX + 10, by + 10, SurveyUiKit.withAlpha(SurveyUiKit.COBALT, alpha));
            SurveyUiKit.drawCheck(g, chkX + 5, by + 5, SurveyUiKit.withAlpha(SurveyUiKit.WHITE, alpha));
        } else {
            g.fill(chkX, by, chkX + 10, by + 10, SurveyUiKit.withAlpha(SurveyUiKit.MATTE, alpha));
            g.renderOutline(chkX, by, 10, 10, SurveyUiKit.withAlpha(boxCol, alpha));
        }
        SurveyUiKit.drawTextAlpha(g, this.font, Component.translatable("training.lensouls.brief.no_auto"),
                chkX + 15, chkY + dy + 5,
                SurveyUiKit.withAlpha((suppressBriefing || hovChk) ? SurveyUiKit.INK : SurveyUiKit.MUTED, alpha));

        // 中部轻量按钮「重置靶桩」
        Component resetLbl = Component.translatable("button.lensouls.training.reset_dummy");
        if (secHoverA > 0.02f) {
            g.fill(resetX, resetY + dy, resetX + resetW, resetY + dy + resetH,
                    SurveyUiKit.withAlpha(SurveyUiKit.RECESS, alpha * secHoverA));
        }
        SurveyUiKit.drawTextAlpha(g, this.font, resetLbl,
                resetX + (resetW - this.font.width(resetLbl)) / 2, resetY + dy + 5,
                SurveyUiKit.withAlpha(SurveyUiKit.lerpColor(SurveyUiKit.MUTED, SurveyUiKit.INK, secHoverA), alpha));

        // 右侧唯一群青主 CTA「开始演练」
        int ctaBg = SurveyUiKit.lerpColor(SurveyUiKit.COBALT, SurveyUiKit.COBALT_HOVER, ctaHover);
        SurveyUiKit.fillChamfer(g, ctaX, ctaY + dy, ctaW, ctaH, 6, SurveyUiKit.withAlpha(ctaBg, alpha));
        Component ctaLbl = Component.translatable("button.lensouls.training.start");
        SurveyUiKit.drawTextAlpha(g, this.font, ctaLbl,
                ctaX + (ctaW - this.font.width(ctaLbl)) / 2, ctaY + dy + (ctaH - 8) / 2,
                SurveyUiKit.withAlpha(SurveyUiKit.WHITE, alpha));
    }

    private void renderCompleteBody(GuiGraphics g, long now, int cy, int dy, float alpha, int mouseX, int mouseY) {
        int contentX = cardX + 14;
        int contentW = cardW - 28;

        int completedCount = 0;
        for (TrainingModule m : TrainingModule.values()) {
            if ((completedMask & (1 << m.index)) != 0 || m.index == module.index) completedCount++;
        }

        // 简短结算说明
        float sumA = alpha * SurveyUiKit.easeOutCubic(SurveyUiKit.clamp01((now - openMs - 30f) / 180f));
        Component summary = Component.translatable("training.lensouls.complete.summary", completedCount, 8);
        SurveyUiKit.drawTextAlpha(g, this.font, summary, contentX, cy + 52,
                SurveyUiKit.withAlpha(SurveyUiKit.INK, sumA));

        // 8 节点横向极简进度条（无框套框）
        int railY = cy + 92;
        int railX1 = contentX + 12;
        int railX2 = contentX + contentW - 12;
        float railT = SurveyUiKit.easeOutCubic(SurveyUiKit.clamp01((now - openMs - 70f) / 260f));
        g.fill(railX1, railY - 1, railX2, railY + 1, SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, alpha));
        for (int i = 0; i < 7; i++) {
            int nx1 = railX1 + Math.round((railX2 - railX1) * (i / 7.0f));
            int nx2 = railX1 + Math.round((railX2 - railX1) * ((i + 1) / 7.0f));
            boolean done = (completedMask & (1 << i)) != 0 || i == module.index;
            if (done) {
                g.fill(nx1, railY - 1, nx1 + Math.round((nx2 - nx1) * railT), railY + 1,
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
                SurveyUiKit.fillChamfer(g, bx, by, w, h, 4, SurveyUiKit.withAlpha(SurveyUiKit.EMERALD, alpha));
                SurveyUiKit.drawCrimsonPip(g, bx + w - 4, by + 2, 2);
                SurveyUiKit.drawTextAlpha(g, this.font, num, cx - this.font.width(num) / 2, railY - 4,
                        SurveyUiKit.withAlpha(SurveyUiKit.WHITE, alpha));
            } else {
                g.fill(bx, by, bx + w, by + h,
                        SurveyUiKit.withAlpha(done ? SurveyUiKit.EMERALD : SurveyUiKit.MATTE, alpha));
                if (!done) g.renderOutline(bx, by, w, h, SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, alpha));
                SurveyUiKit.drawTextAlpha(g, this.font, num, cx - this.font.width(num) / 2, railY - 4,
                        SurveyUiKit.withAlpha(done ? SurveyUiKit.WHITE : SurveyUiKit.MUTED, alpha));
            }
        }

        // 下一关预告一行（若有）
        boolean hasNext = module.index < TrainingModule.values().length - 1;
        if (hasNext) {
            TrainingModule next = TrainingModule.byIndex(module.index + 1);
            String preview = SurveyUiKit.ellipsize(this.font,
                    Component.translatable(next.descKey()).getString(), contentW);
            SurveyUiKit.drawTextAlpha(g, this.font, preview, contentX, cy + 122,
                    SurveyUiKit.withAlpha(SurveyUiKit.MUTED, sumA));
        }

        // 底栏分割线
        SurveyUiKit.hLine(g, cardX + 14, cardX + cardW - 14, footerY + dy - 8,
                SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, alpha));

        // 左下「[←] 返回原处」锚点
        int sqBg = SurveyUiKit.lerpColor(SurveyUiKit.INK, SurveyUiKit.COBALT, backHover);
        g.fill(backX, backY + dy, backX + backH, backY + dy + backH, SurveyUiKit.withAlpha(sqBg, alpha));
        SurveyUiKit.drawLeftArrow(g, backX + backH / 2, backY + dy + backH / 2,
                SurveyUiKit.withAlpha(SurveyUiKit.WHITE, alpha));
        SurveyUiKit.drawTextAlpha(g, this.font, Component.translatable("button.lensouls.training.return"),
                backX + backH + 8, backY + dy + 5,
                SurveyUiKit.withAlpha(SurveyUiKit.lerpColor(SurveyUiKit.INK, SurveyUiKit.COBALT, backHover), alpha));

        // 中部轻量按钮「再练一次」「打开目录」
        if (secHoverA > 0.02f) {
            g.fill(replayX, replayY + dy, replayX + replayW, replayY + dy + replayH,
                    SurveyUiKit.withAlpha(SurveyUiKit.RECESS, alpha * secHoverA));
        }
        Component repLbl = Component.translatable("button.lensouls.training.replay");
        SurveyUiKit.drawTextAlpha(g, this.font, repLbl,
                replayX + (replayW - this.font.width(repLbl)) / 2, replayY + dy + 5,
                SurveyUiKit.withAlpha(SurveyUiKit.lerpColor(SurveyUiKit.MUTED, SurveyUiKit.INK, secHoverA), alpha));

        if (secHoverB > 0.02f) {
            g.fill(catalogX, catalogY + dy, catalogX + catalogW, catalogY + dy + catalogH,
                    SurveyUiKit.withAlpha(SurveyUiKit.RECESS, alpha * secHoverB));
        }
        Component catLbl = Component.translatable("button.lensouls.training.open_catalog");
        SurveyUiKit.drawTextAlpha(g, this.font, catLbl,
                catalogX + (catalogW - this.font.width(catLbl)) / 2, catalogY + dy + 5,
                SurveyUiKit.withAlpha(SurveyUiKit.lerpColor(SurveyUiKit.MUTED, SurveyUiKit.INK, secHoverB), alpha));

        // 右侧唯一群青主 CTA
        int ctaBg = SurveyUiKit.lerpColor(SurveyUiKit.COBALT, SurveyUiKit.COBALT_HOVER, ctaHover);
        SurveyUiKit.fillChamfer(g, ctaX, ctaY + dy, ctaW, ctaH, 6, SurveyUiKit.withAlpha(ctaBg, alpha));
        String ctaText = SurveyUiKit.ellipsize(this.font,
                (hasNext
                        ? Component.translatable("button.lensouls.training.next_module",
                                Component.translatable(TrainingModule.byIndex(module.index + 1).titleKey()))
                        : Component.translatable("button.lensouls.training.return")).getString(),
                ctaW - 12);
        SurveyUiKit.drawTextAlpha(g, this.font, ctaText,
                ctaX + (ctaW - this.font.width(ctaText)) / 2, ctaY + dy + (ctaH - 8) / 2,
                SurveyUiKit.withAlpha(SurveyUiKit.WHITE, alpha));
    }

    private void confirmPrimary() {
        if (mode == Mode.BRIEFING) {
            startClose(null);
        } else {
            finishCloseNow(() -> PacketDistributor.sendToServer(
                    new TrainingActionPacket(TrainingActionPacket.ACTION_NEXT_MODULE, module.index)));
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);
        if (SurveyUiKit.isOver(mouseX, mouseY, closeX, closeY, closeSize, closeSize)) {
            startClose(null);
            return true;
        }
        if (SurveyUiKit.isOver(mouseX, mouseY, ctaX, ctaY, ctaW, ctaH)) {
            confirmPrimary();
            return true;
        }
        if (mode == Mode.BRIEFING) {
            if (SurveyUiKit.isOver(mouseX, mouseY, chkX, chkY, chkW, chkH)) {
                suppressBriefing = !suppressBriefing;
                TrainingHudOverlay.setSuppressBriefingLocal(suppressBriefing);
                PacketDistributor.sendToServer(new TrainingActionPacket(
                        TrainingActionPacket.ACTION_SET_SUPPRESS_BRIEFING, suppressBriefing ? 1 : 0));
                return true;
            }
            if (SurveyUiKit.isOver(mouseX, mouseY, resetX, resetY, resetW, resetH)) {
                finishCloseNow(() -> PacketDistributor.sendToServer(
                        new TrainingActionPacket(TrainingActionPacket.ACTION_RESET_DUMMY, 0)));
                return true;
            }
        } else {
            if (SurveyUiKit.isOver(mouseX, mouseY, backX, backY, backW, backH)) {
                finishCloseNow(() -> PacketDistributor.sendToServer(
                        new TrainingActionPacket(TrainingActionPacket.ACTION_RETURN_ORIGIN, 0)));
                return true;
            }
            if (SurveyUiKit.isOver(mouseX, mouseY, replayX, replayY, replayW, replayH)) {
                finishCloseNow(() -> PacketDistributor.sendToServer(
                        new TrainingActionPacket(TrainingActionPacket.ACTION_REPLAY_MODULE, module.index)));
                return true;
            }
            if (SurveyUiKit.isOver(mouseX, mouseY, catalogX, catalogY, catalogW, catalogH)) {
                finishCloseNow(() -> PacketDistributor.sendToServer(
                        new TrainingActionPacket(TrainingActionPacket.ACTION_OPEN_CATALOG, 0)));
                return true;
            }
        }
        // 点击卡片外区域轻轻关闭
        if (!SurveyUiKit.isOver(mouseX, mouseY, cardX, cardY, cardW, cardH)) {
            startClose(null);
        }
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            startClose(null);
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

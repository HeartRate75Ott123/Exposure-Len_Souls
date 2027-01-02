package com.plumejade.lensouls.training.client;

import com.plumejade.lensouls.client.ui.SurveyUiKit;
import com.plumejade.lensouls.key.KeyBindings;
import com.plumejade.lensouls.training.TrainingDimension;
import com.plumejade.lensouls.training.TrainingDimension.TrainingModule;
import com.plumejade.lensouls.training.TrainingStatePacket;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

/**
 * 教学维度场内左上角提示条与非阻塞白雾转场幕。
 * <p>
 * 统一接入 {@link SurveyUiKit} 令牌与缓动工具：
 * 进出滑入淡入、步骤文本交叉淡入、进度条缓动、翠绿短闪、以及按关卡按需显示的实况遥测子栏。
 */
@OnlyIn(Dist.CLIENT)
public final class TrainingHudOverlay {

    private static final float TRANSITION_MS = 340f;
    private static final float STEP_CROSSFADE_MS = 200f;
    private static final float COMPLETE_FLASH_MS = 320f;

    private static volatile int completedMask = 0;
    private static volatile int activeModule = -1;
    private static volatile int stepIndex = 0;
    private static volatile int stepTotal = 0;
    private static volatile String stepHintKey = "";
    private static volatile boolean suppressBriefing = false;
    private static volatile float metricA = 0f;
    private static volatile float metricB = 0f;
    private static volatile float metricC = 0f;

    // 延迟弹窗队列（确保先等转场或 ReinforceScreen 关闭再淡入，严格互斥）
    private static volatile TrainingPopupScreen.Mode pendingPopup = null;
    private static volatile long pendingPopupAtMs = 0L;

    // 非阻塞白雾快门转场
    private static volatile long transitionStartMs = -10_000L;

    // 客户端渲染平滑状态
    private static long lastRenderMs = 0L;
    private static float hudAlpha = 0f;
    private static float hudSlide = 1f;
    private static float visualProgress = 0f;
    private static float visualHeight = 46f;
    private static float visualMetricA = 0f;
    private static String renderedHintKey = "";
    private static String prevHintKey = "";
    private static int prevModule = -1;
    private static int prevStepIndex = -1;
    private static long hintChangeMs = 0L;
    private static long flashStartMs = -10_000L;

    private TrainingHudOverlay() {}

    public static void accept(TrainingStatePacket packet) {
        long now = Util.getMillis();
        int oldMod = activeModule;
        int oldStep = stepIndex;

        completedMask = packet.completedMask();
        activeModule = packet.activeModule();
        stepIndex = packet.stepIndex();
        stepTotal = packet.stepTotal();
        stepHintKey = packet.stepHintKey() == null ? "" : packet.stepHintKey();
        metricA = packet.metricA();
        metricB = packet.metricB();
        metricC = packet.metricC();

        int flags = packet.flags();
        suppressBriefing = (flags & TrainingStatePacket.FLAG_SUPPRESS_BRIEFING) != 0;

        if ((flags & TrainingStatePacket.FLAG_TRANSITION_PULSE) != 0) {
            transitionStartMs = now;
        }

        if (activeModule != oldMod) {
            prevHintKey = "";
            renderedHintKey = stepHintKey;
            hintChangeMs = now;
            visualProgress = (stepTotal > 0) ? Math.min(1f, stepIndex / (float) stepTotal) : 0f;
            visualMetricA = metricA;
            prevModule = activeModule;
            prevStepIndex = stepIndex;
        } else if (stepIndex > oldStep) {
            flashStartMs = now;
        }

        if (packet.openCatalog()) {
            pendingPopup = null;
            Minecraft.getInstance().setScreen(new TrainingCatalogScreen(completedMask));
            return;
        }

        if ((flags & TrainingStatePacket.FLAG_JUST_COMPLETED) != 0 && activeModule >= 0) {
            pendingPopup = TrainingPopupScreen.Mode.COMPLETE;
            pendingPopupAtMs = now + 480L;
        } else if ((flags & TrainingStatePacket.FLAG_SHOW_BRIEFING) != 0 && activeModule >= 0) {
            pendingPopup = TrainingPopupScreen.Mode.BRIEFING;
            pendingPopupAtMs = now + 140L;
        }
    }

    public static void setSuppressBriefingLocal(boolean suppress) {
        suppressBriefing = suppress;
    }

    /** H 键手动重开当前关要点卡（与目录页/结算页严格互斥）。 */
    public static void openBriefingPopup() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !TrainingDimension.in(mc.level) || activeModule < 0 || mc.screen != null) return;
        pendingPopup = null;
        mc.setScreen(new TrainingPopupScreen(
                TrainingPopupScreen.Mode.BRIEFING, activeModule, completedMask, suppressBriefing));
    }

    public static void clear() {
        activeModule = -1;
        stepIndex = 0;
        stepTotal = 0;
        stepHintKey = "";
        metricA = 0f;
        metricB = 0f;
        metricC = 0f;
        pendingPopup = null;
        hudAlpha = 0f;
        hudSlide = 1f;
        renderedHintKey = "";
        prevHintKey = "";
        prevModule = -1;
        prevStepIndex = -1;
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;

        long now = Util.getMillis();
        if (lastRenderMs == 0L) lastRenderMs = now;
        float dt = Math.min(0.05f, Math.max(0.001f, (now - lastRenderMs) / 1000f));
        lastRenderMs = now;

        GuiGraphics g = event.getGuiGraphics();

        // 1) 消费延迟弹窗（仅当无其他屏幕打开时弹出，避免打断强化界面或弹窗套弹窗）
        if (pendingPopup != null && activeModule >= 0 && TrainingDimension.in(mc.level)
                && mc.screen == null && now >= pendingPopupAtMs) {
            TrainingPopupScreen.Mode mode = pendingPopup;
            pendingPopup = null;
            mc.setScreen(new TrainingPopupScreen(mode, activeModule, completedMask, suppressBriefing));
        }

        // 2) 非阻塞白雾快门转场幕（置顶绘制，不挡输入）
        renderTransitionCurtain(g, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight(), now);

        if (mc.options.hideGui) return;

        boolean shouldShow = TrainingDimension.in(mc.level) && activeModule >= 0;
        hudAlpha = SurveyUiKit.approach(hudAlpha, shouldShow ? 1f : 0f, shouldShow ? 11f : 14f, dt);
        hudSlide = SurveyUiKit.approach(hudSlide, shouldShow ? 0f : 1f, 11f, dt);

        if (hudAlpha <= 0.02f || activeModule < 0) return;

        TrainingModule m = TrainingModule.byIndex(activeModule);
        if (prevModule != activeModule) {
            prevModule = activeModule;
            renderedHintKey = stepHintKey;
            prevHintKey = "";
            hintChangeMs = now;
            prevStepIndex = stepIndex;
        }
        if (!stepHintKey.equals(renderedHintKey)) {
            prevHintKey = renderedHintKey;
            renderedHintKey = stepHintKey;
            hintChangeMs = now;
            if (stepIndex > prevStepIndex) flashStartMs = now;
            prevStepIndex = stepIndex;
        }

        float targetRatio = stepTotal > 0 ? Math.max(0f, Math.min(1f, stepIndex / (float) stepTotal)) : 0f;
        visualProgress = SurveyUiKit.approach(visualProgress, targetRatio, 10f, dt);
        visualMetricA = SurveyUiKit.approach(visualMetricA, metricA, 12f, dt);

        SurveyUiKit.UiViewport vp = SurveyUiKit.UiViewport.forScreen(mc, 380f);
        vp.run(g, () -> renderHudCard(g, mc, vp, m, now, dt));
    }

    private static void renderHudCard(GuiGraphics g, Minecraft mc, SurveyUiKit.UiViewport vp,
                                      TrainingModule m, long now, float dt) {
        boolean showTelemetry = shouldShowTelemetry(m);
        int indexW = 24;
        int bodyW = 204;
        int totalW = indexW + bodyW;
        int chamfer = 7;

        Component title = Component.translatable(m.titleKey());
        Component curHint = renderedHintKey.isEmpty() ? Component.empty() : Component.translatable(renderedHintKey);
        var curLines = mc.font.split(curHint, bodyW - 18);
        int telemetryH = showTelemetry ? 19 : 0;
        float targetH = Math.max(44, 32 + curLines.size() * 10 + telemetryH);
        visualHeight = SurveyUiKit.approach(visualHeight, targetH, 14f, dt);
        int h = Math.round(visualHeight);

        // 顶部居中定位（让出左上角给目标血条 HUD），进场从顶部轻滑落下
        int x = (vp.width - totalW) / 2;
        int y = 10 - Math.round(SurveyUiKit.easeOutQuart(hudSlide) * 14f);
        int bx = x + indexW;
        boolean done = stepTotal > 0 && stepIndex >= stepTotal;
        float alpha = hudAlpha;

        // 闪光：完成一步时左侧序号块翠绿短闪
        float flashT = SurveyUiKit.clamp01((now - flashStartMs) / COMPLETE_FLASH_MS);
        float flashAmt = (flashT < 1f) ? (1f - SurveyUiKit.easeOutCubic(flashT)) : 0f;
        int accent = done ? SurveyUiKit.EMERALD
                : SurveyUiKit.lerpColor(SurveyUiKit.COBALT, SurveyUiKit.EMERALD, flashAmt * 0.85f);

        // 1) 右侧浅雾白主底（右下切角）
        SurveyUiKit.fillChamfer(g, bx, y, bodyW, h, chamfer,
                SurveyUiKit.withAlpha(0xEEF2F5F9, alpha));

        // 2) 左侧实心序号块（完成时显示对勾）
        g.fill(x, y, bx, y + h, SurveyUiKit.withAlpha(accent, alpha));

        // 3) 矢量切角细边框与中竖分隔线
        int border = SurveyUiKit.withAlpha(0xFF28384D, alpha);
        SurveyUiKit.outlineChamfer(g, x, y, totalW, h, chamfer, border, 1);
        SurveyUiKit.vLine(g, bx, y, y + h, border);

        // 4) 右上贴角 45° 矢量三角标（替代旧版红方块点）
        boolean urgentWarn = (m == TrainingModule.XUYUSHI_PARRY && stepIndex == 1 && metricB > 0.5f)
                || (m == TrainingModule.BARRAGE_STAMINA && stepIndex < stepTotal && visualMetricA < 0.10f);
        int cornerCol = done ? SurveyUiKit.EMERALD : (urgentWarn ? SurveyUiKit.CRIMSON : SurveyUiKit.COBALT);
        SurveyUiKit.fillTopRightTriangle(g, x + totalW - 1, y + 1, 8, SurveyUiKit.withAlpha(cornerCol, alpha));

        // 5) 左侧两位序号（完成态叠加小对勾）
        if (done) {
            SurveyUiKit.drawCheck(g, x + indexW / 2, y + h / 2 - 4, SurveyUiKit.withAlpha(SurveyUiKit.WHITE, alpha));
        }
        String numStr = String.format("%02d", m.index + 1);
        SurveyUiKit.drawTextAlpha(g, mc.font, numStr,
                x + (indexW - mc.font.width(numStr)) / 2, y + (done ? h / 2 + 4 : (h - 8) / 2),
                SurveyUiKit.withAlpha(SurveyUiKit.WHITE, alpha));

        // 6) 标题行 + 进度数字
        String progress = Math.min(stepIndex, stepTotal) + "/" + stepTotal;
        int progW = mc.font.width(progress);
        SurveyUiKit.drawTextAlpha(g, mc.font, title, bx + 8, y + 6, SurveyUiKit.withAlpha(SurveyUiKit.INK, alpha));
        SurveyUiKit.drawTextAlpha(g, mc.font, progress, x + totalW - 12 - progW, y + 6,
                SurveyUiKit.withAlpha(accent, alpha));

        // 7) 步骤提示正文（交叉淡入淡出）
        float crossT = SurveyUiKit.clamp01((now - hintChangeMs) / STEP_CROSSFADE_MS);
        float crossEase = SurveyUiKit.easeOutCubic(crossT);
        if (!prevHintKey.isEmpty() && crossT < 1f) {
            var oldLines = mc.font.split(Component.translatable(prevHintKey), bodyW - 18);
            int oldColor = SurveyUiKit.withAlpha(SurveyUiKit.MUTED, alpha * (1f - crossEase));
            if (((oldColor >>> 24) & 0xFF) >= 8) {
                int oldOff = -Math.round(crossEase * 4f);
                for (int i = 0; i < oldLines.size(); i++) {
                    g.drawString(mc.font, oldLines.get(i), bx + 8, y + 19 + i * 10 + oldOff, oldColor, false);
                }
            }
        }
        int newColor = SurveyUiKit.withAlpha(SurveyUiKit.MUTED, alpha * (prevHintKey.isEmpty() ? 1f : crossEase));
        if (((newColor >>> 24) & 0xFF) >= 8) {
            int newOff = prevHintKey.isEmpty() ? 0 : Math.round((1f - crossEase) * 6f);
            for (int i = 0; i < curLines.size(); i++) {
                g.drawString(mc.font, curLines.get(i), bx + 8, y + 19 + i * 10 + newOff, newColor, false);
            }
        }

        // 8) 关卡专属实况遥测子栏（单轴 1px 细线分隔，零内框）
        if (showTelemetry) {
            int subY = y + h - 25;
            SurveyUiKit.hLine(g, bx + 8, x + totalW - 10, subY, SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, alpha));
            renderTelemetry(g, mc, m, bx + 8, subY + 4, bodyW - 18 - chamfer, alpha);
        }

        // 9) 底部 2px 平滑进度条（避开右下切角）
        int barX = bx + 8;
        int barY = y + h - 6;
        int barW = bodyW - 18 - chamfer;
        g.fill(barX, barY, barX + barW, barY + 2, SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, alpha));
        int fillW = Math.round(barW * SurveyUiKit.clamp01(visualProgress));
        if (fillW > 0) {
            g.fill(barX, barY, barX + fillW, barY + 2, SurveyUiKit.withAlpha(accent, alpha));
        }

        // 10) 卡片下方居中的极简快捷键条（目录 + 要点卡）
        Component footer = Component.translatable("training.lensouls.hud.footer_full",
                KeyBindings.trainingCatalogKeyName(), KeyBindings.trainingGuideKeyName());
        int footW = mc.font.width(footer) + 10;
        int footX = x + (totalW - footW) / 2;
        int footY = y + h + 3;
        g.fill(footX, footY, footX + footW, footY + 12, SurveyUiKit.withAlpha(0xD8141C2B, alpha));
        g.fill(footX, footY, footX + 2, footY + 12, SurveyUiKit.withAlpha(SurveyUiKit.COBALT, alpha));
        SurveyUiKit.drawTextAlpha(g, mc.font, footer, footX + 5, footY + 2,
                SurveyUiKit.withAlpha(0xFFE6ECF3, alpha));
    }

    private static boolean shouldShowTelemetry(TrainingModule m) {
        return switch (m) {
            case TOUGHNESS_GOLD -> visualMetricA > 0.02f || metricA > 0.02f;
            case ELEMENT_SYSTEM -> true;
            case XUYUSHI_PARRY -> stepIndex == 1 && (visualMetricA > 0.01f || metricA > 0.01f);
            case BARRAGE_STAMINA -> stepIndex < stepTotal;
            default -> false;
        };
    }

    private static void renderTelemetry(GuiGraphics g, Minecraft mc, TrainingModule m, int x, int y, int w, float alpha) {
        switch (m) {
            case TOUGHNESS_GOLD -> {
                Component lbl = Component.translatable("training.lensouls.hud.gold_window");
                SurveyUiKit.drawTextAlpha(g, mc.font, lbl, x, y, SurveyUiKit.withAlpha(SurveyUiKit.GOLD, alpha));
                int barX = x + mc.font.width(lbl) + 6;
                int barW = Math.max(24, w - (barX - x));
                g.fill(barX, y + 3, barX + barW, y + 6, SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, alpha));
                int fw = Math.round(barW * SurveyUiKit.clamp01(visualMetricA));
                if (fw > 0) {
                    g.fill(barX, y + 3, barX + fw, y + 6, SurveyUiKit.withAlpha(SurveyUiKit.GOLD, alpha));
                }
            }
            case ELEMENT_SYSTEM -> {
                int colW = Math.max(36, w / 3);
                drawDmgCol(g, mc, x, y, colW, "training.lensouls.hud.dmg_plain", metricA, -1f, alpha, SurveyUiKit.MUTED);
                drawDmgCol(g, mc, x + colW, y, colW, "training.lensouls.hud.dmg_counter", metricB, metricA, alpha, SurveyUiKit.COBALT);
                drawDmgCol(g, mc, x + colW * 2, y, w - colW * 2, "training.lensouls.hud.dmg_suppress", metricC, metricA, alpha, SurveyUiKit.EMERALD);
            }
            case XUYUSHI_PARRY -> {
                boolean urgent = metricB > 0.5f;
                Component lbl = Component.translatable(urgent
                        ? "training.lensouls.hud.parry_now"
                        : "training.lensouls.hud.parry_warn");
                int col = urgent ? SurveyUiKit.CRIMSON : SurveyUiKit.INK;
                SurveyUiKit.drawTextAlpha(g, mc.font, lbl, x, y, SurveyUiKit.withAlpha(col, alpha));
                int barX = x + mc.font.width(lbl) + 6;
                int barW = Math.max(24, w - (barX - x));
                g.fill(barX, y + 3, barX + barW, y + 6, SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, alpha));
                int fw = Math.round(barW * SurveyUiKit.clamp01(visualMetricA));
                if (fw > 0) {
                    g.fill(barX, y + 3, barX + fw, y + 6,
                            SurveyUiKit.withAlpha(urgent ? SurveyUiKit.CRIMSON : SurveyUiKit.COBALT, alpha));
                }
            }
            case BARRAGE_STAMINA -> {
                float r = SurveyUiKit.clamp01(visualMetricA);
                boolean low = r < 0.10f;
                Component lbl = Component.translatable(low
                        ? "training.lensouls.hud.stamina_block"
                        : "training.lensouls.hud.stamina");
                int col = low ? SurveyUiKit.CRIMSON : SurveyUiKit.INK;
                SurveyUiKit.drawTextAlpha(g, mc.font, lbl, x, y, SurveyUiKit.withAlpha(col, alpha));
                int barX = x + mc.font.width(lbl) + 6;
                int barW = Math.max(28, w - (barX - x) - 26);
                g.fill(barX, y + 3, barX + barW, y + 6, SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, alpha));
                int fw = Math.round(barW * r);
                if (fw > 0) {
                    g.fill(barX, y + 3, barX + fw, y + 6,
                            SurveyUiKit.withAlpha(low ? SurveyUiKit.CRIMSON : SurveyUiKit.COBALT, alpha));
                }
                // 10% 硬拦截猩红刻度线
                int tickX = barX + Math.round(barW * 0.10f);
                g.fill(tickX, y + 1, tickX + 1, y + 8, SurveyUiKit.withAlpha(SurveyUiKit.CRIMSON, alpha));
                String pct = Math.round(r * 100f) + "%";
                SurveyUiKit.drawTextAlpha(g, mc.font, pct, barX + barW + 4, y, SurveyUiKit.withAlpha(col, alpha));
            }
            default -> {}
        }
    }

    private static void drawDmgCol(GuiGraphics g, Minecraft mc, int x, int y, int colW,
                                   String labelKey, float val, float base, float alpha, int accent) {
        String lbl = Component.translatable(labelKey).getString();
        String valStr = (val < 0f) ? "--" : String.format("%.1f", val);
        String text = lbl + " " + valStr;
        int color = (val >= 0f) ? accent : SurveyUiKit.SOFT;
        if (val >= 0f && base > 0.05f && val > base * 1.04f) {
            int pct = Math.round((val / base - 1f) * 100f);
            text = lbl + " " + valStr + " (+" + pct + "%)";
        }
        String clipped = SurveyUiKit.ellipsize(mc.font, text, colW - 2);
        SurveyUiKit.drawTextAlpha(g, mc.font, clipped, x, y, SurveyUiKit.withAlpha(color, alpha));
    }

    private static void renderTransitionCurtain(GuiGraphics g, int w, int h, long now) {
        long elapsed = now - transitionStartMs;
        if (elapsed < 0L || elapsed >= (long) TRANSITION_MS) return;
        float t = SurveyUiKit.clamp01(elapsed / TRANSITION_MS);
        float remain = 1f - SurveyUiKit.easeOutQuart(t);
        float alpha = remain * 0.85f;
        if (alpha <= 0.01f) return;
        g.pose().pushPose();
        g.pose().translate(0f, 0f, 450f);
        g.fill(0, 0, w, h, SurveyUiKit.withAlpha(SurveyUiKit.MIST_BG, alpha));
        int lineY = Math.round(h * (0.28f + 0.44f * t));
        g.fill(0, lineY, w, lineY + 1, SurveyUiKit.withAlpha(SurveyUiKit.COBALT, remain * 0.55f));
        g.pose().popPose();
    }
}

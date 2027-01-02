package com.plumejade.lensouls.gacha.client;

import com.plumejade.lensouls.client.ui.SurveyUiKit;
import com.plumejade.lensouls.client.ui.SurveyUiKit.Spring;
import com.plumejade.lensouls.client.ui.SurveyUiSounds;
import com.plumejade.lensouls.gacha.GachaDrawRequestPacket;
import com.plumejade.lensouls.gacha.GachaDrawResultPacket;
import com.plumejade.lensouls.gacha.GachaDrawResultPacket.RolledItem;
import com.plumejade.lensouls.gacha.GachaOpenPacket;
import com.plumejade.lensouls.gacha.GachaOpenPacket.EntrySnapshot;
import com.plumejade.lensouls.gacha.GachaOpenPacket.PoolSnapshot;
import com.plumejade.lensouls.gacha.GachaRarity;
import com.plumejade.lensouls.item.ModItems;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * 补给测绘（动态阶段抽卡）界面 —— 白雾测绘风。
 * <p>
 * 严格遵循 {@code lensouls-survey-ui} 规范并复用 {@link SurveyUiKit} 与 {@link SurveyUiSounds}：
 * <ul>
 *   <li>纯色浅雾底 {@code #F2F5F9}、零渐变、零光晕、零框套框</li>
 *   <li>左栏无框切池（左→右实心群青扫色 + {@code >>} 位移）</li>
 *   <li>中栏奖池物品网格（底缘 2px 品级色条 + 惯性滚动 + 细窄平滑滚动条）</li>
 *   <li>右栏渐进式披露详情 + 史诗/传说双层保底进度条</li>
 *   <li>三态流转：PREVIEW → ROLLING（Arc-Quest 式横向卷轴减速）→ RESULT（单抽/十连错峰揭晓）</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public class GachaSurveyScreen extends Screen {

    private enum Phase { PREVIEW, ROLLING, RESULT }

    private static final float OPEN_MS = 220f;
    private static final float BACKDROP_OPEN_MS = 170f;
    private static final float CLOSE_MS = 150f;
    private static final float ROLL_DURATION_MS = 2350f;
    private static final float RESULT_STAGGER_MS = 45f;
    private static final int ROLL_STRIP_LEN = 56;
    private static final int ROLL_TARGET_IDX = 44;

    private static final int PRESS_NONE = 0;
    private static final int PRESS_SINGLE = 1;
    private static final int PRESS_TEN = 2;
    private static final int PRESS_BACK = 3;
    private static final int PRESS_CLOSE = 4;
    private static final int PRESS_AGAIN = 5;
    private static final int PRESS_RETURN = 6;

    private static final class PoolRuntime {
        final PoolSnapshot snap;
        int epicPity;
        int legendaryPity;
        int totalDraws;

        PoolRuntime(PoolSnapshot snap) {
            this.snap = snap;
            this.epicPity = snap.epicPity();
            this.legendaryPity = snap.legendaryPity();
            this.totalDraws = snap.totalDraws();
        }
    }

    private final int unlockedStage;
    private int tickets;
    private final List<PoolRuntime> pools = new ArrayList<>();
    private final ItemStack ticketIconStack;

    // 状态
    private Phase phase = Phase.PREVIEW;
    private int poolIndex = 0;
    private boolean skipAnim = false;
    private boolean showLocked = false;
    private boolean waitingServer = false;
    private int lastDrawCount = 1;
    private String selectedEntryId = null;
    private String lastHoveredId = null;
    private String hoveredEntryId = null;
    private String toastText = null;
    private int toastColor = SurveyUiKit.CRIMSON;
    private long toastUntilMs = 0L;

    // 动效
    private final long openMs;
    private long lastFrameNanos = 0L;
    private boolean closing = false;
    private long closeStartMs = 0L;
    private String cachedTooltipEntryId = null;
    private List<String> cachedTooltipLines = List.of();
    private final float[] poolSweep;
    private final Spring poolHoverY = Spring.snappy(0f);
    private float poolHoverAlpha = 0f;
    private int lastPoolHoverIdx = -1;
    private boolean poolHoverInit = false;

    private final Map<String, Float> cellHoverMap = new HashMap<>();
    private float detailAnim = 1f;
    private String lastDetailId = null;
    private float gridRefreshAnim = 1f;

    // 惯性滚动
    private float targetScroll = 0f;
    private float visualScroll = 0f;
    private float overscroll = 0f;
    private float sbHoverAnim = 0f;
    private boolean sbDragging = false;
    private double sbGrabOffset = 0;

    // 控件动画
    private float chkSkipAnim = 0f, chkSkipHover = 0f;
    private float chkLockAnim = 0f, chkLockHover = 0f;
    private float singleHover = 0f, tenHover = 0f, backHover = 0f, closeHover = 0f;
    private float againHover = 0f, returnHover = 0f;
    private final Spring singlePress = Spring.tactile(0f);
    private final Spring tenPress = Spring.tactile(0f);
    private final Spring backPress = Spring.tactile(0f);
    private final Spring againPress = Spring.tactile(0f);
    private final Spring returnPress = Spring.tactile(0f);
    private int pressedControl = PRESS_NONE;
    private int lastHoverKey = -1;

    // ROLLING 轨道状态
    private record StripCard(ItemStack stack, GachaRarity rarity, boolean isTarget) {}
    private final List<StripCard> rollStrip = new ArrayList<>();
    private long rollStartMs = 0L;
    private int lastTickCard = -1;
    private RolledItem featuredResult = null;
    private List<RolledItem> resultItems = List.of();
    private long resultStartMs = 0L;

    // 布局参数
    private int margin, contentW;
    private SurveyUiKit.UiViewport vp;
    private int headerY, headerH;
    private int bodyTop, bodyBottom, bodyH;
    private int leftX, leftW, sep1X;
    private int gridX, gridW, sep2X;
    private int rightX, rightW;
    private int footerY, footerH;
    private int chkSkipX, chkSkipW, chkLockX, chkLockW, closeX, closeY;
    private int backX, backW, singleX, singleW, tenX, tenW, btnY, btnH;
    private int cellSize, cellGap, cols;
    private float maxScroll = 0f;
    private int againX, againW, returnX, returnW, resultBtnY, resultBtnH;

    public GachaSurveyScreen(GachaOpenPacket packet) {
        super(Component.translatable("gui.lensouls.gacha.title"));
        this.unlockedStage = Math.max(1, Math.min(5, packet.unlockedStage()));
        this.tickets = Math.max(0, packet.tickets());
        for (PoolSnapshot ps : packet.pools()) {
            this.pools.add(new PoolRuntime(ps));
        }
        this.poolSweep = new float[Math.max(1, pools.size())];
        if (!pools.isEmpty()) this.poolSweep[0] = 1f;
        this.ticketIconStack = new ItemStack(ModItems.GACHA_TICKET.get());
        this.openMs = Util.getMillis();
        this.lastFrameNanos = System.nanoTime();
        selectDefaultEntry();
        SurveyUiSounds.playOpen();
    }

    private PoolRuntime currentPool() {
        if (pools.isEmpty()) return null;
        return pools.get(Math.max(0, Math.min(pools.size() - 1, poolIndex)));
    }

    private List<EntrySnapshot> visibleEntries() {
        PoolRuntime pr = currentPool();
        if (pr == null) return List.of();
        if (showLocked) return pr.snap.entries();
        List<EntrySnapshot> out = new ArrayList<>();
        for (EntrySnapshot e : pr.snap.entries()) {
            if (!e.locked()) out.add(e);
        }
        return out;
    }

    private void selectDefaultEntry() {
        selectedEntryId = null;
        hoveredEntryId = null;
        lastHoveredId = null;
        lastDetailId = null;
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
        this.margin = SurveyUiKit.contentMarginX(vw);
        this.contentW = SurveyUiKit.contentWidth(vw);

        this.headerY = 12;
        this.headerH = 22;
        this.footerH = 24;
        this.footerY = vh - 12 - footerH;
        this.bodyTop = headerY + headerH + 10;
        this.bodyBottom = footerY - 12;
        this.bodyH = Math.max(96, bodyBottom - bodyTop);

        int sepGap = Math.max(14, Math.min(22, contentW / 28));
        this.leftX = margin;
        this.leftW = Math.max(76, Math.min(102, Math.round(contentW * 0.17f)));
        this.sep1X = leftX + leftW + sepGap / 2;

        this.rightW = Math.max(138, Math.min(184, Math.round(contentW * 0.29f)));
        this.rightX = margin + contentW - rightW;
        this.sep2X = rightX - sepGap / 2;

        this.gridX = sep1X + sepGap / 2;
        this.gridW = Math.max(120, (sep2X - sepGap / 2) - gridX);

        this.cellGap = 8;
        int targetCell = gridW >= 240 ? 44 : 36;
        this.cols = Math.max(3, Math.min(6, (gridW + cellGap - 10) / (targetCell + cellGap)));
        this.cellSize = Math.max(30, Math.min(48, (gridW - (cols - 1) * cellGap - 10) / cols));

        // 顶栏右侧无框分段切换按钮与关闭按钮（对齐图鉴 /sx 交互）
        this.closeY = headerY + 3;
        this.closeX = margin + contentW - 16;
        Component lockLabel = Component.translatable("gui.lensouls.gacha.show_locked");
        Component skipLabel = Component.translatable("gui.lensouls.gacha.skip_anim");
        this.chkSkipW = 16 + font.width(skipLabel);
        this.chkSkipX = closeX - 8 - chkSkipW;
        this.chkLockW = 16 + font.width(lockLabel);
        this.chkLockX = chkSkipX - 1 - chkLockW;

        // 底栏
        this.backX = margin;
        this.backW = footerH + 8 + font.width(Component.translatable("gui.lensouls.gacha.back")) + 4;
        this.btnH = 22;
        this.btnY = footerY + 1;
        this.tenW = Math.max(96, font.width(Component.translatable("gui.lensouls.gacha.draw_ten", 10)) + 24);
        this.singleW = Math.max(78, font.width(Component.translatable("gui.lensouls.gacha.draw_one", 1)) + 20);
        this.tenX = margin + contentW - tenW;
        this.singleX = tenX - 8 - singleW;

        // 结算按钮
        this.resultBtnH = 22;
        this.resultBtnY = footerY + 1;
        this.againW = 104;
        this.returnW = 92;
        int totalResBtnW = againW + 10 + returnW;
        this.returnX = (vw - totalResBtnW) / 2;
        this.againX = returnX + returnW + 10;

        recalcScrollBounds();
    }

    private void recalcScrollBounds() {
        List<EntrySnapshot> list = visibleEntries();
        int rows = list.isEmpty() ? 0 : (list.size() + cols - 1) / cols;
        int totalH = rows * (cellSize + cellGap) - (rows > 0 ? cellGap : 0) + 4;
        this.maxScroll = Math.max(0f, totalH - bodyH);
        this.targetScroll = Math.max(0f, Math.min(maxScroll, targetScroll));
        this.visualScroll = Math.max(0f, Math.min(maxScroll, visualScroll));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(@NotNull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // 自定义纯色浅雾底，禁用原版暗色模糊
    }

    public void onDrawResult(GachaDrawResultPacket packet) {
        waitingServer = false;
        this.tickets = Math.max(0, packet.ticketsLeft());
        for (PoolRuntime pr : pools) {
            if (pr.snap.id().equals(packet.poolId())) {
                pr.epicPity = packet.epicPity();
                pr.legendaryPity = packet.legendaryPity();
                pr.totalDraws = packet.totalDraws();
                break;
            }
        }

        if (!packet.ok() || packet.results().isEmpty()) {
            String key = packet.errorKey().isEmpty() ? "message.lensouls.gacha.invalid_request" : packet.errorKey();
            showToast(Component.translatable(key).getString(), SurveyUiKit.CRIMSON);
            SurveyUiSounds.playClose();
            return;
        }

        this.resultItems = packet.results();
        this.featuredResult = resultItems.stream()
                .max(Comparator.comparingInt(RolledItem::rarityOrdinal))
                .orElse(resultItems.get(0));

        if (skipAnim) {
            enterResultPhase();
        } else {
            buildRollStrip();
            this.phase = Phase.ROLLING;
            this.rollStartMs = Util.getMillis();
            this.lastTickCard = -1;
            SurveyUiSounds.playSwitch();
        }
    }

    private void buildRollStrip() {
        rollStrip.clear();
        PoolRuntime pr = currentPool();
        List<EntrySnapshot> candidates = new ArrayList<>();
        if (pr != null) {
            for (EntrySnapshot e : pr.snap.entries()) {
                if (!e.locked() && e.weight() > 0) candidates.add(e);
            }
        }
        Random rng = new Random();
        for (int i = 0; i < ROLL_STRIP_LEN; i++) {
            if (i == ROLL_TARGET_IDX && featuredResult != null) {
                rollStrip.add(new StripCard(
                        featuredResult.stack().copyWithCount(1),
                        GachaRarity.byOrdinalSafe(featuredResult.rarityOrdinal()),
                        true));
            } else if (!candidates.isEmpty()) {
                EntrySnapshot pick = weightedPickPreview(candidates, rng);
                rollStrip.add(new StripCard(
                        pick.previewStack(),
                        GachaRarity.byOrdinalSafe(pick.rarityOrdinal()),
                        false));
            } else if (featuredResult != null) {
                rollStrip.add(new StripCard(
                        featuredResult.stack().copyWithCount(1),
                        GachaRarity.byOrdinalSafe(featuredResult.rarityOrdinal()),
                        false));
            }
        }
    }

    private static EntrySnapshot weightedPickPreview(List<EntrySnapshot> list, Random rng) {
        int sum = 0;
        for (EntrySnapshot e : list) sum += Math.max(1, e.weight());
        int r = rng.nextInt(Math.max(1, sum));
        for (EntrySnapshot e : list) {
            int w = Math.max(1, e.weight());
            if (r < w) return e;
            r -= w;
        }
        return list.get(list.size() - 1);
    }

    private void enterResultPhase() {
        this.phase = Phase.RESULT;
        this.resultStartMs = Util.getMillis();
        GachaRarity top = featuredResult != null ? GachaRarity.byOrdinalSafe(featuredResult.rarityOrdinal()) : GachaRarity.COMMON;
        if (top.level() >= GachaRarity.EPIC.level()) {
            SurveyUiSounds.playConfirm();
        } else {
            SurveyUiSounds.playTap();
        }
    }

    private void showToast(String text, int color) {
        this.toastText = text;
        this.toastColor = color;
        this.toastUntilMs = Util.getMillis() + 2200L;
    }

    private int viewWidth() {
        return vp != null ? vp.width : this.width;
    }

    private int viewHeight() {
        return vp != null ? vp.height : this.height;
    }

    private void beginClose() {
        if (closing) {
            finishCloseNow();
            return;
        }
        closing = true;
        closeStartMs = Util.getMillis();
        SurveyUiSounds.playClose();
    }

    private void finishCloseNow() {
        closing = false;
        super.onClose();
    }

    @Override
    public void onClose() {
        beginClose();
    }

    @Override
    public void render(@NotNull GuiGraphics g, int rawMouseX, int rawMouseY, float partialTick) {
        SurveyUiKit.UiViewport view = ensureViewport();
        int mouseX = view.toVirtualIntX(rawMouseX);
        int mouseY = view.toVirtualIntY(rawMouseY);
        view.run(g, () -> renderInner(g, view, mouseX, mouseY));
    }

    private void renderInner(GuiGraphics g, SurveyUiKit.UiViewport view, int mouseX, int mouseY) {
        long nowNanos = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016f : Math.min(0.05f, Math.max(0.0005f, (nowNanos - lastFrameNanos) / 1.0e9f));
        lastFrameNanos = nowNanos;
        long now = Util.getMillis();

        float openRaw = SurveyUiKit.clamp01((now - openMs) / OPEN_MS);
        float openT = SurveyUiKit.easeOutQuart(openRaw);
        float backdropAlpha = SurveyUiKit.easeOutCubic(SurveyUiKit.clamp01((now - openMs) / BACKDROP_OPEN_MS));
        float contentAlpha = openT;
        float contentDy = (1f - openT) * 10f;
        float contentScale = 0.985f + 0.015f * openT;

        if (closing) {
            float closeRaw = SurveyUiKit.clamp01((now - closeStartMs) / CLOSE_MS);
            float closeEase = SurveyUiKit.easeOutCubic(closeRaw);
            if (closeRaw >= 1f) {
                finishCloseNow();
                return;
            }
            backdropAlpha *= (1f - closeEase);
            contentAlpha *= (float) Math.pow(1f - closeEase, 1.35);
            contentDy += 8f * closeEase;
            contentScale *= (1f - 0.015f * closeEase);
        }

        g.fill(0, 0, view.width, view.height, SurveyUiKit.withAlpha(SurveyUiKit.MIST_BG, backdropAlpha));

        final float fBackdropAlpha = backdropAlpha;
        final float fContentAlpha = contentAlpha;
        final float fContentDy = contentDy;
        final float fContentScale = contentScale;
        final float cx = view.width * 0.5f;
        final float cy = view.height * 0.5f;

        SurveyUiKit.withTranslate(g, 0f, fContentDy, () ->
                SurveyUiKit.withScaleAround(g, cx, cy, fContentScale, () -> {
                    // 边缘极淡星盘装饰弧线（单轴 1px 极淡，无网格无光晕）
                    drawHeader(g, mouseX, mouseY, dt, fContentAlpha);

                    switch (phase) {
                        case PREVIEW -> renderPreview(g, mouseX, mouseY, dt, fContentAlpha);
                        case ROLLING -> renderRolling(g, now, fContentAlpha);
                        case RESULT -> renderResult(g, mouseX, mouseY, dt, now, fContentAlpha);
                    }

                    // 物品图标不吃 vertex alpha，淡入淡出期间用浅雾遮罩柔和融入背景
                    if (fContentAlpha < 0.98f && fBackdropAlpha > 0.02f) {
                        float veilAlpha = (1f - fContentAlpha) * fBackdropAlpha;
                        if (veilAlpha > 0.01f) {
                            g.flush();
                            g.pose().pushPose();
                            g.pose().translate(0f, 0f, 300f);
                            g.fill(0, 0, view.width, view.height, SurveyUiKit.withAlpha(SurveyUiKit.MIST_BG, veilAlpha));
                            g.pose().popPose();
                        }
                    }

                    // 顶部提示条（仅出错或系统反馈时出现，互斥简洁）
                    if (toastText != null && now < toastUntilMs) {
                        float fade = Math.min(1f, (toastUntilMs - now) / 350f) * fContentAlpha;
                        int tw = font.width(toastText) + 18;
                        int tx = (view.width - tw) / 2;
                        int ty = headerY + headerH + 6;
                        g.fill(tx, ty, tx + tw, ty + 16, SurveyUiKit.withAlpha(SurveyUiKit.INK, fade * 0.92f));
                        g.fill(tx, ty, tx + 3, ty + 16, SurveyUiKit.withAlpha(toastColor, fade));
                        SurveyUiKit.drawTextAlpha(g, font, toastText, tx + 9, ty + 4, SurveyUiKit.withAlpha(SurveyUiKit.WHITE, fade));
                    } else if (toastText != null && now >= toastUntilMs) {
                        toastText = null;
                    }
                }));
    }

    private void drawHeader(GuiGraphics g, int mouseX, int mouseY, float dt, float openT) {
        int lineY = headerY + headerH + 2;
        int hx = margin;
        int titleCol = SurveyUiKit.withAlpha(SurveyUiKit.INK, openT);
        SurveyUiKit.drawScaledStringAlpha(g, font, Component.translatable("gui.lensouls.gacha.title"),
                hx, headerY + 3, 1.35f, titleCol);
        int titleW = Math.round(font.width(Component.translatable("gui.lensouls.gacha.title")) * 1.35f);

        // 当前阶段读数（直接紧随中文标题，无多余英文角标）
        int stageX = hx + titleW + 10;
        String stageTxt = "S" + unlockedStage;
        int stW = font.width(stageTxt) + 10;
        g.fill(stageX, headerY + 4, stageX + stW, headerY + 18, SurveyUiKit.withAlpha(SurveyUiKit.INK, openT));
        SurveyUiKit.drawTextAlpha(g, font, stageTxt, stageX + 5, headerY + 7,
                SurveyUiKit.withAlpha(SurveyUiKit.WHITE, openT));

        // 签券图标与余额
        int tkX = stageX + stW + 10;
        if (openT > 0.16f) {
            g.renderItem(ticketIconStack, tkX, headerY + 2);
        }
        String tkTxt = String.valueOf(tickets);
        SurveyUiKit.drawTextAlpha(g, font, tkTxt, tkX + 18, headerY + 7,
                SurveyUiKit.withAlpha(tickets > 0 ? SurveyUiKit.INK : SurveyUiKit.CRIMSON, openT));

        // 仅在预览态显示无边框分段切换按钮组（图鉴 /sx 同款风格）
        if (phase == Phase.PREVIEW) {
            boolean hvLock = SurveyUiKit.isOver(mouseX, mouseY, chkLockX, headerY + 2, chkLockW, 18);
            boolean hvSkip = SurveyUiKit.isOver(mouseX, mouseY, chkSkipX, headerY + 2, chkSkipW, 18);
            chkLockHover = SurveyUiKit.approach(chkLockHover, hvLock ? 1f : 0f, 16f, dt);
            chkSkipHover = SurveyUiKit.approach(chkSkipHover, hvSkip ? 1f : 0f, 16f, dt);
            chkLockAnim = SurveyUiKit.approach(chkLockAnim, showLocked ? 1f : 0f, 16f, dt);
            chkSkipAnim = SurveyUiKit.approach(chkSkipAnim, skipAnim ? 1f : 0f, 16f, dt);

            int segY = headerY + 2;
            int segH = 18;
            g.fill(chkLockX, segY, chkSkipX + chkSkipW, segY + segH, SurveyUiKit.withAlpha(SurveyUiKit.RECESS, openT));
            if (chkLockHover > 0.02f) {
                g.fill(chkLockX, segY, chkLockX + chkLockW, segY + segH,
                        SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, openT * chkLockHover * 0.85f));
            }
            if (chkSkipHover > 0.02f) {
                g.fill(chkSkipX, segY, chkSkipX + chkSkipW, segY + segH,
                        SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, openT * chkSkipHover * 0.85f));
            }
            SurveyUiKit.vLine(g, chkSkipX, segY + 4, segY + segH - 4, SurveyUiKit.withAlpha(0xFFC3CFE0, openT));

            Component lockComp = Component.translatable("gui.lensouls.gacha.show_locked");
            int lockFg = SurveyUiKit.lerpColor(SurveyUiKit.MUTED, SurveyUiKit.COBALT, chkLockAnim);
            lockFg = SurveyUiKit.lerpColor(lockFg, SurveyUiKit.INK, chkLockHover * (1f - chkLockAnim) * 0.7f);
            SurveyUiKit.drawTextAlpha(g, font, lockComp, chkLockX + (chkLockW - font.width(lockComp)) / 2, segY + 5,
                    SurveyUiKit.withAlpha(lockFg, openT));
            if (chkLockAnim > 0.02f) {
                int bw = Math.round((chkLockW - 10) * chkLockAnim);
                int bx = chkLockX + (chkLockW - bw) / 2;
                g.fill(bx, segY + segH - 2, bx + bw, segY + segH, SurveyUiKit.withAlpha(SurveyUiKit.COBALT, openT));
            }

            Component skipComp = Component.translatable("gui.lensouls.gacha.skip_anim");
            int skipFg = SurveyUiKit.lerpColor(SurveyUiKit.MUTED, SurveyUiKit.COBALT, chkSkipAnim);
            skipFg = SurveyUiKit.lerpColor(skipFg, SurveyUiKit.INK, chkSkipHover * (1f - chkSkipAnim) * 0.7f);
            SurveyUiKit.drawTextAlpha(g, font, skipComp, chkSkipX + (chkSkipW - font.width(skipComp)) / 2, segY + 5,
                    SurveyUiKit.withAlpha(skipFg, openT));
            if (chkSkipAnim > 0.02f) {
                int bw = Math.round((chkSkipW - 10) * chkSkipAnim);
                int bx = chkSkipX + (chkSkipW - bw) / 2;
                g.fill(bx, segY + segH - 2, bx + bw, segY + segH, SurveyUiKit.withAlpha(SurveyUiKit.COBALT, openT));
            }
        }

        // 关闭按钮（无框，悬停柔底红叉）
        boolean hvClose = SurveyUiKit.isOver(mouseX, mouseY, closeX - 2, closeY - 2, 20, 20);
        closeHover = SurveyUiKit.approach(closeHover, hvClose ? 1f : 0f, 18f, dt);
        int xCol = SurveyUiKit.lerpColor(SurveyUiKit.INK, SurveyUiKit.CRIMSON, closeHover);
        if (closeHover > 0.02f) {
            g.fill(closeX - 1, closeY - 1, closeX + 15, closeY + 15,
                    SurveyUiKit.withAlpha(SurveyUiKit.RECESS, closeHover * openT));
        }
        SurveyUiKit.drawCloseX(g, closeX + 7, closeY + 7, SurveyUiKit.withAlpha(xCol, openT));

        SurveyUiKit.hLine(g, margin, margin + contentW, lineY, SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, openT));
    }

    private void renderPreview(GuiGraphics g, int mouseX, int mouseY, float dt, float openT) {
        PoolRuntime pr = currentPool();
        if (pr == null) return;

        // 仅保留右侧详单一条极淡分割线，去除三栏后台表格式竖线
        SurveyUiKit.vLine(g, sep2X, bodyTop + 4, bodyBottom - 4, SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, openT * 0.8f));

        // 1. 左栏：无框切池（左→右实心群青扫色 + >>）
        int rowH = 28;
        int rowGap = 6;
        int hovPoolIdx = -1;
        for (int i = 0; i < pools.size(); i++) {
            int ry = bodyTop + i * (rowH + rowGap);
            if (SurveyUiKit.isOver(mouseX, mouseY, leftX, ry, leftW, rowH)) {
                hovPoolIdx = i;
            }
        }
        if (hovPoolIdx >= 0 && hovPoolIdx != lastPoolHoverIdx) {
            SurveyUiSounds.playHover(hovPoolIdx * 0.03f);
            if (!poolHoverInit) {
                poolHoverY.snap(bodyTop + hovPoolIdx * (rowH + rowGap));
                poolHoverInit = true;
            }
        }
        lastPoolHoverIdx = hovPoolIdx;
        if (hovPoolIdx >= 0) {
            poolHoverY.setTarget(bodyTop + hovPoolIdx * (rowH + rowGap));
            poolHoverAlpha = SurveyUiKit.approach(poolHoverAlpha, 1f, 18f, dt);
        } else {
            poolHoverAlpha = SurveyUiKit.approach(poolHoverAlpha, 0f, 14f, dt);
        }
        if (poolHoverAlpha > 0.02f) {
            float hy = poolHoverY.step(dt);
            SurveyUiKit.fillChamfer(g, leftX, Math.round(hy), leftW, rowH, 6,
                    SurveyUiKit.withAlpha(SurveyUiKit.RECESS, poolHoverAlpha * openT));
        }

        for (int i = 0; i < pools.size(); i++) {
            PoolRuntime item = pools.get(i);
            int ry = bodyTop + i * (rowH + rowGap);
            boolean sel = i == poolIndex;
            boolean hv = i == hovPoolIdx;
            poolSweep[i] = SurveyUiKit.approach(poolSweep[i], sel ? 1f : 0f, 16f, dt);
            if (poolSweep[i] > 0.01f) {
                SurveyUiKit.fillChamferSweep(g, leftX, ry, leftW, rowH, 6, poolSweep[i],
                        SurveyUiKit.withAlpha(SurveyUiKit.COBALT, openT));
            }
            int txtCol = SurveyUiKit.lerpColor(hv ? SurveyUiKit.INK : SurveyUiKit.MUTED, SurveyUiKit.WHITE, poolSweep[i]);
            String idxStr = String.format(Locale.ROOT, "%02d", i + 1);
            SurveyUiKit.drawTextAlpha(g, font, idxStr, leftX + 7, ry + 10,
                    SurveyUiKit.withAlpha(sel ? 0xFFB8CEFC : SurveyUiKit.SOFT, openT));
            String title = Component.translatable(item.snap.titleKey()).getString();
            SurveyUiKit.drawTextAlpha(g, font, SurveyUiKit.ellipsize(font, title, leftW - 36),
                    leftX + 24, ry + 10, SurveyUiKit.withAlpha(txtCol, openT));
            if (sel || hv) {
                int shift = Math.round(3f * Math.max(poolSweep[i], hv ? 0.6f : 0f));
                SurveyUiKit.drawTextAlpha(g, font, ">>", leftX + leftW - 16 + shift, ry + 10,
                        SurveyUiKit.withAlpha(txtCol, openT * (sel ? 1f : 0.6f)));
            }
        }

        // 左栏底部极简池统计
        int unlockedCount = 0;
        for (EntrySnapshot e : pr.snap.entries()) if (!e.locked()) unlockedCount++;
        String poolStat = unlockedCount + " / " + pr.snap.entries().size();
        SurveyUiKit.drawTextAlpha(g, font, poolStat, leftX + 2, bodyBottom - 10,
                SurveyUiKit.withAlpha(SurveyUiKit.SOFT, openT));

        // 2. 中栏：奖池物品网格（惯性滚动）
        List<EntrySnapshot> list = visibleEntries();
        targetScroll = Math.max(0f, Math.min(maxScroll, targetScroll));
        if (sbDragging) {
            visualScroll = targetScroll;
            overscroll = 0f;
        } else {
            if (Math.abs(overscroll) > 0.05f) {
                overscroll = SurveyUiKit.approach(overscroll, 0f, 16f, dt);
            } else {
                overscroll = 0f;
            }
            visualScroll = SurveyUiKit.approach(visualScroll, targetScroll, 18f, dt);
        }
        gridRefreshAnim = SurveyUiKit.approach(gridRefreshAnim, 1f, 12f, dt);

        hoveredEntryId = null;
        SurveyUiKit.enableScissor(g, gridX, bodyTop, gridX + gridW, bodyBottom);
        float scrollOff = visualScroll + overscroll;
        for (int i = 0; i < list.size(); i++) {
            EntrySnapshot e = list.get(i);
            int col = i % cols;
            int row = i / cols;
            int cx = gridX + col * (cellSize + cellGap);
            float rawY = bodyTop + 2 + row * (cellSize + cellGap) - scrollOff;
            if (rawY + cellSize < bodyTop - 4 || rawY > bodyBottom + 4) continue;

            boolean hv = !sbDragging
                    && SurveyUiKit.isOver(mouseX, mouseY, gridX, bodyTop, gridW - 8, bodyH)
                    && mouseX >= cx && mouseX < cx + cellSize
                    && mouseY >= rawY && mouseY < rawY + cellSize;
            if (hv) {
                hoveredEntryId = e.id();
                lastHoveredId = e.id();
            }
            float hAnim = SurveyUiKit.approach(cellHoverMap.getOrDefault(e.id(), 0f), hv ? 1f : 0f, 16f, dt);
            cellHoverMap.put(e.id(), hAnim);

            GachaRarity rarity = GachaRarity.byOrdinalSafe(e.rarityOrdinal());
            int restBg = e.locked() ? SurveyUiKit.RECESS : SurveyUiKit.MATTE;
            int hovBg = e.locked()
                    ? SurveyUiKit.lerpColor(SurveyUiKit.RECESS, SurveyUiKit.HAIRLINE, 0.72f)
                    : SurveyUiKit.lerpColor(SurveyUiKit.HAIRLINE, rarity.softBg(), 0.42f);
            int bg = SurveyUiKit.lerpColor(restBg, hovBg, hAnim);
            float drawFY = rawY - 1.5f * hAnim;
            int dy = (int) Math.floor(drawFY);
            float fracY = drawFY - dy;
            float cellAlpha = openT * gridRefreshAnim;

            SurveyUiKit.withTranslate(g, 0f, fracY, () -> {
                // 纯无框陈列格 + 悬停丝滑底色浮现（图鉴 /sx 同款，零固定蓝框、零悬停白框）
                g.fill(cx, dy, cx + cellSize, dy + cellSize, SurveyUiKit.withAlpha(bg, cellAlpha));
                int barCol = e.locked() ? SurveyUiKit.SOFT : rarity.color();
                int barH = hv ? 3 : 2;
                g.fill(cx, dy + cellSize - barH, cx + cellSize, dy + cellSize, SurveyUiKit.withAlpha(barCol, cellAlpha * (0.72f + 0.28f * hAnim)));

                // 放大居中渲染真实物品图标
                if (cellAlpha > 0.16f) {
                    float iconScale = cellSize >= 42 ? 1.32f : 1.15f;
                    float icx = cx + cellSize * 0.5f;
                    float icy = dy + (cellSize - 2) * 0.5f;
                    SurveyUiKit.withScaleAround(g, icx, icy, iconScale, () ->
                            g.renderItem(e.previewStack(), cx + (cellSize - 16) / 2, dy + (cellSize - 16) / 2 - 1));
                }

                // 未解锁条目右上角极简阶段标识（仅异常态贴标）
                if (e.locked()) {
                    String tag = "S" + e.minStage();
                    SurveyUiKit.drawScaledStringAlpha(g, font, tag, cx + cellSize - Math.round(font.width(tag) * 0.72f) - 2,
                            dy + 2, 0.72f, SurveyUiKit.withAlpha(SurveyUiKit.MUTED, openT));
                } else if (e.maxCount() > 1) {
                    String cnt = e.minCount() == e.maxCount() ? String.valueOf(e.minCount()) : e.maxCount() + "";
                    SurveyUiKit.drawScaledStringAlpha(g, font, cnt, cx + cellSize - Math.round(font.width(cnt) * 0.72f) - 2,
                            dy + cellSize - 9, 0.72f, SurveyUiKit.withAlpha(SurveyUiKit.MUTED, openT));
                }
            });
        }
        g.disableScissor();

        // 细窄平滑滚动条
        boolean sbHot = maxScroll > 0f && SurveyUiKit.isOver(mouseX, mouseY, gridX + gridW - 8, bodyTop, 12, bodyH);
        sbHoverAnim = SurveyUiKit.approach(sbHoverAnim, (sbHot || sbDragging) ? 1f : 0f, 16f, dt);
        float vpRatio = maxScroll <= 0f ? 1f : (float) bodyH / (bodyH + maxScroll);
        SurveyUiKit.drawScrollbarSmooth(g, gridX + gridW - 4, bodyTop, bodyH, 4f,
                sbHoverAnim, visualScroll, maxScroll, overscroll, vpRatio, openT);

        // 3. 右栏：池说明 + 双层保底 + 当前聚焦物品详情（渐进式披露）
        drawRightDetail(g, pr, list, dt, openT);

        // 4. 底栏：返回锚点 + 单抽 / 十连按钮
        drawFooterPreview(g, pr, mouseX, mouseY, dt, openT);
    }

    private void drawRightDetail(GuiGraphics g, PoolRuntime pr, List<EntrySnapshot> list, float dt, float openT) {
        int rx = rightX;
        int ry = bodyTop;

        // 池说明
        String desc = Component.translatable(pr.snap.subtitleKey()).getString();
        SurveyUiKit.drawTextAlpha(g, font, SurveyUiKit.ellipsize(font, desc, rightW),
                rx, ry, SurveyUiKit.withAlpha(SurveyUiKit.MUTED, openT));
        ry += 14;

        // 双层保底读数（干净纯色进度条）
        if (pr.snap.epicThreshold() > 0) {
            String epLabel = Component.translatable("gui.lensouls.gacha.pity_epic").getString();
            String epNum = pr.epicPity + " / " + pr.snap.epicThreshold();
            SurveyUiKit.drawTextAlpha(g, font, epLabel, rx, ry, SurveyUiKit.withAlpha(SurveyUiKit.INK, openT));
            SurveyUiKit.drawTextAlpha(g, font, epNum, rx + rightW - font.width(epNum), ry,
                    SurveyUiKit.withAlpha(GachaRarity.EPIC.color(), openT));
            ry += 10;
            SurveyUiKit.drawProgressBar(g, rx, ry, rightW, 3,
                    (float) pr.epicPity / Math.max(1, pr.snap.epicThreshold()),
                    SurveyUiKit.HAIRLINE, GachaRarity.EPIC.color());
            ry += 8;
        }
        if (pr.snap.legendaryThreshold() > 0) {
            String lgLabel = Component.translatable("gui.lensouls.gacha.pity_legendary").getString();
            String lgNum = pr.legendaryPity + " / " + pr.snap.legendaryThreshold();
            SurveyUiKit.drawTextAlpha(g, font, lgLabel, rx, ry, SurveyUiKit.withAlpha(SurveyUiKit.INK, openT));
            SurveyUiKit.drawTextAlpha(g, font, lgNum, rx + rightW - font.width(lgNum), ry,
                    SurveyUiKit.withAlpha(GachaRarity.LEGENDARY.color(), openT));
            ry += 10;
            SurveyUiKit.drawProgressBar(g, rx, ry, rightW, 3,
                    (float) pr.legendaryPity / Math.max(1, pr.snap.legendaryThreshold()),
                    SurveyUiKit.HAIRLINE, GachaRarity.LEGENDARY.color());
            ry += 10;
        }

        SurveyUiKit.hLine(g, rx, rx + rightW, ry, SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, openT));
        ry += 10;

        String focusId = hoveredEntryId != null ? hoveredEntryId : (selectedEntryId != null ? selectedEntryId : lastHoveredId);
        if (focusId != null && !focusId.equals(lastDetailId)) {
            lastDetailId = focusId;
            detailAnim = 0f;
        }
        detailAnim = SurveyUiKit.approach(detailAnim, 1f, 16f, dt);
        EntrySnapshot focus = null;
        for (EntrySnapshot e : list) {
            if (e.id().equals(focusId)) {
                focus = e;
                break;
            }
        }
        if (focus == null && !list.isEmpty()) focus = list.get(0);
        if (focus == null) return;

        float da = SurveyUiKit.easeOutCubic(detailAnim) * openT;
        int dyOffset = Math.round((1f - SurveyUiKit.easeOutCubic(detailAnim)) * 4f);
        int dy = ry + dyOffset;
        GachaRarity rarity = GachaRarity.byOrdinalSafe(focus.rarityOrdinal());

        // 图标 + 名称 + 品级（无边框留白布局）
        g.fill(rx, dy, rx + 32, dy + 32, SurveyUiKit.withAlpha(focus.locked() ? SurveyUiKit.RECESS : rarity.softBg(), da));
        g.fill(rx, dy + 30, rx + 32, dy + 32, SurveyUiKit.withAlpha(focus.locked() ? SurveyUiKit.SOFT : rarity.color(), da));
        EntrySnapshot finalFocus = focus;
        final int iconY = dy + 7;
        if (da > 0.16f) {
            SurveyUiKit.withScaleAround(g, rx + 16f, dy + 15f, 1.35f, () ->
                    g.renderItem(finalFocus.previewStack(), rx + 8, iconY));
        }

        String itemName = focus.previewStack().getHoverName().getString();
        SurveyUiKit.drawTextAlpha(g, font, SurveyUiKit.ellipsize(font, itemName, rightW - 40),
                rx + 38, dy + 5, SurveyUiKit.withAlpha(SurveyUiKit.INK, da));
        String rarityText = Component.translatable(rarity.langKey()).getString();
        SurveyUiKit.drawTextAlpha(g, font, rarityText, rx + 38, dy + 18,
                SurveyUiKit.withAlpha(focus.locked() ? SurveyUiKit.MUTED : rarity.color(), da));
        dy += 40;

        // 单行紧凑摘要（去网页参数表感）
        String qtyStr = focus.minCount() == focus.maxCount()
                ? "x" + focus.minCount()
                : focus.minCount() + "-" + focus.maxCount();
        String stageRange = focus.minStage() == focus.maxStage()
                ? "S" + focus.minStage()
                : "S" + focus.minStage() + "-S" + focus.maxStage();
        String meta = focus.locked()
                ? Component.translatable("gui.lensouls.gacha.unlock_at", focus.minStage()).getString() + "  ·  " + qtyStr
                : String.format(Locale.ROOT, "%.2f%%", focus.chancePct()) + "  ·  " + qtyStr + "  ·  " + stageRange;
        SurveyUiKit.drawTextAlpha(g, font, SurveyUiKit.ellipsize(font, meta, rightW),
                rx, dy, SurveyUiKit.withAlpha(focus.locked() ? SurveyUiKit.CRIMSON : SurveyUiKit.INK, da));
        dy += 16;

        // 简要物品 tooltip 摘录（最多 4 行，防文字墙，按条目 ID 缓存避免每帧全模组重算）
        if (!focus.id().equals(cachedTooltipEntryId)) {
            cachedTooltipEntryId = focus.id();
            List<String> extracted = new ArrayList<>(4);
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.player != null) {
                List<Component> lines = focus.previewStack().getTooltipLines(
                        Item.TooltipContext.of(mc.level), mc.player, TooltipFlag.NORMAL);
                for (int i = 1; i < lines.size() && extracted.size() < 4; i++) {
                    String line = lines.get(i).getString().trim();
                    if (!line.isEmpty()) extracted.add(line);
                }
            }
            cachedTooltipLines = extracted;
        }
        for (String line : cachedTooltipLines) {
            if (dy >= bodyBottom - 10) break;
            SurveyUiKit.drawTextAlpha(g, font, SurveyUiKit.ellipsize(font, line, rightW),
                    rx, dy, SurveyUiKit.withAlpha(SurveyUiKit.MUTED, da));
            dy += 10;
        }
    }

    private void drawDetailRow(GuiGraphics g, int x, int y, int w, String k, String v, int valCol, float alpha) {
        SurveyUiKit.drawTextAlpha(g, font, k, x, y, SurveyUiKit.withAlpha(SurveyUiKit.SOFT, alpha));
        SurveyUiKit.drawTextAlpha(g, font, v, x + w - font.width(v), y, SurveyUiKit.withAlpha(valCol, alpha));
    }

    private void drawFooterPreview(GuiGraphics g, PoolRuntime pr, int mouseX, int mouseY, float dt, float openT) {
        SurveyUiKit.hLine(g, margin, margin + contentW, footerY - 6, SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, openT));

        boolean hvBack = SurveyUiKit.isOver(mouseX, mouseY, backX, footerY, backW, footerH);
        backHover = SurveyUiKit.approach(backHover, hvBack ? 1f : 0f, 16f, dt);
        float bp = backPress.step(dt);
        SurveyUiKit.drawBackAnchorAnimated(g, font, backX, footerY, footerH,
                Component.translatable("gui.lensouls.gacha.back"), backHover, bp, openT, true);

        boolean canOne = !waitingServer && tickets >= pr.snap.singleCost();
        boolean canTen = !waitingServer && tickets >= pr.snap.tenCost();
        boolean oneIsPrimary = !canTen && canOne;

        boolean hvOne = SurveyUiKit.isOver(mouseX, mouseY, singleX, btnY, singleW, btnH);
        boolean hvTen = SurveyUiKit.isOver(mouseX, mouseY, tenX, btnY, tenW, btnH);
        singleHover = SurveyUiKit.approach(singleHover, hvOne && canOne ? 1f : 0f, 18f, dt);
        tenHover = SurveyUiKit.approach(tenHover, hvTen && canTen ? 1f : 0f, 18f, dt);
        float sp = singlePress.step(dt);
        float tp = tenPress.step(dt);

        int hoverKey = (hvOne && canOne) ? 1 : ((hvTen && canTen) ? 2 : (hvBack ? 3 : -1));
        if (hoverKey >= 0 && hoverKey != lastHoverKey) {
            SurveyUiSounds.playHover(hoverKey * 0.02f);
        }
        lastHoverKey = hoverKey;

        drawActionButton(g, singleX, btnY, singleW, btnH,
                Component.translatable("gui.lensouls.gacha.draw_one", pr.snap.singleCost()).getString(),
                oneIsPrimary, canOne, singleHover, sp, openT);
        drawActionButton(g, tenX, btnY, tenW, btnH,
                Component.translatable("gui.lensouls.gacha.draw_ten", pr.snap.tenCost()).getString(),
                !oneIsPrimary && canTen, canTen, tenHover, tp, openT);
    }

    private void drawActionButton(GuiGraphics g, int x, int y, int w, int h,
                                  String label, boolean primary, boolean enabled,
                                  float hover, float press, float alpha) {
        int bg;
        int fg;
        if (!enabled) {
            bg = SurveyUiKit.RECESS;
            fg = SurveyUiKit.SOFT;
        } else if (primary) {
            bg = SurveyUiKit.lerpColor(SurveyUiKit.COBALT, SurveyUiKit.COBALT_HOVER, hover);
            fg = SurveyUiKit.WHITE;
        } else {
            // 次按钮无边框，对齐图鉴 /sx 悬停浮现底色风格
            bg = SurveyUiKit.lerpColor(SurveyUiKit.RECESS, SurveyUiKit.HAIRLINE, hover);
            fg = SurveyUiKit.lerpColor(SurveyUiKit.INK, SurveyUiKit.COBALT, hover);
        }

        float scale = 1f - 0.03f * press;
        SurveyUiKit.withScaleAround(g, x + w * 0.5f, y + h * 0.5f, scale, () -> {
            if (primary) {
                SurveyUiKit.fillChamfer(g, x, y, w, h, 6, SurveyUiKit.withAlpha(bg, alpha));
            } else {
                g.fill(x, y, x + w, y + h, SurveyUiKit.withAlpha(bg, alpha));
            }
            int tx = x + (w - font.width(label)) / 2;
            SurveyUiKit.drawTextAlpha(g, font, label, tx, y + (h - 8) / 2, SurveyUiKit.withAlpha(fg, alpha));
        });
    }

    // ===== ROLLING：Arc-Quest 式横向卷轴减速轨道 =====

    private void renderRolling(GuiGraphics g, long now, float openT) {
        float elapsed = Math.max(0f, now - rollStartMs);
        float t = Math.min(1f, elapsed / ROLL_DURATION_MS);
        float eased = 1f - (float) Math.pow(1f - t, 4.0);

        int cardW = 54;
        int cardH = 68;
        int cardGap = 6;
        int stride = cardW + cardGap;
        int cx = viewWidth() / 2;
        int cy = viewHeight() / 2;
        int trackTop = cy - 48;
        int trackH = 96;

        // 纯色浅轨道底与上下 1px 细线
        g.fill(margin, trackTop, margin + contentW, trackTop + trackH, SurveyUiKit.MATTE);
        SurveyUiKit.hLine(g, margin, margin + contentW, trackTop, SurveyUiKit.HAIRLINE);
        SurveyUiKit.hLine(g, margin, margin + contentW, trackTop + trackH, SurveyUiKit.HAIRLINE);

        double startScroll = -cx + cardW / 2.0;
        double stopScroll = ROLL_TARGET_IDX * stride - cx + cardW / 2.0;
        double scrollX = startScroll + (stopScroll - startScroll) * eased;

        int currentIdx = (int) Math.floor((scrollX + cx) / stride);
        if (currentIdx != lastTickCard && t < 0.995f && currentIdx >= 0) {
            lastTickCard = currentIdx;
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.getSoundManager() != null) {
                float pitch = 1.25f - 0.42f * t;
                float vol = 0.22f + 0.14f * t;
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), pitch, vol));
            }
        }

        SurveyUiKit.enableScissor(g, margin, trackTop + 1, margin + contentW, trackTop + trackH);
        for (int i = 0; i < rollStrip.size(); i++) {
            StripCard card = rollStrip.get(i);
            double drawX = i * stride - scrollX;
            if (drawX + cardW < margin - 8 || drawX > margin + contentW + 8) continue;

            float distCenter = (float) Math.abs((drawX + cardW * 0.5) - cx);
            float pop = Math.max(0f, 1f - distCenter / (cardW * 1.4f));
            float scale = 1f + pop * 0.08f;
            int ix = (int) Math.round(drawX);
            int iy = cy - cardH / 2;

            SurveyUiKit.withScaleAround(g, (float) (drawX + cardW * 0.5), cy, scale, () -> {
                SurveyUiKit.fillChamfer(g, ix, iy, cardW, cardH, 6, card.rarity().softBg());
                g.fill(ix, iy + cardH - 3, ix + cardW, iy + cardH, card.rarity().color());
                if (pop > 0.6f || card.rarity().level() >= GachaRarity.EPIC.level()) {
                    SurveyUiKit.outlineChamfer(g, ix, iy, cardW, cardH, 6, card.rarity().color(), 1);
                }
                SurveyUiKit.withScaleAround(g, ix + cardW * 0.5f, iy + 27f, 1.45f, () ->
                        g.renderItem(card.stack(), ix + (cardW - 16) / 2, iy + 19));
                String name = SurveyUiKit.ellipsize(font, card.stack().getHoverName().getString(), cardW - 6);
                SurveyUiKit.drawScaledStringAlpha(g, font, name,
                        ix + (cardW - Math.round(font.width(name) * 0.72f)) / 2, iy + 50,
                        0.72f, SurveyUiKit.INK);
            });
        }
        g.disableScissor();

        // 中轴群青校准指针
        SurveyUiKit.vLine(g, cx, trackTop - 8, trackTop + trackH + 8, SurveyUiKit.COBALT);
        g.fill(cx - 3, trackTop - 8, cx + 4, trackTop - 4, SurveyUiKit.COBALT);
        g.fill(cx - 3, trackTop + trackH + 4, cx + 4, trackTop + trackH + 8, SurveyUiKit.COBALT);

        String hint = Component.translatable("gui.lensouls.gacha.roll_skip_hint").getString();
        SurveyUiKit.drawTextAlpha(g, font, hint, (viewWidth() - font.width(hint)) / 2, trackTop + trackH + 18,
                SurveyUiKit.withAlpha(SurveyUiKit.SOFT, openT));

        if (elapsed >= ROLL_DURATION_MS + 420f) {
            enterResultPhase();
        }
    }

    // ===== RESULT：单抽居中 / 十连 2×5 错峰弹入 =====

    private void renderResult(GuiGraphics g, int mouseX, int mouseY, float dt, long now, float openT) {
        float elapsed = Math.max(0f, now - resultStartMs);

        if (resultItems.size() == 1) {
            RolledItem r = resultItems.get(0);
            float p = SurveyUiKit.easeOutQuart(Math.min(1f, elapsed / 220f));
            float scale = 0.88f + 0.12f * p;
            int cw = 132;
            int ch = 128;
            int cx = (viewWidth() - cw) / 2;
            int cy = (viewHeight() - ch) / 2 - 8;
            GachaRarity rarity = GachaRarity.byOrdinalSafe(r.rarityOrdinal());

            SurveyUiKit.withScaleAround(g, cx + cw * 0.5f, cy + ch * 0.5f, scale, () -> {
                SurveyUiKit.fillChamfer(g, cx, cy, cw, ch, 12, SurveyUiKit.withAlpha(SurveyUiKit.MATTE, p));
                SurveyUiKit.outlineChamfer(g, cx, cy, cw, ch, 12, SurveyUiKit.withAlpha(rarity.color(), p), 2);
                if (rarity.level() >= GachaRarity.EPIC.level()) {
                    SurveyUiKit.fillTopRightTriangle(g, cx + cw, cy, 16, SurveyUiKit.withAlpha(rarity.color(), p));
                }
                g.fill(cx, cy + ch - 4, cx + cw, cy + ch, SurveyUiKit.withAlpha(rarity.color(), p));

                SurveyUiKit.withScaleAround(g, cx + cw * 0.5f, cy + 44f, 2.0f, () ->
                        g.renderItem(r.stack(), cx + (cw - 16) / 2, cy + 36));

                String name = SurveyUiKit.ellipsize(font, r.stack().getHoverName().getString(), cw - 16);
                SurveyUiKit.drawTextAlpha(g, font, name, cx + (cw - font.width(name)) / 2, cy + 78,
                        SurveyUiKit.withAlpha(SurveyUiKit.INK, p));
                String sub = Component.translatable(rarity.langKey()).getString() + "  x" + r.count();
                SurveyUiKit.drawTextAlpha(g, font, sub, cx + (cw - font.width(sub)) / 2, cy + 93,
                        SurveyUiKit.withAlpha(rarity.color(), p));

                if (r.pityKind() > 0) {
                    String pityKey = r.pityKind() == 2
                            ? "gui.lensouls.gacha.pity_hit_legendary"
                            : "gui.lensouls.gacha.pity_hit_epic";
                    String pt = Component.translatable(pityKey).getString();
                    SurveyUiKit.drawTextAlpha(g, font, pt, cx + (cw - font.width(pt)) / 2, cy + 109,
                            SurveyUiKit.withAlpha(SurveyUiKit.GOLD, p));
                }
            });
        } else {
            // 2×5 十连结算阵列
            int rCols = 5;
            int gap = 8;
            int cw = Math.max(58, Math.min(78, (contentW - gap * (rCols - 1)) / rCols));
            int ch = 76;
            int totalW = rCols * cw + (rCols - 1) * gap;
            int totalH = 2 * ch + gap;
            int startX = (viewWidth() - totalW) / 2;
            int startY = (viewHeight() - totalH) / 2 - 8;

            for (int i = 0; i < resultItems.size(); i++) {
                RolledItem r = resultItems.get(i);
                int col = i % rCols;
                int row = i / rCols;
                int cx = startX + col * (cw + gap);
                int cy = startY + row * (ch + gap);

                float local = (elapsed - i * RESULT_STAGGER_MS) / 180f;
                if (local <= 0f) continue;
                float p = SurveyUiKit.easeOutQuart(Math.min(1f, local));
                float dy = (1f - p) * 8f;
                GachaRarity rarity = GachaRarity.byOrdinalSafe(r.rarityOrdinal());

                SurveyUiKit.withTranslate(g, 0f, dy, () -> {
                    SurveyUiKit.fillChamfer(g, cx, cy, cw, ch, 7,
                            SurveyUiKit.withAlpha(rarity.level() >= GachaRarity.EPIC.level() ? rarity.softBg() : SurveyUiKit.MATTE, p));
                    g.fill(cx, cy + ch - 3, cx + cw, cy + ch, SurveyUiKit.withAlpha(rarity.color(), p));
                    if (rarity.level() >= GachaRarity.EPIC.level()) {
                        SurveyUiKit.outlineChamfer(g, cx, cy, cw, ch, 7, SurveyUiKit.withAlpha(rarity.color(), p), 1);
                        SurveyUiKit.fillTopRightTriangle(g, cx + cw, cy, 10, SurveyUiKit.withAlpha(rarity.color(), p));
                    }
                    SurveyUiKit.withScaleAround(g, cx + cw * 0.5f, cy + 27f, 1.3f, () ->
                            g.renderItem(r.stack(), cx + (cw - 16) / 2, cy + 19));
                    String name = SurveyUiKit.ellipsize(font, r.stack().getHoverName().getString(), cw - 8);
                    SurveyUiKit.drawScaledStringAlpha(g, font, name,
                            cx + (cw - Math.round(font.width(name) * 0.72f)) / 2, cy + 48,
                            0.72f, SurveyUiKit.withAlpha(SurveyUiKit.INK, p));
                    String cnt = r.pityKind() > 0
                            ? Component.translatable("gui.lensouls.gacha.pity_tag").getString() + " x" + r.count()
                            : "x" + r.count();
                    SurveyUiKit.drawScaledStringAlpha(g, font, cnt,
                            cx + (cw - Math.round(font.width(cnt) * 0.72f)) / 2, cy + 60,
                            0.72f, SurveyUiKit.withAlpha(rarity.color(), p));
                });
            }
        }

        // 结算底部按钮
        SurveyUiKit.hLine(g, margin, margin + contentW, footerY - 6, SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, openT));
        PoolRuntime pr = currentPool();
        int needCost = pr == null ? 1 : (lastDrawCount == 10 ? pr.snap.tenCost() : pr.snap.singleCost());
        boolean canAgain = pr != null && !waitingServer && tickets >= needCost;

        boolean hvRet = SurveyUiKit.isOver(mouseX, mouseY, returnX, resultBtnY, returnW, resultBtnH);
        boolean hvAg = SurveyUiKit.isOver(mouseX, mouseY, againX, resultBtnY, againW, resultBtnH);
        returnHover = SurveyUiKit.approach(returnHover, hvRet ? 1f : 0f, 18f, dt);
        againHover = SurveyUiKit.approach(againHover, hvAg && canAgain ? 1f : 0f, 18f, dt);
        float rp = returnPress.step(dt);
        float ap = againPress.step(dt);

        drawActionButton(g, returnX, resultBtnY, returnW, resultBtnH,
                Component.translatable("gui.lensouls.gacha.return_pool").getString(),
                false, true, returnHover, rp, openT);
        drawActionButton(g, againX, resultBtnY, againW, resultBtnH,
                Component.translatable("gui.lensouls.gacha.draw_again", lastDrawCount).getString(),
                canAgain, canAgain, againHover, ap, openT);
    }

    // ===== 输入交互 =====

    @Override
    public boolean mouseClicked(double rawMouseX, double rawMouseY, int button) {
        if (button != 0) return super.mouseClicked(rawMouseX, rawMouseY, button);
        if (closing) return true;
        SurveyUiKit.UiViewport view = ensureViewport();
        double mouseX = view.toVirtualX(rawMouseX);
        double mouseY = view.toVirtualY(rawMouseY);

        if (SurveyUiKit.isOver(mouseX, mouseY, closeX - 2, closeY - 2, 20, 20)) {
            pressedControl = PRESS_CLOSE;
            beginClose();
            return true;
        }

        if (phase == Phase.ROLLING) {
            enterResultPhase();
            return true;
        }

        if (phase == Phase.RESULT) {
            if (SurveyUiKit.isOver(mouseX, mouseY, returnX, resultBtnY, returnW, resultBtnH)) {
                pressedControl = PRESS_RETURN;
                returnPress.impulse(12f);
                SurveyUiSounds.playTap();
                phase = Phase.PREVIEW;
                return true;
            }
            if (SurveyUiKit.isOver(mouseX, mouseY, againX, resultBtnY, againW, resultBtnH)) {
                pressedControl = PRESS_AGAIN;
                againPress.impulse(12f);
                requestDraw(lastDrawCount);
                return true;
            }
            return true;
        }

        // PREVIEW 交互
        if (SurveyUiKit.isOver(mouseX, mouseY, backX, footerY, backW, footerH)) {
            pressedControl = PRESS_BACK;
            backPress.impulse(12f);
            beginClose();
            return true;
        }

        if (SurveyUiKit.isOver(mouseX, mouseY, chkLockX, headerY + 1, chkLockW, headerH)) {
            showLocked = !showLocked;
            recalcScrollBounds();
            selectDefaultEntry();
            gridRefreshAnim = 0f;
            SurveyUiSounds.playToggle(showLocked);
            return true;
        }

        if (SurveyUiKit.isOver(mouseX, mouseY, chkSkipX, headerY + 1, chkSkipW, headerH)) {
            skipAnim = !skipAnim;
            SurveyUiSounds.playToggle(skipAnim);
            return true;
        }

        // 切池
        int rowH = 28;
        int rowGap = 6;
        for (int i = 0; i < pools.size(); i++) {
            int ry = bodyTop + i * (rowH + rowGap);
            if (SurveyUiKit.isOver(mouseX, mouseY, leftX, ry, leftW, rowH)) {
                if (poolIndex != i) {
                    poolIndex = i;
                    targetScroll = 0f;
                    visualScroll = 0f;
                    cachedTooltipEntryId = null;
                    recalcScrollBounds();
                    selectDefaultEntry();
                    gridRefreshAnim = 0f;
                    SurveyUiSounds.playSwitch();
                }
                return true;
            }
        }

        // 滚动条拖拽
        if (maxScroll > 0f && SurveyUiKit.isOver(mouseX, mouseY, gridX + gridW - 8, bodyTop, 12, bodyH)) {
            sbDragging = true;
            overscroll = 0f;
            float vpRatio = (float) bodyH / (bodyH + maxScroll);
            SurveyUiKit.ScrollbarMetrics m = SurveyUiKit.scrollbarMetrics(bodyTop, bodyH, visualScroll, maxScroll, 0f, vpRatio);
            if (mouseY >= m.thumbY() && mouseY <= m.thumbY() + m.thumbH()) {
                sbGrabOffset = mouseY - m.thumbY();
            } else {
                sbGrabOffset = m.thumbH() * 0.5;
                float ratio = m.travel() > 0f ? (float) ((mouseY - bodyTop - sbGrabOffset) / m.travel()) : 0f;
                targetScroll = Math.max(0f, Math.min(maxScroll, ratio * maxScroll));
                visualScroll = targetScroll;
            }
            return true;
        }

        // 网格点选
        if (hoveredEntryId != null) {
            selectedEntryId = hoveredEntryId;
            SurveyUiSounds.playTap();
            return true;
        }

        if (SurveyUiKit.isOver(mouseX, mouseY, singleX, btnY, singleW, btnH)) {
            pressedControl = PRESS_SINGLE;
            singlePress.impulse(12f);
            requestDraw(1);
            return true;
        }
        if (SurveyUiKit.isOver(mouseX, mouseY, tenX, btnY, tenW, btnH)) {
            pressedControl = PRESS_TEN;
            tenPress.impulse(12f);
            requestDraw(10);
            return true;
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void requestDraw(int count) {
        PoolRuntime pr = currentPool();
        if (pr == null || waitingServer) return;
        int cost = count == 10 ? pr.snap.tenCost() : pr.snap.singleCost();
        if (tickets < cost) {
            showToast(Component.translatable("message.lensouls.gacha.not_enough_tickets").getString(), SurveyUiKit.CRIMSON);
            SurveyUiSounds.playClose();
            return;
        }
        waitingServer = true;
        lastDrawCount = count;
        SurveyUiSounds.playConfirm();
        PacketDistributor.sendToServer(new GachaDrawRequestPacket(pr.snap.id(), count));
    }

    @Override
    public boolean mouseDragged(double rawMouseX, double rawMouseY, int button, double dragX, double dragY) {
        SurveyUiKit.UiViewport view = ensureViewport();
        double mouseY = view.toVirtualY(rawMouseY);
        if (sbDragging && maxScroll > 0f) {
            float vpRatio = (float) bodyH / (bodyH + maxScroll);
            SurveyUiKit.ScrollbarMetrics m = SurveyUiKit.scrollbarMetrics(bodyTop, bodyH, visualScroll, maxScroll, 0f, vpRatio);
            float ratio = m.travel() > 0f ? (float) ((mouseY - bodyTop - sbGrabOffset) / m.travel()) : 0f;
            targetScroll = Math.max(0f, Math.min(maxScroll, ratio * maxScroll));
            visualScroll = targetScroll;
            overscroll = 0f;
            return true;
        }
        return super.mouseDragged(rawMouseX, rawMouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        sbDragging = false;
        pressedControl = PRESS_NONE;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (phase != Phase.PREVIEW || maxScroll <= 0f) return false;
        float delta = (float) (-scrollY * 26.0);
        float next = targetScroll + delta;
        if (next < 0f) {
            overscroll = Math.max(-22f, overscroll + next * 0.35f);
            targetScroll = 0f;
        } else if (next > maxScroll) {
            overscroll = Math.min(22f, overscroll + (next - maxScroll) * 0.35f);
            targetScroll = maxScroll;
        } else {
            targetScroll = next;
        }
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (phase == Phase.ROLLING && (keyCode == GLFW.GLFW_KEY_SPACE || keyCode == GLFW.GLFW_KEY_ENTER)) {
            enterResultPhase();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (phase == Phase.RESULT) {
                phase = Phase.PREVIEW;
                SurveyUiSounds.playTap();
                return true;
            }
            if (phase == Phase.ROLLING) {
                enterResultPhase();
                return true;
            }
            beginClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}

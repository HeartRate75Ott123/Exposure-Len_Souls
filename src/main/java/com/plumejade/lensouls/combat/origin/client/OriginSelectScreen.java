package com.plumejade.lensouls.combat.origin.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.client.ui.SurveyScreenTransition;
import com.plumejade.lensouls.client.ui.SurveyUiKit;
import com.plumejade.lensouls.client.ui.SurveyUiKit.Spring;
import com.plumejade.lensouls.client.ui.SurveyUiSounds;
import com.plumejade.lensouls.combat.origin.OriginSelectPacket;
import com.plumejade.lensouls.combat.origin.PlayerOrigin;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;

/**
 * 浪人 / 机兵轻出身选择界面（白雾测绘风：错峰入场、弹簧抬升按压、定向交叉淡入、追踪悬停条、微音效）。
 */
@OnlyIn(Dist.CLIENT)
public class OriginSelectScreen extends Screen {

    private static final ResourceLocation RONIN_EMBLEM =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "textures/gui/origin_ronin.png");
    private static final ResourceLocation MECHA_EMBLEM =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "textures/gui/origin_mecha.png");

    private static final float OPEN_MS = 230f;
    private static final float BACKDROP_OPEN_MS = 175f;
    private static final float CLOSE_MS = 150f;
    private static final float SWITCH_CLOSE_MS = 105f;
    private static final float DETAIL_FADE_MS = 155f;

    private static int roninMipmapGlId = -1;
    private static int mechaMipmapGlId = -1;

    private static final int PRESS_NONE = 0;
    private static final int PRESS_RONIN = 1;
    private static final int PRESS_MECHA = 2;
    private static final int PRESS_CTA = 3;
    private static final int PRESS_BACK = 4;

    private PlayerOrigin selected;
    private PlayerOrigin prevSelected;

    // 动效状态
    private final int incomingSwitchDir;
    private final long openMs;
    private long lastFrameMs;
    private boolean closing = false;
    private boolean closingForSwitch = false;
    private int switchOutDir = 1;
    private long closeStartMs = 0L;
    private Runnable pendingAfterClose = null;

    private final Spring roninSel;
    private final Spring mechaSel;
    private final Spring roninLift;
    private final Spring mechaLift;
    private final Spring roninPress = Spring.tactile(0f);
    private final Spring mechaPress = Spring.tactile(0f);
    private float roninHover = 0f;
    private float mechaHover = 0f;
    private boolean wasHovRonin = false;
    private boolean wasHovMecha = false;

    private float detailAnim = 1f;
    private long detailChangeMs = 0L;
    private int detailDir = 1;

    private final Spring statHoverY = Spring.snappy(0f);
    private float statHoverAlpha = 0f;
    private int lastStatHoverIdx = -1;
    private boolean statHoverInitialized = false;

    private float ctaHover = 0f;
    private final Spring ctaPress = Spring.tactile(0f);
    private float backHover = 0f;
    private final Spring backPress = Spring.tactile(0f);
    private int pressedControl = PRESS_NONE;

    // 自适应高清逻辑视口
    private SurveyUiKit.UiViewport vp;

    // 布局参数
    private int cardW, cardH, cardY, roninX, mechaX;
    private int headerY;
    private int sepX, detailX, detailW;
    private int ctaX, ctaY, ctaW, ctaH;
    private int footerY, footerH, backX, backW;

    public OriginSelectScreen(PlayerOrigin current) {
        super(Component.translatable("screen.lensouls.origin.title"));
        this.selected = (current == PlayerOrigin.MECHA) ? PlayerOrigin.MECHA : PlayerOrigin.RONIN;
        this.prevSelected = this.selected;
        boolean r = this.selected == PlayerOrigin.RONIN;
        this.roninSel = Spring.snappy(r ? 1f : 0f);
        this.mechaSel = Spring.snappy(r ? 0f : 1f);
        this.roninLift = Spring.smooth(r ? -3f : 0f);
        this.mechaLift = Spring.smooth(r ? 0f : -3f);
        this.incomingSwitchDir = SurveyScreenTransition.incomingDirection();
        this.openMs = Util.getMillis();
        this.lastFrameMs = this.openMs;
        this.detailChangeMs = this.openMs;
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
        int availW = SurveyUiKit.contentWidth(vw);

        int sepGap = Math.max(16, Math.min(26, availW / 24));
        int cardGap = 14;

        this.detailW = Math.max(150, Math.min(220, Math.round(availW * 0.34f)));
        this.detailX = margin + availW - detailW;
        this.sepX = detailX - sepGap;

        int leftAvail = Math.max(160, (sepX - sepGap) - margin);
        this.cardW = Math.max(76, Math.min(138, (leftAvail - cardGap) / 2));
        this.cardH = Math.max(150, Math.min(204, Math.round(vh * 0.62f)));
        int maxCardH = Math.max(132, vh - 86);
        this.cardH = Math.min(this.cardH, maxCardH);

        int headerH = 20;
        int headerGap = 20;
        this.footerH = 18;
        this.footerY = vh - footerH - 14;
        int blockH = headerH + headerGap + cardH;
        int availH = Math.max(blockH, footerY - 12);
        this.headerY = Math.max(16, (availH - blockH) / 2);
        this.cardY = headerY + headerH + headerGap;

        this.roninX = margin;
        this.mechaX = roninX + cardW + cardGap;

        this.ctaH = 24;
        this.ctaW = 76;
        this.ctaX = detailX;
        this.ctaY = cardY + cardH - ctaH;

        this.backX = margin;
        this.backW = footerH + 8 + this.font.width(Component.translatable("button.lensouls.origin.skip")) + 4;
    }

    private void selectOrigin(PlayerOrigin next) {
        if (next == this.selected) return;
        this.prevSelected = this.selected;
        this.selected = next;
        this.detailDir = (next == PlayerOrigin.MECHA) ? 1 : -1;
        this.detailAnim = 0f;
        this.detailChangeMs = Util.getMillis();
        SurveyUiSounds.playTap();
        SurveyUiSounds.playSwitch();
    }

    private void beginClose(boolean forSwitch, int outDir, Runnable afterClose, boolean confirmed) {
        if (closing) {
            finishCloseNow(afterClose != null ? afterClose : pendingAfterClose);
            return;
        }
        closing = true;
        closingForSwitch = forSwitch;
        switchOutDir = outDir >= 0 ? 1 : -1;
        closeStartMs = Util.getMillis();
        pendingAfterClose = afterClose;
        if (!forSwitch && !confirmed) {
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
        beginClose(false, 0, null, false);
    }

    /** 关闭界面后再执行，用于 O/U/K 等界面入口之间的直接跳转。 */
    public void closeThen(Runnable afterClose) {
        beginClose(false, 0, afterClose, false);
    }

    /** 跨页面无缝切换：浅雾底板常驻，内容沿方向滑出后衔接新页。 */
    public void closeForSwitch(int targetPage, Runnable afterClose) {
        int dir = SurveyScreenTransition.directionBetween(SurveyScreenTransition.PAGE_ORIGIN, targetPage);
        beginClose(true, dir, afterClose, false);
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
                exitScale *= (1f - 0.016f * closeEase);
            }
        }

        // 浅雾平涂底平滑淡入（跨页切换时常驻不闪 3D 世界）
        g.fill(0, 0, view.width, view.height, SurveyUiKit.withAlpha(SurveyUiKit.MIST_BG, backdropAlpha));

        // 悬停探测与音效触发
        boolean hovRonin = !closing && SurveyUiKit.isOver(mouseX, mouseY, roninX, cardY, cardW, cardH);
        boolean hovMecha = !closing && SurveyUiKit.isOver(mouseX, mouseY, mechaX, cardY, cardW, cardH);
        if (hovRonin && !wasHovRonin) SurveyUiSounds.playHover(-0.02f);
        if (hovMecha && !wasHovMecha) SurveyUiSounds.playHover(0.02f);
        wasHovRonin = hovRonin;
        wasHovMecha = hovMecha;

        boolean hovCta = !closing && SurveyUiKit.isOver(mouseX, mouseY, ctaX, ctaY, ctaW, ctaH);
        boolean hovBack = !closing && SurveyUiKit.isOver(mouseX, mouseY, backX, footerY, backW, footerH);

        // 推进弹簧与衰减
        boolean rSel = selected == PlayerOrigin.RONIN;
        roninSel.setTarget(rSel ? 1f : 0f);
        mechaSel.setTarget(rSel ? 0f : 1f);
        roninLift.setTarget(rSel ? -3f : (hovRonin ? -1.5f : 0f));
        mechaLift.setTarget(!rSel ? -3f : (hovMecha ? -1.5f : 0f));
        roninPress.setTarget(pressedControl == PRESS_RONIN ? 1f : 0f);
        mechaPress.setTarget(pressedControl == PRESS_MECHA ? 1f : 0f);
        ctaPress.setTarget(pressedControl == PRESS_CTA ? 1f : 0f);
        backPress.setTarget(pressedControl == PRESS_BACK ? 1f : 0f);

        roninSel.step(dt);
        mechaSel.step(dt);
        roninLift.step(dt);
        mechaLift.step(dt);
        roninPress.step(dt);
        mechaPress.step(dt);
        ctaPress.step(dt);
        backPress.step(dt);

        roninHover = SurveyUiKit.approach(roninHover, hovRonin ? 1f : 0f, 14f, dt);
        mechaHover = SurveyUiKit.approach(mechaHover, hovMecha ? 1f : 0f, 14f, dt);
        ctaHover = SurveyUiKit.approach(ctaHover, hovCta ? 1f : 0f, 15f, dt);
        backHover = SurveyUiKit.approach(backHover, hovBack ? 1f : 0f, 15f, dt);
        detailAnim = Math.min(1f, detailAnim + (dt * 1000f) / DETAIL_FADE_MS);

        float finalContentAlpha = contentAlpha;
        float finalExitDx = exitDx;
        float finalExitDy = exitDy;
        float finalExitScale = exitScale;
        float screenCx = view.width * 0.5f;
        float screenCy = view.height * 0.5f;

        SurveyUiKit.withTranslate(g, finalExitDx, finalExitDy, () ->
                SurveyUiKit.withScaleAround(g, screenCx, screenCy, finalExitScale, () -> {
                    // 顶部主标题（轻落位）
                    float titleEase = SurveyUiKit.easeOutCubic(SurveyUiKit.clamp01((now - openMs) / 190f));
                    SurveyUiKit.withTranslate(g, 0f, (incomingSwitchDir == 0 ? (1f - titleEase) * 6f : 0f), () ->
                            SurveyUiKit.drawScaledStringAlpha(g, this.font, this.title, roninX, headerY, 1.35f,
                                    SurveyUiKit.withAlpha(SurveyUiKit.INK, finalContentAlpha * titleEase)));

                    // 左侧双徽章面板（错峰 35ms + 弹簧微抬与按压回弹）
                    float rOpen = SurveyUiKit.easeOutQuart(SurveyUiKit.clamp01((now - openMs - 20f) / 220f));
                    float mOpen = SurveyUiKit.easeOutQuart(SurveyUiKit.clamp01((now - openMs - 55f) / 220f));
                    float rDy = roninLift.displayValue() + (incomingSwitchDir == 0 ? (1f - rOpen) * 10f : 0f);
                    float mDy = mechaLift.displayValue() + (incomingSwitchDir == 0 ? (1f - mOpen) * 10f : 0f);
                    renderOriginCard(g, PlayerOrigin.RONIN, roninX, "01",
                            Component.translatable("origin.lensouls.ronin"),
                            roninSel.value(), roninHover, rDy,
                            roninPress.value(), 0.985f + 0.015f * rOpen, finalContentAlpha * rOpen);
                    renderOriginCard(g, PlayerOrigin.MECHA, mechaX, "02",
                            Component.translatable("origin.lensouls.mecha"),
                            mechaSel.value(), mechaHover, mDy,
                            mechaPress.value(), 0.985f + 0.015f * mOpen, finalContentAlpha * mOpen);

                    // 中部竖分割线（自上而下生长）
                    float sepEase = SurveyUiKit.easeOutCubic(SurveyUiKit.clamp01((now - openMs - 40f) / 220f));
                    int sepEndY = cardY + Math.round(cardH * sepEase);
                    SurveyUiKit.vLine(g, sepX, cardY, sepEndY, SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, finalContentAlpha));

                    // 右侧无框高对比详情栏（定向交叉淡入 + 悬停追踪条）
                    float detailOpen = SurveyUiKit.easeOutCubic(SurveyUiKit.clamp01((now - openMs - 70f) / 220f));
                    float detailShift = (incomingSwitchDir == 0) ? (1f - detailOpen) * 6f : (1f - detailOpen) * 8f * incomingSwitchDir;
                    SurveyUiKit.withTranslate(g, detailShift, 0f, () ->
                            renderDetail(g, now, dt, mouseX, mouseY, finalContentAlpha * detailOpen));

                    // 页脚返回锚点
                    SurveyUiKit.drawBackAnchorAnimated(g, this.font, backX, footerY, footerH,
                            Component.translatable("button.lensouls.origin.skip"),
                            backHover, backPress.value(), finalContentAlpha, true);
                }));
    }

    private void renderOriginCard(GuiGraphics g, PlayerOrigin origin, int x, String num, Component name,
                                  float selAnim, float hovAnim, float offsetY, float pressAnim,
                                  float openScale, float alpha) {
        if (alpha <= 0.01f) return;
        float s = SurveyUiKit.clamp01(selAnim);
        float hv = SurveyUiKit.clamp01(hovAnim);
        float totalScale = openScale * (1f - 0.025f * pressAnim);
        int bandH = Math.max(38, cardH / 4);
        int bandY = cardY + cardH - bandH;
        float cx = x + cardW * 0.5f;
        float cy = cardY + cardH * 0.5f;

        SurveyUiKit.withTranslate(g, 0f, offsetY, () ->
                SurveyUiKit.withScaleAround(g, cx, cy, totalScale, () -> {
                    int bg = SurveyUiKit.lerpColor(SurveyUiKit.RECESS, SurveyUiKit.MATTE, Math.max(s, hv * 0.35f));
                    SurveyUiKit.fillChamfer(g, x, cardY, cardW, cardH, 10, SurveyUiKit.withAlpha(bg, alpha));

                    // 纹章平滑缩放与透明度过渡
                    float embScale = 1.0f + 0.06f * s + 0.02f * hv;
                    float embAlpha = (0.62f + 0.16f * hv * (1f - s) + 0.38f * s) * alpha;
                    drawEmblem(g, origin, x, cardY, cardW, cardH - bandH, embScale, embAlpha);

                    // 静默分割线
                    if (s < 0.99f) {
                        SurveyUiKit.hLine(g, x + 10, x + cardW - 10, bandY,
                                SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, alpha * (1f - s)));
                    }

                    // 底部深墨色带扫入
                    if (s > 0.005f) {
                        float bandEase = SurveyUiKit.easeOutQuart(s);
                        int drawBandH = Math.max(1, Math.round(bandH * bandEase));
                        int drawBandY = cardY + cardH - drawBandH;
                        SurveyUiKit.fillChamfer(g, x, drawBandY, cardW, drawBandH, 10,
                                SurveyUiKit.withAlpha(SurveyUiKit.INK, alpha));
                    }

                    // 外框颜色与厚度过渡（1px -> 2px）
                    if (s > 0.05f) {
                        int borderCol = SurveyUiKit.lerpColor(SurveyUiKit.HAIRLINE, SurveyUiKit.INK, s);
                        SurveyUiKit.outlineChamfer(g, x, cardY, cardW, cardH, 10,
                                SurveyUiKit.withAlpha(borderCol, alpha * Math.min(1f, s * 1.4f)),
                                s > 0.45f ? 2 : 1);
                    } else if (hv > 0.02f) {
                        SurveyUiKit.outlineChamfer(g, x, cardY, cardW, cardH, 10,
                                SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, alpha * hv), 1);
                    }

                    int numCol = SurveyUiKit.lerpColor(SurveyUiKit.MUTED, 0xFF9FB0C8, s);
                    int nameCol = SurveyUiKit.lerpColor(SurveyUiKit.INK, SurveyUiKit.WHITE, s);
                    SurveyUiKit.drawTextAlpha(g, this.font, num, x + 10, bandY + 8,
                            SurveyUiKit.withAlpha(numCol, alpha));
                    SurveyUiKit.drawScaledStringAlpha(g, this.font, name, x + 10, bandY + bandH - 18, 1.2f,
                            SurveyUiKit.withAlpha(nameCol, alpha));
                }));
    }

    private static void ensureSmoothMipmap(ResourceLocation tex, boolean isRonin) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;
        AbstractTexture texture = mc.getTextureManager().getTexture(tex);
        if (texture == null) return;
        int glId = texture.getId();
        if (glId <= 0) return;
        if (isRonin && roninMipmapGlId == glId) return;
        if (!isRonin && mechaMipmapGlId == glId) return;

        RenderSystem.bindTexture(glId);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);

        if (isRonin) {
            roninMipmapGlId = glId;
        } else {
            mechaMipmapGlId = glId;
        }
    }

    private void drawEmblem(GuiGraphics g, PlayerOrigin origin, int x, int y, int areaW, int areaH,
                            float scale, float alpha) {
        if (alpha <= 0.02f) return;
        boolean isRonin = (origin == PlayerOrigin.RONIN);
        ResourceLocation tex = isRonin ? RONIN_EMBLEM : MECHA_EMBLEM;
        int size = Math.max(48, Math.min(areaW - 20, areaH - 16));
        int ex = x + (areaW - size) / 2;
        int ey = y + (areaH - size) / 2;
        SurveyUiKit.withScaleAround(g, ex + size * 0.5f, ey + size * 0.5f, scale, () -> {
            // blit 走立即绘制，先把 fillChamfer 的 gui 批次提交；否则卡底会盖住纹章。
            g.flush();
            ensureSmoothMipmap(tex, isRonin);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, alpha);
            g.blit(tex, ex, ey, size, size, 0, 0, 256, 256, 256, 256);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        });
    }

    private int statRowsStartY(PlayerOrigin origin) {
        Component desc = Component.translatable(
                origin == PlayerOrigin.RONIN ? "origin.lensouls.ronin.desc" : "origin.lensouls.mecha.desc");
        int lines = this.font.split(desc, detailW).size();
        return cardY + 2 + 12 + 20 + lines * 10 + 8;
    }

    private void renderDetail(GuiGraphics g, long now, float dt, int mouseX, int mouseY, float alpha) {
        // 先探测当前悬停的属性行，驱动连续滑行的 RECESS 追踪条
        int baseStatsY = statRowsStartY(selected);
        int rowStep = (cardH < 165) ? 13 : 15;
        int rowCount = (selected == PlayerOrigin.RONIN) ? 4 : 5;
        int hoveredStat = -1;
        if (!closing) {
            for (int i = 0; i < rowCount; i++) {
                int ry = baseStatsY + i * rowStep;
                if (SurveyUiKit.isOver(mouseX, mouseY, detailX - 4, ry - 2, detailW + 8, 13)) {
                    hoveredStat = i;
                    break;
                }
            }
        }
        if (hoveredStat != lastStatHoverIdx) {
            if (hoveredStat >= 0) {
                SurveyUiSounds.playHover(-0.02f + hoveredStat * 0.02f);
            }
            lastStatHoverIdx = hoveredStat;
        }
        if (hoveredStat >= 0) {
            float targetY = baseStatsY + hoveredStat * rowStep - 2;
            if (!statHoverInitialized || statHoverAlpha < 0.05f) {
                statHoverY.snap(targetY);
                statHoverInitialized = true;
            } else {
                statHoverY.setTarget(targetY);
            }
        }
        statHoverY.step(dt);
        statHoverAlpha = SurveyUiKit.approach(statHoverAlpha, hoveredStat >= 0 ? 1f : 0f, 16f, dt);

        if (statHoverAlpha > 0.01f) {
            float sy = statHoverY.displayValue();
            int baseY = (int) Math.floor(sy);
            float frac = sy - baseY;
            SurveyUiKit.withTranslate(g, 0f, frac, () ->
                    g.fill(detailX - 4, baseY, detailX + detailW + 4, baseY + 13,
                            SurveyUiKit.withAlpha(SurveyUiKit.RECESS, alpha * statHoverAlpha)));
        }

        // 定向交叉淡入：旧详情滑出 + 新详情滑入
        float ease = SurveyUiKit.easeOutCubic(detailAnim);
        if (detailAnim < 0.99f && prevSelected != selected) {
            float outDx = -5f * detailDir * ease;
            float outAlpha = alpha * (1f - ease);
            if (outAlpha > 0.03f) {
                renderDetailContent(g, prevSelected, now, outDx, outAlpha, false);
            }
        }
        float inDx = 6f * detailDir * (1f - ease);
        renderDetailContent(g, selected, now, inDx, alpha * ease, true);

        // 唯一主行动按钮「选定」（悬停变色 + 按压微缩回弹）
        Component cta = Component.translatable("button.lensouls.origin.confirm");
        int ctaBg = SurveyUiKit.lerpColor(SurveyUiKit.COBALT, SurveyUiKit.COBALT_HOVER, ctaHover);
        float ctaScale = 1f - 0.03f * ctaPress.value();
        SurveyUiKit.withScaleAround(g, ctaX + ctaW * 0.5f, ctaY + ctaH * 0.5f, ctaScale, () -> {
            SurveyUiKit.fillChamfer(g, ctaX, ctaY, ctaW, ctaH, 7, SurveyUiKit.withAlpha(ctaBg, alpha));
            float textScale = 1.15f;
            int tw = Math.round(this.font.width(cta) * textScale);
            int th = Math.round(8 * textScale);
            SurveyUiKit.drawScaledStringAlpha(g, this.font, cta,
                    ctaX + (ctaW - tw) / 2,
                    ctaY + (ctaH - th) / 2, textScale, SurveyUiKit.withAlpha(SurveyUiKit.WHITE, alpha));
        });
    }

    private void renderDetailContent(GuiGraphics g, PlayerOrigin origin, long now,
                                     float slideX, float alpha, boolean staggerRows) {
        if (alpha <= 0.03f) return;
        boolean isRonin = (origin == PlayerOrigin.RONIN);
        String num = isRonin ? "01" : "02";
        Component name = Component.translatable(isRonin ? "origin.lensouls.ronin" : "origin.lensouls.mecha");
        Component desc = Component.translatable(isRonin ? "origin.lensouls.ronin.desc" : "origin.lensouls.mecha.desc");

        SurveyUiKit.withTranslate(g, slideX, 0f, () -> {
            int y = cardY + 2;
            SurveyUiKit.drawTextAlpha(g, this.font, num, detailX, y,
                    SurveyUiKit.withAlpha(SurveyUiKit.COBALT, alpha));
            y += 12;
            SurveyUiKit.drawScaledStringAlpha(g, this.font, name, detailX, y, 1.55f,
                    SurveyUiKit.withAlpha(SurveyUiKit.INK, alpha));
            y += 20;
            for (var line : this.font.split(desc, detailW)) {
                int col = SurveyUiKit.withAlpha(SurveyUiKit.MUTED, alpha);
                if (((col >>> 24) & 0xFF) >= 8) {
                    g.drawString(this.font, line, detailX, y, col, false);
                }
                y += 10;
            }
            y += 8;

            int valColX = detailX + Math.min(76, detailW / 2);
            int rowStep = (cardH < 165) ? 13 : 15;
            Component[] labels = isRonin
                    ? new Component[]{
                        Component.translatable("origin.lensouls.stat.atk"),
                        Component.translatable("origin.lensouls.stat.spd"),
                        Component.translatable("origin.lensouls.stat.dodge"),
                        Component.translatable("origin.lensouls.stat.arts")}
                    : new Component[]{
                        Component.translatable("origin.lensouls.stat.ranged"),
                        Component.translatable("origin.lensouls.stat.armor_tough"),
                        Component.translatable("origin.lensouls.stat.armor_pen"),
                        Component.translatable("origin.lensouls.stat.kb_res"),
                        Component.translatable("origin.lensouls.stat.arts")};
            String[] values = isRonin
                    ? new String[]{"+15%", "+12%", "+5%", Component.translatable("origin.lensouls.ronin.arts_val").getString()}
                    : new String[]{"+15%", "+6 / +4", "+15%", "+30%", Component.translatable("origin.lensouls.mecha.arts_val").getString()};
            int[] valCols = isRonin
                    ? new int[]{SurveyUiKit.INK, SurveyUiKit.INK, SurveyUiKit.INK, SurveyUiKit.COBALT}
                    : new int[]{SurveyUiKit.INK, SurveyUiKit.INK, SurveyUiKit.INK, SurveyUiKit.INK, SurveyUiKit.MUTED};

            for (int i = 0; i < labels.length; i++) {
                float rowEase = staggerRows
                        ? SurveyUiKit.easeOutCubic(SurveyUiKit.clamp01((now - detailChangeMs - i * 18f) / 140f))
                        : 1f;
                float rowA = alpha * rowEase;
                float rowDx = staggerRows ? (1f - rowEase) * 4f * detailDir : 0f;
                int ry = y + i * rowStep;
                int finalI = i;
                SurveyUiKit.withTranslate(g, rowDx, 0f, () -> {
                    SurveyUiKit.drawTextAlpha(g, this.font, labels[finalI], detailX, ry,
                            SurveyUiKit.withAlpha(SurveyUiKit.INK, rowA));
                    SurveyUiKit.drawTextAlpha(g, this.font, values[finalI], valColX, ry,
                            SurveyUiKit.withAlpha(valCols[finalI], rowA));
                    SurveyUiKit.hLine(g, detailX, detailX + detailW, ry + 10,
                            SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, rowA));
                });
            }
        });
    }

    private void confirm() {
        SurveyUiSounds.playConfirm();
        PacketDistributor.sendToServer(new OriginSelectPacket(selected.id()));
        beginClose(false, 0, null, true);
    }

    @Override
    public boolean mouseClicked(double rawMouseX, double rawMouseY, int button) {
        if (button != 0) return super.mouseClicked(rawMouseX, rawMouseY, button);
        if (closing) return true;
        SurveyUiKit.UiViewport view = ensureViewport();
        double mouseX = view.toVirtualX(rawMouseX);
        double mouseY = view.toVirtualY(rawMouseY);
        if (SurveyUiKit.isOver(mouseX, mouseY, backX, footerY, backW, footerH)) {
            pressedControl = PRESS_BACK;
            beginClose(false, 0, null, false);
            return true;
        }
        if (SurveyUiKit.isOver(mouseX, mouseY, roninX, cardY, cardW, cardH)) {
            pressedControl = PRESS_RONIN;
            roninPress.impulse(4.5f);
            selectOrigin(PlayerOrigin.RONIN);
            return true;
        }
        if (SurveyUiKit.isOver(mouseX, mouseY, mechaX, cardY, cardW, cardH)) {
            pressedControl = PRESS_MECHA;
            mechaPress.impulse(4.5f);
            selectOrigin(PlayerOrigin.MECHA);
            return true;
        }
        if (SurveyUiKit.isOver(mouseX, mouseY, ctaX, ctaY, ctaW, ctaH)) {
            pressedControl = PRESS_CTA;
            ctaPress.impulse(5.0f);
            confirm();
            return true;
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
            beginClose(false, 0, null, false);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_RIGHT) {
            selectOrigin((selected == PlayerOrigin.RONIN) ? PlayerOrigin.MECHA : PlayerOrigin.RONIN);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            confirm();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}

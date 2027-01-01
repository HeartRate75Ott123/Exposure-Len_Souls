package com.plumejade.lensouls.combat.origin.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.combat.origin.OriginSelectPacket;
import com.plumejade.lensouls.combat.origin.PlayerOrigin;
import com.plumejade.lensouls.client.ui.SurveyUiKit;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.lwjgl.glfw.GLFW;

/**
 * 浪人 / 机兵轻出身选择界面（白雾测绘风：纯色平涂、双徽章面板、高对比属性行、单一具体确认按钮）。
 */
@OnlyIn(Dist.CLIENT)
public class OriginSelectScreen extends Screen {

    private static final ResourceLocation RONIN_EMBLEM =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "textures/gui/origin_ronin.png");
    private static final ResourceLocation MECHA_EMBLEM =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "textures/gui/origin_mecha.png");

    private PlayerOrigin selected;

    private int cardW, cardH, cardY, roninX, mechaX;
    private int headerY;
    private int sepX, detailX, detailW;
    private int ctaX, ctaY, ctaW, ctaH;
    private int footerY, footerH, backX, backW;

    public OriginSelectScreen(PlayerOrigin current) {
        super(Component.translatable("screen.lensouls.origin.title"));
        this.selected = (current == PlayerOrigin.MECHA) ? PlayerOrigin.MECHA : PlayerOrigin.RONIN;
    }

    @Override
    protected void init() {
        super.init();
        int margin = SurveyUiKit.contentMarginX(this.width);
        int availW = SurveyUiKit.contentWidth(this.width);

        int sepGap = Math.max(16, Math.min(26, availW / 24));
        int cardGap = 14;

        this.detailW = Math.max(150, Math.min(220, Math.round(availW * 0.34f)));
        this.detailX = margin + availW - detailW;
        this.sepX = detailX - sepGap;

        int leftAvail = Math.max(160, (sepX - sepGap) - margin);
        this.cardW = Math.max(76, Math.min(138, (leftAvail - cardGap) / 2));
        this.cardH = Math.max(118, Math.min(184, Math.round(this.height * 0.56f)));

        int headerH = 20;
        int headerGap = 20;
        this.footerH = 18;
        this.footerY = this.height - footerH - 14;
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

    @Override
    public void render(@NotNull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        SurveyUiKit.fillBackdrop(g, this.width, this.height);

        // 顶部主标题
        SurveyUiKit.drawScaledString(g, this.font, this.title, roninX, headerY, 1.35f, SurveyUiKit.INK);

        // 左侧双徽章面板（整卡可点击；选中态改深墨底带与边框，全屏只保留「选定」为唯一实心群青主按钮）
        boolean hovRonin = SurveyUiKit.isOver(mouseX, mouseY, roninX, cardY, cardW, cardH);
        boolean hovMecha = SurveyUiKit.isOver(mouseX, mouseY, mechaX, cardY, cardW, cardH);
        renderOriginCard(g, PlayerOrigin.RONIN, roninX, "01",
                Component.translatable("origin.lensouls.ronin"), selected == PlayerOrigin.RONIN, hovRonin);
        renderOriginCard(g, PlayerOrigin.MECHA, mechaX, "02",
                Component.translatable("origin.lensouls.mecha"), selected == PlayerOrigin.MECHA, hovMecha);

        // 右侧无框高对比详情栏（只展示当前选中出身）
        SurveyUiKit.vLine(g, sepX, cardY, cardY + cardH, SurveyUiKit.HAIRLINE);
        renderDetail(g, mouseX, mouseY);

        // 干净页脚（去掉莫名其妙的刻度尺与小红点）
        boolean hovBack = SurveyUiKit.isOver(mouseX, mouseY, backX, footerY, backW, footerH);
        SurveyUiKit.drawBackAnchor(g, this.font, backX, footerY, footerH,
                Component.translatable("button.lensouls.origin.skip"), hovBack, true);
    }

    private void renderOriginCard(GuiGraphics g, PlayerOrigin origin, int x, String num, Component name,
                                  boolean isSel, boolean isHover) {
        int bandH = Math.max(38, cardH / 4);
        int bandY = cardY + cardH - bandH;

        if (isSel) {
            SurveyUiKit.fillChamfer(g, x, cardY, cardW, cardH, 10, SurveyUiKit.MATTE);
            drawEmblem(g, origin, x, cardY, cardW, cardH - bandH, true);
            SurveyUiKit.fillChamfer(g, x, bandY, cardW, bandH, 10, SurveyUiKit.INK);
            SurveyUiKit.outlineChamfer(g, x, cardY, cardW, cardH, 10, SurveyUiKit.INK, 2);
            g.drawString(this.font, num, x + 10, bandY + 8, 0xFF9FB0C8, false);
            SurveyUiKit.drawScaledString(g, this.font, name, x + 10, bandY + bandH - 18, 1.2f, SurveyUiKit.WHITE);
        } else {
            SurveyUiKit.fillChamfer(g, x, cardY, cardW, cardH, 10, SurveyUiKit.RECESS);
            drawEmblem(g, origin, x, cardY, cardW, cardH - bandH, false);
            SurveyUiKit.hLine(g, x + 10, x + cardW - 10, bandY, SurveyUiKit.HAIRLINE);
            if (isHover) {
                SurveyUiKit.outlineChamfer(g, x, cardY, cardW, cardH, 10, SurveyUiKit.HAIRLINE, 1);
            }
            g.drawString(this.font, num, x + 10, bandY + 8, SurveyUiKit.MUTED, false);
            SurveyUiKit.drawScaledString(g, this.font, name, x + 10, bandY + bandH - 18, 1.2f, SurveyUiKit.INK);
        }
    }

    /** 精致透明背景矢量纹章贴图（256×256 RGBA，无红点、无光晕）。 */
    private void drawEmblem(GuiGraphics g, PlayerOrigin origin, int x, int y, int areaW, int areaH, boolean active) {
        ResourceLocation tex = (origin == PlayerOrigin.RONIN) ? RONIN_EMBLEM : MECHA_EMBLEM;
        int size = Math.max(48, Math.min(areaW - 20, areaH - 16));
        int ex = x + (areaW - size) / 2;
        int ey = y + (areaH - size) / 2;
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, active ? 1.0F : 0.62F);
        g.blit(tex, ex, ey, size, size, 0, 0, 256, 256, 256, 256);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private void renderDetail(GuiGraphics g, int mouseX, int mouseY) {
        boolean isRonin = (selected == PlayerOrigin.RONIN);
        String num = isRonin ? "01" : "02";
        Component name = Component.translatable(isRonin ? "origin.lensouls.ronin" : "origin.lensouls.mecha");
        Component desc = Component.translatable(isRonin ? "origin.lensouls.ronin.desc" : "origin.lensouls.mecha.desc");

        int y = cardY + 2;
        g.drawString(this.font, num, detailX, y, SurveyUiKit.COBALT, false);
        y += 12;
        SurveyUiKit.drawScaledString(g, this.font, name, detailX, y, 1.55f, SurveyUiKit.INK);
        y += 20;
        for (var line : this.font.split(desc, detailW)) {
            g.drawString(this.font, line, detailX, y, SurveyUiKit.MUTED, false);
            y += 10;
        }
        y += 10;

        // 高对比度属性行：左侧字段名使用深色 INK，整行悬停高亮（#5）
        int valColX = detailX + Math.min(72, detailW / 2);
        if (isRonin) {
            y = drawStatRow(g, y, Component.translatable("origin.lensouls.stat.atk"), "+1.5", valColX, SurveyUiKit.INK, mouseX, mouseY);
            y = drawStatRow(g, y, Component.translatable("origin.lensouls.stat.spd"), "+5%", valColX, SurveyUiKit.INK, mouseX, mouseY);
            y = drawStatRow(g, y, Component.translatable("origin.lensouls.stat.arts"),
                    Component.translatable("origin.lensouls.ronin.arts_val").getString(), valColX, SurveyUiKit.COBALT, mouseX, mouseY);
        } else {
            y = drawStatRow(g, y, Component.translatable("origin.lensouls.stat.armor"), "+2.0", valColX, SurveyUiKit.INK, mouseX, mouseY);
            y = drawStatRow(g, y, Component.translatable("origin.lensouls.stat.barrage"), "+8%", valColX, SurveyUiKit.INK, mouseX, mouseY);
            y = drawStatRow(g, y, Component.translatable("origin.lensouls.stat.arts"),
                    Component.translatable("origin.lensouls.mecha.arts_val").getString(), valColX, SurveyUiKit.MUTED, mouseX, mouseY);
        }

        // 唯一具体动作主按钮（简洁二字「选定」）
        Component cta = Component.translatable("button.lensouls.origin.confirm");
        boolean hovCta = SurveyUiKit.isOver(mouseX, mouseY, ctaX, ctaY, ctaW, ctaH);
        SurveyUiKit.fillChamfer(g, ctaX, ctaY, ctaW, ctaH, 7,
                hovCta ? SurveyUiKit.COBALT_HOVER : SurveyUiKit.COBALT);
        float ctaScale = 1.15f;
        int tw = Math.round(this.font.width(cta) * ctaScale);
        int th = Math.round(8 * ctaScale);
        SurveyUiKit.drawScaledString(g, this.font, cta,
                ctaX + (ctaW - tw) / 2,
                ctaY + (ctaH - th) / 2, ctaScale, SurveyUiKit.WHITE);
    }

    private int drawStatRow(GuiGraphics g, int y, Component label, String value, int valX, int valColor,
                            int mouseX, int mouseY) {
        if (SurveyUiKit.isOver(mouseX, mouseY, detailX - 4, y - 3, detailW + 8, 15)) {
            g.fill(detailX - 4, y - 3, detailX + detailW + 4, y + 12, SurveyUiKit.RECESS);
        }
        g.drawString(this.font, label, detailX, y, SurveyUiKit.INK, false);
        g.drawString(this.font, value, valX, y, valColor, false);
        SurveyUiKit.hLine(g, detailX, detailX + detailW, y + 11, SurveyUiKit.HAIRLINE);
        return y + 18;
    }

    private void confirm() {
        PacketDistributor.sendToServer(new OriginSelectPacket(selected.id()));
        this.onClose();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);
        if (SurveyUiKit.isOver(mouseX, mouseY, backX, footerY, backW, footerH)) {
            this.onClose();
            return true;
        }
        if (SurveyUiKit.isOver(mouseX, mouseY, roninX, cardY, cardW, cardH)) {
            selected = PlayerOrigin.RONIN;
            return true;
        }
        if (SurveyUiKit.isOver(mouseX, mouseY, mechaX, cardY, cardW, cardH)) {
            selected = PlayerOrigin.MECHA;
            return true;
        }
        if (SurveyUiKit.isOver(mouseX, mouseY, ctaX, ctaY, ctaW, ctaH)) {
            confirm();
            return true;
        }
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            this.onClose();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_RIGHT) {
            selected = (selected == PlayerOrigin.RONIN) ? PlayerOrigin.MECHA : PlayerOrigin.RONIN;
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

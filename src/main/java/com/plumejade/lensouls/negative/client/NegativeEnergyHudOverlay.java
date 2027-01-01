package com.plumejade.lensouls.negative.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.plumejade.lensouls.LenSouls;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.util.List;
import java.util.Optional;

/**
 * 背包界面左下角外缘「负能量」个人货币标签。
 * <p>
 * 位置：{@code (leftPos, topPos + ySize + 1)}，避开 {@code L2Library} 顶沿页签、右下 {@code TrashSlot}、
 * 右侧 {@code JEI} / {@code Quark} 按钮与展开后的配方书 / Curios 面板。仅首胜底片先生解锁后显示。
 */
@OnlyIn(Dist.CLIENT)
public final class NegativeEnergyHudOverlay {

    private static final int BG_COLOR = 0xE6101416;
    private static final int BORDER_COLOR = 0xFF384143;
    private static final int ACCENT_COLOR = 0xFFAADED9;
    private static final int TEXT_COLOR = 0xFFE2E7E0;
    private static final int HEIGHT = 18;
    private static final ResourceLocation ICON_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "textures/gui/negative_energy_icon.png");

    private NegativeEnergyHudOverlay() {}

    @SubscribeEvent
    public static void onScreenRenderPost(ScreenEvent.Render.Post event) {
        if (!(event.getScreen() instanceof InventoryScreen inv)) {
            return;
        }
        if (!NegativeEnergyClientCache.isUnlocked()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        int balance = NegativeEnergyClientCache.getBalance();
        String valueText = Integer.toString(balance);

        int x = inv.getGuiLeft();
        int y = Math.min(inv.getGuiTop() + inv.getYSize() + 1, inv.height - (HEIGHT + 2));
        int w = Math.max(60, 24 + font.width(valueText) + 8);

        GuiGraphics g = event.getGuiGraphics();
        // 银盐暗房风胶囊底框
        g.fill(x, y, x + w, y + HEIGHT, BG_COLOR);
        g.renderOutline(x, y, w, HEIGHT, BORDER_COLOR);
        // 左侧 2px 亮边
        g.fill(x, y, x + 2, y + HEIGHT, ACCENT_COLOR);

        // 16×16 负能量像素图标（1:1 原寸绘制）
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.blit(ICON_TEXTURE, x + 4, y + 1, 0, 0, 16, 16, 16, 16);
        RenderSystem.disableBlend();

        // 精确余额数值（右对齐）
        int tx = x + w - 5 - font.width(valueText);
        int ty = y + (HEIGHT - font.lineHeight) / 2 + 1;
        g.drawString(font, valueText, tx, ty, TEXT_COLOR, false);

        // 悬停提示
        int mx = event.getMouseX();
        int my = event.getMouseY();
        if (mx >= x && mx < x + w && my >= y && my < y + HEIGHT) {
            List<Component> lines = List.of(
                    Component.translatable("hud.lensouls.negative_energy.title").withStyle(ChatFormatting.AQUA),
                    Component.translatable("hud.lensouls.negative_energy.tooltip.balance", balance)
                            .withStyle(ChatFormatting.WHITE),
                    Component.translatable("hud.lensouls.negative_energy.tooltip.usage")
                            .withStyle(ChatFormatting.GRAY)
            );
            g.renderTooltip(font, lines, Optional.empty(), mx, my);
        }
    }
}

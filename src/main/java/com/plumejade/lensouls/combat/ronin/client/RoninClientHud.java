package com.plumejade.lensouls.combat.ronin.client;

import com.plumejade.lensouls.combat.ronin.RoninArtMode;
import com.plumejade.lensouls.combat.ronin.RoninStateSyncPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

/**
 * 浪人剑技客户端 HUD（已移除原版粒子与原版音效，视觉与音效统一由 {@code CombatArtsFxPacket} 驱动）。
 */
@OnlyIn(Dist.CLIENT)
public final class RoninClientHud {

    private static volatile boolean inStance = false;
    private static volatile int modeIndex = 0;
    private static volatile float chargeProgress = 0f;
    private static volatile boolean inPerfectWindow = false;
    private static volatile float staminaRatio = 1f;

    private RoninClientHud() {}

    public static boolean isInStance() {
        return inStance;
    }

    public static RoninArtMode currentMode() {
        return RoninArtMode.byIndex(modeIndex);
    }

    public static float chargeProgress() {
        return chargeProgress;
    }

    public static boolean inPerfectWindow() {
        return inPerfectWindow;
    }

    public static void accept(RoninStateSyncPacket packet) {
        inStance = packet.inStance();
        modeIndex = packet.modeIndex();
        chargeProgress = packet.chargeProgress();
        inPerfectWindow = packet.inPerfectWindow();
        staminaRatio = packet.staminaRatio();
    }

    public static void clear() {
        inStance = false;
        chargeProgress = 0f;
        inPerfectWindow = false;
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        if (!inStance) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;

        GuiGraphics g = event.getGuiGraphics();
        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();
        int cx = sw / 2;
        int cy = sh / 2 + 22;

        int barW = 92;
        int barH = 5;
        int x0 = cx - barW / 2;

        // 背板
        g.fill(x0 - 2, cy - 2, x0 + barW + 2, cy + barH + 2, 0xA80F141D);

        if (modeIndex == 0) {
            // 力击：标出完美窗区间 [0.478 .. 0.783]
            int pStart = x0 + Math.round(barW * (0.55f / 1.15f));
            int pEnd = x0 + Math.round(barW * (0.90f / 1.15f));
            g.fill(pStart, cy - 1, pEnd, cy + barH + 1, 0x55FFE07A);

            int fillW = Math.round(barW * Math.max(0f, Math.min(1f, chargeProgress)));
            int color = inPerfectWindow ? 0xFFFFF6CC : (chargeProgress > 0.783f ? 0xFFC59B38 : 0xFF7FA6D6);
            g.fill(x0, cy, x0 + fillW, cy + barH, color);

            Component label = Component.translatable(
                    inPerfectWindow ? "hud.lensouls.ronin.perfect" : "hud.lensouls.ronin.power");
            int tw = mc.font.width(label);
            g.drawString(mc.font, label, cx - tw / 2, cy + 8, inPerfectWindow ? 0xFFFFE98A : 0xFFD0DAE8, true);
        } else {
            // 迅击：青蓝移速蓄势条
            int fillW = Math.round(barW * Math.max(0f, Math.min(1f, chargeProgress)));
            g.fill(x0, cy, x0 + fillW, cy + barH, 0xFF5EE8F0);
            Component label = Component.translatable("hud.lensouls.ronin.swift");
            int tw = mc.font.width(label);
            g.drawString(mc.font, label, cx - tw / 2, cy + 8, 0xFF8FF5FF, true);
        }

        // 精力细条
        int stamW = Math.round(barW * Math.max(0f, Math.min(1f, staminaRatio)));
        g.fill(x0, cy + barH + 1, x0 + stamW, cy + barH + 2, staminaRatio < 0.25f ? 0xFFFF5A5A : 0xFF66E08A);
    }
}

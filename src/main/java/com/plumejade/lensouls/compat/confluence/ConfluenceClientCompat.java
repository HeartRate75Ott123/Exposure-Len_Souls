package com.plumejade.lensouls.compat.confluence;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;

import java.util.Set;

/**
 * 汇流来世客户端精简层（仅在 {@code Dist.CLIENT} 且已加载 {@code confluence} 时注册）。
 * <p>
 * 精准取消 8 个无 TOML 开关的汇流 HUD 图层；保留 {@code confluence:void_sea_filter}、
 * 全部 {@code terra_curio} 信息饰品 HUD 以及原版/镜魂自身 HUD。
 */
public final class ConfluenceClientCompat {

    private static final Set<ResourceLocation> HIDDEN_HUD_LAYERS = Set.of(
            ResourceLocation.fromNamespaceAndPath("confluence", "mana_hud"),
            ResourceLocation.fromNamespaceAndPath("confluence", "current_selected_skill_hud"),
            ResourceLocation.fromNamespaceAndPath("confluence", "roulette_wheel_small_hud"),
            ResourceLocation.fromNamespaceAndPath("confluence", "roulette_wheel_big_hud"),
            ResourceLocation.fromNamespaceAndPath("confluence", "card_horizontal_l_hud"),
            ResourceLocation.fromNamespaceAndPath("confluence", "card_horizontal_r_hud"),
            ResourceLocation.fromNamespaceAndPath("confluence", "repeater_hud"),
            ResourceLocation.fromNamespaceAndPath("confluence", "goblin_army")
    );

    private ConfluenceClientCompat() {
    }

    @SubscribeEvent
    public static void onRenderGuiLayerPre(RenderGuiLayerEvent.Pre event) {
        if (HIDDEN_HUD_LAYERS.contains(event.getName())) {
            event.setCanceled(true);
        }
    }
}

package com.plumejade.lensouls.mixin.flow;

import com.plumejade.lensouls.flow.FlowWorldData;
import com.plumejade.lensouls.flow.HookPermission;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.OreFeature;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 老国王第三单（{@code king.wish3}）完成前，阻止新区块生成原版钻石矿。
 * 仅读取无锁 volatile 缓存，不访问玩家实体。
 */
@Mixin(OreFeature.class)
public abstract class OreFeatureGateMixin {

    @Inject(method = "place", at = @At("HEAD"), cancellable = true)
    private void lensouls$gateDiamondOre(
            FeaturePlaceContext<OreConfiguration> context,
            CallbackInfoReturnable<Boolean> cir
    ) {
        if (!HookPermission.enabled() || FlowWorldData.isOresUnlockedFast()) {
            return;
        }
        OreConfiguration cfg = context.config();
        if (cfg == null || cfg.targetStates == null) {
            return;
        }
        for (OreConfiguration.TargetBlockState target : cfg.targetStates) {
            Block block = target.state.getBlock();
            if (block == Blocks.DIAMOND_ORE || block == Blocks.DEEPSLATE_DIAMOND_ORE) {
                cir.setReturnValue(false);
                return;
            }
        }
    }
}

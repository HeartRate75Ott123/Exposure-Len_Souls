package com.plumejade.lensouls.compat.confluence.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 放宽世纪之花花苞的种植条件：除汇流丛林草方块外，额外允许放在原版草方块、苔藓块、泥巴、缠根泥土上，
 * 以便玩家在脱离全球肉后转化后也能放置合成的花苞并挖破召唤世纪之花。
 */
@Mixin(targets = "org.confluence.mod.common.block.natural.PlanteraBulbBlock", remap = false)
public abstract class ConfluencePlanteraBulbMixin {

    @Inject(method = "canSurvive", at = @At("HEAD"), cancellable = true, remap = false)
    private void lensouls$allowVanillaSoil(
            BlockState state, LevelReader level, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        BlockState below = level.getBlockState(pos.below());
        if (below.is(Blocks.GRASS_BLOCK)
                || below.is(Blocks.MOSS_BLOCK)
                || below.is(Blocks.MUD)
                || below.is(Blocks.ROOTED_DIRT)) {
            cir.setReturnValue(true);
        }
    }
}

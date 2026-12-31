package com.plumejade.lensouls.compat.confluence.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 停止腐化/猩红/神圣/冰/沙/荆棘方块蔓延。
 * <p>
 * 仅拦截 4 个直接调用 {@code spread(...)} 的具体类 {@code randomTick}；
 * {@code SpreadingGrassBlock.tryGrowPlant}（邪恶蘑菇生长）和
 * {@code JungleGrassBlock} 的 {@code PlanteraBulbBlock.canGrow} 均在调用父类前执行，完整保留。
 */
@Mixin(targets = {
        "org.confluence.mod.common.block.natural.spreadable.SpreadingBlock",
        "org.confluence.mod.common.block.natural.spreadable.SpreadingIceBlock",
        "org.confluence.mod.common.block.natural.spreadable.SpreadingSandBlock",
        "org.confluence.mod.common.block.natural.spreadable.SpreadingThornBlock"
}, remap = false)
public abstract class ConfluenceSpreadableMixin {

    @Inject(method = "randomTick", at = @At("HEAD"), cancellable = true, remap = false)
    private void lensouls$stopSpread(
            BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        ci.cancel();
    }
}

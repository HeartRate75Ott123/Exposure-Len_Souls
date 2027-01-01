package com.plumejade.lensouls.mixin;

import com.plumejade.lensouls.entity.PhantomWorldGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 幻灵 tick 期间拦截方块修改与破坏（补齐不经过 {@code canEntityGrief} 的直接 {@code setBlock} / {@code destroyBlock} / {@code removeBlock}）。
 */
@Mixin(Level.class)
public abstract class PhantomLevelGuardMixin {

    @Shadow @Final public boolean isClientSide;

    @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
            at = @At("HEAD"), cancellable = true)
    private void lensouls$guardSetBlock(BlockPos pos, BlockState state, int flags, int recursionLeft,
                                        CallbackInfoReturnable<Boolean> cir) {
        if (!this.isClientSide && PhantomWorldGuard.isActive()) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "removeBlock", at = @At("HEAD"), cancellable = true)
    private void lensouls$guardRemoveBlock(BlockPos pos, boolean isMoving, CallbackInfoReturnable<Boolean> cir) {
        if (!this.isClientSide && PhantomWorldGuard.isActive()) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "destroyBlock(Lnet/minecraft/core/BlockPos;ZLnet/minecraft/world/entity/Entity;I)Z",
            at = @At("HEAD"), cancellable = true)
    private void lensouls$guardDestroyBlock(BlockPos pos, boolean dropBlock, Entity entity, int recursionLeft,
                                            CallbackInfoReturnable<Boolean> cir) {
        if (!this.isClientSide && PhantomWorldGuard.isActive()) {
            cir.setReturnValue(false);
        }
    }
}

package com.plumejade.lensouls.mixin.compat;

import com.plumejade.lensouls.jicanggui.arena.FiveFingerArenaLayout;
import com.plumejade.lensouls.jicanggui.arena.FiveFingerArenaPiece;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import twilightforest.world.components.structures.type.FinalCastleStructure;

/**
 * 将暮色森林原版终焉堡垒（{@link FinalCastleStructure}）替换为「终焉圣骸 · 五指悬庭」。
 * <p>
 * 仅替换 {@code getFirstPiece} 返回的根结构件，完整保留暮色森林的地标网格定位、
 * 魔法地图图标、进度锁（{@code progress_troll}）、酸雨保护与受控刷怪配置。
 */
@Mixin(value = FinalCastleStructure.class, remap = false)
public abstract class FinalCastleStructureMixin {

    @Inject(method = "getFirstPiece", at = @At("HEAD"), cancellable = true)
    private void lensouls$replaceWithFiveFingerArena(
            Structure.GenerationContext context,
            RandomSource random,
            ChunkPos chunkPos,
            int x, int y, int z,
            CallbackInfoReturnable<StructurePiece> cir) {
        int minY = context.heightAccessor().getMinBuildHeight();
        int maxY = context.heightAccessor().getMaxBuildHeight();
        int plazaY = FiveFingerArenaLayout.resolveTwilightPlazaY(y, minY, maxY);
        cir.setReturnValue(new FiveFingerArenaPiece(x, plazaY, z));
    }
}

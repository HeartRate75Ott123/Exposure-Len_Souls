package com.plumejade.lensouls.mixin.flow;

import com.plumejade.lensouls.mindworld.MindWorldFeatureGate;
import com.plumejade.lensouls.mindworld.MindWorldManager;
import com.plumejade.lensouls.mindworld.PermissionSnapshot;
import com.plumejade.lensouls.mindworld.StructureCategoryRegistry;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 一切唯心结构起点生成门控：
 * 只读一次不可变 {@link PermissionSnapshot}，绝不在世界生成线程查询玩家实体或等待主线程。
 */
@Mixin(ChunkGenerator.class)
public abstract class MindWorldChunkGeneratorMixin {

    @Inject(method = "tryGenerateStructure", at = @At("HEAD"), cancellable = true)
    private void lensouls$gateStructureStart(
            StructureSet.StructureSelectionEntry entry,
            StructureManager structureManager,
            RegistryAccess registryAccess,
            RandomState randomState,
            StructureTemplateManager templateManager,
            long seed,
            ChunkAccess chunk,
            ChunkPos chunkPos,
            SectionPos sectionPos,
            CallbackInfoReturnable<Boolean> cir
    ) {
        if (!MindWorldFeatureGate.isEnabled()) {
            return;
        }
        Holder<Structure> holder = entry.structure();
        ResourceLocation key = holder.unwrapKey().map(k -> k.location()).orElse(null);
        if (key == null) {
            return;
        }
        String structureId = key.toString();
        StructureCategoryRegistry registry = MindWorldManager.registry();
        if (registry.isBaselineAllowed(structureId)) {
            return;
        }
        String dimId = resolveDimensionId(structureManager);
        if (dimId == null) {
            return;
        }
        PermissionSnapshot snapshot = MindWorldManager.snapshotForDimension(dimId);
        if (snapshot == null) {
            // 快照尚未发布（例如出生点区块首帧生成）：仅放行基线，未解锁进度结构拦截。
            cir.setReturnValue(false);
            return;
        }
        if (!snapshot.resolveForStructureStart(chunkPos.x, chunkPos.z, structureId)) {
            cir.setReturnValue(false);
        }
    }

    private static String resolveDimensionId(StructureManager structureManager) {
        if (structureManager == null) {
            return null;
        }
        LevelAccessor level = ((StructureManagerAccessor) structureManager).lensouls$getLevel();
        if (level instanceof ServerLevel serverLevel) {
            return serverLevel.dimension().location().toString();
        }
        if (level instanceof WorldGenRegion region) {
            return region.getLevel().dimension().location().toString();
        }
        return null;
    }
}

package com.plumejade.lensouls.jicanggui.arena;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.jicanggui.entity.DawnCoreEntity;
import com.plumejade.lensouls.jicanggui.registry.JicangguiEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePieceAccessor;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

import java.util.Optional;

/**
 * 「终焉圣骸 · 五指悬庭」世界生成结构件（替换暮色森林 {@code FinalCastleStructure}）。
 * <p>
 * 采用「1 个轻量根件 + 39 个 48×48×48 切片件」的分块模式：
 * 每个世界生成区块仅触发与其相交的 1~2 个切片 {@code placeInWorld}，零卡顿、100% 精确还原 v6 NBT。
 */
public final class FiveFingerArenaPiece extends StructurePiece {

    private final int plazaX;
    private final int plazaY;
    private final int plazaZ;

    public FiveFingerArenaPiece(int plazaX, int plazaY, int plazaZ) {
        super(FiveFingerArenaStructures.ROOT_PIECE.get(), 0,
                new BoundingBox(
                        plazaX - 1, plazaY - 1, plazaZ - 1,
                        plazaX + 1, plazaY + 1, plazaZ + 1));
        this.plazaX = plazaX;
        this.plazaY = plazaY;
        this.plazaZ = plazaZ;
    }

    public FiveFingerArenaPiece(StructurePieceSerializationContext ctx, CompoundTag tag) {
        super(FiveFingerArenaStructures.ROOT_PIECE.get(), tag);
        this.plazaX = tag.getInt("PlazaX");
        this.plazaY = tag.getInt("PlazaY");
        this.plazaZ = tag.getInt("PlazaZ");
    }

    public BlockPos getPlazaCenter() {
        return new BlockPos(plazaX, plazaY, plazaZ);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag tag) {
        tag.putInt("PlazaX", plazaX);
        tag.putInt("PlazaY", plazaY);
        tag.putInt("PlazaZ", plazaZ);
    }

    @Override
    public void addChildren(StructurePiece piece, StructurePieceAccessor pieces, RandomSource random) {
        for (FiveFingerArenaLayout.TileSpec spec : FiveFingerArenaLayout.TILES) {
            pieces.addPiece(new TilePiece(spec, plazaX, plazaY, plazaZ));
        }
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator,
                            RandomSource random, BoundingBox chunkBB, ChunkPos chunkPos, BlockPos pivot) {
        // 实际方块由 39 个 TilePiece 分区块精确放置；根件在中心所在区块放置一次「朝之核」，避免多区块重复生成。
        BlockPos center = getPlazaCenter();
        if (chunkBB.isInside(center)) {
            DawnCoreEntity core = JicangguiEntities.DAWN_CORE.get().create(level.getLevel());
            if (core != null) {
                core.moveTo(center.getX() + 0.5D, center.getY() + FiveFingerArenaLayout.DAWN_CORE_Y_OFFSET,
                        center.getZ() + 0.5D, 0.0F, 0.0F);
                core.setMode(DawnCoreEntity.MODE_IDLE_CENTER);
                core.setArenaCenter(center);
                core.setPulse(1.0F);
                level.addFreshEntity(core);
            }
        }
    }

    /** 单个 48×48×48 切片结构件。 */
    public static final class TilePiece extends StructurePiece {
        private final String tileName;
        private final int originX;
        private final int originY;
        private final int originZ;

        public TilePiece(FiveFingerArenaLayout.TileSpec spec, int plazaX, int plazaY, int plazaZ) {
            super(FiveFingerArenaStructures.TILE_PIECE.get(), 1, spec.worldBox(plazaX, plazaY, plazaZ));
            this.tileName = spec.name();
            this.originX = plazaX + spec.rx();
            this.originY = plazaY + spec.ry();
            this.originZ = plazaZ + spec.rz();
        }

        public TilePiece(StructurePieceSerializationContext ctx, CompoundTag tag) {
            super(FiveFingerArenaStructures.TILE_PIECE.get(), tag);
            this.tileName = tag.getString("Tile");
            this.originX = tag.getInt("OX");
            this.originY = tag.getInt("OY");
            this.originZ = tag.getInt("OZ");
        }

        @Override
        protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag tag) {
            tag.putString("Tile", tileName);
            tag.putInt("OX", originX);
            tag.putInt("OY", originY);
            tag.putInt("OZ", originZ);
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator,
                                RandomSource random, BoundingBox chunkBB, ChunkPos chunkPos, BlockPos pivot) {
            if (level.getServer() == null) return;
            StructureTemplateManager mgr = level.getServer().getStructureManager();
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "five_finger_arena/" + tileName);
            Optional<StructureTemplate> opt = mgr.get(id);
            if (opt.isEmpty()) {
                LenSouls.LOGGER.warn("[FiveFingerArena] Missing structure template during worldgen: {}", id);
                return;
            }
            BlockPos origin = new BlockPos(originX, originY, originZ);
            StructurePlaceSettings settings = new StructurePlaceSettings()
                    .setBoundingBox(chunkBB)
                    .setIgnoreEntities(true);
            opt.get().placeInWorld(level, origin, origin, settings, random, Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_CLIENTS);
        }
    }
}

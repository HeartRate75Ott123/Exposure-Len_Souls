package com.plumejade.lensouls.flow;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import java.util.Arrays;
import java.util.Optional;
import java.util.function.Supplier;

public final class SideStructure extends Structure {
    private static final DeferredRegister<StructureType<?>> TYPES=DeferredRegister.create(Registries.STRUCTURE_TYPE,"lensouls");
    private static final DeferredRegister<StructurePieceType> PIECES=DeferredRegister.create(Registries.STRUCTURE_PIECE,"lensouls");
    private static final MapCodec<SideStructure> CODEC=RecordCodecBuilder.mapCodec(b -> b.group(
            settingsCodec(b),com.mojang.serialization.Codec.STRING.fieldOf("site").forGetter((SideStructure s) -> s.site.name)
    ).apply(b,SideStructure::new));
    private static final Supplier<StructureType<SideStructure>> TYPE=TYPES.register("side_site",()->(StructureType<SideStructure>) ()->CODEC);
    private static final Supplier<StructurePieceType> PIECE=PIECES.register("side_site",()->(StructurePieceType) Piece::new);
    final SideSite site;

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        PIECES.register(bus);
    }

    private SideStructure(StructureSettings settings,String name) {
        super(settings);
        site=Arrays.stream(SideSite.values()).filter(s->s.name.equals(name)).findFirst().orElseThrow();
    }

    @Override public StructureType<?> type() { return TYPE.get(); }

    @Override protected Optional<GenerationStub> findGenerationPoint(GenerationContext c) {
        int x=c.chunkPos().getMiddleBlockX(),z=c.chunkPos().getMiddleBlockZ();
        Rotation rot=Rotation.getRandom(c.random());
        int w=(rot.ordinal()%2==0 ? site.width : site.depth)/2;
        int d=(rot.ordinal()%2==0 ? site.depth : site.width)/2;
        int[] heights=new int[9];
        int k=0;
        for (int dx : new int[]{-w,0,w}) for (int dz : new int[]{-d,0,d}) {
            int top=c.chunkGenerator().getBaseHeight(x+dx,z+dz,Heightmap.Types.WORLD_SURFACE_WG,c.heightAccessor(),c.randomState());
            int bed=c.chunkGenerator().getBaseHeight(x+dx,z+dz,Heightmap.Types.OCEAN_FLOOR_WG,c.heightAccessor(),c.randomState());
            if (top>bed) return Optional.empty();
            heights[k++]=bed-1;
        }
        int front=heights[switch (rot) {
            case NONE -> 3;
            case CLOCKWISE_90 -> 7;
            case CLOCKWISE_180 -> 5;
            case COUNTERCLOCKWISE_90 -> 1;
        }];
        Arrays.sort(heights);
        if (Math.abs(front-heights[4])>1) return Optional.empty();
        if (heights[8]-heights[0]> (site==SideSite.ARCHIVE ? 4 : 2)) return Optional.empty();
        if (site!=SideSite.ARCHIVE && heights[4]-heights[0]>1) return Optional.empty();
        int y=heights[4]-site.buried;
        if (y<c.heightAccessor().getMinBuildHeight() || y+10>=c.heightAccessor().getMaxBuildHeight()) return Optional.empty();
        BlockPos origin=new BlockPos(x-site.width/2,y,z-site.depth/2);
        return Optional.of(new GenerationStub(new BlockPos(x,heights[4],z),
                b->b.addPiece(new Piece(c.structureTemplateManager(),site,origin,rot))));
    }

    public static final class Piece extends TemplateStructurePiece {
        private static StructurePlaceSettings settings(int w,int d,Rotation turn) {
            return new StructurePlaceSettings().setRotationPivot(new BlockPos(w/2,0,d/2))
                    .setRotation(turn).setIgnoreEntities(true).setLiquidSettings(net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings.IGNORE_WATERLOGGING);
        }

        Piece(StructureTemplateManager manager, SideSite site,BlockPos origin,Rotation turn) {
            super(PIECE.get(),0,manager,site.id(),site.id().toString(),settings(site.width,site.depth,turn),origin);
        }

        Piece(StructurePieceSerializationContext ctx,CompoundTag tag) {
            super(PIECE.get(),tag,ctx.structureTemplateManager(),id->{
                var size=ctx.structureTemplateManager().getOrCreate(id).getSize();
                return settings(size.getX(),size.getZ(),Rotation.valueOf(tag.getString("SideTurn")));
            });
        }

        @Override protected void addAdditionalSaveData(StructurePieceSerializationContext ctx,CompoundTag tag) {
            super.addAdditionalSaveData(ctx,tag);
            tag.putString("SideTurn",getRotation().name());
        }

        @Override protected void handleDataMarker(String name,BlockPos pos,ServerLevelAccessor level,RandomSource random,BoundingBox box) {}
    }
}

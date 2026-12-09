package com.plumejade.lensouls.jicanggui.arena;

import com.plumejade.lensouls.LenSouls;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 五指悬庭世界生成结构件注册表。
 */
public final class FiveFingerArenaStructures {

    public static final DeferredRegister<StructurePieceType> STRUCTURE_PIECES =
            DeferredRegister.create(Registries.STRUCTURE_PIECE, LenSouls.MODID);

    public static final DeferredHolder<StructurePieceType, StructurePieceType> ROOT_PIECE =
            STRUCTURE_PIECES.register("five_finger_arena_root",
                    () -> (StructurePieceType.ContextlessType) (tag) -> new FiveFingerArenaPiece(null, tag));

    public static final DeferredHolder<StructurePieceType, StructurePieceType> TILE_PIECE =
            STRUCTURE_PIECES.register("five_finger_arena_tile",
                    () -> (StructurePieceType.ContextlessType) (tag) -> new FiveFingerArenaPiece.TilePiece(null, tag));

    private FiveFingerArenaStructures() {
    }

    public static void register(IEventBus modEventBus) {
        STRUCTURE_PIECES.register(modEventBus);
    }
}

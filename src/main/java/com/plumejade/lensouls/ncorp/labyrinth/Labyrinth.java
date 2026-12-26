package com.plumejade.lensouls.ncorp.labyrinth;

import com.plumejade.lensouls.LenSouls;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 「镜像迷宫」（Mirror Labyrinth）维度常量与引导体注册。
 */
public final class Labyrinth {
    private Labyrinth() {}

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, path);
    }

    public static final ResourceKey<Level> KEY =
            ResourceKey.create(Registries.DIMENSION, id("mirror_labyrinth"));

    public static boolean in(Level level) {
        return level != null && KEY.equals(level.dimension());
    }

    // 阶段枚举
    public static final int ARRIVE = 1;    // 入维高空镜头俯冲 + 类反胃扭曲
    public static final int CORRIDOR = 2;  // 血腥长廊与大厅完全无缝互通，可自由往回走
    public static final int TALK = 3;      // 右键中央引导体对话「....这不是我的经验....」
    public static final int TWITCH = 4;    // 对话确认后剧烈抽搐 + 对话框撤离
    public static final int FIGHT = 5;     // 正式开战（真身 + 二阶段假身）
    public static final int VICTORY = 6;   // 击败真身，出口门打开
    public static final int LEAVE = 7;     // 踏入出口门返程

    // 空间几何（每玩家 1024 格独立轨道）
    public static final double FLOOR = 64.0D;
    public static final double SPAWN_Z = 8.0D;
    public static final double HALL_JOIN_Z = 110.0D;
    public static final double CENTRE_Z = 144.0D;
    public static final double HALL_RADIUS = 30.0D;
    public static final double CORRIDOR_HALF_W = 4.6D;
    public static final double EXIT_GATE_Z = 171.5D;
    public static final int SPACING = 1024;

    // 统一建筑壳体与零穿模通行/镜头几何常量（服务端/客户端/渲染器唯一事实源）
    public static final double COR_SHELL_HW = CORRIDOR_HALF_W + 0.95D; // 5.55
    public static final double COR_SHELL_H = 8.4D;
    public static final double COR_SHELL_Z0 = -4.0D;
    public static final double HALL_SHELL_R = HALL_RADIUS + 0.8D;      // 30.8
    public static final double HALL_SHELL_H = 13.4D;
    public static final double JOIN_DZ = Math.sqrt(HALL_SHELL_R * HALL_SHELL_R - COR_SHELL_HW * COR_SHELL_HW);
    public static final double JOIN_Z = CENTRE_Z - JOIN_DZ;            // 113.7041...
    public static final double DOOR_HALF_ANG = Math.asin(COR_SHELL_HW / HALL_SHELL_R);
    public static final double FIGHT_GATE_Z = JOIN_Z + 0.18D;          // 113.884...

    // 安全通行边界（扣除玩家碰撞半径 0.30 后仍与立柱/档案架保持 >=0.28 格净空）
    public static final double WALK_CORRIDOR_HW = 4.25D;
    public static final double WALK_CORRIDOR_MIN_Z = 1.5D;
    public static final double WALK_HALL_R = 28.40D;
    public static final double BOSS_HALL_R = 27.80D;

    // 演出时长
    public static final double ARRIVE_SECONDS = 3.25D;
    public static final double TWITCH_SECONDS = 1.45D;
    public static final double LEAVE_SECONDS = 0.75D;

    private static final DeferredRegister<EntityType<?>> TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, LenSouls.MODID);

    public static final DeferredHolder<EntityType<?>, EntityType<LabyrinthGuideEntity>> GUIDE =
            TYPES.register("labyrinth_guide", () -> EntityType.Builder.<LabyrinthGuideEntity>of(
                            LabyrinthGuideEntity::new, MobCategory.MISC)
                    .sized(0.96f, 2.40f)
                    .noSave()
                    .noSummon()
                    .fireImmune()
                    .clientTrackingRange(16)
                    .updateInterval(2)
                    .build("labyrinth_guide"));

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
        modBus.addListener(Labyrinth::attributes);
        NeoForge.EVENT_BUS.register(LabyrinthServer.class);
    }

    private static void attributes(EntityAttributeCreationEvent event) {
        event.put(GUIDE.get(), Mob.createMobAttributes().build());
    }
}

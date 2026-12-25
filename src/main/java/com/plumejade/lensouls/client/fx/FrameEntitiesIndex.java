package com.plumejade.lensouls.client.fx;

import com.plumejade.lensouls.jicanggui.entity.DawnCoreEntity;
import com.plumejade.lensouls.jicanggui.entity.JicangguiEntity;
import com.plumejade.lensouls.wenjing.entity.PhantomWolfEntity;
import com.plumejade.lensouls.wenjing.entity.WenJingBarrageEntity;
import com.plumejade.lensouls.wenjing.entity.WenJingBoltEntity;
import com.plumejade.lensouls.wenjing.entity.WenJingDroneEntity;
import com.plumejade.lensouls.wenjing.entity.WenJingEntity;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayList;
import java.util.List;

/** 仅在渲染线程使用。世界特效只共享同一阶段事件，HUD 另取一次当帧候选。 */
public final class FrameEntitiesIndex {
    private static final FrameEntitiesIndex WORLD = new FrameEntitiesIndex();
    private static final List<Entity> BOSSES = new ArrayList<>();
    private static ClientLevel worldLevel, hudLevel;
    private static RenderLevelStageEvent pass;
    private final List<Entity> wenJing = new ArrayList<>();
    private final List<DawnCoreEntity> cores = new ArrayList<>();

    private FrameEntitiesIndex() {}

    public static FrameEntitiesIndex world(ClientLevel level, RenderLevelStageEvent event) {
        if (worldLevel == level && pass == event) return WORLD;
        WORLD.wenJing.clear();
        WORLD.cores.clear();
        for (Entity e : level.entitiesForRendering()) {
            if (e instanceof DawnCoreEntity core) WORLD.cores.add(core);
            if (e instanceof WenJingBarrageEntity || e instanceof WenJingEntity
                    || e instanceof WenJingDroneEntity || e instanceof PhantomWolfEntity
                    || e instanceof WenJingBoltEntity) WORLD.wenJing.add(e);
        }
        worldLevel = level;
        pass = event;
        return WORLD;
    }

    public List<Entity> wenJing() { return wenJing; }
    public List<DawnCoreEntity> cores() { return cores; }

    public static List<Entity> bosses(ClientLevel level) {
        if (hudLevel != level) {
            BOSSES.clear();
            for (Entity e : level.entitiesForRendering()) {
                if (e instanceof WenJingEntity || e instanceof JicangguiEntity) BOSSES.add(e);
            }
            hudLevel = level;
        }
        return BOSSES;
    }

    public static void clear() {
        pass = null;
        worldLevel = hudLevel = null;
        WORLD.wenJing.clear();
        WORLD.cores.clear();
        BOSSES.clear();
    }
}

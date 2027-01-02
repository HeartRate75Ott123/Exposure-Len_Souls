package com.plumejade.lensouls.mindworld;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 一切唯心服务端运行期接线：
 * <ul>
 *   <li>注册结构分类数据包加载器 {@link MindWorldStructureLoader}</li>
 *   <li>定期在主线程发布各维度不可变 {@link PermissionSnapshot} 供世界生成线程无锁读取</li>
 *   <li>停服时清理快照与远程搜索状态</li>
 * </ul>
 */
public final class MindWorldRuntime {

    private static final AtomicLong SNAPSHOT_VERSION = new AtomicLong(1L);

    private MindWorldRuntime() {
    }

    @SubscribeEvent
    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new MindWorldStructureLoader());
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (MindWorldFeatureGate.isEnabled()) {
            publishAllDimensions(event.getServer());
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (!MindWorldFeatureGate.isEnabled()) {
            return;
        }
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % 20 == 0) {
            publishAllDimensions(server);
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        MindWorldManager.clearAll();
    }

    public static void publishAllDimensions(MinecraftServer server) {
        if (server == null) {
            return;
        }
        StructureCategoryRegistry registry = MindWorldManager.registry();
        int radiusChunks = Math.max(8, server.getPlayerList().getViewDistance() + 4);
        long version = SNAPSHOT_VERSION.getAndIncrement();
        for (ServerLevel level : server.getAllLevels()) {
            List<ServerPlayer> players = level.players();
            List<PermissionSnapshot.LocalPlayerCoverage> coverages = new ArrayList<>(players.size());
            for (ServerPlayer player : players) {
                PlayerMindWorldState state = MindWorldAttachments.getIfPresentOrEmpty(player).state();
                PlayerMindWorldState.EffectiveView view = state.effectiveView(player.isCreative());
                Set<String> allowed = new HashSet<>();
                if (!view.creativeAllAccess()) {
                    for (StructureCategoryEntry entry : registry.entries().values()) {
                        if (!entry.baselineAlwaysAllow() && registry.isAllowedForPlayer(entry.structureId(), view)) {
                            allowed.add(entry.structureId());
                        }
                    }
                }
                coverages.add(new PermissionSnapshot.LocalPlayerCoverage(
                        player.getUUID(),
                        player.chunkPosition().x,
                        player.chunkPosition().z,
                        radiusChunks,
                        view.creativeAllAccess(),
                        allowed
                ));
            }
            MindWorldManager.publishSnapshot(new PermissionSnapshot(
                    version,
                    level.dimension().location().toString(),
                    registry,
                    coverages,
                    com.plumejade.lensouls.flow.SideLocator.grants(level)
            ));
        }
    }
}

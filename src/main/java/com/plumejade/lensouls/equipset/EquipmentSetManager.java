package com.plumejade.lensouls.equipset;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 装备套装生命周期管理器。
 * <p>
 * 驱动匹配引擎与 {@link EquipmentSetEffectApplier} 执行层：
 * 换装/登录/重生/换维/离线/reload 精确同步并清除旧修饰符，规则表或药水活跃集为空时 O(1) 短路返回。
 */
public final class EquipmentSetManager {

    private static final EquipmentSetEngine ENGINE = new EquipmentSetEngine();

    static {
        ENGINE.addListener(EquipmentSetEffectApplier.INSTANCE);
    }

    private EquipmentSetManager() {
    }

    public static EquipmentSetEngine engine() {
        return ENGINE;
    }

    public static void onDefinitionsReloaded(EquipmentSetRegistrySnapshot next) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (next == null || next.isEmpty()) {
            EquipmentSetEffectApplier.INSTANCE.clearAll(server);
            ENGINE.replaceRegistry(EquipmentSetRegistrySnapshot.EMPTY, null);
            return;
        }
        Map<UUID, EquipmentSnapshot> online = new HashMap<>();
        if (server != null) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                online.put(player.getUUID(), EquipmentSnapshotAdapter.fromLivingEntity(player));
            }
        }
        ENGINE.replaceRegistry(next, online);
        // 即使命中阈值集合未变化，规则数值可能已变更：对全部在线玩家无条件重新同步一次
        if (server != null) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                EquipmentSetEffectApplier.INSTANCE.syncPlayer(player, ENGINE.currentResult(player.getUUID()), next);
            }
        }
    }

    @SubscribeEvent
    public static void onEquipmentChange(LivingEquipmentChangeEvent event) {
        if (ENGINE.registry().isEmpty()) {
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (EquipmentSnapshotAdapter.fromVanillaSlot(event.getSlot()) == null) {
            return;
        }
        ENGINE.evaluateIncremental(player.getUUID(), EquipmentSnapshotAdapter.fromLivingEntity(player));
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (ENGINE.registry().isEmpty()) return;
        if (event.getEntity() instanceof ServerPlayer player) {
            EquipmentSetMatchResult res = ENGINE.evaluateFull(player.getUUID(), EquipmentSnapshotAdapter.fromLivingEntity(player));
            EquipmentSetEffectApplier.INSTANCE.syncPlayer(player, res, ENGINE.registry());
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (ENGINE.registry().isEmpty()) return;
        if (event.getEntity() instanceof ServerPlayer player) {
            EquipmentSetMatchResult res = ENGINE.evaluateFull(player.getUUID(), EquipmentSnapshotAdapter.fromLivingEntity(player));
            EquipmentSetEffectApplier.INSTANCE.syncPlayer(player, res, ENGINE.registry());
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (ENGINE.registry().isEmpty()) return;
        if (event.getEntity() instanceof ServerPlayer player) {
            EquipmentSetMatchResult res = ENGINE.evaluateFull(player.getUUID(), EquipmentSnapshotAdapter.fromLivingEntity(player));
            EquipmentSetEffectApplier.INSTANCE.syncPlayer(player, res, ENGINE.registry());
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            EquipmentSetEffectApplier.INSTANCE.onPlayerLoggedOut(player);
            ENGINE.removePlayer(player.getUUID());
        } else if (event.getEntity() != null) {
            ENGINE.removePlayer(event.getEntity().getUUID());
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        EquipmentSetEffectApplier.INSTANCE.onServerTick(event.getServer());
    }

    public static void clearAll() {
        EquipmentSetEffectApplier.INSTANCE.clearAll(null);
        ENGINE.clearAll();
    }

    /** 只读调试视图，供 /lensouls equipset debug 命令调用 */
    public static String formatDebugSummary(ServerPlayer player) {
        EquipmentSetRegistrySnapshot reg = ENGINE.registry();
        EquipmentSnapshot liveSnap = EquipmentSnapshotAdapter.fromLivingEntity(player);
        EquipmentSetMatchResult match = reg.isEmpty()
                ? EquipmentSetMatchResult.EMPTY
                : ENGINE.currentResult(player.getUUID());
        StringBuilder sb = new StringBuilder();
        sb.append("[EquipSet] 规则数=").append(reg.size())
                .append(", 追踪玩家=").append(ENGINE.trackedPlayerCount())
                .append(", 最近错误=").append(reg.lastErrors().size())
                .append("\n当前 6 槽快照: ");
        for (EquipmentSetSlot slot : EquipmentSetSlot.values()) {
            sb.append(slot.serializedName()).append("=").append(liveSnap.get(slot)).append(" ");
        }
        sb.append("\n命中套装数=").append(match.matches().size());
        for (EquipmentSetMatch m : match.matches().values()) {
            sb.append("\n  - ").append(m.setId())
                    .append(" count=").append(m.pieceCount())
                    .append(" slots=").append(m.matchedSlots())
                    .append(" active=").append(m.activeThresholds());
        }
        return sb.toString();
    }
}

package com.plumejade.lensouls.equipset;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 纯 Java 的装备套装运行时状态机（S2 + S3）。
 * <p>
 * 按玩家 UUID 严格隔离快照与命中缓存；空规则表直接 O(1) 返回且不写入任何缓存。
 */
public final class EquipmentSetEngine {

    private final Map<UUID, EquipmentSnapshot> lastSnapshots = new ConcurrentHashMap<>();
    private final Map<UUID, EquipmentSetMatchResult> lastResults = new ConcurrentHashMap<>();
    private final List<EquipmentSetChangeListener> listeners = new CopyOnWriteArrayList<>();

    private volatile EquipmentSetRegistrySnapshot registry = EquipmentSetRegistrySnapshot.EMPTY;

    public EquipmentSetRegistrySnapshot registry() {
        return registry;
    }

    public void addListener(EquipmentSetChangeListener listener) {
        if (listener != null) {
            listeners.add(listener);
        }
    }

    public void removeListener(EquipmentSetChangeListener listener) {
        listeners.remove(listener);
    }

    /**
     * 更新规则快照。空表时清空所有玩家缓存。
     */
    public void replaceRegistry(EquipmentSetRegistrySnapshot next, Map<UUID, EquipmentSnapshot> onlineSnapshots) {
        EquipmentSetRegistrySnapshot safe = next == null ? EquipmentSetRegistrySnapshot.EMPTY : next;
        this.registry = safe;
        if (safe.isEmpty()) {
            lastSnapshots.clear();
            lastResults.clear();
            return;
        }
        if (onlineSnapshots != null) {
            for (Map.Entry<UUID, EquipmentSnapshot> entry : onlineSnapshots.entrySet()) {
                evaluateFull(entry.getKey(), entry.getValue());
            }
        }
    }

    /**
     * 槽位变动触发的增量更新。若规则表为空则 O(1) 直接返回。
     */
    public EquipmentSetMatchResult evaluateIncremental(UUID playerId, EquipmentSnapshot snapshot) {
        EquipmentSetRegistrySnapshot reg = this.registry;
        if (reg.isEmpty() || playerId == null || snapshot == null) {
            return EquipmentSetMatchResult.EMPTY;
        }
        EquipmentSnapshot prevSnap = lastSnapshots.get(playerId);
        if (prevSnap == null) {
            return evaluateFull(playerId, snapshot);
        }
        Set<EquipmentSetSlot> changedSlots = prevSnap.diffSlots(snapshot);
        if (changedSlots.isEmpty()) {
            return lastResults.getOrDefault(playerId, EquipmentSetMatchResult.EMPTY);
        }
        EquipmentSetMatchResult prevRes = lastResults.getOrDefault(playerId, EquipmentSetMatchResult.EMPTY);
        EquipmentSetMatchResult nextRes = EquipmentSetMatcher.matchAffected(snapshot, changedSlots, prevRes, reg);
        commit(playerId, snapshot, prevRes, nextRes);
        return nextRes;
    }

    /**
     * 登录/重生/跨维/重载触发的全量评估。
     */
    public EquipmentSetMatchResult evaluateFull(UUID playerId, EquipmentSnapshot snapshot) {
        EquipmentSetRegistrySnapshot reg = this.registry;
        if (reg.isEmpty() || playerId == null || snapshot == null) {
            return EquipmentSetMatchResult.EMPTY;
        }
        EquipmentSetMatchResult prevRes = lastResults.getOrDefault(playerId, EquipmentSetMatchResult.EMPTY);
        EquipmentSetMatchResult nextRes = EquipmentSetMatcher.matchAll(snapshot, reg);
        commit(playerId, snapshot, prevRes, nextRes);
        return nextRes;
    }

    private void commit(UUID playerId, EquipmentSnapshot snapshot, EquipmentSetMatchResult prevRes, EquipmentSetMatchResult nextRes) {
        lastSnapshots.put(playerId, snapshot);
        if (nextRes.isEmpty()) {
            lastResults.remove(playerId);
        } else {
            lastResults.put(playerId, nextRes);
        }
        EquipmentSetMatchDiff diff = EquipmentSetMatcher.diff(prevRes, nextRes);
        if (!diff.isEmpty()) {
            for (EquipmentSetChangeListener listener : listeners) {
                listener.onMatchChanged(playerId, nextRes, diff);
            }
        }
    }

    public EquipmentSetMatchResult currentResult(UUID playerId) {
        if (playerId == null) return EquipmentSetMatchResult.EMPTY;
        return lastResults.getOrDefault(playerId, EquipmentSetMatchResult.EMPTY);
    }

    public EquipmentSnapshot currentSnapshot(UUID playerId) {
        if (playerId == null) return EquipmentSnapshot.EMPTY;
        return lastSnapshots.getOrDefault(playerId, EquipmentSnapshot.EMPTY);
    }

    public void removePlayer(UUID playerId) {
        if (playerId == null) return;
        lastSnapshots.remove(playerId);
        lastResults.remove(playerId);
    }

    public void clearAll() {
        lastSnapshots.clear();
        lastResults.clear();
    }

    public int trackedPlayerCount() {
        return lastSnapshots.size();
    }
}

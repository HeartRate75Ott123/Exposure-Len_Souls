package com.plumejade.lensouls.boss;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;

import java.util.ArrayList;
import java.util.List;

/**
 * 客户端 BOSS 韧性缓存。
 * <p>
 * 由 S2C 包 {@link ToughnessSyncPacket} 更新，
 * 供 {@link ToughnessBarRenderer} 和定身闪烁渲染读取。
 */
public class BossToughnessClientCache {

    private static final List<ToughnessEntry> entries = new ArrayList<>();
    private static final Int2ObjectOpenHashMap<ToughnessEntry> byId = new Int2ObjectOpenHashMap<>();

    public static void update(List<ToughnessEntry> newEntries) {
        clear();
        entries.addAll(newEntries);
        for (ToughnessEntry entry : entries) byId.putIfAbsent(entry.entityId(), entry);
        if (newEntries.isEmpty()) ToughnessBarRenderer.clear();
    }

    public static List<ToughnessEntry> getEntries() {
        return entries;
    }

    /** 某实体是否处于破防定身状态 */
    public static boolean isStunned(int entityId) {
        ToughnessEntry entry = find(entityId);
        return entry != null && entry.broken();
    }

    /** 某实体是否处于削韧无敌窗口 */
    public static boolean isInvincible(int entityId) {
        ToughnessEntry entry = find(entityId);
        return entry != null && entry.invincible();
    }

    /** 查找实体的韧性条目（Jade 显示韧性值用） */
    public static ToughnessEntry find(int entityId) {
        if (byId.isEmpty()) return null;
        return byId.get(entityId);
    }

    public static void clear() {
        entries.clear();
        byId.clear();
    }
}

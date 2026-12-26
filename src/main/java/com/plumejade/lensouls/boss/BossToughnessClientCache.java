package com.plumejade.lensouls.boss;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;

import java.util.ArrayList;
import java.util.List;

/**
 * 客户端 BOSS 韧性缓存。
 * <p>
 * 由 S2C 包 {@link ToughnessSyncPacket} 更新，
 * 供 {@link com.plumejade.lensouls.client.fx.ToughnessCoreRenderer} 和定身红光渲染读取。
 */
public class BossToughnessClientCache {

    private static final List<ToughnessEntry> entries = new ArrayList<>();
    private static final Int2ObjectOpenHashMap<ToughnessEntry> byId = new Int2ObjectOpenHashMap<>();

    public static void update(List<ToughnessEntry> newEntries) {
        update(newEntries, false);
    }

    public static void update(List<ToughnessEntry> newEntries, boolean partial) {
        if (!partial) clear();
        for (ToughnessEntry entry : newEntries) {
            ToughnessEntry old = byId.put(entry.entityId(), entry);
            if (old == null) entries.add(entry);
            else entries.set(entries.indexOf(old), entry);
        }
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

package com.plumejade.lensouls.client.hud;

import com.plumejade.lensouls.network.TargetHudSyncPacket;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 客户端注视目标快照缓存（纯数据类，服务端安全可加载）。
 */
public final class TargetHudClientCache {

    public record Snapshot(
            int entityId,
            float health,
            float maxHealth,
            float armor,
            float armorToughness,
            List<TargetHudSyncPacket.EffectEntry> effects,
            long receivedNanos
    ) {}

    private static volatile Snapshot current;

    private TargetHudClientCache() {}

    public static void update(TargetHudSyncPacket packet) {
        current = new Snapshot(
                packet.entityId(),
                packet.health(),
                packet.maxHealth(),
                packet.armor(),
                packet.armorToughness(),
                packet.effects(),
                System.nanoTime()
        );
    }

    @Nullable
    public static Snapshot getForEntity(int entityId) {
        Snapshot snap = current;
        if (snap == null || snap.entityId() != entityId) return null;
        return snap;
    }

    public static void clear() {
        current = null;
    }
}

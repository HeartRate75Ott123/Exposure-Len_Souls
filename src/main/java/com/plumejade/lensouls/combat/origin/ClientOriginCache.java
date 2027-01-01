package com.plumejade.lensouls.combat.origin;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 客户端轻出身缓存（由 {@link OriginSyncPacket} 同步）。 */
public final class ClientOriginCache {

    private static volatile PlayerOrigin localOrigin = PlayerOrigin.NONE;
    private static final Map<UUID, PlayerOrigin> OTHERS = new ConcurrentHashMap<>();

    private ClientOriginCache() {}

    public static PlayerOrigin local() {
        return localOrigin;
    }

    public static void setLocal(PlayerOrigin origin) {
        localOrigin = origin == null ? PlayerOrigin.NONE : origin;
    }

    public static void clear() {
        localOrigin = PlayerOrigin.NONE;
        OTHERS.clear();
    }
}

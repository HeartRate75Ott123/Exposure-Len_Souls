package com.plumejade.lensouls.negative.client;

/**
 * 负能量客户端镜像缓存（仅由 S2C {@link com.plumejade.lensouls.negative.economy.NegativeEnergySyncPacket} 更新）。
 */
public final class NegativeEnergyClientCache {

    private static volatile boolean unlocked;
    private static volatile int balance;

    private NegativeEnergyClientCache() {}

    public static void update(boolean isUnlocked, int newBalance) {
        unlocked = isUnlocked;
        balance = Math.max(0, newBalance);
    }

    public static boolean isUnlocked() {
        return unlocked;
    }

    public static int getBalance() {
        return balance;
    }

    public static void clear() {
        unlocked = false;
        balance = 0;
    }
}

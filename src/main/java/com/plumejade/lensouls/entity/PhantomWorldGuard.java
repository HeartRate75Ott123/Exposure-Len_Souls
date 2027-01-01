package com.plumejade.lensouls.entity;

/**
 * 线程级幻灵世界副作用护栏。
 * <p>
 * 仅在服务端 {@code ServerLevel.tickNonPassenger} 驱动幻灵本体或随从的 AI 期间置位，
 * 用于零侵入地拦截 {@code setBlock} / {@code removeBlock} / {@code destroyBlock} /
 * {@code setDayTime} / {@code setWeatherParameters}，防止借体 Boss 改地形、改昼夜或改天气。
 */
public final class PhantomWorldGuard {

    private static final ThreadLocal<Integer> DEPTH = ThreadLocal.withInitial(() -> 0);

    private PhantomWorldGuard() {}

    public static void enter() {
        DEPTH.set(DEPTH.get() + 1);
    }

    public static void exit() {
        int next = DEPTH.get() - 1;
        if (next <= 0) {
            DEPTH.remove();
        } else {
            DEPTH.set(next);
        }
    }

    public static boolean isActive() {
        return DEPTH.get() > 0;
    }

    public static void clear() {
        DEPTH.remove();
    }
}

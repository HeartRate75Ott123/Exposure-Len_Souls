package com.plumejade.lensouls.mindworld;

import com.plumejade.lensouls.Config;

/**
 * 一切唯心总开关与调试观察门控。
 * <p>
 * 默认关闭（{@code enabled = false}）：不改世界生成、不改指南针、不写档、不启后台任务。
 */
public final class MindWorldFeatureGate {

    private MindWorldFeatureGate() {
    }

    public static boolean isEnabled() {
        try {
            return Config.MINDWORLD_ENABLED.get();
        } catch (IllegalStateException ignored) {
            return false;
        }
    }

    public static boolean isDebugObserve() {
        try {
            return Config.MINDWORLD_DEBUG_OBSERVE.get();
        } catch (IllegalStateException ignored) {
            return false;
        }
    }

    public static String multiMemberGroupPolicy() {
        try {
            return Config.MINDWORLD_MULTI_MEMBER_GROUP_POLICY.get();
        } catch (IllegalStateException ignored) {
            return "target_only";
        }
    }
}

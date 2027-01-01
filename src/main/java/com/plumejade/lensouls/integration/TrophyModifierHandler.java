package com.plumejade.lensouls.integration;

import com.plumejade.lensouls.attribute.ModAttributes;
import net.minecraft.server.level.ServerPlayer;

/**
 * 韧性修饰结算入口（已从旧暮色战利品头饰随机词条迁移至标准玩家属性）。
 * <p>
 * 暮色 8 个头饰现回归纯展示与强化材料，不再随机 roll 词条、不再叠加强度；
 * 三项数值统一由重要主线 BOSS 照片通过 {@link ModAttributes} 提供，
 * 天然受同生物去重与相册结算控制（无额外玩法硬上限，仅保留物理安全下界）。
 */
public final class TrophyModifierHandler {

    private TrophyModifierHandler() {}

    /** 单次削韧点数加算（含普通拍与金窗拍）。 */
    public static float applyHitsModifier(ServerPlayer player, float baseHits) {
        if (player == null) return baseHits;
        var inst = player.getAttribute(ModAttributes.TOUGHNESS_HITS_BONUS);
        float bonus = inst == null ? 0.0f : (float) inst.getValue();
        return baseHits + bonus;
    }

    /** 破韧定身时长倍率（基础 1.0，保底 1 tick）。 */
    public static int applyStunModifier(ServerPlayer player, int baseStun) {
        if (player == null) return baseStun;
        var inst = player.getAttribute(ModAttributes.TOUGHNESS_STUN_BONUS);
        float mult = inst == null ? 1.0f : (float) inst.getValue();
        return Math.max(1, Math.round(baseStun * mult));
    }

    /** 削韧白霸体/间隔时长倍率（基础 1.0，越小越短，保底 1 tick）。 */
    public static int applyInvincibleModifier(ServerPlayer player, int baseInvincible) {
        if (player == null) return baseInvincible;
        var inst = player.getAttribute(ModAttributes.TOUGHNESS_INTERVAL_MULT);
        float mult = inst == null ? 1.0f : (float) inst.getValue();
        return Math.max(1, Math.round(baseInvincible * mult));
    }
}

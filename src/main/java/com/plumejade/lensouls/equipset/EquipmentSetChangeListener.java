package com.plumejade.lensouls.equipset;

import java.util.UUID;

/**
 * 装备套装匹配变更通知接口（S3 预留给未来奖励模块）。
 * 首版无任何游戏内奖励实现。
 */
@FunctionalInterface
public interface EquipmentSetChangeListener {
    void onMatchChanged(UUID playerId, EquipmentSetMatchResult current, EquipmentSetMatchDiff diff);
}

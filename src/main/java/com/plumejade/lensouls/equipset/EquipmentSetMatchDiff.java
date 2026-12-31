package com.plumejade.lensouls.equipset;

import java.util.List;

/**
 * 两次匹配结果间的增量变化（供未来奖励模块或调试日志监听）。
 */
public record EquipmentSetMatchDiff(
        List<String> activated,
        List<String> deactivated,
        List<String> updated
) {
    public boolean isEmpty() {
        return activated.isEmpty() && deactivated.isEmpty() && updated.isEmpty();
    }
}

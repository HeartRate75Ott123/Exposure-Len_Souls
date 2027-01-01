package com.plumejade.lensouls.gacha;

import java.util.List;

/**
 * 奖池定义（饰品 / 附魔 / 矿物补给）。
 */
public record GachaPoolDef(
        String id,
        int order,
        String titleKey,
        String subtitleKey,
        int singleCost,
        int tenCost,
        int epicPityThreshold,
        int legendaryPityThreshold,
        List<GachaEntryDef> entries
) {
}

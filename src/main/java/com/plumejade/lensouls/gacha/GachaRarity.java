package com.plumejade.lensouls.gacha;

import com.plumejade.lensouls.client.ui.SurveyUiKit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

/**
 * 补给测绘品级枚举（5 档浅底高对比白雾测绘配色，借鉴 Hunter History {@code RarityTiers}）。
 */
public enum GachaRarity {
    COMMON(0, "common", 0xFF64748B, 0xFFEDF1F6),
    UNCOMMON(1, "uncommon", SurveyUiKit.EMERALD, 0xFFE6F4EE),
    RARE(2, "rare", SurveyUiKit.COBALT, SurveyUiKit.COBALT_SOFT),
    EPIC(3, "epic", 0xFF7C3AED, 0xFFF1EBFE),
    LEGENDARY(4, "legendary", SurveyUiKit.GOLD, 0xFFFAF1DC);

    private static final GachaRarity[] ALL = {COMMON, UNCOMMON, RARE, EPIC, LEGENDARY};
    private static final GachaRarity[] TIERS_2 = {COMMON, LEGENDARY};
    private static final GachaRarity[] TIERS_3 = {COMMON, RARE, LEGENDARY};
    private static final GachaRarity[] TIERS_4 = {COMMON, UNCOMMON, EPIC, LEGENDARY};

    private final int level;
    private final String id;
    private final int color;
    private final int softBg;

    GachaRarity(int level, String id, int color, int softBg) {
        this.level = level;
        this.id = id;
        this.color = color;
        this.softBg = softBg;
    }

    public int level() {
        return level;
    }

    public String id() {
        return id;
    }

    public int color() {
        return color;
    }

    public int softBg() {
        return softBg;
    }

    public String langKey() {
        return "gui.lensouls.gacha.rarity." + id;
    }

    public static GachaRarity parseOrNull(String name) {
        if (name == null || name.isBlank()) return null;
        return switch (name.trim().toLowerCase(Locale.ROOT)) {
            case "common" -> COMMON;
            case "uncommon" -> UNCOMMON;
            case "rare" -> RARE;
            case "epic" -> EPIC;
            case "legendary" -> LEGENDARY;
            default -> null;
        };
    }

    public static GachaRarity byOrdinalSafe(int ord) {
        if (ord < 0 || ord >= ALL.length) return COMMON;
        return ALL[ord];
    }

    /**
     * 按当前阶段池内有效权重降序均匀分配 5 档品级；
     * 若条目本身显式指定了 {@code override}，直接采用覆盖值且不干扰其余条目的相对分档。
     */
    public static List<GachaRarity> assignRelative(List<Integer> weights, List<GachaRarity> overrides) {
        int n = weights.size();
        if (n == 0) return List.of();

        TreeSet<Integer> uniqueWeights = new TreeSet<>(Collections.reverseOrder());
        for (int i = 0; i < n; i++) {
            if (overrides.get(i) != null) continue;
            int w = weights.get(i);
            if (w > 0) uniqueWeights.add(w);
        }

        int k = uniqueWeights.size();
        Map<Integer, GachaRarity> map = new HashMap<>(k);
        int rank = 0;
        for (Integer w : uniqueWeights) {
            map.put(w, rarityForRank(rank, k));
            rank++;
        }

        List<GachaRarity> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            GachaRarity ov = overrides.get(i);
            if (ov != null) {
                out.add(ov);
            } else {
                int w = weights.get(i);
                out.add(w <= 0 ? COMMON : map.getOrDefault(w, COMMON));
            }
        }
        return out;
    }

    private static GachaRarity rarityForRank(int rank, int totalRanks) {
        if (totalRanks <= 1) return COMMON;
        if (totalRanks == 2) return TIERS_2[rank];
        if (totalRanks == 3) return TIERS_3[rank];
        if (totalRanks == 4) return TIERS_4[rank];
        int tier = (int) ((rank * (long) ALL.length) / totalRanks);
        if (tier >= ALL.length) tier = ALL.length - 1;
        return ALL[tier];
    }
}

package com.plumejade.lensouls.barrage;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

/**
 * 12 种照片套装「弹幕变体（Barrage Mutator）」。
 * <p>
 * 同一张 Boss/趣味生物照片在不同套装中可呈现截然不同的弹道、资源循环或元素融合形态；
 * 几何类变体同时最多生效 2 个，防止实体数量指数膨胀。
 */
public enum BarrageMutator {
    // 几何 / 弹道（上限同时激活 2 个）
    SPLIT_FAN("split_fan", Category.GEOMETRY),
    HOMING_LOCK("homing_lock", Category.GEOMETRY),
    RICOCHET("ricochet", Category.GEOMETRY),
    ORBITAL_GUARD("orbital_guard", Category.GEOMETRY),
    ECHO_AFTERSHOCK("echo_aftershock", Category.GEOMETRY),

    // 资源 / 节奏
    OVERCHARGE("overcharge", Category.RESOURCE),
    SIPHON_STAMINA("siphon_stamina", Category.RESOURCE),
    FOCUS_VOLLEY("focus_volley", Category.RESOURCE),

    // 机制 / 融合
    ELEMENTAL_IMBUE("elemental_imbue", Category.MECHANISM),
    FROSTFIRE_FUSION("frostfire_fusion", Category.MECHANISM),
    SWITCH_SALVO("switch_salvo", Category.MECHANISM),
    COUNTER_RIPOSTE("counter_riposte", Category.MECHANISM);

    public enum Category {
        GEOMETRY, RESOURCE, MECHANISM
    }

    public static final int MAX_GEOMETRY_ACTIVE = 2;

    private final String id;
    private final Category category;

    BarrageMutator(String id, Category category) {
        this.id = id;
        this.category = category;
    }

    public String id() {
        return id;
    }

    public Category category() {
        return category;
    }

    public static BarrageMutator byId(String id) {
        if (id == null) return null;
        String lower = id.trim().toLowerCase(Locale.ROOT);
        if ("execute_barrage".equals(lower)) return COUNTER_RIPOSTE;
        for (BarrageMutator m : values()) {
            if (m.id.equals(lower)) return m;
        }
        return null;
    }

    /** 从玩家 {@code lensouls:set_flags -> mutators} 读取当前激活的弹幕变体集合（自动限制几何类最多 2 个）。 */
    public static Set<BarrageMutator> activeOf(ServerPlayer player) {
        EnumSet<BarrageMutator> out = EnumSet.noneOf(BarrageMutator.class);
        if (player == null) return out;
        CompoundTag flags = player.getPersistentData().getCompound("lensouls:set_flags");
        if (!flags.contains("mutators", Tag.TAG_LIST)) return out;
        ListTag list = flags.getList("mutators", Tag.TAG_STRING);
        int geoCount = 0;
        for (int i = 0; i < list.size(); i++) {
            BarrageMutator m = byId(list.getString(i));
            if (m == null || out.contains(m)) continue;
            if (m.category == Category.GEOMETRY) {
                if (geoCount >= MAX_GEOMETRY_ACTIVE) continue;
                geoCount++;
            }
            out.add(m);
        }
        return out;
    }
}

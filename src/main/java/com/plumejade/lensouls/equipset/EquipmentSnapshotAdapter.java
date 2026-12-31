package com.plumejade.lensouls.equipset;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 将 Minecraft {@link LivingEntity} 的 6 槽装备转换为纯 Java {@link EquipmentSnapshot}。
 * <p>
 * 零编译期 TaCZ 依赖：直接通过 {@link DataComponents#CUSTOM_DATA} 的 {@code "GunId"} 字段读取实际枪械 ID
 * （已用 javap 核对 TaCZ 1.2.0-hotfix2 {@code GunItemDataAccessor.GUN_ID_TAG = "GunId"}）。
 */
public final class EquipmentSnapshotAdapter {

    private static final String TACZ_GUN_ID_TAG = "GunId";

    private EquipmentSnapshotAdapter() {
    }

    public static EquipmentSlot toVanillaSlot(EquipmentSetSlot slot) {
        return switch (slot) {
            case HEAD -> EquipmentSlot.HEAD;
            case CHEST -> EquipmentSlot.CHEST;
            case LEGS -> EquipmentSlot.LEGS;
            case FEET -> EquipmentSlot.FEET;
            case MAINHAND -> EquipmentSlot.MAINHAND;
            case OFFHAND -> EquipmentSlot.OFFHAND;
        };
    }

    public static EquipmentSetSlot fromVanillaSlot(EquipmentSlot slot) {
        if (slot == null) return null;
        return switch (slot) {
            case HEAD -> EquipmentSetSlot.HEAD;
            case CHEST -> EquipmentSetSlot.CHEST;
            case LEGS -> EquipmentSetSlot.LEGS;
            case FEET -> EquipmentSetSlot.FEET;
            case MAINHAND -> EquipmentSetSlot.MAINHAND;
            case OFFHAND -> EquipmentSetSlot.OFFHAND;
            default -> null;
        };
    }

    public static EquipmentSnapshot fromLivingEntity(LivingEntity entity) {
        if (entity == null) {
            return EquipmentSnapshot.EMPTY;
        }
        EnumMap<EquipmentSetSlot, ResolvedEquipment> map = new EnumMap<>(EquipmentSetSlot.class);
        for (EquipmentSetSlot slot : EquipmentSetSlot.values()) {
            ItemStack stack = entity.getItemBySlot(toVanillaSlot(slot));
            map.put(slot, resolveStack(stack));
        }
        return new EquipmentSnapshot(map);
    }

    public static ResolvedEquipment resolveStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return ResolvedEquipment.EMPTY;
        }
        ResourceLocation itemKey = BuiltInRegistries.ITEM.getKey(stack.getItem());
        String itemId = itemKey == null ? null : itemKey.toString();

        String gunId = null;
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData != null && !customData.isEmpty()) {
            CompoundTag nbt = customData.copyTag();
            if (nbt.contains(TACZ_GUN_ID_TAG, Tag.TAG_STRING)) {
                String raw = nbt.getString(TACZ_GUN_ID_TAG);
                if (raw != null && !raw.isBlank()) {
                    gunId = raw.trim();
                }
            }
        }

        Set<String> tags = new LinkedHashSet<>();
        stack.getTags().forEach(tagKey -> {
            if (tagKey != null && tagKey.location() != null) {
                tags.add(tagKey.location().toString());
            }
        });

        return new ResolvedEquipment(itemId, gunId, tags);
    }
}

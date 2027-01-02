package com.plumejade.lensouls.equipset;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

import java.util.List;

/**
 * 装备套装阈值效果规格（不可变）。
 */
public final class EquipmentSetEffectSpec {

    public static final int DEFAULT_EFFECT_DURATION_TICKS = 220;
    public static final int EFFECT_RENEW_INTERVAL_TICKS = 80;

    private EquipmentSetEffectSpec() {
    }

    public record AttributeBonus(
            ResourceLocation attributeId,
            double amount,
            AttributeModifier.Operation operation
    ) {
        public AttributeBonus {
            if (attributeId == null) {
                throw new IllegalArgumentException("attributeId must not be null");
            }
            if (!Double.isFinite(amount)) {
                throw new IllegalArgumentException("attribute amount must be finite for " + attributeId);
            }
            if (operation == null) {
                throw new IllegalArgumentException("attribute operation must not be null for " + attributeId);
            }
        }
    }

    public record MobEffectBonus(
            ResourceLocation effectId,
            int amplifier,
            int durationTicks
    ) {
        public MobEffectBonus {
            if (effectId == null) {
                throw new IllegalArgumentException("effectId must not be null");
            }
            if (amplifier < 0) {
                throw new IllegalArgumentException("mob effect amplifier must be >= 0 for " + effectId);
            }
            if (durationTicks <= 0) {
                throw new IllegalArgumentException("mob effect duration_ticks must be > 0 for " + effectId);
            }
        }
    }

    public record ThresholdEffects(
            List<AttributeBonus> attributes,
            List<MobEffectBonus> mobEffects
    ) {
        public static final ThresholdEffects EMPTY = new ThresholdEffects(List.of(), List.of());

        public ThresholdEffects {
            attributes = attributes == null ? List.of() : List.copyOf(attributes);
            mobEffects = mobEffects == null ? List.of() : List.copyOf(mobEffects);
        }

        public boolean isEmpty() {
            return attributes.isEmpty() && mobEffects.isEmpty();
        }
    }
}

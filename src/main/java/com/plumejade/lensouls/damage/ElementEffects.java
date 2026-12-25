package com.plumejade.lensouls.damage;

import com.plumejade.lensouls.effect.ElementInfusionEffect;
import com.plumejade.lensouls.effect.SoulDotEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/** 仅在单次事件的只读阶段使用。攻击取两类首个匹配，防守取两类中的最高等级。 */
public final class ElementEffects {
    private static final ElementEffects EMPTY = new ElementEffects();
    private int seen;
    private final int[] levels = new int[ElementDamage.ALL.size() * 3];

    private ElementEffects() {}

    public static ElementEffects read(Entity entity) {
        if (!(entity instanceof LivingEntity living)) return EMPTY;
        ElementEffects result = null;
        for (MobEffectInstance inst : living.getActiveEffects()) {
            var effect = inst.getEffect().value();
            boolean dot = effect instanceof SoulDotEffect;
            ElementDamage element;
            if (effect instanceof ElementInfusionEffect infusion) element = infusion.getElement();
            else if (effect instanceof SoulDotEffect soul) element = soul.getElement();
            else continue;
            if (element == null) continue;
            if (result == null) result = new ElementEffects();
            int base = element.ordinal() * 3;
            int index = dot ? base + 1 : base;
            int level = inst.getAmplifier() + 1;
            if ((result.seen & (1 << index)) == 0) result.levels[index] = level;
            result.seen |= 1 << index;
            result.levels[base + 2] = Math.max(result.levels[base + 2], level);
        }
        return result == null ? EMPTY : result;
    }

    public float addTo(float value, ElementDamage element) {
        int base = element.ordinal() * 3;
        // 保持浮点累加顺序，不能先把两项相加。
        if ((seen & (1 << base)) != 0) value += ElementDamage.getActivityByLevel(levels[base]);
        if ((seen & (1 << (base + 1))) != 0) value += ElementDamage.getActivityByLevel(levels[base + 1]);
        return value;
    }

    public boolean hasDot(ElementDamage element) {
        return (seen & (1 << (element.ordinal() * 3 + 1))) != 0;
    }

    public int maximum(ElementDamage element) {
        return levels[element.ordinal() * 3 + 2];
    }
}

package com.plumejade.lensouls.combat;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

/** A hit absorbed by a shield or a zero-damage modifier must not award an on-hit buff. */
public final class CombatArtDamage {
    private CombatArtDamage() {}

    public static boolean hit(LivingEntity target, DamageSource source, float damage) {
        float health = target.getHealth();
        float absorption = target.getAbsorptionAmount();
        return target.hurt(source, damage)
                && (target.getHealth() < health || target.getAbsorptionAmount() < absorption || !target.isAlive());
    }
}

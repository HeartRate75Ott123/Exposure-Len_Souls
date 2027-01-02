package com.plumejade.lensouls.mixin.compat;

import com.plumejade.lensouls.boss.StunPauseHelper;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Infernal Dragon: disable the high-armor passive during stun.
 * <p>
 * Because {@link BlockFactorysBossStunMixin} cancels {@code tick()} at HEAD while stunned,
 * armor clearing now runs around {@code hurt()} (HEAD saves &amp; zeroes base armor,
 * RETURN immediately restores it). The {@code tick()} RETURN hook remains purely as a
 * safety fallback to restore saved armor if an abnormal interrupt leaves it non-negative.
 */
@Mixin(targets = "net.unusual.block_factorys_bosses.entity.boss.dragon.boss.InfernalDragonEntity", remap = false)
public abstract class InfernalDragonStunPassiveMixin {

    @Unique
    private double lensoulsSavedArmor = -1;

    @Inject(method = "hurt", at = @At("HEAD"), remap = false, require = 0)
    private void lensoulsNeutralizeArmorOnHurtHead(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (!StunPauseHelper.isStunPaused(self)) return;
        AttributeInstance armor = self.getAttribute(Attributes.ARMOR);
        if (armor != null && lensoulsSavedArmor < 0) {
            lensoulsSavedArmor = armor.getBaseValue();
            armor.setBaseValue(0.0);
        }
    }

    @Inject(method = "hurt", at = @At("RETURN"), remap = false, require = 0)
    private void lensoulsRestoreArmorOnHurtReturn(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (lensoulsSavedArmor < 0) return;
        AttributeInstance armor = ((LivingEntity) (Object) this).getAttribute(Attributes.ARMOR);
        if (armor != null) {
            armor.setBaseValue(lensoulsSavedArmor);
        }
        lensoulsSavedArmor = -1;
    }

    @Inject(method = "tick", at = @At("RETURN"), remap = false, require = 0)
    private void lensoulsNeutralizeArmor(CallbackInfo ci) {
        if (lensoulsSavedArmor < 0) return;
        Entity self = (Entity) (Object) this;
        if (StunPauseHelper.isStunPaused(self)) return;
        AttributeInstance armor = ((LivingEntity) (Object) this).getAttribute(Attributes.ARMOR);
        if (armor != null) {
            armor.setBaseValue(lensoulsSavedArmor);
        }
        lensoulsSavedArmor = -1;
    }
}

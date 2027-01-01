package com.plumejade.lensouls.mixin.compat;

import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 逆卡巴拉·王国（{@code fdbosses:malkuth}）真实血量桥接 Mixin（仅在加载 fdbosses 时启用）。
 */
@Mixin(targets = "com.finderfeed.fdbosses.content.entities.malkuth_boss.MalkuthEntity", remap = false)
public abstract class MalkuthHpBridgeMixin extends LivingEntity {

    protected MalkuthHpBridgeMixin(EntityType<? extends LivingEntity> type, Level level) {
        super(type, level);
    }

    @Inject(method = "hurt", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void lensouls$allowRealDamage(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (source.is(DamageTypes.GENERIC_KILL) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return;
        }
        if (amount > 0f && !this.isDeadOrDying()) {
            cir.setReturnValue(super.hurt(source, amount));
        }
    }

    @Inject(method = "hurtBoss", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void lensouls$bridgeCannonHit(int n, CallbackInfo ci) {
        if (!this.level().isClientSide() && !this.isDeadOrDying() && n > 0) {
            float dmg = this.getMaxHealth() * 0.08f * n;
            super.hurt(this.damageSources().generic(), dmg);
        }
        ci.cancel();
    }

    @Inject(method = "isBelowHalfHP", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void lensouls$phaseFromHp(CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(this.getHealth() <= this.getMaxHealth() * 0.5f);
    }

    @ModifyArg(
            method = "tick",
            at = @At(value = "INVOKE",
                    target = "Lcom/finderfeed/fdlib/systems/hud/bossbars/FDServerBossBar;setPercentage(F)V"),
            index = 0,
            remap = false,
            require = 0
    )
    private float lensouls$bossBarFromHp(float vanilla) {
        return Mth.clamp(this.getHealth() / Math.max(1.0f, this.getMaxHealth()), 0.0f, 1.0f);
    }
}

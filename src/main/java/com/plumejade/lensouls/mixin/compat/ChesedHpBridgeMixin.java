package com.plumejade.lensouls.mixin.compat;

import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 逆卡巴拉·慈悲（{@code fdbosses:chesed}）真实血量桥接 Mixin（仅在加载 fdbosses 时启用）。
 * <ul>
 *   <li>放行常规伤害进入 {@link LivingEntity#hurt}（完整衔接 LenSouls 双抗 / 元素 / 破刹 / 浓雾管线）；</li>
 *   <li>原 {@code decreaseHitCount} 机制命中改为扣除 8% 最大生命真实重创，不再 10 次直接秒杀；</li>
 *   <li>BossBar 与半血二阶段改读真实血量比例；</li>
 *   <li>二阶段硬扣玩家血量保留至少 25% 最大生命，不再硬压到 10 点。</li>
 * </ul>
 */
@Mixin(targets = "com.finderfeed.fdbosses.content.entities.chesed_boss.ChesedEntity", remap = false)
public abstract class ChesedHpBridgeMixin extends LivingEntity {

    protected ChesedHpBridgeMixin(EntityType<? extends LivingEntity> type, Level level) {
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

    @Inject(method = "decreaseHitCount", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void lensouls$bridgeHitToDamage(int n, CallbackInfo ci) {
        if (!this.level().isClientSide() && !this.isDeadOrDying()) {
            float dmg = this.getMaxHealth() * 0.08f * Math.max(1, n);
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

    @Redirect(
            method = "tickSecondPhaseStart",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/player/Player;setHealth(F)V"),
            remap = false,
            require = 0
    )
    private void lensouls$softenPhasePlayerCap(Player player, float targetHp) {
        player.setHealth(Math.max(targetHp, player.getMaxHealth() * 0.25f));
    }
}

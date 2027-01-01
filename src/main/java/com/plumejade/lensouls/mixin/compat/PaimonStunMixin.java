package com.plumejade.lensouls.mixin.compat;

import com.plumejade.lensouls.boss.StunPauseHelper;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 派蒙之怒（wrathofpaimon）定身兼容：
 * 定身期间冻结 {@code PaimonEntity#tick()}（含 {@code PaimonCombatDirector} 招式推进）；
 * 假死/二阶段觉醒/演出态由 {@link StunPauseHelper} 豁免并自动清定身。
 */
@Mixin(targets = "com.github.wal_bos.wrathofpaimon.paimon.entity.PaimonEntity", remap = false)
public abstract class PaimonStunMixin {

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void lensouls$pausePaimonTick(CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.isDeadOrDying()) return;
        if (StunPauseHelper.isExemptFromStun(self)) {
            if (!self.level().isClientSide()) {
                StunPauseHelper.clearStunOnPhaseTransition(self);
            }
            return;
        }
        if (StunPauseHelper.isStunPaused(self)) {
            self.yRotO = self.getYRot();
            self.xRotO = self.getXRot();
            self.xOld = self.getX();
            self.yOld = self.getY();
            self.zOld = self.getZ();
            self.yBodyRotO = self.yBodyRot;
            self.yHeadRotO = self.yHeadRot;
            ci.cancel();
        }
    }
}

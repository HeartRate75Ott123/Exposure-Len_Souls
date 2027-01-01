package com.plumejade.lensouls.mixin.compat;

import com.plumejade.lensouls.boss.StunPauseHelper;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 汇流来世（confluence）Boss 定身兼容：
 * <ul>
 *   <li>冻结 {@code EaterOfWorlds} / {@code BrainOfCthulhu} / {@code HillOfFlesh} / {@code DeerClops} 自定义刻；</li>
 *   <li>破刹期间短路 {@code DeerClops#isFarForInvulnerable} 远程无敌窗；</li>
 *   <li>重排/初始化/一阶段神经元态由 {@link StunPauseHelper} 豁免并自动清定身。</li>
 * </ul>
 */
@Mixin(targets = {
        "org.confluence.mod.common.entity.boss.BrainOfCthulhu",
        "org.confluence.mod.common.entity.boss.HillOfFlesh",
        "org.confluence.mod.common.entity.boss.DeerClops",
        "org.confluence.mod.common.entity.boss.EaterOfWorlds"
}, remap = false)
public abstract class ConfluenceBossStunMixin {

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void lensouls$pauseConfluenceTick(CallbackInfo ci) {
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

    @Inject(method = "isFarForInvulnerable", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void lensouls$bypassDeerClopsFarInvuln(CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (StunPauseHelper.isToughnessBroken(self)) {
            cir.setReturnValue(false);
        }
    }
}

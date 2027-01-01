package com.plumejade.lensouls.mixin.compat;

import com.plumejade.lensouls.boss.StunPauseHelper;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 阿撒泻勒（netherman）双 Boss 定身兼容：
 * 定身期间冻结自定义 {@code tick()} 计时器；5% 处决演出与 30% 对话转阶段由 {@link StunPauseHelper} 豁免。
 */
@Mixin(targets = {
        "com.benji.netherman.common.entity.AzazelEntity",
        "com.benji.netherman.common.entity.AzazelHumanEntity"
}, remap = false)
public abstract class AzazelStunMixin {

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void lensouls$pauseAzazelTick(CallbackInfo ci) {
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

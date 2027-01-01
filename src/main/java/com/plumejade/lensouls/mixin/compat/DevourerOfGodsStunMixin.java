package com.plumejade.lensouls.mixin.compat;

import com.plumejade.lensouls.boss.StunPauseHelper;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 神明吞噬者（dog）头 + 101 节体节 + 尾定身兼容：
 * 依托 {@link com.plumejade.lensouls.boss.BossPartGroupResolver} 实现整链同步冻结/解冻，
 * 并通过 {@code BossToughnessData} 快照恢复原始 {@code noGravity}/{@code noPhysics}。
 */
@Mixin(targets = {
        "it.yuruni.dog.entity.boss.DevourerHeadEntity",
        "it.yuruni.dog.entity.segment.DevourerSegmentEntity",
        "it.yuruni.dog.entity.segment.DevourerTailEntity"
}, remap = false)
public abstract class DevourerOfGodsStunMixin {

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void lensouls$pauseDogTick(CallbackInfo ci) {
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

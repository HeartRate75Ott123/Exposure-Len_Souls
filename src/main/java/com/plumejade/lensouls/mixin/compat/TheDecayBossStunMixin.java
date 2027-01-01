package com.plumejade.lensouls.mixin.compat;

import com.plumejade.lensouls.boss.StunPauseHelper;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Blackey 的 Boss 战（thedecay）五大主线 Boss 定身兼容：
 * 定身期间暂停 {@code tick()}（停止服务端招式状态机与客户端 {@code clientAnimTick} 推进）；
 * 过场/无敌演出态由 {@link StunPauseHelper} 豁免并自动清定身。
 */
@Mixin(targets = {
        "com.thedecay.entity.TheDecayEntity",
        "com.thedecay.entity.sylvaneth.SylvanethEntity",
        "com.thedecay.entity.mirror.MirrorOfRancorEntity",
        "com.thedecay.entity.boss.luna.LunaEntity",
        "com.thedecay.entity.boss.black.BlackEntity"
}, remap = false)
public abstract class TheDecayBossStunMixin {

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void lensouls$pauseTheDecayTick(CallbackInfo ci) {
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

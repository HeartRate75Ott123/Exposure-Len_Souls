package com.plumejade.lensouls.compat.confluence.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 短路召唤师批量粒子每 Tick 刷新（已全量精简召唤师体系）。
 */
@Pseudo
@Mixin(targets = "org.confluence.mod.common.particle.SummonerParticleData", remap = false)
public abstract class ConfluenceSummonerParticleDataMixin {

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true, remap = false)
    private static void lensouls$skipSummonerParticleTick(CallbackInfo ci) {
        ci.cancel();
    }
}

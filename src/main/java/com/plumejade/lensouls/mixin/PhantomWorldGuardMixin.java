package com.plumejade.lensouls.mixin;

import com.plumejade.lensouls.entity.BossPhantomManager;
import com.plumejade.lensouls.entity.PhantomDamageHandler;
import com.plumejade.lensouls.entity.PhantomWorldGuard;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 幻灵 tick 期间拦截昼夜与天气修改（如神明吞噬者 {@code seizeTheSun}、克拉肯/希尔瓦妮丝/欺诈者改天气）。
 */
@Mixin(ServerLevel.class)
public abstract class PhantomWorldGuardMixin {

    @Inject(method = "tickNonPassenger", at = @At("HEAD"))
    private void lensouls$enterPhantomTick(Entity entity, CallbackInfo ci) {
        if (BossPhantomManager.getInstance().hasActive() && PhantomDamageHandler.isPhantomSource(entity)) {
            PhantomWorldGuard.enter();
        }
    }

    @Inject(method = "tickNonPassenger", at = @At("RETURN"))
    private void lensouls$exitPhantomTick(Entity entity, CallbackInfo ci) {
        if (PhantomWorldGuard.isActive()) {
            PhantomWorldGuard.exit();
        }
    }

    @Inject(method = "setDayTime", at = @At("HEAD"), cancellable = true)
    private void lensouls$guardDayTime(long time, CallbackInfo ci) {
        if (PhantomWorldGuard.isActive()) {
            ci.cancel();
        }
    }

    @Inject(method = "setWeatherParameters", at = @At("HEAD"), cancellable = true)
    private void lensouls$guardWeather(int clearTime, int weatherTime, boolean isRaining, boolean isThundering,
                                       CallbackInfo ci) {
        if (PhantomWorldGuard.isActive()) {
            ci.cancel();
        }
    }
}

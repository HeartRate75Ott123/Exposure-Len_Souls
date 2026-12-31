package com.plumejade.lensouls.compat.confluence.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 汇流随机事件拦截：
 * <ul>
 *   <li>实际拦截事件启动由 {@link ConfluenceMixinPlugin#postApply} 在 {@code GameEventSystem.tick()}
 *       内将 {@code INVOKEINTERFACE GameEvent.canStart()Z} 替换为
 *       {@code ConfluenceReflectionBridge.allowGameEventStart(Object)}，避免编译期依赖汇流接口。</li>
 *   <li>同时取消每实体每 Tick 的 {@code pushEventWind} 空转风场计算。</li>
 * </ul>
 */
@Mixin(targets = "org.confluence.mod.common.gameevent.GameEventSystem", remap = false)
public abstract class ConfluenceGameEventMixin {

    @Inject(method = "pushEventWind", at = @At("HEAD"), cancellable = true, remap = false)
    private void lensouls$skipPushEventWind(CallbackInfo ci) {
        ci.cancel();
    }
}

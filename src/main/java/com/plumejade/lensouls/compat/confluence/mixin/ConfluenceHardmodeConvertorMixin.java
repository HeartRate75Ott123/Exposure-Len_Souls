package com.plumejade.lensouls.compat.confluence.mixin;

import com.plumejade.lensouls.compat.confluence.ConfluenceReflectionBridge;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 只读暂停 {@code HardmodeConvertor.scheduleRefill}，保护旧存档残留任务不被清空且不继续改写地形。
 */
@Mixin(targets = "org.confluence.mod.common.data.saved.HardmodeConvertor", remap = false)
public abstract class ConfluenceHardmodeConvertorMixin {

    @Inject(method = "scheduleRefill", at = @At("HEAD"), cancellable = true, remap = false)
    private void lensouls$pauseScheduleRefill(ServerLevel level, CallbackInfo ci) {
        ConfluenceReflectionBridge.logHardmodeRefillPausedOnce(this);
        ci.cancel();
    }
}

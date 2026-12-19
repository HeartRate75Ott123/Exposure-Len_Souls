package com.plumejade.lensouls.mixin.compat;

import com.plumejade.lensouls.wenjing.mirage.Mirage;
import com.plumejade.lensouls.wenjing.mirage.MirageDaylight;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Iris reads fixedTime directly for worldTime, independently of the sun angle. */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.uniforms.WorldTimeUniforms", remap = false)
public abstract class IrisMirageTimeMixin {
    @Inject(method = "getWorldDayTime()I", at = @At("HEAD"), cancellable = true, require = 0)
    private static void lensouls$mirageWorldTime(CallbackInfoReturnable<Integer> cir) {
        if (Mirage.in(Minecraft.getInstance().level)) {
            cir.setReturnValue((int) Math.round(MirageDaylight.CLIENT.time(1)));
        }
    }
}

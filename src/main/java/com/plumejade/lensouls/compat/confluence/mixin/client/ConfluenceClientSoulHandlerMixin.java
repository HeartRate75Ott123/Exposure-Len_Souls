package com.plumejade.lensouls.compat.confluence.mixin.client;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 屏蔽汇流魂师客户端按键、快捷法器及滚轮劫持。
 */
@Mixin(targets = "org.confluence.mod.client.handler.soulcerer.ClientSoulHandler", remap = false)
public abstract class ConfluenceClientSoulHandlerMixin {

    @Inject(method = "handleSoulSkills()V", at = @At("HEAD"), cancellable = true, remap = false)
    private static void lensouls$disableSoulSkillsNoArg(CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = "handleSoulSkills(Lnet/minecraft/client/Minecraft;)V", at = @At("HEAD"), cancellable = true, remap = false)
    private static void lensouls$disableSoulSkillsWithMc(Minecraft minecraft, CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = "useQuickSoulArtifact()V", at = @At("HEAD"), cancellable = true, remap = false)
    private static void lensouls$disableQuickSoulArtifact(CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = "scrollSoulSkills", at = @At("HEAD"), cancellable = true, remap = false)
    private static void lensouls$disableSoulScroll(double delta, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(false);
    }
}

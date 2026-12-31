package com.plumejade.lensouls.compat.confluence.mixin;

import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 阻止新物品生成汇流词缀；旧存档物品上已有的词缀组件保持只读不剥离。
 */
@Mixin(targets = "org.confluence.mod.util.PrefixUtils", remap = false)
public abstract class ConfluencePrefixUtilsMixin {

    @Inject(method = "canInit", at = @At("HEAD"), cancellable = true, remap = false)
    private static void lensouls$disablePrefixInit(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(false);
    }
}

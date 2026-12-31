package com.plumejade.lensouls.compat.confluence.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 移除 TerraFurniture 全部 3 个 JEI 分类（玻璃窑 / 冰雪机 / 生命木织布机）。
 */
@Pseudo
@Mixin(targets = "org.confluence.terra_furniture.integration.jei.TFJeiPlugin", remap = false)
public abstract class ConfluenceTFJeiPluginMixin {

    @Inject(
            method = {"registerCategories", "registerRecipes", "registerRecipeCatalysts", "registerGuiHandlers"},
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private void lensouls$cancelTFJei(CallbackInfo ci) {
        ci.cancel();
    }
}

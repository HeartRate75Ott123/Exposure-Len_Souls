package com.plumejade.lensouls.mixin.client;

import com.plumejade.lensouls.client.menu.MenuArt;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces the dimension transfer / terrain receiving screen with Photo Wanderer's live water mirror
 * and accurate localized Chinese dimension name (no color tint overlay).
 */
@Mixin(value = ReceivingLevelScreen.class, priority = 1200)
public abstract class WandererReceivingLevelMixin {

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void lensouls$renderDimensionLoading(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        Screen self = (Screen) (Object) this;
        MenuArt.updateMouse(mouseX, mouseY, self.width, self.height);
        MenuArt.loading(guiGraphics, self.width, self.height, -1);
        ci.cancel();
    }
}

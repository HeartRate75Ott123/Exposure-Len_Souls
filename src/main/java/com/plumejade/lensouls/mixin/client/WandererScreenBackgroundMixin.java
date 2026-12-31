package com.plumejade.lensouls.mixin.client;

import com.plumejade.lensouls.client.menu.MenuArt;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces backgrounds on archive, connection, and pause screens with Photo Wanderer's live water-mirror style.
 */
@Mixin(value = Screen.class, priority = 1200)
public abstract class WandererScreenBackgroundMixin {

    @Shadow
    protected abstract void renderBlurredBackground(float partialTick);

    @SuppressWarnings("removal")
    @Inject(method = "renderBackground", at = @At("HEAD"), cancellable = true)
    private void lensouls$renderWandererBackdrop(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        Screen self = (Screen) (Object) this;
        MenuArt.updateMouse(mouseX, mouseY, self.width, self.height);
        if (MenuArt.themed(self)) {
            MenuArt.backdrop(guiGraphics, self);
            NeoForge.EVENT_BUS.post(new ScreenEvent.BackgroundRendered(self, guiGraphics));
            ci.cancel();
            return;
        }
        if (MenuArt.isPauseMenu(self)) {
            this.renderBlurredBackground(partialTick);
            MenuArt.pauseBackdrop(guiGraphics, self);
            NeoForge.EVENT_BUS.post(new ScreenEvent.BackgroundRendered(self, guiGraphics));
            ci.cancel();
        }
    }
}

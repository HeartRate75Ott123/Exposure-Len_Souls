package com.plumejade.lensouls.mixin.client;

import com.plumejade.lensouls.client.menu.MenuArt;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.server.level.progress.StoringChunkProgressListener;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces the world-generation loading screen with Photo Wanderer's live water mirror, aperture, and real percentage.
 */
@Mixin(value = LevelLoadingScreen.class, priority = 1200)
public abstract class WandererLevelLoadingMixin {

    @Shadow
    @Final
    private StoringChunkProgressListener progressListener;

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void lensouls$renderWorldLoading(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        Screen self = (Screen) (Object) this;
        MenuArt.updateMouse(mouseX, mouseY, self.width, self.height);
        int progress = Mth.clamp(this.progressListener.getProgress(), 0, 100);
        MenuArt.loading(guiGraphics, self.width, self.height, progress);
        ci.cancel();
    }
}

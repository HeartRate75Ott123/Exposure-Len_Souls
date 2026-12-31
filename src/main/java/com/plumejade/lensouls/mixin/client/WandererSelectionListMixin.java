package com.plumejade.lensouls.mixin.client;

import com.plumejade.lensouls.client.menu.MenuArt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSelectionList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Styles selection lists on Singleplayer and Multiplayer screens into clean Skyrim/film-archive lists
 * while preserving ModernUI smooth scrolling and all vanilla/modded list entries.
 */
@Mixin(value = AbstractSelectionList.class, priority = 1200)
public abstract class WandererSelectionListMixin {

    @Shadow
    @Final
    protected Minecraft minecraft;

    @Inject(method = "renderListBackground", at = @At("HEAD"), cancellable = true)
    private void lensouls$renderListBackground(GuiGraphics guiGraphics, CallbackInfo ci) {
        if (this.minecraft != null && MenuArt.archive(this.minecraft.screen)) {
            AbstractSelectionList<?> self = (AbstractSelectionList<?>) (Object) this;
            MenuArt.listBackground(guiGraphics, self.getX(), self.getY(), self.getRight(), self.getBottom());
            ci.cancel();
        }
    }

    @Inject(method = "renderListSeparators", at = @At("HEAD"), cancellable = true)
    private void lensouls$renderListSeparators(GuiGraphics guiGraphics, CallbackInfo ci) {
        if (this.minecraft != null && MenuArt.archive(this.minecraft.screen)) {
            AbstractSelectionList<?> self = (AbstractSelectionList<?>) (Object) this;
            MenuArt.listSeparators(guiGraphics, self.getX(), self.getY(), self.getRight(), self.getBottom());
            ci.cancel();
        }
    }

    @Inject(method = "renderSelection", at = @At("HEAD"), cancellable = true)
    private void lensouls$renderSelection(GuiGraphics guiGraphics, int top, int width, int height, int outerColor, int innerColor, CallbackInfo ci) {
        if (this.minecraft != null && MenuArt.archive(this.minecraft.screen)) {
            AbstractSelectionList<?> self = (AbstractSelectionList<?>) (Object) this;
            int x0 = self.getX() + (self.getWidth() - width) / 2;
            int x1 = self.getX() + (self.getWidth() + width) / 2;
            MenuArt.listSelection(guiGraphics, x0, top, x1, top + height, outerColor == -1);
            ci.cancel();
        }
    }

    @Inject(method = "getScrollbarPosition", at = @At("HEAD"), cancellable = true)
    private void lensouls$scrollbarPosition(CallbackInfoReturnable<Integer> cir) {
        if (this.minecraft != null && MenuArt.archive(this.minecraft.screen)) {
            AbstractSelectionList<?> self = (AbstractSelectionList<?>) (Object) this;
            cir.setReturnValue(self.getRight() - 6);
        }
    }
}

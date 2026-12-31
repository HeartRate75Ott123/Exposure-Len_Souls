package com.plumejade.lensouls.mixin.client;

import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import net.minecraft.client.gui.screens.worldselection.WorldSelectionList;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Fits row widths cleanly inside the Skyrim left-column list at every window size without clipping.
 */
@Mixin({WorldSelectionList.class, ServerSelectionList.class})
public abstract class WandererArchiveRowWidthMixin {

    @Inject(method = "getRowWidth", at = @At("HEAD"), cancellable = true)
    private void lensouls$fitArchiveRowWidth(CallbackInfoReturnable<Integer> cir) {
        AbstractSelectionList<?> self = (AbstractSelectionList<?>) (Object) this;
        if (self.getWidth() > 0) {
            cir.setReturnValue(Mth.clamp(self.getWidth() - 22, 160, 420));
        }
    }
}

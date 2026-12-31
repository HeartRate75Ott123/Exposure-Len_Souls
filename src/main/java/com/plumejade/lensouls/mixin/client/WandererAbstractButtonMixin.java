package com.plumejade.lensouls.mixin.client;

import com.plumejade.lensouls.client.menu.MenuArt;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Renders frameless Skyrim/GRIS minimalist typographic buttons with smooth hover transitions
 * on themed Photo Wanderer screens.
 */
@Mixin(value = AbstractButton.class, priority = 1200)
public abstract class WandererAbstractButtonMixin extends AbstractWidget {

    protected WandererAbstractButtonMixin(int x, int y, int width, int height, Component message) {
        super(x, y, width, height, message);
    }

    @Unique
    private float lensouls$hover;

    @Unique
    private long lensouls$lastFrame;

    @Inject(method = "renderWidget", at = @At("HEAD"), cancellable = true)
    private void lensouls$renderThemedButton(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || !MenuArt.usesThemedButton(mc.screen)) {
            return;
        }
        AbstractButton self = (AbstractButton) (Object) this;
        long now = Util.getMillis();
        long dt = lensouls$lastFrame == 0L ? 16L : Math.min(80L, Math.max(0L, now - lensouls$lastFrame));
        lensouls$lastFrame = now;
        float target = (self.active && self.isHoveredOrFocused()) ? 1.0f : 0.0f;
        float step = MenuArt.motion() == 0f ? 1.0f : 1.0f - (float) Math.exp(-dt / 100.0);
        lensouls$hover += (target - lensouls$hover) * step;
        boolean skyrimColumn = MenuArt.archive(mc.screen);
        MenuArt.button(guiGraphics, self, lensouls$hover, this.alpha, skyrimColumn);
        ci.cancel();
    }
}

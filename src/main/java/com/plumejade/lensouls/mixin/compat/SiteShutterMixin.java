package com.plumejade.lensouls.mixin.compat;

import com.plumejade.lensouls.flow.SiteInvestigation;
import io.github.mortuusars.exposure.world.entity.CameraHolder;
import io.github.mortuusars.exposure.world.item.camera.CameraItem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CameraItem.class)
abstract class SiteShutterMixin {
    @Inject(method="takePhoto",at=@At("HEAD"),cancellable=true)
    private void lensouls$siteShutter(CameraHolder holder,ServerPlayer photographer,ItemStack stack,CallbackInfo ci) {
        if (holder.asHolderEntity()==photographer && !SiteInvestigation.shutter(photographer,stack)) ci.cancel();
    }
}

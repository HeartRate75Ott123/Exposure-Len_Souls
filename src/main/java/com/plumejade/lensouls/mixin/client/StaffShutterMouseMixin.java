package com.plumejade.lensouls.mixin.client;

import com.plumejade.lensouls.client.fx.StaffShutter;
import com.plumejade.lensouls.ncorp.labyrinth.Labyrinth;
import com.plumejade.lensouls.ncorp.labyrinth.client.LabyrinthClient;
import net.minecraft.client.MouseHandler;
import net.minecraft.util.SmoothDouble;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class StaffShutterMouseMixin {
    @Shadow private double accumulatedDX;
    @Shadow private double accumulatedDY;
    @Shadow @Final private SmoothDouble smoothTurnX;
    @Shadow @Final private SmoothDouble smoothTurnY;

    // Consume look input before cinematic smoothing. GUI cursor events stay untouched.
    @Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
    private void lensouls$filterLook(double movementTime, CallbackInfo ci) {
        int stage = LabyrinthClient.stage();
        double scale = (stage == Labyrinth.TALK || stage == Labyrinth.TWITCH)
                ? 0.0 : StaffShutter.inputScale(StaffShutter.elapsed());
        if (scale >= 1.0) return;
        accumulatedDX *= scale;
        accumulatedDY *= scale;
        if (scale == 0.0) {
            smoothTurnX.reset();
            smoothTurnY.reset();
            ci.cancel();
        }
    }
}

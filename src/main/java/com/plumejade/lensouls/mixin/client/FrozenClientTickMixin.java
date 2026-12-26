package com.plumejade.lensouls.mixin.client;

import com.plumejade.lensouls.client.fx.FrozenPoseManager;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
abstract class FrozenClientTickMixin {

    @Shadow
    private void tickPassenger(Entity vehicle, Entity passenger) {
    }

    // LivingEntity.tick is too late: tickCount has advanced and subclass AI can still animate.
    @Inject(method = "tickNonPassenger", at = @At("HEAD"), cancellable = true)
    private void lensouls$freezeClock(Entity entity, CallbackInfo ci) {
        if (FrozenPoseManager.syncAndEnforce(entity, 0.0F)) {
            for (Entity passenger : entity.getPassengers()) {
                this.tickPassenger(entity, passenger);
            }
            ci.cancel();
        }
    }

    @Inject(method = "tickPassenger", at = @At("HEAD"), cancellable = true)
    private void lensouls$freezePassengerClock(Entity vehicle, Entity passenger, CallbackInfo ci) {
        if (!passenger.isRemoved() && passenger.getVehicle() == vehicle
                && FrozenPoseManager.syncAndEnforce(passenger, 0.0F)) {
            for (Entity sub : passenger.getPassengers()) {
                this.tickPassenger(passenger, sub);
            }
            ci.cancel();
        }
    }
}

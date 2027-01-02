package com.plumejade.lensouls.mixin.client;

import com.plumejade.lensouls.ncorp.labyrinth.client.LabyrinthClient;
import com.plumejade.lensouls.training.client.TrainingClientBounds;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
public abstract class LabyrinthMovementMixin {
    @ModifyVariable(method = "move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V",
            at = @At("HEAD"), argsOnly = true, index = 2)
    private Vec3 lensouls$clipLabyrinthMove(Vec3 movement) {
        LocalPlayer self = (LocalPlayer) (Object) this;
        movement = LabyrinthClient.clipMove(self, movement);
        return TrainingClientBounds.clipMove(self, movement);
    }

    // 兼容直接改坐标的位移技能。ClientTickEvent.Post 晚于原版移动包发送。
    @Inject(method = "sendPosition()V", at = @At("HEAD"))
    private void lensouls$beforeLabyrinthPosition(CallbackInfo ci) {
        LocalPlayer self = (LocalPlayer) (Object) this;
        LabyrinthClient.applyBounds(self);
        TrainingClientBounds.applyBounds(self);
    }
}

package com.plumejade.lensouls.mixin.client;

import com.plumejade.lensouls.client.fx.FrozenPoseManager;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Apply the snapshot before vanilla interpolates world coordinates. */
@OnlyIn(Dist.CLIENT)
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {

    @ModifyVariable(method = "renderEntity",
            at = @At("HEAD"), argsOnly = true)
    private float lensouls$freezePartialTicks(float modified, Entity entity,
                                              double camX, double camY, double camZ,
                                              float partialTicks,
                                              PoseStack poseStack,
                                              net.minecraft.client.renderer.MultiBufferSource buffer) {
        FrozenPoseManager.syncAndEnforce(entity, modified);
        return FrozenPoseManager.renderPartial(entity, modified);
    }

    /**
     * 时停：跳过云（云层会写深度，把自定义天穹切成一块一块）。
     * <p>
     * 只有"能看到冻结天穹的那个客户端"才需要跳过——其他玩家只是世界被定住，
     * 天空照旧，云不该凭空消失。
     */
    @Inject(method = "renderClouds(Lcom/mojang/blaze3d/vertex/PoseStack;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;FDDD)V",
            at = @At("HEAD"), cancellable = true, require = 1)
    private void lensouls$skipClouds(PoseStack poseStack, Matrix4f matrix,
                                     Matrix4f projection, float partialTick,
                                     double camX, double camY, double camZ,
                                     CallbackInfo ci) {
        if (com.plumejade.lensouls.jicanggui.client.arena.FiveFingerArenaSky.shouldSuppressVanillaClouds()) {
            ci.cancel();
        }
    }
}

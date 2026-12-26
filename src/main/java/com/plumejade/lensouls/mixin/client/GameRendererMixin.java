package com.plumejade.lensouls.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.plumejade.lensouls.jicanggui.client.arena.ArenaCutsceneClient;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = GameRenderer.class, priority = 900)
public abstract class GameRendererMixin {

    @Shadow @Final
    private Minecraft minecraft;

    /** 五指悬庭 / 镜像迷宫 CG 演出期间禁止渲染第一人称手臂/手持物，防止挡住电影机位画面。 */
    @Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
    private void lensouls$hideFirstPersonHandDuringCutscene(Camera camera, float partialTick, Matrix4f modelViewMatrix,
                                                            CallbackInfo ci) {
        if (ArenaCutsceneClient.isCutsceneActive()
                || com.plumejade.lensouls.ncorp.labyrinth.client.LabyrinthClient.isCutsceneLocked()) {
            ci.cancel();
        }
    }

    /** 五指悬庭 / 镜像迷宫 CG 演出期间屏蔽原版视角晃动（bobView），保证电影镜头平稳。 */
    @Inject(method = "bobView", at = @At("HEAD"), cancellable = true)
    private void lensouls$disableBobViewDuringCutscene(PoseStack poseStack, float partialTicks, CallbackInfo ci) {
        if (ArenaCutsceneClient.isCutsceneActive()
                || com.plumejade.lensouls.ncorp.labyrinth.client.LabyrinthClient.isCutsceneLocked()) {
            ci.cancel();
        }
    }
}

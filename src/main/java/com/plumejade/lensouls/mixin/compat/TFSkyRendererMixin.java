package com.plumejade.lensouls.mixin.compat;

import com.plumejade.lensouls.jicanggui.client.arena.ArenaCutsceneClient;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import twilightforest.client.renderer.TFSkyRenderer;

/**
 * 暮色森林黎明重燃天空交还 Mixin（由 {@code LensoulsMixinPlugin} 守卫 {@code twilightforest} 存在性）：
 * 当暮色黎明已重燃或处于 OUTRO 升空日出阶段时，拦截 {@link TFSkyRenderer#renderSky} 返回 {@code false}，
 * 将天空渲染交回原版 {@code LevelRenderer#renderSky}（自动渲染太阳、月亮、朝霞及 Iris 真实太阳光照）。
 */
@OnlyIn(Dist.CLIENT)
@Mixin(value = TFSkyRenderer.class, remap = false)
public abstract class TFSkyRendererMixin {

    @Inject(method = "renderSky", at = @At("HEAD"), cancellable = true)
    private static void lensouls$useVanillaSkyWhenDawnRestored(
            ClientLevel level, float partialTick, Matrix4f modelViewMatrix,
            Camera camera, Matrix4f projectionMatrix, Runnable setupFog,
            CallbackInfoReturnable<Boolean> cir) {
        if (ArenaCutsceneClient.shouldUseDynamicTwilightTime()) {
            cir.setReturnValue(false);
        }
    }
}

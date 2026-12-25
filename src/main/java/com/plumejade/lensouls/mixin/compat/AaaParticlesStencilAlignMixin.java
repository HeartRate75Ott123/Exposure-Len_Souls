package com.plumejade.lensouls.mixin.compat;

import com.mojang.blaze3d.pipeline.RenderTarget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 可选兼容（aaa_particles）：
 * 在 {@code RenderUtil.copySafely(src, dst)} 直接调用 glBlitFramebuffer 拷贝颜色+深度前，
 * 确保目标帧缓冲与源帧缓冲的 Stencil 状态对齐，防止深度格式不匹配触发 OpenGL id=1175。
 */
@Pseudo
@Mixin(targets = "mod.chloeprime.aaaparticles.client.render.RenderUtil", remap = false)
public abstract class AaaParticlesStencilAlignMixin {

    @Inject(
            method = "copySafely(Lcom/mojang/blaze3d/pipeline/RenderTarget;Lcom/mojang/blaze3d/pipeline/RenderTarget;)V",
            at = @At("HEAD"),
            require = 0
    )
    private static void lensouls$alignStencilOnCopySafely(RenderTarget src, RenderTarget dst, CallbackInfo ci) {
        if (src != null && dst != null && src.isStencilEnabled() && !dst.isStencilEnabled()) {
            dst.enableStencil();
        }
    }
}

package com.plumejade.lensouls.mixin.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 通用深度拷贝模板格式对齐：
 * 当源帧缓冲已开启 NeoForge Stencil（深度附件为 GL_DEPTH32F_STENCIL8）而目标离屏帧缓冲尚未开启时，
 * 在 {@link RenderTarget#copyDepthFrom(RenderTarget)} 执行 glBlitFramebuffer 前自动为目标开启模板通道，
 * 避免 AMD/OpenGL 4.6 驱动因深度格式不一致报 GL_INVALID_OPERATION (id=1175) 并导致深度拷贝失效。
 */
@Mixin(RenderTarget.class)
public abstract class RenderTargetCopyDepthMixin {

    @Inject(method = "copyDepthFrom", at = @At("HEAD"))
    private void lensouls$alignStencilBeforeCopyDepth(RenderTarget otherTarget, CallbackInfo ci) {
        RenderTarget self = (RenderTarget) (Object) this;
        if (otherTarget != null && otherTarget.isStencilEnabled() && !self.isStencilEnabled()) {
            self.enableStencil();
        }
    }
}

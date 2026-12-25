package com.plumejade.lensouls.mixin.compat;

import com.mojang.blaze3d.pipeline.RenderTarget;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 可选兼容（LDLib2 / Photon 2）：
 * {@code HDRTarget} 覆写了 {@link RenderTarget#copyDepthFrom(RenderTarget)} 且直接走底层
 * {@code glBlitFramebuffer}，绕过了原版 {@code RenderTarget.copyDepthFrom}。
 * 当源帧缓冲已开启 Stencil 或通过外部深度挂载了 DEPTH_STENCIL 纹理而当前目标未开启时，
 * 在执行深度拷贝前自动调用 {@link RenderTarget#enableStencil()} 对齐深度格式，消除 AMD 驱动 OpenGL id=1175 刷屏。
 */
@Pseudo
@Mixin(targets = "com.lowdragmc.lowdraglib2.client.shader.HDRTarget", remap = false)
public abstract class Ldlib2HdrTargetStencilMixin {

    @Inject(
            method = "copyDepthFrom(Lcom/mojang/blaze3d/pipeline/RenderTarget;)V",
            at = @At("HEAD"),
            require = 0
    )
    private void lensouls$alignStencilOnCopyDepth(RenderTarget otherTarget, CallbackInfo ci) {
        lensouls$ensureStencilAligned((RenderTarget) (Object) this, otherTarget);
    }

    @Inject(
            method = "copyDepthAndColorFrom(Lcom/mojang/blaze3d/pipeline/RenderTarget;)V",
            at = @At("HEAD"),
            require = 0
    )
    private void lensouls$alignStencilOnCopyDepthAndColor(RenderTarget otherTarget, CallbackInfo ci) {
        lensouls$ensureStencilAligned((RenderTarget) (Object) this, otherTarget);
    }

    @Unique
    private static void lensouls$ensureStencilAligned(RenderTarget self, RenderTarget source) {
        if (self == null || source == null || self.isStencilEnabled()) {
            return;
        }
        if (source.isStencilEnabled() || lensouls$hasStencilAttachment(source)) {
            self.enableStencil();
        }
    }

    @Unique
    private static boolean lensouls$hasStencilAttachment(RenderTarget source) {
        int fbo = source.frameBufferId;
        if (fbo <= 0) {
            return false;
        }
        int prevReadFbo = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        try {
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, fbo);
            int type = GL30.glGetFramebufferAttachmentParameteri(
                    GL30.GL_READ_FRAMEBUFFER,
                    GL30.GL_STENCIL_ATTACHMENT,
                    GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE
            );
            return type != GL11.GL_NONE;
        } finally {
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevReadFbo);
        }
    }
}

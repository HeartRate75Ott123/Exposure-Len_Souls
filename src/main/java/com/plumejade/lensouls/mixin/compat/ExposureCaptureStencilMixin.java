package com.plumejade.lensouls.mixin.compat;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 可选兼容（exposure）：
 * {@code BackgroundScreenshotCaptureTask} 创建临时截图 TextureTarget 时默认未开启 Stencil，
 * 随后会短暂替换 {@code Minecraft.getMainRenderTarget()}。若主帧缓冲已开启 Stencil，
 * 其他模组（如 aaa_particles / kubejs）已同步为 Stencil 格式的离屏 FBO 会与临时非 Stencil 截图 FBO 产生反向格式冲突。
 * 在截图目标首次清屏与渲染前自动同步主帧缓冲的 Stencil 状态即可彻底消除冲突。
 */
@Pseudo
@Mixin(targets = "io.github.mortuusars.exposure.client.capture.task.BackgroundScreenshotCaptureTask", remap = false)
public abstract class ExposureCaptureStencilMixin {

    @Shadow
    private static RenderTarget renderTarget;

    @Inject(
            method = "execute()Ljava/util/concurrent/CompletableFuture;",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;setClearColor(FFFF)V"),
            require = 0
    )
    private void lensouls$alignCaptureTargetStencil(CallbackInfoReturnable<?> cir) {
        if (renderTarget != null && !renderTarget.isStencilEnabled()) {
            RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
            if (main != null && main.isStencilEnabled()) {
                renderTarget.enableStencil();
            }
        }
    }
}

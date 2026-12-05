package com.plumejade.lensouls.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.plumejade.lensouls.client.itemoutline.ItemOutlinePostProcessor;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * 第一人称手持物描边捕获：在 {@code ItemRenderer.render} 的 HEAD 将 {@code bufferSource}
 * 包装为 Tee 分流缓冲，仅渲染一次物品即可同步收集剪影顶点与 3D 包围盒。
 * 非第一人称或无活跃 BOSS 镜魂配色时直接原样返回，零额外开销。
 */
@Mixin(ItemRenderer.class)
public abstract class ItemRendererOutlineMixin {

    @ModifyVariable(
            method = "render(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IILnet/minecraft/client/resources/model/BakedModel;)V",
            at = @At("HEAD"),
            argsOnly = true,
            require = 1)
    private MultiBufferSource lensouls$wrapBufferForOutline(
            MultiBufferSource original,
            ItemStack stack, ItemDisplayContext context, boolean leftHand,
            PoseStack poseStack, MultiBufferSource bufferSource,
            int combinedLight, int combinedOverlay, BakedModel model) {
        return ItemOutlinePostProcessor.wrapBufferSource(original, stack, context);
    }
}

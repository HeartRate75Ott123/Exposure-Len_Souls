package com.plumejade.lensouls.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.plumejade.lensouls.client.fx.FrozenPoseManager;
import com.plumejade.lensouls.ability.client.ItemRenderTracker;
import com.plumejade.lensouls.ability.client.StatusGlintBufferSource;
import com.plumejade.lensouls.client.phantom.ClientPhantomHandler;
import com.plumejade.lensouls.client.phantom.PhantomBufferSource;
import com.plumejade.lensouls.client.phantom.SwarmPhantomClient;
import com.plumejade.lensouls.jicanggui.client.arena.ArenaActorStencilFade;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.entity.PartEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 破定红光覆盖层统一注入点（仅保留 {@link StatusGlintBufferSource.State#STUNNED}）。
 * <p>
 * 已移除白 glow（INVINCIBLE）、蓝 glow（FROZEN）与描边 mask FBO 管线。
 */
@OnlyIn(Dist.CLIENT)
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {

    private static final String RENDER_METHOD =
            "render(Lnet/minecraft/world/entity/Entity;DDDFFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V";
    private static final String RENDERER_RENDER =
            "Lnet/minecraft/client/renderer/entity/EntityRenderer;render(Lnet/minecraft/world/entity/Entity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V";

    private static Entity resolveRoot(Entity entity) {
        while (entity instanceof PartEntity<?> part) {
            Entity parent = part.getParent();
            if (parent == null) break;
            entity = parent;
        }
        return entity;
    }

    /** 文镜幻境演出期间，玩家模型通过 PoseStack 位移表演；跳过原版视锥剔除。 */
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void lensouls$keepMirageCutscenePlayer(Entity entity, Frustum frustum, double x, double y, double z,
                                                   CallbackInfoReturnable<Boolean> cir) {
        if (com.plumejade.lensouls.wenjing.mirage.client.MirageCamera.isCutsceneActor(entity)) {
            cir.setReturnValue(true);
        }
    }

    @SuppressWarnings("rawtypes")
    @Redirect(method = RENDER_METHOD, at = @At(value = "INVOKE", target = RENDERER_RENDER))
    private void lensouls$redirectRender(EntityRenderer renderer, Entity entity,
                                         float rotationYaw, float partialTicks,
                                         PoseStack poseStack, MultiBufferSource buffer,
                                         int packedLight) {
        Float previous = FrozenPoseManager.renderTime();
        boolean item = ItemRenderTracker.isRenderingItem();
        Entity root = resolveRoot(entity);
        boolean frozen = !item && FrozenPoseManager.syncAndEnforce(root, partialTicks);
        float renderPartialTicks = item ? partialTicks : FrozenPoseManager.renderPartial(root, partialTicks);
        boolean override = frozen || (!item && FrozenPoseManager.isResuming(root));
        float renderYaw = frozen ? entity.getYRot() : rotationYaw;
        if (override) FrozenPoseManager.setRenderTime(renderPartialTicks);
        else if (previous != null) FrozenPoseManager.setRenderTime(null);
        try {
            if (item) {
                renderer.render(entity, rotationYaw, partialTicks, poseStack, buffer, packedLight);
                return;
            }
            MultiBufferSource targetBuffer = ArenaActorStencilFade.shouldWrapEntity(root)
                    ? ArenaActorStencilFade.wrapBufferSource(buffer)
                    : buffer;
            Float swarmAlpha = SwarmPhantomClient.alphaOrNull(root);
            if (swarmAlpha != null) {
                renderer.render(entity, renderYaw, renderPartialTicks, poseStack,
                        new PhantomBufferSource(targetBuffer, swarmAlpha), packedLight);
                return;
            }
            StatusGlintBufferSource.GlintSpec spec = StatusGlintBufferSource.resolve(root);
            if (!spec.isActive()) {
                if (ClientPhantomHandler.isPhantomEntity(root)) {
                    renderer.render(entity, renderYaw, renderPartialTicks, poseStack,
                            new PhantomBufferSource(targetBuffer), packedLight);
                    return;
                }
                renderer.render(entity, renderYaw, renderPartialTicks, poseStack, targetBuffer, packedLight);
                return;
            }
            renderer.render(entity, renderYaw, renderPartialTicks, poseStack,
                    new StatusGlintBufferSource(targetBuffer, spec),
                    packedLight);
        } finally {
            if (override || previous != null) FrozenPoseManager.setRenderTime(previous);
        }
    }
}

package com.plumejade.lensouls.wenjing.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.integration.IrisCompat;
import com.plumejade.lensouls.wenjing.client.vfx.WenJingWorldVfx;
import com.plumejade.lensouls.wenjing.entity.WenJingDroneEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * 文镜四形态浮游构筑无人机 GeckoLib 4 渲染器（棱镜炮台 / 护盾发生器 / 供能节点 / 三阶段六翼浮游刃）。
 * <ul>
 *   <li>常规存活态走 {@code entityCutoutNoCull} + 非加法 {@code entityTranslucentEmissive} 自发光层；</li>
 *   <li>解除构筑淡出期改为捕获当帧骨骼动画几何体提交给 {@link WenJingWorldVfx}，在 {@code AFTER_LEVEL}
 *       着色器天空绘制完成之后禁写深度混合渲染，彻底杜绝半透明实体写深度抠出原版蓝天轮廓。</li>
 * </ul>
 */
public class WenJingDroneRenderer extends GeoEntityRenderer<WenJingDroneEntity> {

    private static final ResourceLocation EMISSIVE_TEX =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "textures/entity/wen_jing_drone_emissive.png");

    private boolean capturingDeconstruct = false;

    public WenJingDroneRenderer(EntityRendererProvider.Context context) {
        super(context, new WenJingDroneModel());
        this.shadowRadius = 0.0F;
        this.addRenderLayer(new DroneEmissiveLayer(this));
    }

    @Override
    public RenderType getRenderType(WenJingDroneEntity animatable, ResourceLocation texture,
                                    @Nullable MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityCutoutNoCull(texture);
    }

    @Override
    public void render(WenJingDroneEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        if (entity.isDeconstructing()) {
            // 淡出期不投射阴影、不写入主深度缓冲，改为提交到 AFTER_LEVEL 着色器天空之后平滑混合渲染
            if (IrisCompat.isRenderingShadowPass()) {
                return;
            }
            float u = entity.getDeconstructProgress(partialTick);
            if (u >= 0.995F) {
                return;
            }

            Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            List<Float> quads = new ArrayList<>(1024);
            DroneQuadCollector collector = new DroneQuadCollector(quads, cam);
            MultiBufferSource captureSource = rt -> collector;

            capturingDeconstruct = true;
            try {
                super.render(entity, entityYaw, partialTick, poseStack, captureSource, packedLight);
            } finally {
                capturingDeconstruct = false;
            }

            if (!quads.isEmpty()) {
                // 慢起缓收淡出曲线（1 - u²）：前段保持清晰全息轮廓，中后段丝滑消散不显急促
                float bodyAlpha = Mth.clamp(1.0F - u * u, 0.0F, 1.0F);
                float tintU = u * u;
                float r = Mth.lerp(tintU, 1.0F, 0.42F);
                float g = Mth.lerp(tintU, 1.0F, 0.93F);

                // Freeze the pulse at deconstruction onset and fade with the body.
                float startAge = entity.tickCount + partialTick - u * WenJingDroneEntity.DECONSTRUCT_TICKS;
                float emissiveAlpha = glowAlpha(startAge, entity.getId()) * bodyAlpha;

                int blockLight = LightTexture.block(packedLight);
                int skyLight = LightTexture.sky(packedLight);
                float lightFactor = Mth.lerp(Math.max(blockLight, skyLight) / 15.0F, 0.42F, 1.0F);

                Vec3 center = new Vec3(
                        Mth.lerp(partialTick, entity.xOld, entity.getX()),
                        Mth.lerp(partialTick, entity.yOld, entity.getY()) + 0.75D,
                        Mth.lerp(partialTick, entity.zOld, entity.getZ()));
                ResourceLocation baseTex = getGeoModel().getTextureResource(entity);
                WenJingWorldVfx.submitDroneFadeMesh(quads, baseTex, EMISSIVE_TEX, center,
                        r, g, 1.0F, bodyAlpha, emissiveAlpha, lightFactor);
            }
            return;
        }
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
    }

    private static float glowAlpha(float age, int id) {
        return Math.min(WenJingEmissiveLayer.MAX_ALPHA, 0.26F + 0.04F * Mth.sin(age * (Mth.TWO_PI / 72F) + id));
    }

    private boolean isCapturingDeconstruct() {
        return capturingDeconstruct;
    }

    /** 收集 GeckoLib 变换后的四边面（世界坐标 + 贴图 UV + 世界法线，每面 23 float）。 */
    private static final class DroneQuadCollector implements VertexConsumer {
        private final List<Float> out;
        private final float camX, camY, camZ;
        private final float[] vx = new float[4], vy = new float[4], vz = new float[4];
        private final float[] vu = new float[4], vv = new float[4];
        private float nx = 0.0F, ny = 1.0F, nz = 0.0F;
        private int idx = 0;

        DroneQuadCollector(List<Float> out, Vec3 cam) {
            this.out = out;
            this.camX = (float) cam.x;
            this.camY = (float) cam.y;
            this.camZ = (float) cam.z;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            vx[idx] = x + camX;
            vy[idx] = y + camY;
            vz[idx] = z + camZ;
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            vu[idx] = u;
            vv[idx] = v;
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            nx = x;
            ny = y;
            nz = z;
            idx++;
            if (idx == 4) {
                for (int i = 0; i < 4; i++) {
                    out.add(vx[i]);
                    out.add(vy[i]);
                    out.add(vz[i]);
                    out.add(vu[i]);
                    out.add(vv[i]);
                }
                out.add(nx);
                out.add(ny);
                out.add(nz);
                idx = 0;
            }
            return this;
        }
    }

    private static final class DroneEmissiveLayer extends GeoRenderLayer<WenJingDroneEntity> {

        DroneEmissiveLayer(WenJingDroneRenderer renderer) {
            super(renderer);
        }

        @Override
        public void render(PoseStack poseStack, WenJingDroneEntity entity, BakedGeoModel bakedModel,
                           RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                           float partialTick, int packedLight, int packedOverlay) {
            if (((WenJingDroneRenderer) getRenderer()).isCapturingDeconstruct()) {
                return;
            }
            float age = entity.tickCount + partialTick;
            float breath = glowAlpha(age, entity.getId());
            int a = WenJingEmissiveLayer.alphaByte(breath);
            int argb = (a << 24) | 0xFFFFFF;
            RenderType glow = RenderType.entityTranslucentEmissive(EMISSIVE_TEX);
            getRenderer().reRender(bakedModel, poseStack, bufferSource, entity, glow,
                    bufferSource.getBuffer(glow), partialTick, LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY, argb);
        }
    }
}

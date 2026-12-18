package com.plumejade.lensouls.wenjing.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.plumejade.lensouls.integration.IrisCompat;
import com.plumejade.lensouls.wenjing.client.vfx.WenJingAfterimageManager;
import com.plumejade.lensouls.wenjing.client.vfx.WenJingWorldVfx;
import com.plumejade.lensouls.wenjing.entity.WenJingEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.util.Color;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 文镜 GeckoLib 4 主渲染器：
 * <ul>
 *   <li>挂载高饱和自发光层 {@link WenJingEmissiveLayer}；</li>
 *   <li>每帧追踪全部 15 个空骨骼程序挂点并上报给 {@link WenJingWorldVfx}（用于钩锁起点、推进尾迹、三阶段磁浮肩部能量链）；</li>
 *   <li>当 {@link WenJingAfterimageManager} 挂起残影抓取请求时，直接烘焙当帧全部非隐藏骨骼立方体的真实世界坐标！</li>
 * </ul>
 */
public class WenJingRenderer extends GeoEntityRenderer<WenJingEntity> {

    private static final String[] TRACKED_LOCATORS = {
            "head_anchor", "loc_gun_muzzle", "loc_grapple_hand",
            "loc_thruster_L", "loc_thruster_R", "loc_book_center",
            "loc_construct_core", "loc_cannon_muzzle", "loc_astrolabe_center",
            "Right Arm", "Left Arm", "arm_cannon_r", "arm_astrolabe_l", "tail_keel"
    };
    private static final Set<String> TRACKED_LOCATOR_SET = Set.of(TRACKED_LOCATORS);

    private boolean capturingAfterimage = false;
    private boolean inShadowPass = false;
    private boolean inReRenderPass = false;
    @Nullable
    private Map<String, Vec3> frameLocators = null;
    private Vec3 captureEntityOrigin = Vec3.ZERO;
    private final List<Float> capturedQuadFloats = new ArrayList<>(2048);

    public WenJingRenderer(EntityRendererProvider.Context context) {
        super(context, new WenJingModel());
        this.shadowRadius = 0.65F;
        this.addRenderLayer(new WenJingEmissiveLayer(this));
    }

    @Override
    protected float getDeathMaxRotation(WenJingEntity animatable) {
        return 0.0F;
    }

    @Override
    public int getPackedOverlay(WenJingEntity animatable, float u, float partialTick) {
        return OverlayTexture.pack(OverlayTexture.u(u), OverlayTexture.v(animatable.hurtTime > 0));
    }

    @Override
    public RenderType getRenderType(WenJingEntity animatable, ResourceLocation texture,
                                    @Nullable MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityTranslucent(texture);
    }

    @Override
    public Color getRenderColor(WenJingEntity animatable, float partialTick, int packedLight) {
        if (!animatable.isAlive() || animatable.deathTime > 0) {
            float alpha = animatable.getDeathCorpseAlpha(partialTick);
            if (alpha < 0.999F) {
                return Color.ofRGBA(0.75F, 0.92F, 1.0F, Math.max(0.0F, alpha));
            }
        }
        return super.getRenderColor(animatable, partialTick, packedLight);
    }

    @Override
    public void render(WenJingEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        if ((!entity.isAlive() || entity.deathTime > 0) && entity.getDeathCorpseAlpha(partialTick) <= 0.01F) {
            return;
        }
        // Iris 阴影贴图通道隔离：绝不消耗残影抓帧请求，也绝不用阴影相机矩阵覆写主视野骨骼挂点缓存！
        boolean shadowPass = IrisCompat.isRenderingShadowPass();
        this.inShadowPass = shadowPass;
        this.inReRenderPass = false;

        boolean collectLocators = !shadowPass && (entity.isAlive() || entity.isDyingConstructActive());
        Map<String, Vec3> locMap = collectLocators ? new HashMap<>(TRACKED_LOCATORS.length * 2) : null;
        this.frameLocators = locMap;

        if (collectLocators) {
            for (String name : TRACKED_LOCATORS) {
                getGeoModel().getBone(name).ifPresent(b -> b.setTrackingMatrices(true));
            }
        }

        WenJingAfterimageManager.CaptureRequest req = shadowPass ? null : WenJingAfterimageManager.pollCapture(entity.getId());
        if (req != null) {
            capturingAfterimage = true;
            capturedQuadFloats.clear();
            captureEntityOrigin = new Vec3(
                    Mth.lerp(partialTick, entity.xOld, entity.getX()),
                    Mth.lerp(partialTick, entity.yOld, entity.getY()),
                    Mth.lerp(partialTick, entity.zOld, entity.getZ()));
        }

        try {
            super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
        } finally {
            this.frameLocators = null;
            this.inShadowPass = false;
            this.inReRenderPass = false;
        }

        if (capturingAfterimage) {
            capturingAfterimage = false;
            int quadCount = capturedQuadFloats.size() / WenJingAfterimageManager.STRIDE;
            if (quadCount > 0 && req != null) {
                float[] arr = new float[capturedQuadFloats.size()];
                for (int i = 0; i < arr.length; i++) arr[i] = capturedQuadFloats.get(i);
                WenJingAfterimageManager.submitBakedSnapshot(arr, quadCount, req.color(), req.durationTicks());
            }
            capturedQuadFloats.clear();
        }

        if (locMap != null && !locMap.isEmpty()) {
            WenJingWorldVfx.updateEntityLocators(entity.getId(), locMap);
        }
    }

    @Override
    public void renderRecursively(PoseStack poseStack, WenJingEntity animatable, GeoBone bone, RenderType renderType,
                                  MultiBufferSource bufferSource, VertexConsumer buffer, boolean isReRender,
                                  float partialTick, int packedLight, int packedOverlay, int colour) {
        boolean prevReRender = this.inReRenderPass;
        this.inReRenderPass = isReRender;
        try {
            super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, buffer, isReRender,
                    partialTick, packedLight, packedOverlay, colour);
            // 仅主模型趟读取 GeckoLib 纯局部空间偏移（getLocalPosition），彻底绕开 getWorldPosition() 的 20Hz 未插值硬跳与大坐标 float 精度抖动，
            // 同时避免 WenJingEmissiveLayer.reRender() 二次覆盖骨骼矩阵；过滤首帧未初始化前的零向量避免挂点闪回脚底！
            if (!isReRender && !this.inShadowPass && this.frameLocators != null && TRACKED_LOCATOR_SET.contains(bone.getName())) {
                var lp = bone.getLocalPosition();
                if (Double.isFinite(lp.x) && Double.isFinite(lp.y) && Double.isFinite(lp.z)
                        && (lp.x != 0.0D || lp.y != 0.0D || lp.z != 0.0D)) {
                    this.frameLocators.put(bone.getName(), new Vec3(lp.x, lp.y, lp.z));
                }
            }
        } finally {
            this.inReRenderPass = prevReRender;
        }
    }

    @Override
    public void renderCubesOfBone(PoseStack poseStack, GeoBone bone, VertexConsumer buffer,
                                  int packedLight, int packedOverlay, int colour) {
        super.renderCubesOfBone(poseStack, bone, buffer, packedLight, packedOverlay, colour);
        if (capturingAfterimage && !inReRenderPass && !bone.isHidden()) {
            // 直接使用 poseStack.last().pose()（含完整层级旋转/空翻/缩放到位）+ 相机世界坐标，零矩阵偏差！
            Matrix4f poseMat = poseStack.last().pose();
            // 检查累积缩放（跳过 P1/P2 中 scale=0 的 construct_root 子树）
            Vector3f scaleCheck = poseMat.getScale(new Vector3f());
            if (Math.abs(scaleCheck.x) < 0.05F || Math.abs(scaleCheck.y) < 0.05F) return;

            Vec3 cam = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            Matrix4f worldMat = new Matrix4f().translate((float) cam.x, (float) cam.y, (float) cam.z).mul(poseMat);

            String bName = bone.getName();
            // 跳过悬浮控制台平面，避免在残影中形成怪异实心方板
            if ("holo_console".equals(bName)) return;
            // 人形基础部位含内层躯干 + 外层衣物膨胀层双立方体：残影仅抓取内层核心轮廓，彻底杜绝双层叠加发白过曝！
            boolean coreOnly = "Head".equals(bName) || "Body".equals(bName)
                    || "Right Arm".equals(bName) || "Left Arm".equals(bName)
                    || "Right Leg".equals(bName) || "Left Leg".equals(bName);

            var cubes = bone.getCubes();
            int limit = coreOnly ? Math.min(1, cubes.size()) : cubes.size();
            for (int cIdx = 0; cIdx < limit; cIdx++) {
                GeoCube cube = cubes.get(cIdx);
                for (GeoQuad quad : cube.quads()) {
                    if (quad == null || quad.vertices().length < 4) continue;
                    var vs = quad.vertices();
                    WenJingAfterimageManager.appendQuad(capturedQuadFloats, worldMat, (float) captureEntityOrigin.y,
                            new Vector3f(vs[0].position()),
                            new Vector3f(vs[1].position()),
                            new Vector3f(vs[2].position()),
                            new Vector3f(vs[3].position()));
                }
            }
        }
    }
}

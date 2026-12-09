package com.plumejade.lensouls.jicanggui.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.plumejade.lensouls.integration.IrisCompat;
import com.plumejade.lensouls.jicanggui.client.arena.ArenaCutsceneClient;
import com.plumejade.lensouls.jicanggui.entity.DawnCoreEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * 「朝之核（Core of Dawn）」方块内核渲染器：
 * <ul>
 *   <li>双交错灼亮内炽核 + 半透明高饱和外晶壳（走 {@code RENDERTYPE_BEACON_BEAM_SHADER} 兼容 Iris HDR Bloom）；</li>
 *   <li>魔化过渡期间依据 120fps 连续 {@code corruption ∈ [0, 1]} 平滑由圣金晨曦侵蚀为焦橙猩红，
 *       最终内缩为暗渊蚀核 + 炽红震颤晶壳，彻底杜绝单帧硬切变色。</li>
 * </ul>
 */
public final class DawnCoreRenderer extends EntityRenderer<DawnCoreEntity> {

    private static final ResourceLocation WHITE_TEX =
            ResourceLocation.withDefaultNamespace("textures/misc/white.png");

    public DawnCoreRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.0F;
    }

    @Override
    public boolean shouldRender(DawnCoreEntity entity, Frustum frustum, double camX, double camY, double camZ) {
        double dx = entity.getX() - camX;
        double dy = entity.getY() - camY;
        double dz = entity.getZ() - camZ;
        if (dx * dx + dy * dy + dz * dz < 160.0D * 160.0D) {
            return true;
        }
        return super.shouldRender(entity, frustum, camX, camY, camZ);
    }

    @Override
    public void render(DawnCoreEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        float age = entity.tickCount + partialTick;
        float pulse = Mth.clamp(entity.getPulse(), 0.4F, 3.2F);
        int mode = entity.getMode();
        boolean postDeath = (mode == DawnCoreEntity.MODE_POST_DEATH || mode == DawnCoreEntity.MODE_ASCENDING);
        float corrupt = ArenaCutsceneClient.resolveDawnCoreCorruption(entity);
        float implosion = ArenaCutsceneClient.getDawnCoreImplosion();
        boolean shaders = IrisCompat.isShadersActive();

        float bobY = entity.getHoverOffset(partialTick);
        float swayRoll = Mth.sin(age * 0.065F) * (6.5F * (1.0F - corrupt * 0.5F));
        // 严禁把大数值 age 乘以动态变化的 corrupt，统一用常量角频率 + 有界附加相移，彻底消除抽搐频闪
        float heartbeat = 1.0F + (0.038F + 0.055F * corrupt) * Mth.sin(age * 0.18F + corrupt * 6.283F);
        // 临近爆裂 (96..104t) 时核心剧烈内缩蓄能，随即在 104t 轰然释放
        float implosionSqueeze = 1.0F - implosion * 0.36F;
        float overallScale = (0.86F + 0.12F * pulse) * heartbeat * implosionSqueeze;

        // 柔和低频的能量搏动微颤（克制振幅与频率，告别高频抽搐）
        float jitterAmp = 0.016F * corrupt * corrupt * (1.0F + implosion * 0.85F);
        float jx = Mth.sin(age * 0.85F) * jitterAmp;
        float jy = Mth.cos(age * 1.05F) * jitterAmp * 0.80F;
        float jz = Mth.sin(age * 0.72F + 1.3F) * jitterAmp;

        // 基础自转 + 魔化额外平滑加速旋转（不依赖实体存活总时长 age * corrupt）
        float spinPhase = age + corrupt * corrupt * 150.0F;

        poseStack.pushPose();
        poseStack.translate(jx, entity.getBbHeight() * 0.5F + bobY + jy, jz);
        poseStack.mulPose(Axis.ZP.rotationDegrees(swayRoll));
        poseStack.scale(overallScale, overallScale, overallScale);

        VertexConsumer vc = buffer.getBuffer(JicangguiAuxRenderers.dawnCoreEmissive());

        // ---- 连续三段配色插值：圣金 -> 焦橙 -> 暗渊魔红 ----
        float c1 = smoothstep(0.0F, 0.55F, corrupt);
        float c2 = smoothstep(0.45F, 1.0F, corrupt);

        // 1. 内核主方块（圣金白炽 -> 灼橙 -> 暗红黑蚀心）
        float in1R = postDeath ? 1.00F : lerp3(1.00F, 1.00F, 0.36F, c1, c2);
        float in1G = postDeath ? 0.99F : lerp3(0.96F, 0.72F, 0.04F, c1, c2);
        float in1B = postDeath ? 0.90F : lerp3(0.72F, 0.28F, 0.06F, c1, c2);

        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(spinPhase * 1.35F));
        poseStack.mulPose(Axis.XP.rotationDegrees(spinPhase * 0.75F));
        drawShadedCube(poseStack.last().pose(), vc, 0.34F, in1R, in1G, in1B, 0.98F);
        poseStack.popPose();

        // 2. 内核交错方块（金黄 -> 熔岩猩红 -> 灼亮血焰）
        float in2R = postDeath ? 1.00F : lerp3(1.00F, 1.00F, 1.00F, c1, c2);
        float in2G = postDeath ? 0.95F : lerp3(0.84F, 0.44F, 0.18F, c1, c2);
        float in2B = postDeath ? 0.76F : lerp3(0.36F, 0.12F, 0.08F, c1, c2);

        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(-spinPhase * 1.05F + 45.0F));
        poseStack.mulPose(Axis.ZP.rotationDegrees(45.0F + spinPhase * 0.65F));
        poseStack.mulPose(Axis.XP.rotationDegrees(45.0F));
        drawShadedCube(poseStack.last().pose(), vc, 0.34F, in2R, in2G, in2B, 0.98F);
        poseStack.popPose();

        // 3. 外层通透发光晶壳（琥珀金 -> 灼红 -> 深恶魔猩红，alpha >= 0.60F 避免光影抖动镂空）
        float shellAlpha = shaders ? 0.62F : 0.72F;
        float shR = postDeath ? 1.00F : lerp3(1.00F, 1.00F, 0.92F, c1, c2);
        float shG = postDeath ? 0.92F : lerp3(0.56F, 0.28F, 0.07F, c1, c2);
        float shB = postDeath ? 0.56F : lerp3(0.10F, 0.06F, 0.08F, c1, c2);

        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(-spinPhase * 0.72F + 22.5F));
        poseStack.mulPose(Axis.XP.rotationDegrees(35.0F - spinPhase * 0.45F));
        drawShadedCube(poseStack.last().pose(), vc, 0.48F, shR, shG, shB, shellAlpha);
        poseStack.popPose();

        poseStack.popPose();
    }

    private static float lerp3(float a, float b, float c, float t1, float t2) {
        return Mth.lerp(t2, Mth.lerp(t1, a, b), c);
    }

    private static float smoothstep(float e0, float e1, float x) {
        float t = Mth.clamp((x - e0) / (e1 - e0), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    private static void drawShadedCube(Matrix4f m, VertexConsumer vc, float h,
                                       float cr, float cg, float cb, float ca) {
        quad(vc, m, -h, h, -h, -h, h, h, h, h, h, h, h, -h,
                cr, cg, cb, ca, 0.0F, 1.0F, 0.0F);
        quad(vc, m, -h, -h, h, -h, -h, -h, h, -h, -h, h, -h, h,
                cr * 0.86F, cg * 0.82F, cb * 0.76F, ca, 0.0F, -1.0F, 0.0F);
        quad(vc, m, -h, h, h, -h, -h, h, h, -h, h, h, h, h,
                cr * 0.96F, cg * 0.94F, cb * 0.92F, ca, 0.0F, 0.0F, 1.0F);
        quad(vc, m, h, h, -h, h, -h, -h, -h, -h, -h, -h, h, -h,
                cr * 0.92F, cg * 0.88F, cb * 0.84F, ca, 0.0F, 0.0F, -1.0F);
        quad(vc, m, h, h, h, h, -h, h, h, -h, -h, h, h, -h,
                cr * 0.98F, cg * 0.95F, cb * 0.90F, ca, 1.0F, 0.0F, 0.0F);
        quad(vc, m, -h, h, -h, -h, -h, -h, -h, -h, h, -h, h, h,
                cr * 0.90F, cg * 0.85F, cb * 0.80F, ca, -1.0F, 0.0F, 0.0F);
    }

    private static void quad(VertexConsumer vc, Matrix4f m,
                             float x0, float y0, float z0,
                             float x1, float y1, float z1,
                             float x2, float y2, float z2,
                             float x3, float y3, float z3,
                             float r, float g, float b, float a,
                             float nx, float ny, float nz) {
        vc.addVertex(m, x0, y0, z0).setColor(r, g, b, a).setUv(0.0F, 0.0F)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(nx, ny, nz);
        vc.addVertex(m, x1, y1, z1).setColor(r, g, b, a).setUv(1.0F, 0.0F)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(nx, ny, nz);
        vc.addVertex(m, x2, y2, z2).setColor(r, g, b, a).setUv(1.0F, 1.0F)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(nx, ny, nz);
        vc.addVertex(m, x3, y3, z3).setColor(r, g, b, a).setUv(0.0F, 1.0F)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(nx, ny, nz);
    }

    @Override
    public ResourceLocation getTextureLocation(DawnCoreEntity entity) {
        return WHITE_TEX;
    }
}

package com.plumejade.lensouls.ncorp.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.plumejade.lensouls.client.fx.Level2StaffFx;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.integration.IrisCompat;
import com.plumejade.lensouls.ncorp.client.vfx.NCorpAfterimageManager;
import com.plumejade.lensouls.ncorp.entity.Level2StaffCloneEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

import java.util.ArrayList;
import java.util.List;

/**
 * 假身渲染器：与真身 <b>100% 同一套模型、同一张贴图、无任何着色器染红</b>，
 * 玩家只能靠假身周期性爆出的猩红血浆粒子区分真假！
 */
@OnlyIn(Dist.CLIENT)
public class Level2StaffCloneRenderer extends GeoEntityRenderer<Level2StaffCloneEntity> {

    private static final ResourceLocation GEO =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "geo/entity/level2_staff_boss.geo.json");
    private static final ResourceLocation TEX =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "textures/entity/level2_staff_boss.png");
    private static final ResourceLocation ANIM =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "animations/entity/level2_staff_boss.animation.json");

    private int samplingId;
    private boolean capturing;
    private float footY;
    private final List<Float> captured = new ArrayList<>(1024);

    private static final float MODEL_SCALE = 1.2F;

    public Level2StaffCloneRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new GeoModel<>() {
            @Override public ResourceLocation getModelResource(Level2StaffCloneEntity a) { return GEO; }
            @Override public ResourceLocation getTextureResource(Level2StaffCloneEntity a) { return TEX; }
            @Override public ResourceLocation getAnimationResource(Level2StaffCloneEntity a) { return ANIM; }
        });
        this.shadowRadius = 0.66F;
    }

    @Override
    protected float getDeathMaxRotation(Level2StaffCloneEntity animatable) {
        return 0.0F;
    }

    @Override
    public void render(Level2StaffCloneEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        NCorpAfterimageManager.CaptureReq req = IrisCompat.isRenderingShadowPass()
                ? null : NCorpAfterimageManager.pollCapture(entity.getId());
        if (req != null) {
            capturing = true;
            captured.clear();
            footY = (float) Mth.lerp(partialTick, entity.yOld, entity.getY());
        }
        poseStack.pushPose();
        poseStack.scale(MODEL_SCALE, MODEL_SCALE, MODEL_SCALE);
        try {
            samplingId = IrisCompat.isRenderingShadowPass() ? 0 : entity.getId();
            super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
        } finally {
            poseStack.popPose();
            samplingId = 0;
            if (capturing) {
                capturing = false;
                int count = captured.size() / NCorpAfterimageManager.STRIDE;
                if (count > 0 && req != null) {
                    float[] arr = new float[captured.size()];
                    for (int i = 0; i < arr.length; i++) arr[i] = captured.get(i);
                    NCorpAfterimageManager.submit(arr, count, req.color(), req.durationSec());
                }
                captured.clear();
            }
        }
    }

    @Override
    public void renderCubesOfBone(PoseStack poseStack, GeoBone bone, VertexConsumer buffer,
                                  int packedLight, int packedOverlay, int colour) {
        super.renderCubesOfBone(poseStack, bone, buffer, packedLight, packedOverlay, colour);
        if (samplingId != 0 && "chest".equals(bone.getName()) && !bone.isHidden()) {
            Level2StaffFx.sampleCase(samplingId, poseStack.last().pose(), bone);
        }
        if (!capturing || bone.isHidden()) return;
        Matrix4f poseMat = poseStack.last().pose();
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Matrix4f worldMat = new Matrix4f().translate((float) cam.x, (float) cam.y, (float) cam.z).mul(poseMat);
        for (GeoCube cube : bone.getCubes()) {
            for (GeoQuad quad : cube.quads()) {
                if (quad == null || quad.vertices().length < 4) continue;
                var vs = quad.vertices();
                NCorpAfterimageManager.appendQuad(captured, worldMat, footY,
                        new Vector3f(vs[0].position()),
                        new Vector3f(vs[1].position()),
                        new Vector3f(vs[2].position()),
                        new Vector3f(vs[3].position()));
            }
        }
    }
}

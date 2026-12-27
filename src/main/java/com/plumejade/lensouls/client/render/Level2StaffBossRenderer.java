package com.plumejade.lensouls.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.plumejade.lensouls.client.fx.Level2StaffFx;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.plumejade.lensouls.client.model.Level2StaffBossModel;
import com.plumejade.lensouls.entity.Level2StaffBossEntity;
import com.plumejade.lensouls.integration.IrisCompat;
import com.plumejade.lensouls.ncorp.client.vfx.NCorpAfterimageManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

import java.util.ArrayList;
import java.util.List;

/**
 * N公司2级员工渲染器（GeckoLib + 真实骨骼猩红残影烘焙）。
 */
public class Level2StaffBossRenderer extends GeoEntityRenderer<Level2StaffBossEntity> {

    private int samplingId;
    private boolean capturingAfterimage;
    private float captureFootY;
    private final List<Float> captured = new ArrayList<>(1024);

    private static final float MODEL_SCALE = 1.2F;

    public Level2StaffBossRenderer(EntityRendererProvider.Context context) {
        super(context, new Level2StaffBossModel<>());
        this.shadowRadius = 0.66F;
    }

    @Override
    protected float getDeathMaxRotation(Level2StaffBossEntity animatable) {
        return 0.0F;
    }

    @Override
    public void render(Level2StaffBossEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        boolean shadowPass = IrisCompat.isRenderingShadowPass();
        NCorpAfterimageManager.CaptureReq req = shadowPass ? null : NCorpAfterimageManager.pollCapture(entity.getId());
        if (req != null) {
            capturingAfterimage = true;
            captured.clear();
            captureFootY = (float) Mth.lerp(partialTick, entity.yOld, entity.getY());
        }
        poseStack.pushPose();
        poseStack.scale(MODEL_SCALE, MODEL_SCALE, MODEL_SCALE);
        try {
            samplingId = IrisCompat.isRenderingShadowPass() ? 0 : entity.getId();
            super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
        } finally {
            poseStack.popPose();
            samplingId = 0;
            if (capturingAfterimage) {
                capturingAfterimage = false;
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
        if (!capturingAfterimage || bone.isHidden()) return;
        Matrix4f poseMat = poseStack.last().pose();
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Matrix4f worldMat = new Matrix4f().translate((float) cam.x, (float) cam.y, (float) cam.z).mul(poseMat);
        for (GeoCube cube : bone.getCubes()) {
            for (GeoQuad quad : cube.quads()) {
                if (quad == null || quad.vertices().length < 4) continue;
                var vs = quad.vertices();
                NCorpAfterimageManager.appendQuad(captured, worldMat, captureFootY,
                        new Vector3f(vs[0].position()),
                        new Vector3f(vs[1].position()),
                        new Vector3f(vs[2].position()),
                        new Vector3f(vs[3].position()));
            }
        }
    }
}

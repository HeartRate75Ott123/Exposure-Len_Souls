package com.plumejade.lensouls.wenjing.client.renderer;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.wenjing.entity.WenJingDroneEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.state.BoneSnapshot;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;

import java.util.Map;

/**
 * 文镜 16px 零混素四形态浮游构筑无人机 GeckoLib 4 模型（内置 2π 最短角防倒转守卫，保证任意形态丝滑过渡切换不反转）。
 */
public class WenJingDroneModel extends GeoModel<WenJingDroneEntity> {

    private static final ResourceLocation MODEL =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "geo/entity/wen_jing_drone.geo.json");
    private static final ResourceLocation ANIM =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "animations/entity/wen_jing_drone.animation.json");
    private static final ResourceLocation TEX =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "textures/entity/wen_jing_drone.png");

    private static final String[] NORMALIZED_BONES = {
            "core_hub", "prism_root", "prism_wing_l", "prism_wing_r",
            "shield_root", "shield_crystal", "shield_ring",
            "node_root", "node_claws_up", "node_claws_dn", "node_ring_h", "node_rings_v",
            "wing_root"
    };

    @Override
    public ResourceLocation getModelResource(WenJingDroneEntity animatable) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(WenJingDroneEntity animatable) {
        return TEX;
    }

    @Override
    public ResourceLocation getAnimationResource(WenJingDroneEntity animatable) {
        return ANIM;
    }

    @Override
    public void setCustomAnimations(WenJingDroneEntity animatable, long instanceId,
                                    AnimationState<WenJingDroneEntity> animationState) {
        super.setCustomAnimations(animatable, instanceId, animationState);
        // 渲染层按形态硬隔离 4 组构造体根骨骼显隐：彻底杜绝首帧、过渡帧或动画播完后弹出 4 形态糅杂模型
        int variant = animatable.getVariant();
        isolateVariantRoot("prism_root", variant == WenJingDroneEntity.VARIANT_PRISM);
        isolateVariantRoot("shield_root", variant == WenJingDroneEntity.VARIANT_SHIELD);
        isolateVariantRoot("node_root", variant == WenJingDroneEntity.VARIANT_ENERGY_NODE);
        isolateVariantRoot("wing_root", variant == WenJingDroneEntity.VARIANT_SIX_WING);
        GeoBone coreHub = getAnimationProcessor().getBone("core_hub");
        if (coreHub != null) {
            boolean coreVisible = coreHub.getScaleX() > 0.005F
                    || coreHub.getScaleY() > 0.005F
                    || coreHub.getScaleZ() > 0.005F;
            coreHub.setHidden(!coreVisible);
        }

        AnimatableManager<WenJingDroneEntity> mgr = animatable.getAnimatableInstanceCache().getManagerForId(instanceId);
        Map<String, BoneSnapshot> snapshots = mgr != null ? mgr.getBoneSnapshotCollection() : null;

        for (String name : NORMALIZED_BONES) {
            GeoBone bone = getAnimationProcessor().getBone(name);
            if (bone == null) continue;
            BoneSnapshot init = bone.getInitialSnapshot();
            float rx = wrapNear(bone.getRotX(), init.getRotX());
            float ry = wrapNear(bone.getRotY(), init.getRotY());
            float rz = wrapNear(bone.getRotZ(), init.getRotZ());
            if (rx != bone.getRotX() || ry != bone.getRotY() || rz != bone.getRotZ()) {
                bone.setRotX(rx);
                bone.setRotY(ry);
                bone.setRotZ(rz);
            }
            if (snapshots != null) {
                BoneSnapshot snap = snapshots.get(name);
                if (snap != null) {
                    snap.updateRotation(rx, ry, rz);
                }
            }
        }
        // 为棱镜狙击炮台叠加丝滑 3D 俯仰角追踪（自动低头/抬头咬住目标）与转向微侧倾 Banking！
        if (animatable.getVariant() == WenJingDroneEntity.VARIANT_PRISM) {
            GeoBone prismRoot = getAnimationProcessor().getBone("prism_root");
            if (prismRoot != null) {
                float targetPitch = -Mth.clamp(animatable.getAimPitchDeg(), -55.0F, 55.0F) * Mth.DEG_TO_RAD;
                animatable.clientSmoothPitchRad += (targetPitch - animatable.clientSmoothPitchRad) * 0.25F;
                prismRoot.setRotX(prismRoot.getRotX() + animatable.clientSmoothPitchRad);
                float yawVel = Mth.wrapDegrees(animatable.yBodyRot - animatable.yBodyRotO);
                float targetRoll = Mth.clamp(yawVel * 0.018F, -0.32F, 0.32F);
                animatable.clientBankRollRad += (targetRoll - animatable.clientBankRollRad) * 0.20F;
                prismRoot.setRotZ(prismRoot.getRotZ() + animatable.clientBankRollRad);
            }
        }
        // 解除构筑淡出期：围绕机体核心（drone_body pivot [0,12,0]）柔和向心收束 + 微幅全息拆解抖动与轻盈上浮
        if (animatable.isDeconstructing()) {
            GeoBone body = getAnimationProcessor().getBone("drone_body");
            if (body != null) {
                float u = animatable.getDeconstructProgress(animationState.getPartialTick());
                float shrink = Mth.lerp(u * u, 1.0F, 0.72F);
                float age = animatable.tickCount + animationState.getPartialTick();
                float jitter = Mth.sin(age * 4.8F) * 0.22F * u * (1.0F - u * 0.4F);
                body.setScaleX(body.getScaleX() * shrink);
                body.setScaleY(body.getScaleY() * shrink);
                body.setScaleZ(body.getScaleZ() * shrink);
                body.setPosX(body.getPosX() + jitter);
                body.setPosY(body.getPosY() + u * 2.2F);
            }
        }
    }

    private void isolateVariantRoot(String boneName, boolean active) {
        GeoBone root = getAnimationProcessor().getBone(boneName);
        if (root == null) return;
        root.setHidden(!active);
        if (!active) {
            root.setScaleX(0.0F);
            root.setScaleY(0.0F);
            root.setScaleZ(0.0F);
        }
    }

    private static float wrapNear(float angleRad, float refRad) {
        float diff = angleRad - refRad;
        while (diff > Mth.PI) diff -= Mth.TWO_PI;
        while (diff < -Mth.PI) diff += Mth.TWO_PI;
        return refRad + diff;
    }
}

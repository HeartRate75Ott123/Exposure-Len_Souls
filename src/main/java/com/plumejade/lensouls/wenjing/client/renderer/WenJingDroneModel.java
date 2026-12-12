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
    }

    private static float wrapNear(float angleRad, float refRad) {
        float diff = angleRad - refRad;
        while (diff > Mth.PI) diff -= Mth.TWO_PI;
        while (diff < -Mth.PI) diff += Mth.TWO_PI;
        return refRad + diff;
    }
}

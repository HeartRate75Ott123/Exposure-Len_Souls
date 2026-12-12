package com.plumejade.lensouls.wenjing.client.renderer;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.wenjing.entity.WenJingEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.state.BoneSnapshot;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;

import java.util.Map;

/**
 * 文镜 GeckoLib 4 模型（1.25x 烘焙几何 + 128×128 合并图集 + BoneSnapshot 2π 最短角防倒转守卫）。
 */
public class WenJingModel extends GeoModel<WenJingEntity> {

    private static final ResourceLocation MODEL =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "geo/entity/wen_jing.geo.json");
    private static final ResourceLocation ANIM =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "animations/entity/wen_jing.animation.json");
    private static final ResourceLocation TEX =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "textures/entity/wen_jing.png");

    private static final String[] NORMALIZED_BONES = {
            "root", "body_center", "Waist", "Body", "Head", "backpack",
            "Right Arm", "pistol_r", "Left Arm", "grapple_gauntlet",
            "Right Leg", "Left Leg", "book_grimoire",
            "construct_root", "holo_console", "tail_keel", "halo_ring",
            "wing_1", "wing_2", "wing_3", "wing_4", "wing_5", "wing_6",
            "arm_cannon_r", "arm_astrolabe_l", "astrolabe_orb"
    };

    @Override
    public ResourceLocation getModelResource(WenJingEntity animatable) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(WenJingEntity animatable) {
        return TEX;
    }

    @Override
    public ResourceLocation getAnimationResource(WenJingEntity animatable) {
        return ANIM;
    }

    /**
     * 同步归一化 GeoBone 与 AnimatableManager.BoneSnapshot（防止钩锁 360° 空翻、书典/六翼/星盘旋转在打断或过载时原地倒转）。
     */
    @Override
    public void setCustomAnimations(WenJingEntity animatable, long instanceId, AnimationState<WenJingEntity> animationState) {
        super.setCustomAnimations(animatable, instanceId, animationState);
        AnimatableManager<WenJingEntity> mgr = animatable.getAnimatableInstanceCache().getManagerForId(instanceId);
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

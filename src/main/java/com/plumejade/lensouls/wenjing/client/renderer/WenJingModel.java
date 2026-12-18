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
        // 存活且处于 CONSTRUCT_HIDDEN（一/二阶段）时直接硬隐藏 construct_root，彻底根治出生首帧六翼闪现！
        GeoBone constructRoot = getAnimationProcessor().getBone("construct_root");
        if (constructRoot != null) {
            boolean hideConstruct = animatable.isAlive() && animatable.getConstructState() == WenJingEntity.CONSTRUCT_HIDDEN;
            constructRoot.setHidden(hideConstruct);
            constructRoot.setChildrenHidden(hideConstruct);
            if (hideConstruct) {
                constructRoot.setScaleX(0.0F);
                constructRoot.setScaleY(0.0F);
                constructRoot.setScaleZ(0.0F);
            }
        }
        // 为三阶段脚下三推进器（tail_keel）叠加悬浮呼吸律动与加速后倾姿态动画（仅存活且非过载态）！
        if (animatable.isAlive() && animatable.getConstructState() >= WenJingEntity.CONSTRUCT_ACTIVE && !animatable.isOverloaded()) {
            GeoBone keel = getAnimationProcessor().getBone("tail_keel");
            if (keel != null) {
                float age = animatable.tickCount + animationState.getPartialTick();
                float hoverWave = Mth.sin(age * 0.22F) * 0.65F;
                float tilt = animatable.isFlyingHigh() ? -0.22F : -0.08F;
                keel.setPosY(keel.getPosY() + hoverWave);
                keel.setRotX(keel.getRotX() + tilt + Mth.sin(age * 0.16F) * 0.05F);
            }
        } else if (!animatable.isAlive() || animatable.deathTime > 0) {
            GeoBone rootC = getAnimationProcessor().getBone("construct_root");
            boolean constructVisible = animatable.getConstructState() != WenJingEntity.CONSTRUCT_HIDDEN
                    || (rootC != null && rootC.getScaleX() > 0.001F);
            if (constructVisible) {
                // 死亡构造体短路解体程序化演出（1..18t）：
                // 1) 在各子组件自身枢轴上独立施加坍缩缩放，避免缩放 construct_root 把子组件和挂点吸向腰腹中心；
                // 2) 即使客户端在 17t 提前收到 CONSTRUCT_HIDDEN 进入 2t 过渡，也保持下坠与坍缩不弹回原位。
                float dticks = Math.max(0.0F, animatable.deathTime + animationState.getPartialTick());
                float u = Mth.clamp(dticks / (float) WenJingEntity.DEATH_CONSTRUCT_DISINTEGRATE_TICKS, 0.0F, 1.0F);
                float drop = u * u;
                float sway = (1.0F - u * 0.55F) * Mth.sin(dticks * 0.85F);
                float shrinkU = Mth.clamp((u - 0.64F) / 0.36F, 0.0F, 1.0F);
                float collapseScale = animatable.getConstructState() == WenJingEntity.CONSTRUCT_HIDDEN
                        ? 0.0F
                        : Math.max(0.0F, 1.0F - shrinkU * shrinkU);

                if (rootC != null) {
                    rootC.setPosY(rootC.getPosY() - drop * 4.8F);
                    if (collapseScale <= 0.001F) {
                        rootC.setScaleX(0.0F);
                        rootC.setScaleY(0.0F);
                        rootC.setScaleZ(0.0F);
                    }
                }
                GeoBone cannon = getAnimationProcessor().getBone("arm_cannon_r");
                if (cannon != null) {
                    cannon.setPosX(cannon.getPosX() - drop * 2.2F);
                    cannon.setPosY(cannon.getPosY() - drop * 6.0F);
                    cannon.setRotX(cannon.getRotX() + drop * 0.55F + sway * 0.06F);
                    cannon.setRotZ(cannon.getRotZ() - drop * 0.38F - sway * 0.04F);
                    cannon.setScaleX(cannon.getScaleX() * collapseScale);
                    cannon.setScaleY(cannon.getScaleY() * collapseScale);
                    cannon.setScaleZ(cannon.getScaleZ() * collapseScale);
                }
                GeoBone astro = getAnimationProcessor().getBone("arm_astrolabe_l");
                if (astro != null) {
                    astro.setPosX(astro.getPosX() + drop * 2.4F);
                    astro.setPosY(astro.getPosY() - drop * 5.2F);
                    astro.setRotX(astro.getRotX() + drop * 0.48F - sway * 0.06F);
                    astro.setRotZ(astro.getRotZ() + drop * 0.42F + sway * 0.04F);
                    astro.setScaleX(astro.getScaleX() * collapseScale);
                    astro.setScaleY(astro.getScaleY() * collapseScale);
                    astro.setScaleZ(astro.getScaleZ() * collapseScale);
                }
                GeoBone halo = getAnimationProcessor().getBone("halo_ring");
                if (halo != null) {
                    halo.setPosY(halo.getPosY() - drop * 4.5F);
                    halo.setRotX(halo.getRotX() - drop * 0.45F);
                    halo.setScaleX(halo.getScaleX() * collapseScale);
                    halo.setScaleY(halo.getScaleY() * collapseScale);
                    halo.setScaleZ(halo.getScaleZ() * collapseScale);
                }
                float wingLiveDamp = 1.0F - u;
                for (int i = 0; i < 6; i++) {
                    GeoBone wing = getAnimationProcessor().getBone("wing_" + (i + 1));
                    if (wing == null) continue;
                    float side = (i < 3) ? 1.0F : -1.0F;
                    float tier = 1.0F - (i % 3) * 0.14F;
                    wing.setRotX(wing.getRotX() * wingLiveDamp);
                    wing.setRotY(wing.getRotY() * wingLiveDamp + side * drop * 0.18F * tier);
                    wing.setRotZ(wing.getRotZ() * wingLiveDamp + side * drop * 0.28F * tier);
                }
                GeoBone keel = getAnimationProcessor().getBone("tail_keel");
                if (keel != null) {
                    keel.setPosY(keel.getPosY() - drop * 3.2F);
                    keel.setRotX(keel.getRotX() + drop * 0.30F + sway * 0.04F);
                    keel.setScaleX(keel.getScaleX() * collapseScale);
                    keel.setScaleY(keel.getScaleY() * collapseScale);
                    keel.setScaleZ(keel.getScaleZ() * collapseScale);
                }
                GeoBone console = getAnimationProcessor().getBone("holo_console");
                if (console != null) {
                    float consoleFade = 1.0F - Mth.clamp((u - 0.32F) / 0.36F, 0.0F, 1.0F);
                    float flicker = (Mth.sin(dticks * 5.1F) > -0.35F) ? 1.0F : 0.25F;
                    float cs = Math.max(0.0F, consoleFade * flicker) * collapseScale;
                    console.setScaleX(console.getScaleX() * cs);
                    console.setScaleY(console.getScaleY() * cs);
                    console.setScaleZ(console.getScaleZ() * cs);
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

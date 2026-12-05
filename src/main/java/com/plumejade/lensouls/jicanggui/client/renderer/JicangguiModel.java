package com.plumejade.lensouls.jicanggui.client.renderer;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.jicanggui.entity.JicangguiEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.state.BoneSnapshot;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;

import java.util.Map;

/**
 * 季沧癸 GeckoLib 4 模型（1.4x 几何模型 + 阶段一/二贴图无缝切换 + BoneSnapshot 2π/对偶欧拉角防乱转）。
 */
public class JicangguiModel extends GeoModel<JicangguiEntity> {

    private static final ResourceLocation MODEL =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "geo/entity/twilight_twisted_jicanggui.geo.json");
    private static final ResourceLocation ANIM =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "animations/entity/twilight_twisted_jicanggui.animation.json");
    private static final ResourceLocation TEX_P1 =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "textures/entity/jicanggui_stage1.png");
    private static final ResourceLocation TEX_P2 =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "textures/entity/jicanggui_stage2.png");

    private static final String[] NORMALIZED_BONES = {
            "root", "Waist", "Head", "Right Arm", "Left Arm", "sword", "Right Leg", "Left Leg"
    };

    // 当前阶段待机态的 sword 动画偏移角（度），用于确保归一化始终落在对应阶段待机姿态的 ±180° 最短分支内
    private static final float[] P1_SWORD_IDLE_DEG = {83.6199F, 89.0095F, -121.8959F};
    private static final float[] P2_SWORD_IDLE_DEG = {-31.49F, -48.63F, 71.55F};

    @Override
    public ResourceLocation getModelResource(JicangguiEntity animatable) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(JicangguiEntity animatable) {
        return animatable.getPhase() >= 2 ? TEX_P2 : TEX_P1;
    }

    @Override
    public ResourceLocation getAnimationResource(JicangguiEntity animatable) {
        return ANIM;
    }

    /**
     * 运行时骨骼与 {@link AnimatableManager#getBoneSnapshotCollection()} 双重最短角归一化：
     * <ol>
     *   <li>GeckoLib 4 的 {@code AnimationProcessor.tickAnimation} 会在本回调之前将未归一化的原始弧度
     *       写入 {@code AnimatableManager} 的 {@code BoneSnapshot}，且下帧切换动画时直接从该快照拷贝起插角，
     *       因此必须同步写回 {@code BoneSnapshot}（仅改 {@code GeoBone} 无法影响下帧过渡）；</li>
     *   <li>对全部 8 根骨骼剥离整数倍 {@code 2π}，并对 {@code sword} 额外比较 ZYX 等价对偶欧拉角
     *       {@code (x + π, π - y, z + π)}（渲染旋转矩阵严格恒等，误差 2e-16），始终保留距当前阶段待机姿态
     *       欧拉距离最短的等价表示，彻底杜绝动作衔接/提前截断/中途打断时的原地多圈倒转与翻刀。</li>
     * </ol>
     */
    @Override
    public void setCustomAnimations(JicangguiEntity animatable, long instanceId, AnimationState<JicangguiEntity> animationState) {
        super.setCustomAnimations(animatable, instanceId, animationState);
        boolean p2 = animatable.getPhase() >= 2;
        float[] swordRefDeg = p2 ? P2_SWORD_IDLE_DEG : P1_SWORD_IDLE_DEG;

        AnimatableManager<JicangguiEntity> mgr = animatable.getAnimatableInstanceCache().getManagerForId(instanceId);
        Map<String, BoneSnapshot> snapshots = mgr != null ? mgr.getBoneSnapshotCollection() : null;

        for (String name : NORMALIZED_BONES) {
            GeoBone bone = getAnimationProcessor().getBone(name);
            if (bone == null) continue;
            BoneSnapshot init = bone.getInitialSnapshot();
            float refX = init.getRotX();
            float refY = init.getRotY();
            float refZ = init.getRotZ();
            boolean isSword = "sword".equals(name);
            if (isSword) {
                // GeckoLib 对 Bedrock 动画 X/Y 取负、Z 取正
                refX -= swordRefDeg[0] * Mth.DEG_TO_RAD;
                refY -= swordRefDeg[1] * Mth.DEG_TO_RAD;
                refZ += swordRefDeg[2] * Mth.DEG_TO_RAD;
            }

            float curX = bone.getRotX();
            float curY = bone.getRotY();
            float curZ = bone.getRotZ();

            // 候选 A：仅剥离整数倍 2π（同分支最短角）
            float ax = wrapNear(curX, refX);
            float ay = wrapNear(curY, refY);
            float az = wrapNear(curZ, refZ);

            float bestX = ax;
            float bestY = ay;
            float bestZ = az;

            // 候选 B（sword 专用）：ZYX 恒等对偶欧拉表示 (x+π, π-y, z+π)，彻底消除 180° 对偶翻刀
            if (isSword) {
                float bx = wrapNear(curX + Mth.PI, refX);
                float by = wrapNear(Mth.PI - curY, refY);
                float bz = wrapNear(curZ + Mth.PI, refZ);
                float distA = sqDist(ax, ay, az, refX, refY, refZ);
                float distB = sqDist(bx, by, bz, refX, refY, refZ);
                if (distB < distA) {
                    bestX = bx;
                    bestY = by;
                    bestZ = bz;
                }
            }

            if (bestX != curX || bestY != curY || bestZ != curZ) {
                bone.setRotX(bestX);
                bone.setRotY(bestY);
                bone.setRotZ(bestZ);
            }
            // 关键：同步更新 AnimatableManager 的持久化 BoneSnapshot，确保下帧任何动画切换都使用最短角！
            if (snapshots != null) {
                BoneSnapshot snap = snapshots.get(name);
                if (snap != null) {
                    snap.updateRotation(bestX, bestY, bestZ);
                }
            }
        }
    }

    private static float sqDist(float x, float y, float z, float rx, float ry, float rz) {
        float dx = x - rx;
        float dy = y - ry;
        float dz = z - rz;
        return dx * dx + dy * dy + dz * dz;
    }

    private static float wrapNear(float currentRad, float refRad) {
        float delta = currentRad - refRad;
        if (delta > Mth.PI || delta < -Mth.PI) {
            float turns = Math.round(delta / Mth.TWO_PI);
            if (turns != 0.0F) {
                return currentRad - turns * Mth.TWO_PI;
            }
        }
        return currentRad;
    }
}

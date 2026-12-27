package com.plumejade.lensouls.client.model;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.client.fx.FrozenPoseManager;
import net.minecraft.world.entity.LivingEntity;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;

import java.util.Collection;
import java.util.WeakHashMap;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/**
 * N公司2级员工模型。
 * <p>
 * 对应资源：
 * <ul>
 *   <li>geo：{@code assets/lensouls/geo/entity/level2_staff_boss.geo.json}</li>
 *   <li>纹理：{@code assets/lensouls/textures/entity/level2_staff_boss.png}</li>
 *   <li>动画：{@code assets/lensouls/animations/entity/level2_staff_boss.animation.json}</li>
 * </ul>
 */
public class Level2StaffBossModel<T extends LivingEntity & GeoEntity> extends GeoModel<T> {
    // GeckoLib caches bones by resource path, even across different renderers.
    private final WeakHashMap<T, Pose> poses = new WeakHashMap<>();

    @Override
    public void handleAnimations(T entity, long id, AnimationState<T> state, float partialTick) {
        Collection<GeoBone> bones = getAnimationProcessor().getRegisteredBones();
        Pose pose = poses.get(entity);
        boolean valid = pose != null && pose.matches(bones);
        boolean frozen = FrozenPoseManager.shouldFreeze(entity);
        // A repeated render pass can skip animation evaluation entirely.
        if (valid) pose.restore();
        super.handleAnimations(entity, id, state, partialTick);
        if (bones.isEmpty()) return;
        if (frozen && valid) {
            pose.restore();
        } else {
            if (!valid) {
                pose = new Pose(bones);
                poses.put(entity, pose);
            }
            pose.capture();
        }
    }

    private static final class Pose {
        private final GeoBone[] bones;
        private final float[] transforms;

        Pose(Collection<GeoBone> active) {
            bones = active.toArray(GeoBone[]::new);
            transforms = new float[bones.length * 9];
        }

        boolean matches(Collection<GeoBone> active) {
            // Resource reload replaces the baked bones.
            return active.size() == bones.length && bones.length > 0 && active.iterator().next() == bones[0];
        }

        void capture() {
            int i = 0;
            for (GeoBone b : bones) {
                transforms[i++] = b.getRotX();
                transforms[i++] = b.getRotY();
                transforms[i++] = b.getRotZ();
                transforms[i++] = b.getPosX();
                transforms[i++] = b.getPosY();
                transforms[i++] = b.getPosZ();
                transforms[i++] = b.getScaleX();
                transforms[i++] = b.getScaleY();
                transforms[i++] = b.getScaleZ();
            }
        }

        void restore() {
            int i = 0;
            for (GeoBone b : bones) {
                b.updateRotation(transforms[i], transforms[i + 1], transforms[i + 2]);
                b.updatePosition(transforms[i + 3], transforms[i + 4], transforms[i + 5]);
                b.updateScale(transforms[i + 6], transforms[i + 7], transforms[i + 8]);
                b.resetStateChanges();
                i += 9;
            }
        }
    }


    @Override
    public ResourceLocation getModelResource(T animatable) {
        return ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "geo/entity/level2_staff_boss.geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(T animatable) {
        return ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "textures/entity/level2_staff_boss.png");
    }

    @Override
    public ResourceLocation getAnimationResource(T animatable) {
        return ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "animations/entity/level2_staff_boss.animation.json");
    }
}

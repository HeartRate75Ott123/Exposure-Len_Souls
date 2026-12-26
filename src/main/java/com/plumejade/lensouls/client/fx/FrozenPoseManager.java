package com.plumejade.lensouls.client.fx;

import com.plumejade.lensouls.boss.StunPauseHelper;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * Unified client-side frozen pose and animation clock locker for stun and time-freeze.
 */
@OnlyIn(Dist.CLIENT)
public final class FrozenPoseManager {

    private static final double TELEPORT_RELEASE_SQR = 9.0;
    private static final long PRUNE_INTERVAL_NANOS = 2_000_000_000L;

    private static final class FrozenPose {
        double x, y, z;
        float yRot, xRot;
        float yBodyRot, yHeadRot;
        float attackAnim, partialTick;
        int tickCount;
        int swingTime;
        boolean swinging;
        boolean hasGeckoTick;
        double geckoTick;
        boolean hasGeckoAnimTime;
        double geckoAnimTime;
    }

    private static final Int2ObjectOpenHashMap<FrozenPose> POSES = new Int2ObjectOpenHashMap<>();
    private static final IntOpenHashSet JUST_UNFROZE = new IntOpenHashSet();
    private record Resume(int tick, float partial) {}
    private static final java.util.WeakHashMap<Entity, Resume> RESUMING = new java.util.WeakHashMap<>();
    private static long lastPruneNanos;

    private FrozenPoseManager() {
    }

    public static boolean shouldFreeze(Entity entity) {
        if (entity == null || entity instanceof Player || entity.isRemoved()) return false;
        if (entity instanceof LivingEntity living && living.isDeadOrDying()) return false;
        return StunPauseHelper.isStunPaused(entity);
    }

    public static boolean syncAndEnforce(Entity entity, float partialTick) {
        if (entity == null) return false;
        maybePruneStale();
        int id = entity.getId();
        if (!shouldFreeze(entity)) {
            FrozenPose removed = POSES.remove(id);
            if (removed != null && entity.tickCount == removed.tickCount && !entity.isRemoved()
                    && !(entity instanceof LivingEntity living && living.isDeadOrDying())) {
                RESUMING.put(entity, new Resume(removed.tickCount, removed.partialTick));
            }
            if (removed != null && (removed.hasGeckoTick || removed.hasGeckoAnimTime)) {
                JUST_UNFROZE.add(id);
            }
            return false;
        }

        JUST_UNFROZE.remove(id);
        FrozenPose pose = POSES.get(id);
        if (pose == null) {
            RESUMING.remove(entity);
            pose = capture(entity, partialTick);
            POSES.put(id, pose);
        } else {
            double dx = entity.getX() - pose.x;
            double dy = entity.getY() - pose.y;
            double dz = entity.getZ() - pose.z;
            if (dx * dx + dy * dy + dz * dz > TELEPORT_RELEASE_SQR) {
                pose.x = entity.getX();
                pose.y = entity.getY();
                pose.z = entity.getZ();
            }
        }

        apply(entity, pose);
        return true;
    }

    // Only the current renderer may override direct timer reads (Lionfish, Ignis, etc.).
    private static final ThreadLocal<Float> RENDER_TIME = new ThreadLocal<>();

    public static Float renderTime() {
        return RENDER_TIME.get();
    }

    public static void setRenderTime(Float time) {
        if (time == null) RENDER_TIME.remove();
        else RENDER_TIME.set(time);
    }

    // A release packet can arrive between ticks. Never rewind the held keyframe.
    public static float renderPartial(Entity entity, float live) {
        FrozenPose pose = POSES.get(entity.getId());
        if (pose != null) return pose.partialTick;
        if (!RESUMING.isEmpty()) {
            Resume r = RESUMING.get(entity);
            if (r != null) {
                if (entity.tickCount == r.tick && live <= r.partial) return r.partial;
                RESUMING.remove(entity);
            }
        }
        return live;
    }

    public static boolean isResuming(Entity entity) {
        return !RESUMING.isEmpty() && RESUMING.containsKey(entity);
    }

    public static boolean isFrozen(Entity entity) {
        if (entity == null) return false;
        return POSES.containsKey(entity.getId()) && shouldFreeze(entity);
    }

    public static Vec3 getFrozenPosition(Entity entity) {
        if (entity == null) return null;
        FrozenPose pose = POSES.get(entity.getId());
        if (pose == null) return null;
        return new Vec3(pose.x, pose.y, pose.z);
    }

    public static double getOrCaptureGeckoTick(Entity entity, double currentTick) {
        int id = entity.getId();
        FrozenPose pose = POSES.get(id);
        if (pose == null) {
            pose = capture(entity, 0.0F);
            POSES.put(id, pose);
        }
        if (!pose.hasGeckoTick) {
            pose.geckoTick = currentTick;
            pose.hasGeckoTick = true;
        }
        return pose.geckoTick;
    }

    public static double getOrCaptureGeckoAnimTime(Entity entity, double currentAnimTime) {
        int id = entity.getId();
        FrozenPose pose = POSES.get(id);
        if (pose == null) {
            pose = capture(entity, 0.0F);
            POSES.put(id, pose);
        }
        if (!pose.hasGeckoAnimTime) {
            pose.geckoAnimTime = currentAnimTime;
            pose.hasGeckoAnimTime = true;
        }
        return pose.geckoAnimTime;
    }

    public static boolean consumeJustUnfroze(int entityId) {
        return JUST_UNFROZE.remove(entityId);
    }

    public static void release(int entityId) {
        FrozenPose removed = POSES.remove(entityId);
        if (removed != null && (removed.hasGeckoTick || removed.hasGeckoAnimTime)) {
            JUST_UNFROZE.add(entityId);
        }
    }

    public static void clear() {
        POSES.clear();
        RESUMING.clear();
        JUST_UNFROZE.clear();
        lastPruneNanos = 0L;
    }

    private static void maybePruneStale() {
        if (POSES.size() <= 32 && JUST_UNFROZE.size() <= 32) return;
        long now = System.nanoTime();
        if (now - lastPruneNanos < PRUNE_INTERVAL_NANOS) return;
        lastPruneNanos = now;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            clear();
            return;
        }
        POSES.keySet().removeIf((int id) -> {
            Entity e = level.getEntity(id);
            return e == null || e.isRemoved() || !shouldFreeze(e);
        });
        JUST_UNFROZE.removeIf((int id) -> level.getEntity(id) == null);
    }

    private static FrozenPose capture(Entity entity, float pt) {
        FrozenPose p = new FrozenPose();
        float clampedPt = Mth.clamp(pt, 0.0F, 1.0F);
        p.partialTick = clampedPt;
        boolean farJump = entity.distanceToSqr(entity.xOld, entity.yOld, entity.zOld) > TELEPORT_RELEASE_SQR;
        if (farJump || clampedPt <= 1.0E-4F) {
            p.x = entity.getX();
            p.y = entity.getY();
            p.z = entity.getZ();
            p.yRot = entity.getYRot();
            p.xRot = entity.getXRot();
        } else {
            p.x = Mth.lerp(clampedPt, entity.xOld, entity.getX());
            p.y = Mth.lerp(clampedPt, entity.yOld, entity.getY());
            p.z = Mth.lerp(clampedPt, entity.zOld, entity.getZ());
            p.yRot = Mth.rotLerp(clampedPt, entity.yRotO, entity.getYRot());
            p.xRot = Mth.lerp(clampedPt, entity.xRotO, entity.getXRot());
        }
        p.tickCount = entity.tickCount;
        if (entity instanceof LivingEntity living) {
            if (clampedPt <= 1.0E-4F) {
                p.yBodyRot = living.yBodyRot;
                p.yHeadRot = living.yHeadRot;
                p.attackAnim = living.attackAnim;
            } else {
                p.yBodyRot = Mth.rotLerp(clampedPt, living.yBodyRotO, living.yBodyRot);
                p.yHeadRot = Mth.rotLerp(clampedPt, living.yHeadRotO, living.yHeadRot);
                p.attackAnim = Mth.lerp(clampedPt, living.oAttackAnim, living.attackAnim);
            }
            p.swingTime = living.swingTime;
            p.swinging = living.swinging;
        }
        return p;
    }

    private static void apply(Entity entity, FrozenPose p) {
        entity.setPosRaw(p.x, p.y, p.z);
        entity.xo = p.x;
        entity.yo = p.y;
        entity.zo = p.z;
        entity.xOld = p.x;
        entity.yOld = p.y;
        entity.zOld = p.z;

        entity.setYRot(p.yRot);
        entity.yRotO = p.yRot;
        entity.setXRot(p.xRot);
        entity.xRotO = p.xRot;
        entity.tickCount = p.tickCount;

        if (entity instanceof LivingEntity living) {
            living.yBodyRot = p.yBodyRot;
            living.yBodyRotO = p.yBodyRot;
            living.yHeadRot = p.yHeadRot;
            living.yHeadRotO = p.yHeadRot;
            living.attackAnim = p.attackAnim;
            living.oAttackAnim = p.attackAnim;
            living.swingTime = p.swingTime;
            living.swinging = p.swinging;
            living.hurtTime = 0;
        }
    }
}
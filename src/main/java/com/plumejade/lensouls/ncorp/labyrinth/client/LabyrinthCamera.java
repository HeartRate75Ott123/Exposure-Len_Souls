package com.plumejade.lensouls.ncorp.labyrinth.client;

import com.plumejade.lensouls.jicanggui.client.arena.ArenaActorStencilFade;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import javax.annotation.Nullable;

import static com.plumejade.lensouls.ncorp.labyrinth.Labyrinth.*;

/**
 * 镜像迷宫入维高空俯冲镜头 + 对话/抽搐电影构图机位 + 硬件模板点阵玩家模型淡出（与季沧癸 / 文镜同款）。
 */
@OnlyIn(Dist.CLIENT)
public final class LabyrinthCamera {
    public record Frame(Vec3 pos, float yaw, float pitch) {}

    private static final double STENCIL_FAR = 4.2D;
    private static final double STENCIL_NEAR = 0.85D;
    private static final double FALLBACK_HIDE_DIST = 1.35D;
    private static final double TALK_EASE_SECONDS = 0.42D;

    private static double lastDistToEye = 99.0D;
    @Nullable
    private static Vec3 talkStartPos;
    private static float talkStartYaw;
    private static float talkStartPitch;
    private static float returnYawDelta = Float.NaN;
    @Nullable
    private static Vec3 lockedTalkDir;

    private LabyrinthCamera() {}

    static void onStageChange(int from, int to) {
        returnYawDelta = Float.NaN;
        if (to == TALK) {
            var mc = LabyrinthClient.mc();
            Camera cam = mc.gameRenderer.getMainCamera();
            talkStartPos = cam != null ? cam.getPosition() : null;
            talkStartYaw = cam != null ? cam.getYRot() : (mc.player != null ? mc.player.getYRot() : 0.0F);
            talkStartPitch = cam != null ? cam.getXRot() : (mc.player != null ? mc.player.getXRot() : 0.0F);
            lockedTalkDir = null;
        }
        if (to != ARRIVE && to != TALK && to != TWITCH) {
            lastDistToEye = 99.0D;
            talkStartPos = null;
            lockedTalkDir = null;
            ArenaActorStencilFade.reset();
        }
    }

    static void clear() {
        returnYawDelta = Float.NaN;
        lastDistToEye = 99.0D;
        talkStartPos = null;
        lockedTalkDir = null;
        ArenaActorStencilFade.reset();
    }

    public static boolean isStencilFadeActive() {
        if (LabyrinthClient.state == null) return false;
        int st = LabyrinthClient.stage();
        return st == ARRIVE || st == TALK || st == TWITCH;
    }

    public static boolean isCutsceneActor(@Nullable Entity entity) {
        return isStencilFadeActive() && entity != null && entity == LabyrinthClient.mc().player;
    }

    /** 相机距玩家眼位过近时彻底隐藏玩家模型，防止 opacity 归零后模板关闭导致模型突然回弹穿模。 */
    public static boolean shouldHidePlayer() {
        if (!isStencilFadeActive()) return false;
        if (!ArenaActorStencilFade.isVisible()) return true;
        return !ArenaActorStencilFade.isStencilSupported() && lastDistToEye < FALLBACK_HIDE_DIST;
    }

    /** 仿照季沧癸演出：淡出至不可见时将 Camera.detached 切回 false，与 RenderPlayerEvent 双重防穿模。 */
    public static boolean shouldDetachCamera() {
        return !shouldHidePlayer();
    }

    @Nullable
    public static Frame frame(Camera camera, float partialTick) {
        var mc = LabyrinthClient.mc();
        if (mc.player == null || !in(mc.level) || LabyrinthClient.state == null) {
            lastDistToEye = 99.0D;
            return null;
        }
        int st = LabyrinthClient.stage();
        if (st == ARRIVE) {
            return arriveFrame(mc);
        }
        if (st == TALK || st == TWITCH) {
            return dialogueFrame(mc, camera, partialTick, st == TWITCH);
        }
        return null;
    }

    private static Frame arriveFrame(net.minecraft.client.Minecraft mc) {
        double u = Mth.clamp(LabyrinthClient.stageElapsed() / ARRIVE_SECONDS, 0.0D, 1.0D);
        double ease = 1.0D - Math.pow(1.0D - u, 3.0D);

        Vec3 eye = new Vec3(mc.player.getX(), mc.player.getEyeY(), mc.player.getZ());
        CameraType camType = mc.options.getCameraType();
        Vec3 targetPos = switch (camType) {
            case FIRST_PERSON -> eye;
            case THIRD_PERSON_BACK -> eye.add(0.0D, 0.0D, -4.0D);
            case THIRD_PERSON_FRONT -> eye.add(0.0D, 0.0D, 4.0D);
        };
        Vec3 high = new Vec3(LabyrinthClient.originX(), FLOOR + 5.8D, SPAWN_Z - 5.2D);
        Vec3 pos = high.lerp(targetPos, ease);

        // 镜头距玩家头骨越来越近时，用 8x8 Bayer 模板点阵丝滑溶解玩家模型（连同盔甲饰品）
        double dist = pos.distanceTo(eye);
        lastDistToEye = dist;
        if (camType.isFirstPerson()) {
            float opacity = ArenaActorStencilFade.distanceRamp(dist, STENCIL_NEAR, STENCIL_FAR);
            ArenaActorStencilFade.setOpacity(opacity);
        } else {
            float opacity = ArenaActorStencilFade.distanceRamp(dist, STENCIL_NEAR, 2.2D);
            ArenaActorStencilFade.setOpacity(opacity);
        }

        float pitch = (float) Mth.lerp(ease, 36.0D, 0.0D);
        float yaw = (float) Mth.lerp(ease, Math.sin(u * Math.PI) * 5.0D, 0.0D);
        return new Frame(pos, yaw, pitch);
    }

    /**
     * 对话 / 抽搐过场电影构图机位（对齐 1.2x 引导体胸肩与头部黄金比例，底部对话框完全不遮挡人物主体）。
     */
    private static Frame dialogueFrame(net.minecraft.client.Minecraft mc, Camera camera, float partialTick, boolean twitching) {
        Vec3 actorPos = new Vec3(LabyrinthClient.originX(), FLOOR, CENTRE_Z);
        if (mc.level != null && LabyrinthClient.state != null && LabyrinthClient.state.actorId() >= 0) {
            Entity actor = mc.level.getEntity(LabyrinthClient.state.actorId());
            if (actor != null && actor.isAlive()) {
                actorPos = actor.position();
            }
        }
        Vec3 playerEye = mc.player.getEyePosition(partialTick);
        if (lockedTalkDir == null) {
            Vec3 d = new Vec3(mc.player.getX() - actorPos.x, 0.0D, mc.player.getZ() - actorPos.z);
            lockedTalkDir = d.lengthSqr() < 1.0E-4D ? new Vec3(0.0D, 0.0D, -1.0D) : d.normalize();
        }
        Vec3 fwd = lockedTalkDir;
        Vec3 right = new Vec3(-fwd.z, 0.0D, fwd.x);

        // 1.2x 员工头顶约在 +2.35 格、视线在 +2.02 格；镜头定于身前 3.35 格、微偏右 0.72 格、高 1.72 格
        double t = twitching ? LabyrinthClient.stageElapsed() : 0.0D;
        double pushIn = 0.42D * ease((t - 0.30D) / 0.35D);
        double shake = ease(t / 0.12D) * (1.0D - ease((t - 0.60D) / 0.46D));
        double jitterX = Math.sin(t * 58.0D) * 0.032D * shake;
        double jitterY = Math.cos(t * 71.0D) * 0.024D * shake;
        Vec3 goalPos = actorPos
                .add(fwd.scale(3.35D - pushIn))
                .add(right.scale(0.72D + jitterX))
                .add(0.0D, 1.72D + jitterY, 0.0D);
        // 视点略微抬至胸肩与下颌之间（+1.58），让人物头部与帽檐稳居画面中上部，避开底部对话框
        Vec3 lookTarget = actorPos.add(0.0D, 1.58D, 0.0D);
        Vec3 lookVec = lookTarget.subtract(goalPos);
        double horiz = Math.hypot(lookVec.x, lookVec.z);
        float goalYaw = (float) (Mth.atan2(lookVec.z, lookVec.x) * (180.0D / Math.PI)) - 90.0F;
        float goalPitch = (float) (-Math.toDegrees(Math.atan2(lookVec.y, Math.max(1.0E-4D, horiz))));

        Vec3 pos = goalPos;
        float yaw = goalYaw;
        float pitch = goalPitch;
        if (!twitching && talkStartPos != null) {
            double u = Mth.clamp(LabyrinthClient.stageElapsed() / TALK_EASE_SECONDS, 0.0D, 1.0D);
            double ease = 1.0D - Math.pow(1.0D - u, 3.0D);
            pos = talkStartPos.lerp(goalPos, ease);
            yaw = Mth.rotLerp((float) ease, talkStartYaw, goalYaw);
            pitch = Mth.lerp((float) ease, talkStartPitch, goalPitch);
        }

        // 若推镜途经或贴近玩家，采用同款 8x8 Bayer 模板点阵淡出，杜绝遮挡与穿模
        if (twitching && t > 0.65D) {
            // Camera.setup has already resolved vanilla view mode, eye smoothing and collisions.
            // Settle slightly early so the last server tick can release the camera without a cut.
            double blend = ease((t - 0.65D) / (TWITCH_SECONDS - 0.75D));
            Vec3 target = camera.getPosition();
            if (!mc.player.isSpectator()) {
                target = constrainCamera(target, playerEye, true);
            }
            pos = pos.lerp(target, blend);
            // Unwrap around the previous delta so jitter cannot flip a front-view turn at 180 degrees.
            float delta = camera.getYRot() - yaw;
            returnYawDelta = Float.isNaN(returnYawDelta) ? Mth.wrapDegrees(delta)
                    : returnYawDelta + Mth.wrapDegrees(delta - returnYawDelta);
            yaw += (float) blend * returnYawDelta;
            pitch = Mth.lerp((float) blend, pitch, camera.getXRot());
        }
        double dist = pos.distanceTo(playerEye);
        lastDistToEye = dist;
        float opacity = ArenaActorStencilFade.distanceRamp(dist, STENCIL_NEAR, 2.35D);
        ArenaActorStencilFade.setOpacity(opacity);

        return new Frame(pos, yaw, pitch);
    }

    /**
     * 第三人称（F5）及常规探索视角墙体防穿模钳制：
     * 因镜像迷宫墙体由着色器直接渲染、没有真实方块阻挡，原版镜头射线不会停在墙内；
     * 此处沿「玩家眼位 → 目标机位」做二分收缩，使镜头自然贴靠走廊/大厅内壁滑动，绝不穿出墙外。
     */
    @Nullable
    public static Vec3 clampInteriorCamera(Camera camera, Entity entity, float partialTick) {
        var mc = LabyrinthClient.mc();
        if (mc.player == null || entity != mc.player || !in(mc.level) || LabyrinthClient.state == null) {
            return null;
        }
        int st = LabyrinthClient.stage();
        if (st == ARRIVE || st == TALK || st == TWITCH || mc.player.isSpectator()) {
            return null;
        }
        Vec3 pos = camera.getPosition();
        Vec3 result = constrainCamera(pos, entity.getEyePosition(partialTick), st >= FIGHT);
        return result == pos ? null : result;
    }

    private static double ease(double x) {
        double u = Mth.clamp(x, 0.0D, 1.0D);
        return u * u * u * (10.0D + u * (6.0D * u - 15.0D));
    }

    private static Vec3 constrainCamera(Vec3 camPos, Vec3 eye, boolean hallOnly) {
        double ox = LabyrinthClient.originX();
        if (isInsideCameraEnvelope(camPos.x - ox, camPos.y - FLOOR, camPos.z, hallOnly)) {
            return camPos;
        }
        if (!isInsideCameraEnvelope(eye.x - ox, eye.y - FLOOR, eye.z, hallOnly)) {
            return clampPointToCameraEnvelope(eye, ox, hallOnly);
        }
        double lo = 0.0D;
        double hi = 1.0D;
        for (int i = 0; i < 10; i++) {
            double mid = (lo + hi) * 0.5D;
            Vec3 p = eye.lerp(camPos, mid);
            if (isInsideCameraEnvelope(p.x - ox, p.y - FLOOR, p.z, hallOnly)) {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        return eye.lerp(camPos, lo);
    }

    private static boolean isInsideCameraEnvelope(double lx, double ly, double lz, boolean hallOnly) {
        if (ly < 0.22D) return false;
        double corCamHW = COR_SHELL_HW - 0.82D;
        double hallCamR = 29.00D;
        double dist = Math.hypot(lx, lz - CENTRE_Z);

        if (hallOnly) {
            return dist <= hallCamR && lz >= FIGHT_GATE_Z + 0.35D && ly <= HALL_SHELL_H - 0.55D;
        }
        boolean inHall = dist <= hallCamR && ly <= HALL_SHELL_H - 0.55D
                && (lz >= JOIN_Z + 0.30D || Math.abs(lx) <= corCamHW);
        boolean inCorridor = lz >= COR_SHELL_Z0 + 0.45D && lz <= CENTRE_Z
                && Math.abs(lx) <= corCamHW && ly <= COR_SHELL_H - 0.85D;
        return inHall || inCorridor;
    }

    private static Vec3 clampPointToCameraEnvelope(Vec3 p, double ox, boolean hallOnly) {
        double lx = p.x - ox;
        double ly = Mth.clamp(p.y - FLOOR, 0.25D, (p.z < JOIN_Z ? COR_SHELL_H - 0.85D : HALL_SHELL_H - 0.55D));
        double lz = p.z;
        double corCamHW = COR_SHELL_HW - 0.82D;
        double hallCamR = 29.00D;
        if (hallOnly || lz >= JOIN_Z + 0.30D) {
            double dz = lz - CENTRE_Z;
            double dist = Math.hypot(lx, dz);
            if (dist > hallCamR) {
                double k = hallCamR / dist;
                lx *= k;
                lz = CENTRE_Z + dz * k;
            }
            if (hallOnly && lz < FIGHT_GATE_Z + 0.35D) {
                lz = FIGHT_GATE_Z + 0.35D;
            }
        } else {
            lx = Mth.clamp(lx, -corCamHW, corCamHW);
            lz = Math.max(lz, COR_SHELL_Z0 + 0.45D);
        }
        return new Vec3(ox + lx, FLOOR + ly, lz);
    }
}

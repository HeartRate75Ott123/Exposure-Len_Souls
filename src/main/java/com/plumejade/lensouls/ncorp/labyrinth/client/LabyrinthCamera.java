package com.plumejade.lensouls.ncorp.labyrinth.client;

import com.plumejade.lensouls.jicanggui.client.arena.ArenaActorStencilFade;
import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import javax.annotation.Nullable;

import static com.plumejade.lensouls.ncorp.labyrinth.Labyrinth.*;

/**
 * 镜像迷宫入维高空俯冲镜头 + 硬件模板点阵玩家模型淡出。
 */
@OnlyIn(Dist.CLIENT)
public final class LabyrinthCamera {
    public record Frame(Vec3 pos, float yaw, float pitch) {}

    private static final double STENCIL_FAR = 4.6D;
    private static final double STENCIL_NEAR = 0.9D;

    private LabyrinthCamera() {}

    static void onStageChange(int from, int to) {
        if (to != ARRIVE) {
            ArenaActorStencilFade.reset();
        }
    }

    static void clear() {
        ArenaActorStencilFade.reset();
    }

    public static boolean isStencilFadeActive() {
        return LabyrinthClient.state != null && LabyrinthClient.stage() == ARRIVE;
    }

    public static boolean isCutsceneActor(@Nullable Entity entity) {
        return isStencilFadeActive() && entity != null && entity == LabyrinthClient.mc().player;
    }

    @Nullable
    public static Frame frame(Camera camera) {
        var mc = LabyrinthClient.mc();
        if (mc.player == null || !in(mc.level) || LabyrinthClient.state == null) return null;
        if (LabyrinthClient.stage() != ARRIVE) return null;

        double u = Mth.clamp(LabyrinthClient.stageElapsed() / ARRIVE_SECONDS, 0.0D, 1.0D);
        // 三次平滑缓出：高空缓慢加速下落，临近眼位柔和刹停
        double ease = 1.0D - Math.pow(1.0D - u, 3.0D);

        Vec3 eye = new Vec3(mc.player.getX(), mc.player.getEyeY(), mc.player.getZ());
        Vec3 high = new Vec3(LabyrinthClient.originX(), FLOOR + 7.2D, SPAWN_Z - 6.8D);
        Vec3 pos = high.lerp(eye, ease);

        // 镜头距玩家头骨越来越近时，用 8x8 Bayer 模板点阵丝滑溶解玩家模型（连同盔甲饰品）
        double dist = pos.distanceTo(eye);
        float opacity = ArenaActorStencilFade.distanceRamp(dist, STENCIL_NEAR, STENCIL_FAR);
        ArenaActorStencilFade.setOpacity(opacity);

        // 视角从微俯视平滑抬升到水平直视走廊深处（yaw = 0 facing +Z）
        float pitch = (float) Mth.lerp(ease, 36.0D, 0.0D);
        float yaw = (float) Mth.lerp(ease, Math.sin(u * Math.PI) * 5.0D, 0.0D);
        return new Frame(pos, yaw, pitch);
    }
}

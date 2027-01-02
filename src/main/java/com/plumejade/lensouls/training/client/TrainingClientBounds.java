package com.plumejade.lensouls.training.client;

import com.plumejade.lensouls.training.TrainingBounds;
import com.plumejade.lensouls.training.TrainingDimension;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 教学场客户端移动预测边界，与 N 公司场地边缘同款平滑贴边滑动体验。
 */
@OnlyIn(Dist.CLIENT)
public final class TrainingClientBounds {

    private TrainingClientBounds() {}

    private static boolean active(LocalPlayer player) {
        Minecraft mc = Minecraft.getInstance();
        return mc != null && player == mc.player && player.level() != null
                && TrainingDimension.in(player.level())
                && player.isAlive() && !player.isSpectator();
    }

    public static Vec3 clipMove(LocalPlayer player, Vec3 movement) {
        if (!active(player)) return movement;
        return TrainingBounds.clipMove(player.position(), movement, TrainingDimension.laneCenterX(player.getUUID()));
    }

    public static void applyBounds(LocalPlayer player) {
        if (!active(player)) return;
        double cx = TrainingDimension.laneCenterX(player.getUUID());
        Vec3 pos = player.position();
        Vec3 target = TrainingBounds.limit(pos, cx);
        if (target.distanceToSqr(pos) > 1.0E-12D) player.setPos(target);
        Vec3 velocity = player.getDeltaMovement();
        Vec3 slide = TrainingBounds.slide(target, velocity, cx);
        if (pos.y < TrainingBounds.FLOOR_Y && slide.y < 0.0D) {
            slide = new Vec3(slide.x, 0.0D, slide.z);
        }
        if (slide != velocity) player.setDeltaMovement(slide);
    }
}

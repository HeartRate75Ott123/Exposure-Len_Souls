package com.plumejade.lensouls.handler;

import com.plumejade.lensouls.network.FilterAppliedFxPacket;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 药水玻璃板滤镜（光学玻璃螺旋）与元素抑制（玄银光圈掐灭褪色）广播出口。
 */
public final class FilterAppliedFx {

    private FilterAppliedFx() {
    }

    public static void broadcast(LivingEntity target, int rgb) {
        send(target, rgb, false);
    }

    public static void broadcastSuppress(LivingEntity target, int rgb) {
        send(target, rgb, true);
    }

    private static void send(LivingEntity target, int rgb, boolean suppress) {
        if (target == null || target.level().isClientSide()) return;
        int packed = (rgb == 0 || rgb == -1) ? 0xCFE4FF : rgb;
        float r = ((packed >> 16) & 0xFF) / 255.0F;
        float g = ((packed >> 8) & 0xFF) / 255.0F;
        float b = (packed & 0xFF) / 255.0F;
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(target,
                new FilterAppliedFxPacket(target.getId(), r, g, b, suppress));
    }
}

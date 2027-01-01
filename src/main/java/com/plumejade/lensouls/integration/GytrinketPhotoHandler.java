package com.plumejade.lensouls.integration;

import com.plumejade.lensouls.attribute.ModAttributes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import javax.annotation.Nullable;
import java.lang.reflect.Method;

/**
 * {@code gytrinket} 构造体（无人机 / 蜂群 / 僚机）照片伤害乘区处理器（零 Mixin）。
 * <p>
 * 仅识别来源链中实际属于 {@code com.gytrinket.gytrinket.core.entity.construct.} 的构造体，
 * 不把玩家自身的 {@code execute_damage} 混算进来。
 */
public final class GytrinketPhotoHandler {

    private static final String CONSTRUCT_PKG = "com.gytrinket.gytrinket.core.entity.construct.";

    private GytrinketPhotoHandler() {}

    @SubscribeEvent
    public static void onLivingIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        float dmg = event.getAmount();
        if (dmg <= 0f) return;

        Entity construct = resolveConstruct(event.getSource());
        if (construct == null) return;

        ServerPlayer owner = resolveOwnerPlayer(construct);
        if (owner == null) return;

        double mult = owner.getAttributeValue(ModAttributes.GY_CONSTRUCT_DAMAGE);
        if (Math.abs(mult - 1.0) > 1e-4) {
            event.setAmount((float) Math.max(0.0, dmg * mult));
        }
    }

    @Nullable
    private static Entity resolveConstruct(DamageSource source) {
        if (source == null) return null;
        Entity direct = source.getDirectEntity();
        if (isConstruct(direct)) return direct;
        Entity causing = source.getEntity();
        if (isConstruct(causing)) return causing;
        if (direct instanceof Projectile proj) {
            Entity projOwner = proj.getOwner();
            if (isConstruct(projOwner)) return projOwner;
        }
        return null;
    }

    private static boolean isConstruct(@Nullable Entity e) {
        return e != null && e.getClass().getName().startsWith(CONSTRUCT_PKG);
    }

    @Nullable
    private static ServerPlayer resolveOwnerPlayer(Entity construct) {
        try {
            Method m = construct.getClass().getMethod("getOwner");
            Object res = m.invoke(construct);
            if (res instanceof ServerPlayer sp) return sp;
        } catch (Throwable ignored) {
        }
        return null;
    }
}

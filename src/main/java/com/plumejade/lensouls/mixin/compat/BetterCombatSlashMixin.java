package com.plumejade.lensouls.mixin.compat;

import com.plumejade.lensouls.client.fx.SoulBladeTrailRenderer;
import net.bettercombat.api.fx.ParticlePlacement;
import net.bettercombat.api.fx.TrailAppearance;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * 更好战斗（Better Combat 2.3.2）刀光精准适配与替换 Mixin。
 * <p>
 * 挂载在 {@code SlashParticleUtil.spawnParticles} 入口（前摇结束、实际挥出那一帧触发，
 * 同时覆盖本地玩家与联机其他玩家；挖掘、切物品、右键交互绝不会进入此路径）：
 * 当玩家带有镜魂 DoT 增益时，按每招真实招式配置（slash90/180/360/stab、滚转角、武器射程、副手镜像）
 * 播放 3A 元素刀光，并取消 Better Combat 原版素白刀光以保持画面纯净。
 */
@Mixin(targets = "net.bettercombat.client.particle.SlashParticleUtil", remap = false)
public abstract class BetterCombatSlashMixin {

    @Inject(method = "spawnParticles(Lnet/minecraft/client/player/AbstractClientPlayer;ZFLjava/util/List;Lnet/bettercombat/api/fx/TrailAppearance;)V",
            at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void lensouls$replaceBetterCombatSlash(
            AbstractClientPlayer player,
            boolean isOffhand,
            float weaponRange,
            List<ParticlePlacement> settingsList,
            TrailAppearance appearance,
            CallbackInfo ci) {
        if (player == null || settingsList == null || settingsList.isEmpty()) return;
        if (!SoulBladeTrailRenderer.hasActiveSoulDot(player)) return;

        boolean isLeftMain = player.getMainArm() == HumanoidArm.LEFT;
        boolean mirror = isOffhand ^ isLeftMain;
        int baseParity = SoulBladeTrailRenderer.nextSwingParity(player.getId());
        boolean spawnedAny = false;
        int idx = 0;

        for (ParticlePlacement placement : settingsList) {
            if (placement == null) continue;
            String type = placement.particle_type();
            if (type == null || type.isEmpty()) continue;
            spawnedAny |= SoulBladeTrailRenderer.spawnBetterCombatPlacement(
                    player,
                    mirror,
                    weaponRange,
                    type,
                    placement.x_addition(),
                    placement.y_addition(),
                    placement.z_addition(),
                    placement.local_yaw(),
                    placement.pitch_addition(),
                    placement.roll_set(),
                    baseParity + idx);
            idx++;
        }

        if (spawnedAny) {
            ci.cancel();
        }
    }
}

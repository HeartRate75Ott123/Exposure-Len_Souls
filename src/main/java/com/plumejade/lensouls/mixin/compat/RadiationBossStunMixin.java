package com.plumejade.lensouls.mixin.compat;

import com.plumejade.lensouls.boss.StunPauseHelper;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 辐射荒原（radiation_zone_reborn）三主线 Boss 定身兼容：
 * <ul>
 *   <li>拦截重写 {@code tick()}，在定身期间冻结移动/AI/状态推进并同步插值基准；</li>
 *   <li>破刹期间短路 {@code DecayedTotemEntity#hurt} 的攻击 2 免伤窗判定。</li>
 * </ul>
 */
@Mixin(targets = {
        "net.mayoi.radiationzonereborn.entity.DecayedTotemEntity",
        "net.mayoi.radiationzonereborn.entity.SandstoneWitherEntity",
        "net.mayoi.radiationzonereborn.entity.WastelandsTyrantEntity"
}, remap = false)
public abstract class RadiationBossStunMixin {

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void lensouls$pauseRadiationTick(CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.isDeadOrDying()) return;
        if (StunPauseHelper.isStunPaused(self)) {
            self.yRotO = self.getYRot();
            self.xRotO = self.getXRot();
            self.xOld = self.getX();
            self.yOld = self.getY();
            self.zOld = self.getZ();
            self.yBodyRotO = self.yBodyRot;
            self.yHeadRotO = self.yHeadRot;
            ci.cancel();
        }
    }

    @Redirect(
            method = "hurt",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/network/syncher/SynchedEntityData;get(Lnet/minecraft/network/syncher/EntityDataAccessor;)Ljava/lang/Object;"),
            remap = false,
            require = 0
    )
    private Object lensouls$bypassTotemAttack2Invuln(SynchedEntityData data, EntityDataAccessor<?> accessor) {
        Object val = data.get(accessor);
        LivingEntity self = (LivingEntity) (Object) this;
        if (val instanceof Boolean b && b
                && self.getClass().getName().endsWith("DecayedTotemEntity")
                && StunPauseHelper.isToughnessBroken(self)) {
            return Boolean.FALSE;
        }
        return val;
    }
}

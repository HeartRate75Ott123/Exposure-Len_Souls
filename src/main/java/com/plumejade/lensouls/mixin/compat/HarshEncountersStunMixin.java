package com.plumejade.lensouls.mixin.compat;

import com.plumejade.lensouls.boss.StunPauseHelper;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * HarshEncounters（雷霆之塔双 Boss）定身兼容：
 * <ul>
 *   <li>冻结 {@code VoltaicStormElementalEntity} 与 {@code DeviserEntity} 自定义 {@code tick()}；</li>
 *   <li>破刹期间短路 {@code DeviserEntity#hurt} 的格挡反击状态（102）与雷击回血，保留转阶段/死亡无敌（200/201/999）。</li>
 * </ul>
 */
@Mixin(targets = {
        "net.mcreator.harshencounters.entity.VoltaicStormElementalEntity",
        "net.mcreator.harshencounters.entity.DeviserEntity"
}, remap = false)
public abstract class HarshEncountersStunMixin {

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void lensouls$pauseHarshTick(CallbackInfo ci) {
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
                    target = "Lnet/mcreator/harshencounters/entity/DeviserEntity;getActionState()I"),
            remap = false,
            require = 0
    )
    private static int lensouls$bypassDeviserParry(@Coerce Object deviserObj) {
        LivingEntity self = (LivingEntity) deviserObj;
        int state = invokeGetActionState(deviserObj);
        if (state == 102 && StunPauseHelper.isToughnessBroken(self)) {
            return 0;
        }
        return state;
    }

    @Redirect(
            method = "hurt",
            at = @At(value = "INVOKE",
                    target = "Lnet/mcreator/harshencounters/entity/DeviserEntity;heal(F)V"),
            remap = false,
            require = 0
    )
    private static void lensouls$blockDeviserHealOnStun(@Coerce Object deviserObj, float amount) {
        LivingEntity self = (LivingEntity) deviserObj;
        if (StunPauseHelper.isToughnessBroken(self)) {
            return;
        }
        self.heal(amount);
    }

    private static int invokeGetActionState(Object obj) {
        try {
            var m = obj.getClass().getMethod("getActionState");
            return (Integer) m.invoke(obj);
        } catch (Throwable ignored) {
            return 0;
        }
    }
}

package com.plumejade.lensouls.mixin;

import com.plumejade.lensouls.jicanggui.entity.JicangguiEntity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 季沧癸二阶段投技《极冰锁喉·熔刃贯穿》极寒冻结穿透：
 * 当目标带有 {@link JicangguiEntity#FORCE_FREEZE_UNTIL_TAG} 时限标记时，
 * 穿透原版皮革装备（{@code #minecraft:freeze_immune_wearables}）与常规防冻免疫，
 * 确保玩家稳定进入原版冰冻状态并触发原版冻伤减速/冻伤伤害与冻伤覆盖层。
 */
@Mixin(LivingEntity.class)
public class ForcedFreezePenetrationMixin {

    @Inject(method = "canFreeze", at = @At("HEAD"), cancellable = true)
    private void lensouls$bypassFreezeImmunityOnJcgGrab(CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.isSpectator()) return;
        var pd = com.plumejade.lensouls.util.EntityPersistentDataHelper.raw(self);
        if (pd == null || pd.isEmpty()) return;
        long until = pd.getLong(JicangguiEntity.FORCE_FREEZE_UNTIL_TAG);
        if (until > self.level().getGameTime()) {
            cir.setReturnValue(true);
        }
    }
}

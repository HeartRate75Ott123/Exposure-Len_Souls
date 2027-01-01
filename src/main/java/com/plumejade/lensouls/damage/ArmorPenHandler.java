package com.plumejade.lensouls.damage;

import com.plumejade.lensouls.entity.GunBulletEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

/**
 * 次元枪穿甲兼容入口。
 * <p>
 * 当 {@link com.plumejade.lensouls.Config#DUAL_DEFENSE_ENABLED} 开启时，
 * {@link GunBulletEntity#getArmorPen()} 已由 {@link DualDefenseHandler} 直接计入有效护甲穿透，
 * 此处跳过以避免重复加回；仅在关闭新双抗公式时保留旧版补偿逻辑。
 */
public class ArmorPenHandler {

    @SubscribeEvent
    public static void onLivingDamagePre(LivingDamageEvent.Pre event) {
        if (event.getEntity().level().isClientSide) return;
        if (com.plumejade.lensouls.Config.DUAL_DEFENSE_ENABLED.get()) return;
        if (!(event.getSource().getDirectEntity() instanceof GunBulletEntity bullet)) return;

        double pen = bullet.getArmorPen() / 100.0;
        if (pen <= 0) return;

        float armorReduction = event.getContainer().getReduction(DamageContainer.Reduction.ARMOR);
        if (armorReduction <= 0) return;

        event.setNewDamage(event.getNewDamage() + armorReduction * (float) pen);
    }
}

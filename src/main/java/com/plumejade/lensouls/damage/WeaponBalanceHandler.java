package com.plumejade.lensouls.damage;

import com.plumejade.lensouls.barrage.BarrageArchetypeExecutor;
import com.plumejade.lensouls.combat.CombatFormulasLoader;
import com.plumejade.lensouls.combat.CombatTierLoader;
import com.plumejade.lensouls.combat.ElementFusionHelper;
import com.plumejade.lensouls.config.ItemElementActivityLoader;
import com.plumejade.lensouls.entity.GunBulletEntity;
import com.plumejade.lensouls.entity.PhantomDamageHandler;
import com.plumejade.lensouls.handler.SoulDotHandler;
import com.plumejade.lensouls.reinforce.ReinforceHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

/**
 * 武器跨阶段/跨流派收敛处理器（必须在 {@link DualDefenseHandler} 之前注册）：
 * <ul>
 *   <li>TaCZ 子弹：按目标阶段施加 {@code stage_damage_mult}、按枪械 ID 施加离群修正、并接入次元锤强化乘法缩放；</li>
 *   <li>近战 / 弓箭 / Iron 火器：按已强化材料种类数施加强化里程碑倍率，缓解加法强化在 S4/S5 的天花板断层。</li>
 * </ul>
 */
public final class WeaponBalanceHandler {

    private WeaponBalanceHandler() {}

    public static boolean isTaczBullet(DamageSource source) {
        if (source == null) return false;
        var keyOpt = source.typeHolder().unwrapKey();
        return keyOpt.isPresent() && "tacz".equals(keyOpt.get().location().getNamespace());
    }

    public static ItemStack resolveHeldTaczGun(LivingEntity entity) {
        if (entity == null) return ItemStack.EMPTY;
        ItemStack main = entity.getMainHandItem();
        if (ItemElementActivityLoader.resolveGunId(main) != null) return main;
        ItemStack off = entity.getOffhandItem();
        if (ItemElementActivityLoader.resolveGunId(off) != null) return off;
        return ItemStack.EMPTY;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingDamagePre(LivingDamageEvent.Pre event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide()) return;
        float dmg = event.getNewDamage();
        if (dmg <= 0f) return;
        DamageSource source = event.getSource();
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        if (PhantomDamageHandler.resolvePhantomEntity(source) != null) return;
        if (!(source.getEntity() instanceof Player player)) return;

        // 分支 A：TaCZ 子弹（阶段系数 × 离群修正 × 强化乘法）
        if (isTaczBullet(source)) {
            ItemStack gunStack = resolveHeldTaczGun(player);
            ResourceLocation gunId = ItemElementActivityLoader.resolveGunId(gunStack);
            double stageMult = (target instanceof Player)
                    ? 1.0
                    : CombatFormulasLoader.taczStageDamageMult(CombatTierLoader.getStage(target));
            double gunMult = CombatFormulasLoader.taczGunOverride(gunId);
            double reinfPts = ReinforceHelper.totalReinforceAttackPoints(gunStack);
            double reinfMult = 1.0 + Math.min(
                    CombatFormulasLoader.taczReinforceCap(),
                    reinfPts * CombatFormulasLoader.taczReinforceDamagePerPoint());
            event.setNewDamage((float) (dmg * stageMult * gunMult * reinfMult));
            return;
        }

        // 分支 B：非 TaCZ 玩家武器攻击（跳过弹幕 / 镜魂 DoT / 次元枪子弹）
        if (BarrageArchetypeExecutor.isInBarrageDamage()) return;
        if (SoulDotHandler.getApplyingDotElement() != null) return;
        if (source.getDirectEntity() instanceof GunBulletEntity) return;

        ItemStack weapon = player.getMainHandItem();
        int usedCount = ReinforceHelper.usedCount(weapon);
        if (usedCount <= 0) return;

        double mult;
        if (ElementFusionHelper.isIronGun(weapon)) {
            mult = 1.0 + Math.min(
                    CombatFormulasLoader.ironMilestoneCap(),
                    usedCount * CombatFormulasLoader.ironMilestonePerCount());
        } else {
            mult = 1.0 + Math.min(
                    CombatFormulasLoader.meleeMilestoneCap(),
                    usedCount * CombatFormulasLoader.meleeMilestonePerCount());
        }
        event.setNewDamage((float) (dmg * mult));
    }
}

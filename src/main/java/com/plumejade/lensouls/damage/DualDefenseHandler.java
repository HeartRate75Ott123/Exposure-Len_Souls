package com.plumejade.lensouls.damage;

import com.plumejade.lensouls.Config;
import com.plumejade.lensouls.attribute.ModAttributes;
import com.plumejade.lensouls.entity.GunBulletEntity;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

/**
 * 双向双曲双抗公式处理器（敌我双向生效）。
 * <ul>
 *   <li><b>护甲（Armor）</b>专门减免<b>物理伤害</b>：{@code K_A / (effArmor + K_A)}</li>
 *   <li><b>韧性（Armor Toughness）</b>专门减免<b>非物理伤害</b>：{@code K_T / (effToughness + K_T)}</li>
 * </ul>
 * 本处理器必须在 {@link DamageHandler} 之前注册（同为 {@link EventPriority#HIGHEST}）：
 * 先撤销原版在 Pre 之前已结算的 {@code ARMOR} 减免，再套用本公式（含物理穿甲 / 次元枪穿甲 / 韧性穿甲）。
 */
public final class DualDefenseHandler {

    private static final ThreadLocal<Double> TEMP_EXTRA_PEN = ThreadLocal.withInitial(() -> 0.0);

    private DualDefenseHandler() {}

    /** 在临时额外穿甲/穿韧加成下执行伤害结算（如 counter_riposte 破招反击）。 */
    public static void withExtraPen(double extraPen, Runnable action) {
        double prev = TEMP_EXTRA_PEN.get();
        TEMP_EXTRA_PEN.set(prev + Math.max(0.0, extraPen));
        try {
            action.run();
        } finally {
            TEMP_EXTRA_PEN.set(prev);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingDamagePre(LivingDamageEvent.Pre event) {
        if (!Config.DUAL_DEFENSE_ENABLED.get()) return;
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide()) return;
        DamageSource source = event.getSource();
        if (isTrueDamageBypass(source)) return;
        float dmg = event.getNewDamage();
        if (dmg <= 0f) return;

        boolean nonPhys = isNonPhysical(source);
        // 仅跳过既非非物理、又标记 BYPASSES_ARMOR 的真伤（如跌落/饿死等）
        if (!nonPhys && source.is(DamageTypeTags.BYPASSES_ARMOR)) return;

        float vanillaArmorRed = event.getContainer().getReduction(DamageContainer.Reduction.ARMOR);
        float rawPreArmor = dmg + vanillaArmorRed;

        LivingEntity attacker = source.getEntity() instanceof LivingEntity le ? le : null;
        if (nonPhys) {
            float mult = nonPhysicalMultiplier(target, attacker, 0.0, source);
            event.setNewDamage(rawPreArmor * mult);
        } else {
            float mult = physicalMultiplier(target, attacker, 0.0, source);
            event.setNewDamage(rawPreArmor * mult);
        }
    }

    /** 供 {@link com.plumejade.lensouls.entity.PhantomDamageHandler} 等系统共用物理护甲减免。 */
    public static float physicalMultiplier(LivingEntity target, LivingEntity attacker, double extraArmorPen, DamageSource source) {
        double penCap = com.plumejade.lensouls.combat.CombatFormulasLoader.penetrationHardCap();
        double pen = Math.max(0.0, Math.min(penCap, getArmorPen(attacker, source) + Math.max(0.0, extraArmorPen)));
        double armor = Math.max(0.0, getAttrValue(target, Attributes.ARMOR));
        double effA = Math.max(0.0, armor * (1.0 - pen));
        double kA = Config.ARMOR_CURVE_K.get();
        return (float) (kA / (kA + effA));
    }

    /** 供 {@link DamageHandler} 结算物理攻击附带的元素追伤时单独吃目标韧性减免。 */
    public static float nonPhysicalMultiplier(LivingEntity target, LivingEntity attacker) {
        return nonPhysicalMultiplier(target, attacker, 0.0);
    }

    /** 同上，并支持叠加额外韧性穿透（如元素抑制 {@code 10% × S}）。 */
    public static float nonPhysicalMultiplier(LivingEntity target, LivingEntity attacker, double extraToughnessPen) {
        return nonPhysicalMultiplier(target, attacker, extraToughnessPen, null);
    }

    /** 同上，额外传入 DamageSource 以便识别幻灵穿透继承（{@code phantom_inherit_pen}）。 */
    public static float nonPhysicalMultiplier(LivingEntity target, LivingEntity attacker, double extraToughnessPen, DamageSource source) {
        double penCap = com.plumejade.lensouls.combat.CombatFormulasLoader.penetrationHardCap();
        double pen = Math.max(0.0, Math.min(penCap, getToughnessPen(attacker, source) + Math.max(0.0, extraToughnessPen)));
        double tough = Math.max(0.0, getAttrValue(target, Attributes.ARMOR_TOUGHNESS));
        double effT = Math.max(0.0, tough * (1.0 - pen));
        double kT = Config.TOUGHNESS_CURVE_K.get();
        return (float) (kT / (kT + effT));
    }

    public static boolean isNonPhysical(DamageSource source) {
        if (source.is(DamageTypeTags.IS_FIRE)
                || source.is(DamageTypeTags.IS_FREEZING)
                || source.is(DamageTypeTags.IS_LIGHTNING)
                || source.is(DamageTypeTags.WITCH_RESISTANT_TO)
                || source.is(Tags.DamageTypes.IS_MAGIC)
                || source.is(DamageTypes.MAGIC)
                || source.is(DamageTypes.INDIRECT_MAGIC)
                || source.is(DamageTypes.WITHER)
                || source.is(DamageTypes.WITHER_SKULL)
                || source.is(DamageTypes.DRAGON_BREATH)
                || source.is(DamageTypes.SONIC_BOOM)) {
            return true;
        }
        String typeId = source.type().msgId();
        if (typeId != null && (typeId.contains("soul_dot") || typeId.contains("element")
                || typeId.contains("lensouls.magic") || typeId.contains("lensouls.fire")
                || typeId.contains("lensouls.water") || typeId.contains("lensouls.earth")
                || typeId.contains("lensouls.ender"))) {
            return true;
        }
        // fdbosses（逆卡巴拉：觉醒）能量/射线/脉冲系伤害归入非物理，吃韧性减伤（不再被 bypasses_armor 跳过）
        var keyOpt = source.typeHolder().unwrapKey();
        if (keyOpt.isPresent()) {
            var rl = keyOpt.get().location();
            if ("fdbosses".equals(rl.getNamespace())) {
                return switch (rl.getPath()) {
                    case "electric_sphere", "chesed_vertical_ray", "chesed_attack",
                         "chesed_lor_attack", "chesed_ba_attack",
                         "malkuth_tsars_wrath", "malkuth_cowardice" -> true;
                    default -> false;
                };
            }
        }
        return false;
    }

    private static boolean isTrueDamageBypass(DamageSource source) {
        return source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                || source.is(DamageTypes.FELL_OUT_OF_WORLD)
                || source.is(DamageTypes.GENERIC_KILL)
                || source.is(DamageTypes.STARVE);
    }

    private static double getArmorPen(LivingEntity attacker, DamageSource source) {
        double pen = TEMP_EXTRA_PEN.get();
        LivingEntity penSource = resolvePenSource(attacker, source);
        if (penSource != null) {
            pen += getAttrValue(penSource, ModAttributes.ARMOR_PEN);
        }
        if (source != null && source.getDirectEntity() instanceof GunBulletEntity bullet) {
            pen += bullet.getArmorPen() / 100.0;
        }
        if (attacker != null && WeaponBalanceHandler.isTaczBullet(source)) {
            double reinfPts = com.plumejade.lensouls.reinforce.ReinforceHelper.totalReinforceAttackPoints(
                    WeaponBalanceHandler.resolveHeldTaczGun(attacker));
            pen += Math.min(
                    com.plumejade.lensouls.combat.CombatFormulasLoader.taczReinforceArmorPenCap(),
                    reinfPts * com.plumejade.lensouls.combat.CombatFormulasLoader.taczReinforceArmorPenPerPoint());
        }
        double penCap = com.plumejade.lensouls.combat.CombatFormulasLoader.penetrationHardCap();
        return Math.max(0.0, Math.min(penCap, pen));
    }

    private static double getToughnessPen(LivingEntity attacker, DamageSource source) {
        double pen = TEMP_EXTRA_PEN.get();
        LivingEntity penSource = resolvePenSource(attacker, source);
        if (penSource != null) {
            pen += getAttrValue(penSource, ModAttributes.TOUGHNESS_PEN);
        }
        double penCap = com.plumejade.lensouls.combat.CombatFormulasLoader.penetrationHardCap();
        return Math.max(0.0, Math.min(penCap, pen));
    }

    /** 幻灵激活 {@code phantom_inherit_pen} 时，改读召唤者玩家的物理/非物理穿透属性。 */
    private static LivingEntity resolvePenSource(LivingEntity attacker, DamageSource source) {
        net.minecraft.world.entity.Entity phantom = source != null
                ? com.plumejade.lensouls.entity.PhantomDamageHandler.resolvePhantomEntity(source)
                : (com.plumejade.lensouls.entity.PhantomDamageHandler.isPhantomSource(attacker) ? attacker : null);
        if (phantom != null) {
            var owner = com.plumejade.lensouls.entity.PhantomDamageHandler.resolveOwnerPlayer(
                    source != null ? source : null);
            if (owner == null) {
                var uuid = com.plumejade.lensouls.entity.PhantomDamageHandler.resolveOwnerUUID(phantom);
                var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
                if (uuid != null && server != null) owner = server.getPlayerList().getPlayer(uuid);
            }
            if (owner != null && com.plumejade.lensouls.integration.PhotoSetEffects.hasPhantomInheritPen(owner)) {
                return owner;
            }
        }
        return attacker;
    }

    private static double getAttrValue(LivingEntity entity, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attr) {
        AttributeInstance inst = entity.getAttribute(attr);
        return inst != null ? inst.getValue() : 0.0;
    }
}

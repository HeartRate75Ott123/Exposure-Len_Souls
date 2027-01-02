package com.plumejade.lensouls.damage;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.config.ArmorElementDefenseLoader;
import com.plumejade.lensouls.config.AttackerElementLoader;
import com.plumejade.lensouls.config.DamageTypeElementLoader;
import com.plumejade.lensouls.config.DataPackLoader;
import com.plumejade.lensouls.combat.CombatTierLoader;
import com.plumejade.lensouls.config.ItemElementActivityLoader;
import com.plumejade.lensouls.effect.SoulDotEffect;
import com.plumejade.lensouls.handler.FeatherAbyssHandler;
import com.plumejade.lensouls.handler.SoulDotHandler;
import com.plumejade.lensouls.handler.SuppressHandler;
import com.plumejade.lensouls.integration.PhotoSpecialEffects;
import com.plumejade.lensouls.network.ElementSpiralPacket;
import com.plumejade.lensouls.util.WeaknessLensPhoto;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Map;

/**
 * 元素追加伤害处理器（统一公式）。
 * <p>
 * 对所有元素统一计算：
 * <pre>
 * 追加伤害 = 护甲后伤害 × 受击者弱点 × Σ(攻击方活性)
 * Σ(攻击方活性) = 武器活性 + 药水活性 + 实体活性 + 子弹活性 + 伤害类型活性
 * </pre>
 * 活性曲线取自 combat_formulas，见 {@link ElementDamage#getActivityByLevel}。
 * <p>
 * 免伤对抗（对玩家打实体、实体打玩家对称适用）：
 * 受击方身上对应元素的灌注药水等级 ≥ 攻击方该元素活性等级 → 该元素追加完全免疫（原伤害照常）。
 * 攻击方活性等级：玩家 = 武器活性等级，实体 = attacker_element 配置等级。
 */
public class DamageHandler {

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingDamagePre(LivingDamageEvent.Pre event) {
        LivingEntity target = event.getEntity();
        LivingEntity rootTarget = com.plumejade.lensouls.boss.BossPartGroupResolver.resolveRootLiving(target);
        DamageSource source = event.getSource();
        Level level = target.level();
        float originalDamage = event.getOriginalDamage();
        if (originalDamage <= 0f) return;

        ResourceLocation entityId = BuiltInRegistries.ENTITY_TYPE.getKey(rootTarget.getType());
        float totalBonusMultiplier = 0f;

        // 幻灵伤害识别与前置基准结算（解决优先级倒挂 + 入场 AOE causer=玩家 误判武器攻击）
        Entity phantomSource = com.plumejade.lensouls.entity.PhantomDamageHandler.resolvePhantomEntity(source);
        boolean isPhantomAttack = phantomSource != null
                && !(target instanceof Player)
                && !com.plumejade.lensouls.entity.PhantomDamageHandler.isPhantomEntity(target);
        com.plumejade.lensouls.entity.BossPhantomType phantomType = null;
        ResourceLocation phantomBossId = null;
        Map<ElementDamage, Integer> phantomBossElems = java.util.Map.of();
        int phantomSoulLevel = 1;
        int phantomElemBonus = 0;
        if (isPhantomAttack) {
            com.plumejade.lensouls.entity.PhantomDamageHandler.applyPhantomBaseDamage(event, phantomSource);
            phantomType = com.plumejade.lensouls.entity.PhantomDamageHandler.resolvePhantomType(phantomSource);
            phantomBossId = phantomType != null
                    ? phantomType.getEntityTypeId()
                    : BuiltInRegistries.ENTITY_TYPE.getKey(phantomSource.getType());
            phantomBossElems = AttackerElementLoader.getLevels(phantomBossId);
            var ptag = com.plumejade.lensouls.util.EntityPersistentDataHelper.raw(phantomSource);
            phantomSoulLevel = ptag != null
                    ? net.minecraft.util.Mth.clamp(ptag.getInt(com.plumejade.lensouls.entity.PhantomDamageHandler.PHANTOM_LEVEL_TAG), 1, 5)
                    : 1;
            ServerPlayer phantomOwner = com.plumejade.lensouls.entity.PhantomDamageHandler.resolveOwnerPlayer(source);
            if (phantomOwner != null) {
                phantomElemBonus = (int) Math.round(phantomOwner.getAttributeValue(
                        com.plumejade.lensouls.attribute.ModAttributes.PHANTOM_ELEM_BONUS));
            }
        }

        Entity attacker = source.getEntity();
        boolean isPlayer = !isPhantomAttack && (attacker instanceof Player);
        Player player = isPlayer ? (Player) attacker : null;

        // 攻击者侧基础信息（保留 ItemStack 供 TaCZ GunId 与元素融合查表）
        ItemStack mainHand = isPlayer ? player.getMainHandItem() : ItemStack.EMPTY;
        ResourceLocation attackerId = attacker != null
                ? BuiltInRegistries.ENTITY_TYPE.getKey(attacker.getType()) : null;

        // 弱点透镜照片：装上武器后视为「照片记录元素」的 2 级武器活性（武器自身更高则按自身的）。
        // 一次读出供整轮元素循环复用（伤害结算全服热路径，不逐元素重复解析武器 NBT）。
        WeaknessLensPhoto.Installed weaponLens = isPlayer
                ? WeaknessLensPhoto.inspectActive(mainHand, level.registryAccess())
                : WeaknessLensPhoto.Installed.NONE;
        ElementDamage lensElement = weaponLens.element();

        // 佩戴照片的元素追伤加成：**一次算完四个元素**，供下面整轮元素循环查表。
        // 原实现把 getPhotoElementBonus 放在元素循环里逐元素调用，每次都要重扫 Curios 装备照片、
        // 逐张 copyTag、逐张 ResourceLocation.parse（一次命中最多四遍）。现在走
        // PhotoSetEffects 的 tick 级装备缓存 + id 只解析一次，无加成时是空表、零额外分配。
        // ⚠ 这里只是「把表算出来」：**生效条件仍在循环内的 activitySum 闸里**（逐元素独立），
        // 见下面元素循环里的注释——不要因为表在循环外就把加成当成无条件项。
        Map<ElementDamage, Float> photoElementBonuses = isPlayer && player instanceof ServerPlayer sp
                ? com.plumejade.lensouls.integration.PhotoSetEffects.computeElementBonuses(sp)
                : java.util.Map.of();

        // 次元枪子弹固有元素（模组内设计，活性固定 2.0）
        ElementDamage bulletElement = null;
        if (source.getDirectEntity() instanceof com.plumejade.lensouls.entity.GunBulletEntity gunBullet) {
            bulletElement = com.plumejade.lensouls.entity.GunBulletEntity.getBulletElement(gunBullet.getBulletType());
        }

        // 伤害类型 → 元素映射（配置了才有活性，无 = 0）
        ResourceLocation dtId = level.registryAccess()
                .registryOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE)
                .getKey(source.type());

        // 减速标记现记录在镜魂 DoT 效果侧（照片活性不携带减速）
        boolean slowness = isPlayer && SoulDotEffect.hasPlayerSlowness(player);

        // 此次结算独享，嵌套伤害各取自己的状态。
        ElementEffects attackEffects = ElementEffects.read(attacker);
        ElementEffects targetEffects = null;
        double maxSuppressToughPen = 0.0;
        for (ElementDamage element : ElementDamage.ALL) {
            if (element == ElementDamage.PROJECTILE) continue;

            // 攻击方活性等级（免伤对抗用）：玩家 = 武器等级（含 TaCZ GunId 与元素融合），实体 = attacker_element 等级
            int attackerLevel = 0;
            float activitySum = 0f;

            if (isPhantomAttack) {
                if (!phantomBossElems.isEmpty()) {
                    int bossLvl = phantomBossElems.getOrDefault(element, 0);
                    if (bossLvl > 0) {
                        attackerLevel = net.minecraft.util.Mth.clamp(Math.max(bossLvl, phantomSoulLevel) + phantomElemBonus, 1, 9);
                        activitySum += ElementDamage.getActivityByLevel(attackerLevel);
                    }
                } else if (phantomType != null && phantomType.getElement() == element) {
                    attackerLevel = net.minecraft.util.Mth.clamp(phantomSoulLevel + phantomElemBonus, 1, 9);
                    activitySum += ElementDamage.getActivityByLevel(attackerLevel);
                }
            } else if (isPlayer) {
                int baseLevel = ItemElementActivityLoader.getLevel(mainHand, element);
                int lensLevel = lensElement == element ? WeaknessLensPhoto.ACTIVITY_LEVEL : 0;
                attackerLevel = Math.max(baseLevel, lensLevel);
                activitySum += ElementDamage.getActivityByLevel(attackerLevel);
            } else if (attacker != null) {
                attackerLevel = AttackerElementLoader.getLevel(attackerId, element);
                activitySum += AttackerElementLoader.getActivity(attackerId, element);
            }

            // 攻击者药水活性（玩家或实体均可挂灌注；镜魂 DoT 增益同样贡献活性）
            activitySum = attackEffects.addTo(activitySum, element);

            // 次元枪子弹活性（模组内固定 2.0）
            if (bulletElement == element) activitySum += 2.0f;

            // 伤害类型映射活性
            if (dtId != null) {
                activitySum += DamageTypeElementLoader.getActivity(dtId, element);
            }

            // 玩家侧副作用：水灌注减速（云筑魔像镜魂）
            if (isPlayer) {
                if (slowness && element == ElementDamage.WATER) {
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1, false, false, true));
                    // 添加药水可同步触发第三方回调，重新读取双方。
                    targetEffects = null;
                    attackEffects = ElementEffects.read(attacker);
                }
            }

            if (activitySum <= 0f) continue;

            // 元素段增量（先计算照片追伤与弱点倍率，再应用防护对抗与抑制独立破稀释乘区）
            float elemDelta = 0f;
            if (isPlayer) {
                elemDelta += photoElementBonuses.getOrDefault(element, 0f);
            }

            // 护甲元素防护聚合 + 梯度减伤（不占药水栏）
            float defMult = 1.0f;
            if (attackerLevel > 0) {
                if (targetEffects == null) {
                    targetEffects = target == attacker ? attackEffects : ElementEffects.read(target);
                }
                int potionDef = targetEffects.maximum(element);
                int armorDef = ArmorElementDefenseLoader.getTotalEquippedLevel(target, element);
                int totalDef = Math.max(potionDef, armorDef);
                if (potionDef >= attackerLevel) {
                    // 灌注药水等级 ≥ 攻击方等级：完全免疫
                    continue;
                } else if (totalDef >= attackerLevel) {
                    // 护甲聚合达标：按配置减免（默认保留 5%，即减免 95%）
                    defMult = com.plumejade.lensouls.combat.CombatFormulasLoader.armorElemDefMatchMult();
                } else if (totalDef > 0) {
                    // 梯度减免：默认每级 22%，上限 85%
                    float resist = Math.min(
                            com.plumejade.lensouls.combat.CombatFormulasLoader.armorElemDefCap(),
                            com.plumejade.lensouls.combat.CombatFormulasLoader.armorElemDefPerLevel() * totalDef);
                    defMult = 1.0f - resist;
                }
            }

            float weakness = DataPackLoader.getWeakness(entityId, element);

            // 照片元素弱点（佩戴者受到）：读自定义弱点属性（由 PhotoSpecialEffects 每 tick 核算）
            // 属性基值 1.0、修饰为 ADD_MULTIPLIED_BASE → 实际系数 = 属性值 - 1（tooltip 显示为百分比）
            if (target instanceof ServerPlayer targetPlayer) {
                double photoWeak = switch (element) {
                    case FIRE -> targetPlayer.getAttributeValue(com.plumejade.lensouls.attribute.ModAttributes.FIRE_WEAKNESS);
                    case WATER -> targetPlayer.getAttributeValue(com.plumejade.lensouls.attribute.ModAttributes.WATER_WEAKNESS);
                    case EARTH -> targetPlayer.getAttributeValue(com.plumejade.lensouls.attribute.ModAttributes.EARTH_WEAKNESS);
                    case ENDER -> targetPlayer.getAttributeValue(com.plumejade.lensouls.attribute.ModAttributes.ENDER_WEAKNESS);
                    default -> 1.0;
                };
                weakness += (float) (photoWeak - 1.0);
            }

            if (weakness > 0f) {
                elemDelta += activitySum * weakness;
                // 镜魂 DoT 元素不爆 up 螺旋（仅停粒子，追伤照常）；武器/照片活性等其他来源照常触发
                if (!(isPlayer && attackEffects.hasDot(element))) {
                    emitSpiralParticle(level, target, entityId, element);
                }
            }

            elemDelta *= defMult;

            // 元素抑制破稀释独立乘区：对应元素追加整体 ×(1 + k × S)，并无视 p × S 韧性抗性
            if (elemDelta > 0f) {
                int suppressLvl = SuppressHandler.getSuppressLevel(target, element);
                if (suppressLvl > 0) {
                    elemDelta *= (1.0f + com.plumejade.lensouls.combat.CombatFormulasLoader.suppressElemBonusPerLevel() * suppressLvl);
                    maxSuppressToughPen = Math.max(maxSuppressToughPen, Math.min(
                            com.plumejade.lensouls.combat.CombatFormulasLoader.suppressToughPenCap(),
                            com.plumejade.lensouls.combat.CombatFormulasLoader.suppressToughPenPerLevel() * suppressLvl));
                }
                totalBonusMultiplier += elemDelta;
            }
        }

        // 弹射物弱点已移除（旧版数据包中的 projectile 在 DataPackLoader 中静默跳过）

        // 恶意：折翼沉渊佩戴者受到的元素附加伤害 +12%（相对增幅）
        if (target instanceof ServerPlayer targetPlayer && FeatherAbyssHandler.hasAbyss(targetPlayer)) {
            totalBonusMultiplier *= 1.12f;
        }

        // 追加叠加在护甲后伤害上（护甲仍然有效）
        // 当新双抗公式开启且基础伤害是物理伤害时，元素追伤部分本身属于非物理，单独吃目标韧性减免（不双重减免）。
        if (!level.isClientSide && totalBonusMultiplier > 0f) {
            float current = event.getNewDamage();
            float elementBonus = current * totalBonusMultiplier;
            if (com.plumejade.lensouls.Config.DUAL_DEFENSE_ENABLED.get()
                    && !DualDefenseHandler.isNonPhysical(source)) {
                LivingEntity attackerLiving = attacker instanceof LivingEntity le ? le : null;
                elementBonus *= DualDefenseHandler.nonPhysicalMultiplier(target, attackerLiving, maxSuppressToughPen);
            }
            event.setNewDamage(current + elementBonus);
            // ③ 羽·元素觉醒者 整款共用反转条件：活性等级 ≥10 且生命 ≥90% 时造成一次 10000 点元素附加伤害
            if (!isPhantomAttack && attacker instanceof ServerPlayer bonusPlayer) {
                com.plumejade.lensouls.handler.FeatherElementRiseHandler.onElementBonus(bonusPlayer, elementBonus);
            }
        }

        // 普通战斗只结算上面的弱点追伤。
        // 首领：错误元素改为当次结算伤害的独立 ×0.10 乘区（与满韧 90% 减伤独立叠乘，不绕过主机制）；
        // PvP 保留原规则（截断至原伤 ×0.10）。
        if (!level.isClientSide && isPlayer
                && (rootTarget instanceof Player || CombatTierLoader.hasBossWeaknessGate(rootTarget))) {
            Map<ElementDamage, Float> weaknesses = DataPackLoader.getAllWeaknesses(entityId);
            boolean needsMatch = false;
            boolean matches = false;
            for (ElementDamage weakElem : weaknesses.keySet()) {
                if (weakElem == ElementDamage.PROJECTILE) continue;   // 弹射物弱点已移除，兜底跳过
                if (weaknesses.get(weakElem) <= 0f) continue;        // 0 值占位弱点：无增伤也不要求武器匹配
                needsMatch = true;
                // 武器活性（含 TaCZ GunId、元素融合与弱点透镜照片提供的 2 级活性）匹配任一弱点即不算「不匹配」
                int weaponLevel = ItemElementActivityLoader.getLevel(mainHand, weakElem);
                if (lensElement == weakElem) weaponLevel = Math.max(weaponLevel, WeaknessLensPhoto.ACTIVITY_LEVEL);
                if (weaponLevel > 0) {
                    matches = true;
                    break;
                }
                if (bulletElement == weakElem) {
                    matches = true;
                    break;
                }
            }
            if (needsMatch && !matches) {
                // gytrinket 无人机/构造体豁免与克拉肯船炮豁免：仅在原本会被 ×0.1 拦截时才检查
                ElementDamage dotElem = SoulDotHandler.getApplyingDotElement();
                if (!isGytrinketDamage(event.getSource())
                        && !isKrakenCannonball(event.getSource())
                        && !(dotElem != null && weaknesses.containsKey(dotElem))) {
                    float mult = com.plumejade.lensouls.combat.CombatFormulasLoader.weaknessMismatchCap();
                    if (rootTarget instanceof Player) {
                        float cap = event.getOriginalDamage() * mult;
                        if (event.getNewDamage() > cap) event.setNewDamage(cap);
                    } else {
                        event.setNewDamage(event.getNewDamage() * mult);
                        if (player instanceof ServerPlayer sp) {
                            notifyWrongElementBoss(sp, weaknesses, level.getGameTime());
                        }
                    }
                }
            }
        }
    }

    private static final java.util.Map<java.util.UUID, Long> WRONG_ELEM_NOTIFY_TICK = new java.util.concurrent.ConcurrentHashMap<>();

    private static void notifyWrongElementBoss(ServerPlayer sp, Map<ElementDamage, Float> weaknesses, long nowTick) {
        Long last = WRONG_ELEM_NOTIFY_TICK.get(sp.getUUID());
        if (last != null && nowTick - last < 50L) return;
        WRONG_ELEM_NOTIFY_TICK.put(sp.getUUID(), nowTick);
        StringBuilder names = new StringBuilder();
        for (var e : weaknesses.entrySet()) {
            if (e.getKey() == ElementDamage.PROJECTILE || e.getValue() <= 0f) continue;
            if (names.length() > 0) names.append(" / ");
            names.append(net.minecraft.network.chat.Component.translatable(
                    "element.lensouls." + e.getKey().getSerializedName() + ".short").getString());
        }
        sp.displayClientMessage(
                net.minecraft.network.chat.Component.translatable("message.lensouls.combat.wrong_element_boss", names.toString())
                        .withStyle(net.minecraft.ChatFormatting.RED),
                true);
    }

    /**
     * 是否为 gytrinket 构造体（无人机 / 蜂群 / 僚机）造成的伤害（用于豁免上面的 ×0.1 武器匹配惩罚）。
     * <p>
     * 三种特征任一命中即认定 —— 单看某一项都会漏（见每种特征后面的备注）：
     * <ol>
     *   <li><b>伤害类型命名空间是 {@code gytrinket}</b>：覆盖 {@code drone_bullet}
     *       （无人机子弹 / 爆炸弹。它的 causing entity 常常是<b>玩家</b>——构造体归玩家所有，
     *       所以只看攻击者类名会漏）、{@code swarm_damage}（蜂群电弧）、
     *       {@code execute_damage}（僚机斩杀，归属玩家）、{@code siphon_damage} 等该模组自有伤害类型；</li>
     *   <li>直接实体或攻击实体的<b>类名</b>以 {@code com.gytrinket.} 开头：覆盖它用原版
     *       {@code mobAttack} / {@code indirectMagic} 造伤害的光束与近战（伤害类型是原版的）；</li>
     *   <li>直接实体或攻击实体的<b>实体类型命名空间</b>是 {@code gytrinket}：与类名互为兜底
     *       （对方若改包名/类名，实体类型 id 仍稳定）。</li>
     * </ol>
     * 全部按字符串比对，未安装该模组时自然恒为 false。
     */
    private static boolean isGytrinketDamage(DamageSource source) {
        if (source == null) return false;

        var typeKey = source.typeHolder().unwrapKey();
        if (typeKey.isPresent() && "gytrinket".equals(typeKey.get().location().getNamespace())) {
            return true;
        }

        return isGytrinketEntity(source.getDirectEntity()) || isGytrinketEntity(source.getEntity());
    }

    private static boolean isGytrinketEntity(Entity e) {
        if (e == null) return false;
        if (e.getClass().getName().startsWith("com.gytrinket.")) return true;
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
        return id != null && "gytrinket".equals(id.getNamespace());
    }

    /**
     * 是否为 block_factorys_bosses「克拉肯船炮」造成的伤害（用于豁免上面的 ×0.1 武器匹配惩罚）。
     * <p>
     * 该模组的炮弹实体是 {@code block_factorys_bosses:cannonball}，伤害类型是
     * {@code block_factorys_bosses:cannonball_hit}（见其 data 包），由 {@code kraken_cannon_item}
     * （大炮物品 / 船上的 CannonEntity）发射。三种特征任一命中即认定，全部按字符串比对，
     * 未安装该模组时自然恒为 false。
     */
    private static boolean isKrakenCannonball(DamageSource source) {
        if (source == null) return false;

        var typeKey = source.typeHolder().unwrapKey();
        if (typeKey.isPresent()) {
            ResourceLocation id = typeKey.get().location();
            if ("block_factorys_bosses".equals(id.getNamespace())
                    && ("cannonball_hit".equals(id.getPath()) || "cannonball".equals(id.getPath())
                        || "kraken_cannon_item".equals(id.getPath()))) {
                return true;
            }
        }

        return isKrakenCannonEntity(source.getDirectEntity()) || isKrakenCannonEntity(source.getEntity());
    }

    private static boolean isKrakenCannonEntity(Entity e) {
        if (e == null) return false;
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
        return id != null && "block_factorys_bosses".equals(id.getNamespace())
                && ("cannonball".equals(id.getPath()) || "kraken_cannon".equals(id.getPath()));
    }


    /** 发射元素弱点螺旋粒子（仅显式配置的弱点） */
    private static void emitSpiralParticle(Level level, LivingEntity target, ResourceLocation entityId, ElementDamage element) {
        if (!level.isClientSide && DataPackLoader.getAllWeaknesses(entityId).containsKey(element)) {
            PacketDistributor.sendToPlayersTrackingEntity(target,
                    new ElementSpiralPacket(target.getId(), element.ordinal(), false));
        }
    }


}

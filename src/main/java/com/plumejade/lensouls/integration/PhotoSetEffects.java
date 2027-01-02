package com.plumejade.lensouls.integration;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.config.AttackerElementLoader;
import com.plumejade.lensouls.config.PhotoSetDefs;
import com.plumejade.lensouls.config.PhotoSetLoader;
import com.plumejade.lensouls.damage.ElementDamage;
import com.plumejade.lensouls.effect.ModEffects;
import com.plumejade.lensouls.integration.PhotoSpecialEffects;
import com.plumejade.lensouls.integration.PhotographEffectRegistry;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 照片套装运行时：每 tick 结算激活套装并施加属性/环境/免疫，命中和受击时结算抑制与增减伤，死亡时图腾复活。
 * <p>全部效果由数据包（photo_set / photo_set_defs）描述，本类只提供可复用机制。
 */
public class PhotoSetEffects {

    private static final String FLAGS = "lensouls:set_flags";
    private static final String ONHIT = "lensouls:set_onhit";
    private static final String DEATH = "lensouls:set_death";

    private static final Map<UUID, Map<ResourceLocation, Holder<Attribute>>> APPLIED = new ConcurrentHashMap<>();

    private static final ResourceLocation ID_MAXHP = ResourceLocation.fromNamespaceAndPath("lensouls", "set_maxhp");
    private static final ResourceLocation ID_SPEED = ResourceLocation.fromNamespaceAndPath("lensouls", "set_speed");
    private static final ResourceLocation ID_ARMOR = ResourceLocation.fromNamespaceAndPath("lensouls", "set_armor");
    private static final ResourceLocation ID_KB = ResourceLocation.fromNamespaceAndPath("lensouls", "set_kb");
    private static final ResourceLocation ID_DODGE = ResourceLocation.fromNamespaceAndPath("lensouls", "set_dodge");
    private static final ResourceLocation ID_ARMOR_PEN = ResourceLocation.fromNamespaceAndPath("lensouls", "set_armor_pen");
    private static final ResourceLocation ID_TOUGH_PEN = ResourceLocation.fromNamespaceAndPath("lensouls", "set_tough_pen");
    private static final ResourceLocation ID_BARRAGE_SLOTS = ResourceLocation.fromNamespaceAndPath("lensouls", "set_barrage_slots");
    private static final ResourceLocation ID_BARRAGE_COST = ResourceLocation.fromNamespaceAndPath("lensouls", "set_barrage_cost");
    private static final ResourceLocation ID_BARRAGE_DMG = ResourceLocation.fromNamespaceAndPath("lensouls", "set_barrage_dmg");
    private static final ResourceLocation ID_DOT_DMG = ResourceLocation.fromNamespaceAndPath("lensouls", "set_dot_dmg");
    private static final ResourceLocation ID_DOT_RATE = ResourceLocation.fromNamespaceAndPath("lensouls", "set_dot_rate");
    private static final ResourceLocation ID_PHANTOM_DMG = ResourceLocation.fromNamespaceAndPath("lensouls", "set_phantom_dmg");
    private static final ResourceLocation ID_SWITCH_CD = ResourceLocation.fromNamespaceAndPath("lensouls", "set_switch_cd");
    private static final ResourceLocation ID_MAX_STAMINA = ResourceLocation.fromNamespaceAndPath("lensouls", "set_max_stamina");
    private static final ResourceLocation ID_STAMINA_REGEN = ResourceLocation.fromNamespaceAndPath("lensouls", "set_stamina_regen");
    private static final ResourceLocation ID_RONIN_CHARGE = ResourceLocation.fromNamespaceAndPath("lensouls", "set_ronin_charge");
    private static final ResourceLocation ID_RONIN_PERFECT = ResourceLocation.fromNamespaceAndPath("lensouls", "set_ronin_perfect");
    private static final ResourceLocation ID_RONIN_SPEED_DMG = ResourceLocation.fromNamespaceAndPath("lensouls", "set_ronin_speed_dmg");
    private static final ResourceLocation ID_RONIN_STANCE_COST = ResourceLocation.fromNamespaceAndPath("lensouls", "set_ronin_stance_cost");
    private static final ResourceLocation ID_GY_CONSTRUCT_DMG = ResourceLocation.fromNamespaceAndPath("lensouls", "set_gy_construct_dmg");
    private static final ResourceLocation ID_GY_SHIELD_CAP = ResourceLocation.fromNamespaceAndPath("lensouls", "set_gy_shield_cap");
    private static final ResourceLocation ID_GY_SHIELD_CD = ResourceLocation.fromNamespaceAndPath("lensouls", "set_gy_shield_cd");
    private static final ResourceLocation ID_PHANTOM_DUR = ResourceLocation.fromNamespaceAndPath("lensouls", "set_phantom_dur");
    private static final ResourceLocation ID_PHANTOM_CD = ResourceLocation.fromNamespaceAndPath("lensouls", "set_phantom_cd");
    private static final ResourceLocation ID_PHANTOM_MAX_ACTIVE = ResourceLocation.fromNamespaceAndPath("lensouls", "set_phantom_max_active");
    private static final ResourceLocation ID_PHANTOM_AOE_MULT = ResourceLocation.fromNamespaceAndPath("lensouls", "set_phantom_aoe_mult");
    private static final ResourceLocation ID_PHANTOM_ELEM_BONUS = ResourceLocation.fromNamespaceAndPath("lensouls", "set_phantom_elem_bonus");
    private static final ResourceLocation ID_PHANTOM_PANEL_RATIO = ResourceLocation.fromNamespaceAndPath("lensouls", "set_phantom_panel_ratio");
    private static final Map<UUID, Long> PHANTOM_CDR_LAST_TICK = new ConcurrentHashMap<>();
    private static final Map<String, Long> PHANTOM_SUPPRESS_ICD = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> PHANTOM_BARRAGE_ICD = new ConcurrentHashMap<>();
    private static final ResourceLocation ID_SWITCH_SKILL_DMG = ResourceLocation.fromNamespaceAndPath("lensouls", "set_switch_skill_dmg");
    private static final ResourceLocation ID_SWITCH_RED_DUR = ResourceLocation.fromNamespaceAndPath("lensouls", "set_switch_red_dur");
    private static final ResourceLocation ID_SWITCH_PARRY = ResourceLocation.fromNamespaceAndPath("lensouls", "set_switch_parry");
    private static final ResourceLocation ID_DG_DMG = ResourceLocation.fromNamespaceAndPath("lensouls", "set_dg_dmg");
    private static final ResourceLocation ID_DG_FIRE_RATE = ResourceLocation.fromNamespaceAndPath("lensouls", "set_dg_fire_rate");
    private static final ResourceLocation ID_DG_AMMO_REGEN = ResourceLocation.fromNamespaceAndPath("lensouls", "set_dg_ammo_regen");

    private static final Set<String> IRON_DEFAULT_ADD_VALUE_PATHS = Set.of(
            "projectile_count", "piercing", "ricochet", "leech", "force_auto_fire", "breaks_blocks"
    );

    private record DynamicAttrKey(ResourceLocation attrId, AttributeModifier.Operation op) {}
    /**
     * 移速「乘区」修饰符：与 {@link #ID_SPEED}（ADD_MULTIPLIED_BASE，与其它 base 加成同池相加）分离，
     * 走 ADD_MULTIPLIED_TOTAL，从而与速度药水等所有加成相乘，形成独立的乘法层。
     */
    private static final ResourceLocation ID_SPEED_MULT = ResourceLocation.fromNamespaceAndPath("lensouls", "set_speed_mult");

    /** 转化时获得的临时增伤：存在 persistentData 根键（不放 FLAGS，避免被每 tick 的 applyPlan 覆盖） */
    private static final String CONVERT_DMG_MULT = "lensouls:convert_dmg_mult";
    private static final String CONVERT_DMG_UNTIL = "lensouls:convert_dmg_until";

    private static final List<Holder<Attribute>> SET_ATTRS = List.of(
            net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH,
            net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED,
            net.minecraft.world.entity.ai.attributes.Attributes.ARMOR,
            net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE,
            com.plumejade.lensouls.attribute.ModAttributes.DODGE_CHANCE,
            com.plumejade.lensouls.attribute.ModAttributes.ARMOR_PEN,
            com.plumejade.lensouls.attribute.ModAttributes.TOUGHNESS_PEN,
            com.plumejade.lensouls.attribute.ModAttributes.BARRAGE_SLOTS,
            com.plumejade.lensouls.attribute.ModAttributes.BARRAGE_STAMINA_COST,
            com.plumejade.lensouls.attribute.ModAttributes.BARRAGE_DAMAGE,
            com.plumejade.lensouls.attribute.ModAttributes.DOT_DAMAGE,
            com.plumejade.lensouls.attribute.ModAttributes.DOT_TICK_RATE,
            com.plumejade.lensouls.attribute.ModAttributes.PHANTOM_DAMAGE,
            com.plumejade.lensouls.attribute.ModAttributes.SWITCH_COOLDOWN,
            com.plumejade.lensouls.attribute.ModAttributes.MAX_STAMINA_BONUS,
            com.plumejade.lensouls.attribute.ModAttributes.STAMINA_REGEN_BONUS,
            com.plumejade.lensouls.attribute.ModAttributes.RONIN_CHARGE_SPEED,
            com.plumejade.lensouls.attribute.ModAttributes.RONIN_PERFECT_MULT,
            com.plumejade.lensouls.attribute.ModAttributes.RONIN_SPEED_DAMAGE,
            com.plumejade.lensouls.attribute.ModAttributes.RONIN_STANCE_COST,
            com.plumejade.lensouls.attribute.ModAttributes.GY_CONSTRUCT_DAMAGE,
            com.plumejade.lensouls.attribute.ModAttributes.GY_SHIELD_CAPACITY,
            com.plumejade.lensouls.attribute.ModAttributes.GY_SHIELD_COOLDOWN,
            com.plumejade.lensouls.attribute.ModAttributes.PHANTOM_DURATION,
            com.plumejade.lensouls.attribute.ModAttributes.PHANTOM_COOLDOWN,
            com.plumejade.lensouls.attribute.ModAttributes.PHANTOM_MAX_ACTIVE,
            com.plumejade.lensouls.attribute.ModAttributes.PHANTOM_AOE_MULT,
            com.plumejade.lensouls.attribute.ModAttributes.PHANTOM_ELEM_BONUS,
            com.plumejade.lensouls.attribute.ModAttributes.PHANTOM_PANEL_RATIO,
            com.plumejade.lensouls.attribute.ModAttributes.SWITCH_SKILL_DAMAGE,
            com.plumejade.lensouls.attribute.ModAttributes.SWITCH_RED_DURATION,
            com.plumejade.lensouls.attribute.ModAttributes.SWITCH_PARRY_BONUS,
            com.plumejade.lensouls.attribute.ModAttributes.DG_DAMAGE,
            com.plumejade.lensouls.attribute.ModAttributes.DG_FIRE_RATE,
            com.plumejade.lensouls.attribute.ModAttributes.DG_AMMO_REGEN);

    /** 缓存结构（参照 L2Artifacts：重算仅在装备变动时发生，不在每 tick 重解析） */
    private record ElementActivity(ElementDamage el, int lvl) {}
    // 每条规则各位置的数值类型固定。只记成功解析的值，坏配置仍在原分支、原顺序报错。
    private static final class Fields {
        final String[] tokens;
        private Number[] numbers;

        Fields(String source) { tokens = source.split(":"); }

        private Number[] numbers() {
            if (numbers == null) numbers = new Number[tokens.length];
            return numbers;
        }

        int integer(int index) {
            Number[] values = numbers();
            if (values[index] == null) values[index] = Integer.parseInt(tokens[index]);
            return values[index].intValue();
        }

        double decimal(int index) {
            Number[] values = numbers();
            if (values[index] == null) values[index] = Double.parseDouble(tokens[index]);
            return values[index].doubleValue();
        }

        float scalar(int index) {
            Number[] values = numbers();
            if (values[index] == null) values[index] = Float.parseFloat(tokens[index]);
            return values[index].floatValue();
        }
    }

    private record Rule(Fields condition, String inner, Fields fields) {}
    private record TierRules(Fields when, List<Rule> rules) {}
    private record Plan(List<TierRules> tiers, Map<String, Fields> hitRules) {}
    private record PlanCache(List<String> gear, String signature, Object definitions, Object membership, Plan plan) {}

    /** 复用原有的同刻装备快照。只在命中时计算，保留 EnumMap 顺序和逐项浮点加法。 */
    private static final class GearCache {
        long tick;
        final List<String> gear;
        private Object mappings;
        private Map<ElementDamage, Float> bonuses = Map.of();
        private Map<ElementDamage, Integer> suppression = Map.of();

        GearCache(long tick, List<String> gear) {
            this.tick = tick;
            this.gear = List.copyOf(gear);
        }

        void resolveElements() {
            if (gear.isEmpty() || mappings == AttackerElementLoader.allMappings()) return;
            EnumMap<ElementDamage, Float> sums = new EnumMap<>(ElementDamage.class);
            EnumMap<ElementDamage, Integer> counts = new EnumMap<>(ElementDamage.class);
            for (String id : gear) {
                ResourceLocation rl = ResourceLocation.tryParse(id);
                if (rl == null) continue;
                var levels = AttackerElementLoader.getLevels(rl);
                for (ElementDamage el : ElementDamage.ALL) {
                    int level = levels.getOrDefault(el, 0);
                    if (level <= 0) continue;
                    counts.merge(el, 1, Integer::sum);
                    if (el != ElementDamage.PROJECTILE) sums.merge(el, level * 0.03f, Float::sum);
                }
            }
            counts.values().removeIf(count -> count < 2);
            counts.replaceAll((el, count) -> count / 2);
            bonuses = Collections.unmodifiableMap(sums);
            suppression = counts;
            mappings = AttackerElementLoader.allMappings();
        }
    }

    private static final Map<UUID, GearCache> GEAR_CACHE = new ConcurrentHashMap<>();
    private static final Map<UUID, PlanCache> PLAN_CACHE = new ConcurrentHashMap<>();
    private static final Set<UUID> LAST_PLAN_EMPTY = ConcurrentHashMap.newKeySet();

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        applyPlan(player, getPlan(player));
    }

    public static void invalidateGear(UUID uuid) {
        if (uuid != null) GEAR_CACHE.remove(uuid);
    }

    public static void clearAll() {
        GEAR_CACHE.clear();
        PLAN_CACHE.clear();
        APPLIED.clear();
        LAST_PLAN_EMPTY.clear();
        PHANTOM_CDR_LAST_TICK.clear();
        PHANTOM_SUPPRESS_ICD.clear();
        PHANTOM_BARRAGE_ICD.clear();
    }

    private static GearCache gearCache(ServerPlayer player) {
        long tick = player.level().getGameTime();
        GearCache cache = GEAR_CACHE.get(player.getUUID());
        if (cache == null || cache.tick != tick) {
            List<String> fresh = PhotoSpecialEffects.collectGearEntities(player);
            if (cache != null && cache.gear.equals(fresh)) {
                // 仍逐刻读取装备。只有有序内容相同时才保留解析结果，resolveElements 另检数据版本。
                cache.tick = tick;
            } else {
                cache = new GearCache(tick, fresh);
                GEAR_CACHE.put(player.getUUID(), cache);
            }
        }
        return cache;
    }

    public static List<String> getGear(ServerPlayer player) {
        return gearCache(player).gear;
    }

    /**
     * 各元素的「佩戴照片追伤加成」（照片 mob attacker_element 等级 ×3%，与
     * {@link PhotoSpecialEffects#getPhotoElementBonus} 同口径，只是<b>一趟算完四个元素</b>）。
     * <p>
     * 伤害结算原本在元素循环里逐元素调 {@code getPhotoElementBonus}：每次调用都重扫一遍 Curios +
     * 每张照片 copyTag + 每张照片 {@code ResourceLocation.parse}，一次近战命中最多四遍。
     * 现在 gear 走 tick 缓存、id 只解析一次、四个元素一起返回（无加成时返回 {@link Map#of()} 空表）。
     * <p>
     * <b>本方法只算表，不含任何生效条件</b>：调用方 {@code DamageHandler} 必须把查表放在
     * 「该元素 activitySum &gt; 0」的闸之内，四个元素各自的加成依旧互不干涉、也依旧不能脱离元素活性生效。
     * 把这张表当成「无条件加成」直接加总，会改变逐元素独立的特性。
     */
    public static Map<ElementDamage, Float> computeElementBonuses(ServerPlayer player) {
        GearCache cache = gearCache(player);
        cache.resolveElements();
        return cache.bonuses;
    }

    /**
     * 玩家登出时清掉本类为它缓存的两份数据（{@code GEAR_CACHE} / {@code PLAN_CACHE}）。
     * <p>
     * 这两个 map 以 UUID 为键、只在玩家 tick 时覆盖写入，<b>没有清理就永远不会缩小</b>——
     * 长期运行的服务器上每个来过的玩家都会永久留下一条装备列表与一份套装计划。
     * 由 {@code PhotoSpecialEffects.onPlayerLogout}（既有的登出监听里）调用，不另注册监听。
     */
    public static void evictPlayer(UUID uuid) {
        if (uuid == null) return;
        GEAR_CACHE.remove(uuid);
        PLAN_CACHE.remove(uuid);
        APPLIED.remove(uuid);
        LAST_PLAN_EMPTY.remove(uuid);
        PHANTOM_CDR_LAST_TICK.remove(uuid);
        com.plumejade.lensouls.handler.ElementActivityMath.clearSetBonus(uuid);
    }

    /** 取激活套装计划；仅当装备签名变化时重新解析描述符 */
    private static Plan getPlan(ServerPlayer player) {
        List<String> gear = getGear(player);
        var definitions = PhotoSetDefs.allMap();
        var membership = PhotoSetLoader.getAll();
        PlanCache cached = PLAN_CACHE.get(player.getUUID());
        if (cached != null && cached.definitions == definitions && cached.membership == membership
                && cached.gear.equals(gear)) return cached.plan;

        // 顺序改变时仍遵循原本的去重签名；稳定装备无需每刻排序、拼字符串。
        String signature = String.join(",", new TreeSet<>(gear));
        Plan plan;
        if (cached != null && cached.definitions == definitions && cached.membership == membership
                && cached.signature.equals(signature)) {
            plan = cached.plan;
        } else {
            plan = buildPlan(player, gear, PhotoSpecialEffects.countBossPhotos(player));
        }
        PLAN_CACHE.put(player.getUUID(), new PlanCache(gear, signature, definitions, membership, plan));
        return plan;
    }

    private static Plan buildPlan(ServerPlayer player, List<String> gear, int bossCount) {
        List<TierRules> tiers = new ArrayList<>();
        Map<String, Fields> hitRules = new HashMap<>();
        for (PhotoSetDefs.Tier tier : PhotoSetRegistry.getActiveTiers(player, gear, bossCount)) {
            List<Rule> rules = new ArrayList<>();
            for (String eff : tier.effects()) {
                Fields condition = null;
                String inner = eff;
                if (eff.startsWith("cond:")) {
                    int bar = eff.indexOf('|');
                    if (bar < 5) continue;
                    condition = new Fields(eff.substring(5, bar));
                    inner = eff.substring(bar + 1);
                }
                Fields fields = new Fields(inner);
                rules.add(new Rule(condition, inner, fields));
                if (inner.startsWith("on_hit_effect:") || inner.startsWith("on_hit_suppress:")) {
                    hitRules.put(inner, fields);
                }
            }
            tiers.add(new TierRules(tier.when() == null ? null : new Fields(tier.when()), rules));
        }
        return new Plan(tiers, Map.copyOf(hitRules));
    }

    private static void applyPlan(ServerPlayer player, Plan plan) {
        boolean empty = plan.tiers().isEmpty();
        UUID pid = player.getUUID();
        if (empty && LAST_PLAN_EMPTY.contains(pid)
                && APPLIED.get(pid) == null
                && !player.getPersistentData().getBoolean("lensouls:set_flight")) {
            return;
        }
        if (!empty) {
            LAST_PLAN_EMPTY.remove(pid);
        }
        Map<ResourceLocation, Holder<Attribute>> desired = empty ? Map.of() : new HashMap<>();
        double maxhp = 0, speed = 0, armor = 0, kb = 0, dodge = 0;
        double armorPen = 0, toughPen = 0, barrageSlots = 0, barrageCost = 0, barrageDmgAttr = 0;
        double dotDmgAttr = 0, dotRateAttr = 0, phantomDmgAttr = 0, switchCdAttr = 0;
        double maxStaminaBonus = 0, staminaRegenBonus = 0;
        double roninCharge = 0, roninPerfect = 0, roninSpeedDmg = 0, roninStanceCost = 0;
        double gyConstructDmg = 0, gyShieldCap = 0, gyShieldCd = 0;
        double phantomDur = 0, phantomCd = 0;
        double phantomMaxActive = 0, phantomAoeMult = 0, phantomElemBonus = 0, phantomPanelRatio = 0;
        double switchSkillDmg = 0, switchRedDur = 0, switchParry = 0;
        double dgDmg = 0, dgFireRate = 0, dgAmmoRegen = 0;
        Map<DynamicAttrKey, Double> dynamicAttrs = empty ? Map.of() : new LinkedHashMap<>();
        Set<String> mutators = empty ? Set.of() : new LinkedHashSet<>();
        Set<String> waivedEntities = empty ? Set.of() : new LinkedHashSet<>();
        List<ElementActivity> elems = empty ? List.of() : new ArrayList<>();
        Set<String> envs = empty ? Set.of() : new HashSet<>();
        int deathCharges = 0, deathCd = 0;
        Set<String> onHit = empty ? Set.of() : new HashSet<>();
        CompoundTag flags = new CompoundTag();
        int infusionBoost = 0;
        double speedMult = 1.0;
        // 转化类：from → 转化目标 / 转化回血 / 转化临时增伤（乘数,秒）
        Map<String, String> convertTo = empty ? Map.of() : new HashMap<>();
        Map<String, Double> convertHeal = empty ? Map.of() : new HashMap<>();
        Map<String, double[]> convertBuff = empty ? Map.of() : new HashMap<>();

        for (TierRules tier : plan.tiers()) {
            if (tier.when() != null && !condMet(tier.when(), player)) continue;
            for (Rule rule : tier.rules()) {
                if (rule.condition() != null && !condMet(rule.condition(), player)) continue;
                String inner = rule.inner();
                String[] p = rule.fields().tokens;
                if (p.length == 0) continue;
                // 兼容 defs 里 immune_fire / immune_explosion（无冒号）写法
                if (p[0].startsWith("immune_")) {
                    flags.putBoolean(p[0], true);
                    continue;
                }
                try {
                    switch (p[0]) {
                        case "maxhp" -> maxhp += rule.fields().decimal(1);
                        case "speed" -> speed += rule.fields().decimal(1);
                        // 护甲：数据里写的是「比例」（0.15 = 护甲值 +15%），运算见下方 applyAttr 处
                        case "armor" -> armor += rule.fields().decimal(1);
                        case "kb_resist" -> kb += rule.fields().decimal(1);
                        case "elem_activity" -> {
                            ElementDamage el = ElementDamage.byName(p[1]);
                            int lvl = rule.fields().integer(2);
                            elems.add(new ElementActivity(el, lvl));
                        }
                        case "immune" -> flags.putBoolean("immune_" + p[1], true);
                        case "env" -> {
                            envs.add(p[1]);
                            flags.putBoolean("env_" + p[1], true);
                        }
                        case "death_revive" -> {
                            deathCharges = Math.max(deathCharges, rule.fields().integer(1));
                            deathCd = Math.max(deathCd, rule.fields().integer(2));
                        }
                        case "dodge" -> dodge += rule.fields().decimal(1);
                        case "on_hit_effect", "on_hit_suppress" -> onHit.add(inner);
                        case "dmg_mod" -> flags.putString("dmg_mod_" + p[1], p[2]);
                        case "dmg_taken" -> flags.putString("dmg_taken_" + p[1], p[2]);
                        // 玩家造成的 火焰/冰冻/凋零/中毒 伤害 ×p[2]（同类取最高）
                        case "dmg_element" -> flags.putFloat("dmg_element_" + p[1],
                                Math.max(flags.getFloat("dmg_element_" + p[1]), rule.fields().scalar(2)));
                        // 元素 DoT（火焰/流水/大地/末影）×p[2]（同类取最高）
                        case "dot_mult" -> flags.putFloat("dot_mult_" + p[1],
                                Math.max(flags.getFloat("dot_mult_" + p[1]), rule.fields().scalar(2)));
                        // 移速乘区：多套装叠乘（x1.7 → 1.7 倍）
                        case "speed_mult" -> speedMult *= rule.fields().decimal(1);
                        case "infusion_boost" -> infusionBoost += rule.fields().integer(1);
                        case "convert_eff" -> convertTo.put("minecraft:" + p[1], p[2]);
                        case "convert_heal" -> convertHeal.merge("minecraft:" + p[1], rule.fields().decimal(2), Double::sum);
                        case "convert_buff" -> {
                            String from = "minecraft:" + p[1];
                            double mult = 1.0 + rule.fields().decimal(2);
                            int secs = rule.fields().integer(3);
                            double[] prev = convertBuff.get(from);
                            if (prev == null) {
                                convertBuff.put(from, new double[]{mult, secs});
                            } else {
                                prev[0] = Math.max(prev[0], mult);
                                prev[1] = Math.max(prev[1], secs);
                            }
                        }
                        case "barrage_trigger" -> flags.putInt("barrage_trigger", Math.max(flags.getInt("barrage_trigger"), rule.fields().integer(1)));
                        case "barrage_dmg" -> flags.putFloat("barrage_dmg", Math.max(flags.getFloat("barrage_dmg"), rule.fields().scalar(1)));
                        case "barrage_mutator" -> { if (p.length >= 2) mutators.add(p[1]); }
                        case "waive_drawback" -> { if (p.length >= 2) waivedEntities.add(inner.substring(inner.indexOf(':') + 1)); }
                        case "armor_pen" -> armorPen += rule.fields().decimal(1);
                        case "toughness_pen" -> toughPen += rule.fields().decimal(1);
                        case "barrage_slots" -> barrageSlots += rule.fields().decimal(1);
                        case "barrage_stamina_cost" -> barrageCost += rule.fields().decimal(1);
                        case "barrage_damage" -> barrageDmgAttr += rule.fields().decimal(1);
                        case "dot_damage" -> dotDmgAttr += rule.fields().decimal(1);
                        case "dot_tick_rate" -> dotRateAttr += rule.fields().decimal(1);
                        case "phantom_damage" -> phantomDmgAttr += rule.fields().decimal(1);
                        case "switch_cooldown" -> switchCdAttr += rule.fields().decimal(1);
                        case "max_stamina_bonus" -> maxStaminaBonus += rule.fields().decimal(1);
                        case "stamina_regen_bonus" -> staminaRegenBonus += rule.fields().decimal(1);
                        case "ronin_charge_speed" -> roninCharge += rule.fields().decimal(1);
                        case "ronin_perfect_mult" -> roninPerfect += rule.fields().decimal(1);
                        case "ronin_speed_damage" -> roninSpeedDmg += rule.fields().decimal(1);
                        case "ronin_stance_cost" -> roninStanceCost += rule.fields().decimal(1);
                        case "gy_construct_damage" -> gyConstructDmg += rule.fields().decimal(1);
                        case "gy_shield_capacity" -> gyShieldCap += rule.fields().decimal(1);
                        case "gy_shield_cooldown" -> gyShieldCd += rule.fields().decimal(1);
                        case "phantom_duration" -> phantomDur += rule.fields().decimal(1);
                        case "phantom_cooldown" -> phantomCd += rule.fields().decimal(1);
                        case "phantom_max_active" -> phantomMaxActive += rule.fields().decimal(1);
                        case "phantom_aoe_mult" -> phantomAoeMult += rule.fields().decimal(1);
                        case "phantom_elem_bonus" -> phantomElemBonus += rule.fields().decimal(1);
                        case "phantom_owner_dmg" -> {
                            float raw = rule.fields().scalar(1);
                            float bonus = raw > 1.0f ? raw / 100.0f : raw;
                            flags.putFloat("phantom_owner_dmg", flags.getFloat("phantom_owner_dmg") + bonus);
                        }
                        case "phantom_hit_cdr" -> flags.putFloat("phantom_hit_cdr",
                                Math.max(flags.getFloat("phantom_hit_cdr"), rule.fields().scalar(1)));
                        case "phantom_taunt" -> flags.putInt("phantom_taunt",
                                Math.max(flags.getInt("phantom_taunt"), rule.fields().integer(1)));
                        case "phantom_phase2_sync" -> flags.putBoolean("phantom_phase2_sync", true);
                        case "phantom_panel_ratio" -> phantomPanelRatio += rule.fields().decimal(1);
                        case "phantom_inherit_dot" -> flags.putBoolean("phantom_inherit_dot", true);
                        case "phantom_inherit_suppress" -> flags.putBoolean("phantom_inherit_suppress", true);
                        case "phantom_inherit_barrage" -> flags.putBoolean("phantom_inherit_barrage", true);
                        case "phantom_inherit_pen" -> flags.putBoolean("phantom_inherit_pen", true);
                        case "switch_skill_damage" -> switchSkillDmg += rule.fields().decimal(1);
                        case "switch_red_duration" -> switchRedDur += rule.fields().decimal(1);
                        case "switch_parry_bonus" -> switchParry += rule.fields().decimal(1);
                        case "dg_damage" -> dgDmg += rule.fields().decimal(1);
                        case "dg_fire_rate" -> dgFireRate += rule.fields().decimal(1);
                        case "dg_ammo_regen" -> dgAmmoRegen += rule.fields().decimal(1);
                        case "attr" -> {
                            if (p.length >= 4) {
                                ResourceLocation aid = ResourceLocation.tryParse(p[1] + ":" + p[2]);
                                if (aid != null) {
                                    double amt = rule.fields().decimal(3);
                                    AttributeModifier.Operation op = parseDynamicOp(aid, p.length >= 5 ? p[4] : null);
                                    dynamicAttrs.merge(new DynamicAttrKey(aid, op), amt, Double::sum);
                                }
                            }
                        }
                        case "irons_artifice" -> {
                            if (p.length >= 3) {
                                ResourceLocation aid = ResourceLocation.tryParse("irons_artifice:" + p[1]);
                                if (aid != null) {
                                    double amt = rule.fields().decimal(2);
                                    AttributeModifier.Operation op = parseDynamicOp(aid, p.length >= 4 ? p[3] : null);
                                    dynamicAttrs.merge(new DynamicAttrKey(aid, op), amt, Double::sum);
                                }
                            }
                        }
                        default -> LenSouls.LOGGER.warn("[PhotoSet] 套装定义含未知效果类型 '{}': {}", p[0], inner);
                    }
                } catch (Exception ex) {
                    LenSouls.LOGGER.warn("[PhotoSet] 忽略无效效果描述符 '{}': {}", inner, ex.getMessage());
                }
            }
        }

        applyAttr(player, net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH, ID_MAXHP, maxhp, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, desired);
        applyAttr(player, net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED, ID_SPEED, speed, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, desired);
        // 护甲是「百分比」语义（armor:0.15 = 护甲值 +15%），必须走 ADD_MULTIPLIED_TOTAL：
        // ARMOR 的基值是 0，装备护甲是 LivingEntity.collectEquipmentChanges 里 addTransientModifier 的
        // ADD_VALUE 项；AttributeInstance.calculateValue 的结算顺序是
        //   (base + Σ ADD_VALUE) → ×(1 + Σ ADD_MULTIPLIED_BASE) → ×Π(1 + ADD_MULTIPLIED_TOTAL 逐条) → 末尾 clamp 一次。
        // 注意第三个桶的行为与中间桶不同（javap -c 实测字节码：中间桶是 `d3 += d0 * amount` 相加，
        // 末尾桶是 `d3 *= 1 + amount` 逐条相乘）——**只有单个 TOTAL 修饰符时**才等价于「×(1+Σ)」。
        // 多条 TOTAL 同时存在时是连乘：例如本条的 +15% 护甲与 ⑤ e11 锈甲的 -60%（也是 TOTAL）结果是
        // ×0.4 × 1.15 = ×0.46，而不是 ×(1 - 0.6 + 0.15) = ×0.55。于是：
        //   · ADD_MULTIPLIED_BASE  → 0 × 0.15 = 0，永远不生效；
        //   · ADD_VALUE            → 只加 0.15 点，getArmorValue() 取 floor 后护甲条 0 格、减伤 <1%（1.8.31 之前的实况）；
        //   · ADD_MULTIPLIED_TOTAL → 按当前护甲总值乘 1.15（穿 20 点即 +3 点），与文案「护甲值 +15%」一致。
        // 多个套装的 armor 比例先相加再加到一个修饰符上（0.15+0.15 = +30%），不会自我复利。
        applyAttr(player, net.minecraft.world.entity.ai.attributes.Attributes.ARMOR, ID_ARMOR, armor,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, desired);
        applyAttr(player, net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE, ID_KB, kb, AttributeModifier.Operation.ADD_VALUE, desired);
        applyAttr(player, com.plumejade.lensouls.attribute.ModAttributes.DODGE_CHANCE, ID_DODGE, dodge, AttributeModifier.Operation.ADD_VALUE, desired);
        applyAttr(player, com.plumejade.lensouls.attribute.ModAttributes.ARMOR_PEN, ID_ARMOR_PEN, armorPen, AttributeModifier.Operation.ADD_VALUE, desired);
        applyAttr(player, com.plumejade.lensouls.attribute.ModAttributes.TOUGHNESS_PEN, ID_TOUGH_PEN, toughPen, AttributeModifier.Operation.ADD_VALUE, desired);
        applyAttr(player, com.plumejade.lensouls.attribute.ModAttributes.BARRAGE_SLOTS, ID_BARRAGE_SLOTS, barrageSlots, AttributeModifier.Operation.ADD_VALUE, desired);
        applyAttr(player, com.plumejade.lensouls.attribute.ModAttributes.BARRAGE_STAMINA_COST, ID_BARRAGE_COST, barrageCost, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, desired);
        applyAttr(player, com.plumejade.lensouls.attribute.ModAttributes.BARRAGE_DAMAGE, ID_BARRAGE_DMG, barrageDmgAttr, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, desired);
        applyAttr(player, com.plumejade.lensouls.attribute.ModAttributes.DOT_DAMAGE, ID_DOT_DMG, dotDmgAttr, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, desired);
        applyAttr(player, com.plumejade.lensouls.attribute.ModAttributes.DOT_TICK_RATE, ID_DOT_RATE, dotRateAttr, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, desired);
        applyAttr(player, com.plumejade.lensouls.attribute.ModAttributes.PHANTOM_DAMAGE, ID_PHANTOM_DMG, phantomDmgAttr, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, desired);
        applyAttr(player, com.plumejade.lensouls.attribute.ModAttributes.SWITCH_COOLDOWN, ID_SWITCH_CD, switchCdAttr, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, desired);
        applyAttr(player, com.plumejade.lensouls.attribute.ModAttributes.MAX_STAMINA_BONUS, ID_MAX_STAMINA, maxStaminaBonus, AttributeModifier.Operation.ADD_VALUE, desired);
        applyAttr(player, com.plumejade.lensouls.attribute.ModAttributes.STAMINA_REGEN_BONUS, ID_STAMINA_REGEN, staminaRegenBonus, AttributeModifier.Operation.ADD_VALUE, desired);
        applyAttr(player, com.plumejade.lensouls.attribute.ModAttributes.RONIN_CHARGE_SPEED, ID_RONIN_CHARGE, roninCharge, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, desired);
        applyAttr(player, com.plumejade.lensouls.attribute.ModAttributes.RONIN_PERFECT_MULT, ID_RONIN_PERFECT, roninPerfect, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, desired);
        applyAttr(player, com.plumejade.lensouls.attribute.ModAttributes.RONIN_SPEED_DAMAGE, ID_RONIN_SPEED_DMG, roninSpeedDmg, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, desired);
        applyAttr(player, com.plumejade.lensouls.attribute.ModAttributes.RONIN_STANCE_COST, ID_RONIN_STANCE_COST, roninStanceCost, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, desired);
        applyAttr(player, com.plumejade.lensouls.attribute.ModAttributes.GY_CONSTRUCT_DAMAGE, ID_GY_CONSTRUCT_DMG, gyConstructDmg, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, desired);
        applyAttr(player, com.plumejade.lensouls.attribute.ModAttributes.GY_SHIELD_CAPACITY, ID_GY_SHIELD_CAP, gyShieldCap, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, desired);
        applyAttr(player, com.plumejade.lensouls.attribute.ModAttributes.GY_SHIELD_COOLDOWN, ID_GY_SHIELD_CD, gyShieldCd, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, desired);
        applyAttr(player, com.plumejade.lensouls.attribute.ModAttributes.PHANTOM_DURATION, ID_PHANTOM_DUR, phantomDur, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, desired);
        applyAttr(player, com.plumejade.lensouls.attribute.ModAttributes.PHANTOM_COOLDOWN, ID_PHANTOM_CD, phantomCd, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, desired);
        applyAttr(player, com.plumejade.lensouls.attribute.ModAttributes.PHANTOM_MAX_ACTIVE, ID_PHANTOM_MAX_ACTIVE, phantomMaxActive, AttributeModifier.Operation.ADD_VALUE, desired);
        applyAttr(player, com.plumejade.lensouls.attribute.ModAttributes.PHANTOM_AOE_MULT, ID_PHANTOM_AOE_MULT, phantomAoeMult, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, desired);
        applyAttr(player, com.plumejade.lensouls.attribute.ModAttributes.PHANTOM_ELEM_BONUS, ID_PHANTOM_ELEM_BONUS, phantomElemBonus, AttributeModifier.Operation.ADD_VALUE, desired);
        applyAttr(player, com.plumejade.lensouls.attribute.ModAttributes.PHANTOM_PANEL_RATIO, ID_PHANTOM_PANEL_RATIO, phantomPanelRatio, AttributeModifier.Operation.ADD_VALUE, desired);
        applyAttr(player, com.plumejade.lensouls.attribute.ModAttributes.SWITCH_SKILL_DAMAGE, ID_SWITCH_SKILL_DMG, switchSkillDmg, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, desired);
        applyAttr(player, com.plumejade.lensouls.attribute.ModAttributes.SWITCH_RED_DURATION, ID_SWITCH_RED_DUR, switchRedDur, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, desired);
        applyAttr(player, com.plumejade.lensouls.attribute.ModAttributes.SWITCH_PARRY_BONUS, ID_SWITCH_PARRY, switchParry, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, desired);
        applyAttr(player, com.plumejade.lensouls.attribute.ModAttributes.DG_DAMAGE, ID_DG_DMG, dgDmg, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, desired);
        applyAttr(player, com.plumejade.lensouls.attribute.ModAttributes.DG_FIRE_RATE, ID_DG_FIRE_RATE, dgFireRate, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, desired);
        applyAttr(player, com.plumejade.lensouls.attribute.ModAttributes.DG_AMMO_REGEN, ID_DG_AMMO_REGEN, dgAmmoRegen, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, desired);
        // 动态第三方/通用属性（如 irons_artifice:*）：缺失模组时静默跳过
        for (Map.Entry<DynamicAttrKey, Double> e : dynamicAttrs.entrySet()) {
            double val = e.getValue();
            if (val == 0.0) continue;
            DynamicAttrKey key = e.getKey();
            var holderOpt = BuiltInRegistries.ATTRIBUTE.getHolder(key.attrId());
            if (holderOpt.isEmpty()) continue;
            ResourceLocation modId = ResourceLocation.fromNamespaceAndPath("lensouls",
                    "set_dyn_" + key.attrId().getNamespace() + "_" + key.attrId().getPath()
                            + "_" + key.op().getSerializedName());
            applyAttr(player, holderOpt.get(), modId, val, key.op(), desired);
        }
        // 移速乘区：amount = 乘数 - 1（x1.7 → +70% 的乘法层）
        applyAttr(player, net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED, ID_SPEED_MULT,
                speedMult - 1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, desired);
        reconcile(player, desired);

        // 活性加成并入活性层（不再自己 addEffect 灌注）：
        // 变成「我们自己那份」的加项，与 ③ 的 boost 并列 ⇒ 同一元素出现第二来源时不会互相每 tick 抢写。
        int[] setBonus = elems.isEmpty() ? null : new int[4];
        for (ElementActivity ea : elems) {
            int idx = infusionIndex(ea.el());
            if (idx < 0) continue;
            setBonus[idx] = Math.max(setBonus[idx], ea.lvl() + infusionBoost);
        }
        com.plumejade.lensouls.handler.ElementActivityMath.setSetBonus(player, setBonus);
        for (String env : envs) {
            if (!"flight".equals(env)) applyEnv(player, env);
        }

        boolean wantFly = envs.contains("flight");
        boolean hadFly = player.getPersistentData().getBoolean("lensouls:set_flight");
        if (wantFly) {
            if (!com.plumejade.lensouls.wenjing.entity.WenJingEntity.isFlightSuppressed(player)
                    && !player.getAbilities().mayfly) {
                player.getAbilities().mayfly = true;
                player.onUpdateAbilities();
            }
        } else if (hadFly) {
            player.getPersistentData().remove(com.plumejade.lensouls.wenjing.entity.WenJingEntity.TAG_RESTORE_MAYFLY);
            player.getAbilities().mayfly = false;
            player.getAbilities().flying = false;
            player.onUpdateAbilities();
        }
        player.getPersistentData().putBoolean("lensouls:set_flight", wantFly);

        ListTag conv = new ListTag();
        if (!convertTo.isEmpty() || !convertHeal.isEmpty() || !convertBuff.isEmpty()) {
            Set<String> convertFroms = new LinkedHashSet<>();
            convertFroms.addAll(convertTo.keySet());
            convertFroms.addAll(convertHeal.keySet());
            convertFroms.addAll(convertBuff.keySet());
            for (String from : convertFroms) {
                double[] buff = convertBuff.get(from);
                conv.add(StringTag.valueOf(from + "|" + convertTo.getOrDefault(from, "")
                        + "|" + convertHeal.getOrDefault(from, 0.0)
                        + "|" + (buff == null ? 1.0 : buff[0]) + "|" + (buff == null ? 0 : (int) buff[1])));
            }
        }
        flags.put("convert", conv);
        if (!mutators.isEmpty()) {
            ListTag mutTag = new ListTag();
            for (String m : mutators) mutTag.add(StringTag.valueOf(m));
            flags.put("mutators", mutTag);
        }
        if (!waivedEntities.isEmpty()) {
            ListTag wTag = new ListTag();
            for (String w : waivedEntities) wTag.add(StringTag.valueOf(w));
            flags.put("waived", wTag);
        }
        player.getPersistentData().put(FLAGS, flags);

        CompoundTag onhit = new CompoundTag();
        ListTag list = new ListTag();
        for (String s : onHit) list.add(StringTag.valueOf(s));
        onhit.put("list", list);
        player.getPersistentData().put(ONHIT, onhit);

        // 不死图腾：可循环充能（cd 过后回满，无 cd 则常满）
        CompoundTag dr = player.getPersistentData().getCompound(DEATH);
        if (deathCharges <= 0) {
            dr.putInt("max", 0);
            dr.putInt("charges", 0);
        } else {
            int max = deathCharges;
            int charges = dr.contains("charges") ? dr.getInt("charges") : 0;
            int curMax = dr.contains("max") ? dr.getInt("max") : 0;
            long last = dr.contains("last") ? dr.getLong("last") : 0;
            long now = player.level().getGameTime();
            if (max != curMax) {
                dr.putInt("max", max);
                charges = max;
            } else if (charges < max && (deathCd == 0 || (last != 0 && now - last >= deathCd))) {
                charges = max;
            }
            dr.putInt("charges", charges);
        }
        dr.putInt("cd", deathCd);
        player.getPersistentData().put(DEATH, dr);
        if (empty) {
            LAST_PLAN_EMPTY.add(pid);
        }
    }

    /** 条件求值：night/day/water/fire/flying/armor_gt:N/hp_gt:N/has_eff:<id> */
    private static boolean condMet(Fields condition, ServerPlayer p) {
        String[] kv = condition.tokens;
        switch (kv[0]) {
            case "night" -> { long t = p.level().getDayTime() % 24000; return t >= 12542 && t <= 23458; }
            case "day" -> { long t = p.level().getDayTime() % 24000; return t < 12542 || t > 23458; }
            case "water" -> { return p.isEyeInFluid(FluidTags.WATER) || p.isInWater(); }
            case "fire" -> { return p.isOnFire(); }
            case "flying" -> { return p.getAbilities().flying; }
            case "armor_gt" -> { return kv.length > 1 && p.getArmorValue() > condition.integer(1); }
            case "hp_gt" -> { return kv.length > 1 && p.getHealth() > condition.decimal(1); }
            case "has_eff" -> {
                if (kv.length <= 1) return false;
                ResourceLocation rl = ResourceLocation.tryParse(kv[1]);
                if (rl == null) return false;
                var holder = BuiltInRegistries.MOB_EFFECT.getHolder(rl);
                return holder.isPresent() && p.hasEffect(holder.get());
            }
            default -> { return false; }
        }
    }

    private static AttributeModifier.Operation parseDynamicOp(ResourceLocation attrId, String opStr) {
        if (opStr != null && !opStr.isEmpty()) {
            return switch (opStr.toLowerCase(Locale.ROOT)) {
                case "add", "add_value" -> AttributeModifier.Operation.ADD_VALUE;
                case "multiply_total", "add_multiplied_total" -> AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL;
                default -> AttributeModifier.Operation.ADD_MULTIPLIED_BASE;
            };
        }
        if ("irons_artifice".equals(attrId.getNamespace())
                && IRON_DEFAULT_ADD_VALUE_PATHS.contains(attrId.getPath())) {
            return AttributeModifier.Operation.ADD_VALUE;
        }
        return AttributeModifier.Operation.ADD_MULTIPLIED_BASE;
    }

    private static void applyAttr(Player player, Holder<Attribute> attr, ResourceLocation id, double value,
                                   AttributeModifier.Operation op, Map<ResourceLocation, Holder<Attribute>> desired) {
        if (value == 0) return;
        AttributeInstance ai = player.getAttribute(attr);
        if (ai == null) return;
        AttributeModifier current = ai.getModifier(id);
        if (current == null || current.operation() != op || Double.compare(current.amount(), value) != 0) {
            ai.addOrUpdateTransientModifier(new AttributeModifier(id, value, op));
        }
        desired.put(id, attr);
    }

    private static void reconcile(Player player, Map<ResourceLocation, Holder<Attribute>> desired) {
        Map<ResourceLocation, Holder<Attribute>> prev = APPLIED.getOrDefault(player.getUUID(), Map.of());
        if (!prev.isEmpty()) {
            for (Map.Entry<ResourceLocation, Holder<Attribute>> entry : prev.entrySet()) {
                if (!desired.containsKey(entry.getKey())) {
                    AttributeInstance ai = player.getAttribute(entry.getValue());
                    if (ai != null) ai.removeModifier(entry.getKey());
                }
            }
        }
        if (desired.isEmpty()) {
            if (!prev.isEmpty()) APPLIED.remove(player.getUUID());
        } else if (!desired.equals(prev)) {
            APPLIED.put(player.getUUID(), desired);
        }
    }

    /** 元素 → 活性层下标（与 ElementActivityMath.INFUSIONS 对齐）；−1 = 该元素不提供活性 */
    private static int infusionIndex(ElementDamage el) {
        return switch (el) {
            case FIRE -> 0;
            case WATER -> 1;
            case EARTH -> 2;
            case ENDER -> 3;
            default -> -1;
        };
    }

    private static void applyEnv(Player player, String kind) {
        switch (kind) {
            case "water_breath" -> refreshEffect(player, MobEffects.WATER_BREATHING, 0);
            case "swim" -> refreshEffect(player, MobEffects.DOLPHINS_GRACE, 0);
            case "dark_invis" -> refreshEffect(player, MobEffects.INVISIBILITY, 0);
        }
    }

    private static void refreshEffect(Player player, Holder<MobEffect> effect, int amp) {
        var inst = player.getEffect(effect);
        if (inst == null || inst.getDuration() < 100) {
            player.addEffect(new MobEffectInstance(effect, 300, amp, false, false, true));
        }
    }

    /** 玩家是否激活 {@code phantom_phase2_sync}（同源二阶段觉醒）。 */
    public static boolean hasPhantomPhase2Sync(ServerPlayer player) {
        return player != null && player.getPersistentData().getCompound(FLAGS).getBoolean("phantom_phase2_sync");
    }

    /** 玩家当前的 {@code phantom_taunt} 嘲讽持续 tick（0=未激活）。 */
    public static int getPhantomTauntTicks(ServerPlayer player) {
        return player != null ? player.getPersistentData().getCompound(FLAGS).getInt("phantom_taunt") : 0;
    }

    public static boolean hasPhantomInheritDot(ServerPlayer player) {
        return player != null && player.getPersistentData().getCompound(FLAGS).getBoolean("phantom_inherit_dot");
    }

    public static boolean hasPhantomInheritSuppress(ServerPlayer player) {
        return player != null && player.getPersistentData().getCompound(FLAGS).getBoolean("phantom_inherit_suppress");
    }

    public static boolean hasPhantomInheritBarrage(ServerPlayer player) {
        return player != null && player.getPersistentData().getCompound(FLAGS).getBoolean("phantom_inherit_barrage");
    }

    public static boolean hasPhantomInheritPen(ServerPlayer player) {
        return player != null && player.getPersistentData().getCompound(FLAGS).getBoolean("phantom_inherit_pen");
    }

    private static void applyPhantomHitCdr(ServerPlayer player, LivingEntity target) {
        CompoundTag flags = player.getPersistentData().getCompound(FLAGS);
        float cdrSec = flags.getFloat("phantom_hit_cdr");
        if (cdrSec <= 0f) return;
        long now = player.level().getGameTime();
        Long last = PHANTOM_CDR_LAST_TICK.get(player.getUUID());
        if (last != null && now - last < 20L) return;
        if (!com.plumejade.lensouls.entity.BossPhantomManager.getInstance()
                .isAnyPhantomTargeting(player.getUUID(), target)) {
            return;
        }
        PHANTOM_CDR_LAST_TICK.put(player.getUUID(), now);
        long reduceTicks = Math.max(1L, Math.round(cdrSec * 20.0));
        com.plumejade.lensouls.timer.TimerService.getInstance()
                .reducePrefix(player.getUUID(), "soul_item_", reduceTicks);
        // 同步缩减背包镜魂物品与转换器中的持久化冷却
        reduceSoulStackCooldowns(player, reduceTicks, now);
    }

    private static void reduceSoulStackCooldowns(ServerPlayer player, long reduceTicks, long now) {
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (st.isEmpty() || !(st.getItem() instanceof com.plumejade.lensouls.item.LensoulItem)) continue;
            var cdComp = st.get(com.plumejade.lensouls.component.ModDataComponents.SOUL_COOLDOWN.get());
            if (cdComp != null && cdComp.remainingTicks(now) > 0) {
                long nextEnd = Math.max(now, cdComp.endTime() - reduceTicks);
                st.set(com.plumejade.lensouls.component.ModDataComponents.SOUL_COOLDOWN.get(),
                        new com.plumejade.lensouls.component.SoulCooldownData(nextEnd, cdComp.duration()));
            }
            var custom = st.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
            if (custom != null) {
                CompoundTag tag = custom.copyTag();
                if (tag.contains("SoulCooldownEnd")) {
                    long end = tag.getLong("SoulCooldownEnd");
                    if (end > now) {
                        tag.putLong("SoulCooldownEnd", Math.max(now, end - reduceTicks));
                        st.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                                net.minecraft.world.item.component.CustomData.of(tag));
                    }
                }
            }
        }
        ItemStack converter = com.plumejade.lensouls.gui.ModMenus.findConverter(player);
        if (!converter.isEmpty()) {
            var custom = converter.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
            if (custom != null) {
                CompoundTag tag = custom.copyTag();
                if (tag.contains("SoulCooldowns", Tag.TAG_COMPOUND)) {
                    CompoundTag cds = tag.getCompound("SoulCooldowns");
                    boolean changed = false;
                    for (String k : cds.getAllKeys()) {
                        CompoundTag entry = cds.getCompound(k);
                        long end = entry.getLong("end");
                        if (end > now) {
                            entry.putLong("end", Math.max(now, end - reduceTicks));
                            cds.put(k, entry);
                            changed = true;
                        }
                    }
                    if (changed) {
                        tag.put("SoulCooldowns", cds);
                        converter.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                                net.minecraft.world.item.component.CustomData.of(tag));
                    }
                }
            }
        }
    }

    // ========== 伤害事件 ==========

    @SubscribeEvent
    public static void onLivingDamage(LivingDamageEvent.Pre event) {
        if (event.getEntity().level().isClientSide()) return;

        // ── 幻灵命中继承玩家特性（抑制/命中减益/弹幕协同，仅激活对应套装词条时触发） ──
        Entity phantomSrc = com.plumejade.lensouls.entity.PhantomDamageHandler.resolvePhantomEntity(event.getSource());
        if (phantomSrc != null
                && !(event.getEntity() instanceof Player)
                && !com.plumejade.lensouls.entity.PhantomDamageHandler.isPhantomEntity(event.getEntity())) {
            ServerPlayer owner = com.plumejade.lensouls.entity.PhantomDamageHandler.resolveOwnerPlayer(event.getSource());
            if (owner != null) {
                LivingEntity target = event.getEntity();
                long now = target.level().getGameTime();
                if (hasPhantomInheritSuppress(owner)) {
                    String skey = owner.getUUID() + "|" + target.getId();
                    Long lastSup = PHANTOM_SUPPRESS_ICD.get(skey);
                    if (lastSup == null || now - lastSup >= 10L || now < lastSup) {
                        PHANTOM_SUPPRESS_ICD.put(skey, now);
                        GearCache cache = gearCache(owner);
                        cache.resolveElements();
                        applyGenericSuppress(owner, target, cache.suppression, 1.0f);
                        applySetOnHit(owner, target, 1.0f);
                    }
                }
                if (hasPhantomInheritBarrage(owner)) {
                    Long lastBar = PHANTOM_BARRAGE_ICD.get(owner.getUUID());
                    if (lastBar == null || now - lastBar >= 30L || now < lastBar) {
                        PHANTOM_BARRAGE_ICD.put(owner.getUUID(), now);
                        BossPhotoProjHelper.triggerPhantomBarrage(owner, target);
                    }
                }
            }
        }

        // ── 玩家造成伤害（排除幻灵直接攻击/入场冲击波） ──
        if (event.getSource().getEntity() instanceof ServerPlayer player
                && !com.plumejade.lensouls.entity.PhantomDamageHandler.isPhantomSource(event.getSource().getDirectEntity())) {
            LivingEntity target = event.getEntity();
            boolean isRanged = com.plumejade.lensouls.damage.RangedAttackHelper.isRanged(event.getSource());
            float procCoeff = com.plumejade.lensouls.combat.ProcCoefficientHelper.compute(player, isRanged);
            GearCache cache = gearCache(player);
            cache.resolveElements();
            applyGenericSuppress(player, target, cache.suppression, procCoeff);
            applySetOnHit(player, target, procCoeff);
            applySetDealtDamage(player, target, event);
            applyPhantomHitCdr(player, target);
        }

        // ── 玩家受到伤害 ──
        if (event.getEntity() instanceof ServerPlayer player) {
            applySetTakenDamage(player, event);
        }
    }

    /** 通用元素抑制（组件驱动）：按去重装备实体统计各元素等级，玩家攻击时每种元素独立 3% × Proc 归一化概率施加抑制 */
    private static void applyGenericSuppress(ServerPlayer player, LivingEntity target,
                                             Map<ElementDamage, Integer> levels, float procCoeff) {
        if (levels.isEmpty()) return;
        float chance = Math.min(1.0f, 0.03f * procCoeff);
        for (Map.Entry<ElementDamage, Integer> e : levels.entrySet()) {
            if (player.level().random.nextFloat() >= chance) continue;
            Holder<MobEffect> sup = switch (e.getKey()) {
                case FIRE -> ModEffects.SUPPRESS_FIRE;
                case WATER -> ModEffects.SUPPRESS_WATER;
                case EARTH -> ModEffects.SUPPRESS_EARTH;
                case ENDER -> ModEffects.SUPPRESS_ENDER;
                default -> null;
            };
            if (sup == null) continue;
            // 非玩家被抑制时播「对焦收束」法印（1.8.74 随 FilterAppliedFxHandler 一起被删的那套）；
            // 玩家被抑制不播 —— 用户 2026-11-20 裁定。
            boolean applied = target.addEffect(new MobEffectInstance(sup, 100, Math.max(0, e.getValue() - 1), false, true, true));
            if (applied && !(target instanceof net.minecraft.world.entity.player.Player)) {
                com.plumejade.lensouls.handler.FilterAppliedFx.broadcastSuppress(target, sup.value().getColor());
            }
        }
    }

    private static void applySetOnHit(ServerPlayer player, LivingEntity target, float procCoeff) {
        CompoundTag onhit = player.getPersistentData().getCompound(ONHIT);
        if (!onhit.contains("list", Tag.TAG_LIST)) return;
        ListTag list = onhit.getList("list", Tag.TAG_STRING);
        // NBT 决定当前生效的词条与次序，只复用和原字符串完全相同的解析结果。
        PlanCache cached = PLAN_CACHE.get(player.getUUID());
        for (int i = 0; i < list.size(); i++) {
            String row = list.getString(i);
            Fields fields = cached == null ? null : cached.plan().hitRules().get(row);
            if (fields == null) fields = new Fields(row);
            String[] p = fields.tokens;
            if (p.length < 1) continue;
            if ("on_hit_effect".equals(p[0]) && p.length >= 5) {
                float prob = Math.min(1.0f, fields.scalar(2) * procCoeff);
                if (player.level().random.nextFloat() >= prob) continue;
                Holder<MobEffect> effect = onHitEffect(p[1]);
                if (effect == null) continue;
                int dur = fields.integer(3);
                int amp = fields.integer(4);
                target.addEffect(new MobEffectInstance(effect, dur, amp, false, false, true));
            } else if ("on_hit_suppress".equals(p[0]) && p.length >= 4) {
                float prob = Math.min(1.0f, fields.scalar(2) * procCoeff);
                if (player.level().random.nextFloat() >= prob) continue;
                ElementDamage el = ElementDamage.byName(p[1]);
                Holder<MobEffect> sup = switch (el) {
                    case FIRE -> ModEffects.SUPPRESS_FIRE;
                    case WATER -> ModEffects.SUPPRESS_WATER;
                    case EARTH -> ModEffects.SUPPRESS_EARTH;
                    case ENDER -> ModEffects.SUPPRESS_ENDER;
                    default -> null;
                };
                if (sup == null) continue;
                int dur = fields.integer(3);
                // 同上：非玩家播法印，玩家不播。
                boolean applied = target.addEffect(new MobEffectInstance(sup, dur, 0, false, true, true));
                if (applied && !(target instanceof net.minecraft.world.entity.player.Player)) {
                    com.plumejade.lensouls.handler.FilterAppliedFx.broadcastSuppress(target, sup.value().getColor());
                }
            }
        }
    }

    private static Holder<MobEffect> onHitEffect(String name) {
        return switch (name) {
            case "slow" -> MobEffects.MOVEMENT_SLOWDOWN;
            case "poison" -> MobEffects.POISON;
            case "wither" -> MobEffects.WITHER;
            case "weak" -> MobEffects.WEAKNESS;
            case "blind" -> MobEffects.BLINDNESS;
            case "freeze" -> MobEffects.MOVEMENT_SLOWDOWN;
            default -> null;
        };
    }

    private static void applySetDealtDamage(ServerPlayer player, LivingEntity target, LivingDamageEvent.Pre event) {
        CompoundTag flags = player.getPersistentData().getCompound(FLAGS);

        // 人灵合击：场上有自家幻灵存活时，召唤者自身伤害加成
        float ownerBonus = flags.getFloat("phantom_owner_dmg");
        if (ownerBonus > 0f && com.plumejade.lensouls.entity.BossPhantomManager.getInstance()
                .countActiveForPlayer(player.getUUID()) > 0) {
            event.setNewDamage(event.getNewDamage() * (1.0f + ownerBonus));
        }

        // 转化类：转化后限时增伤（独立根键，不与每 tick 重写的 FLAGS 冲突）
        var pd = player.getPersistentData();
        long until = pd.getLong(CONVERT_DMG_UNTIL);
        if (until > 0 && player.level().getGameTime() < until) {
            float mult = pd.getFloat(CONVERT_DMG_MULT);
            if (mult > 1.0f) event.setNewDamage(event.getNewDamage() * mult);
        } else if (until != 0) {
            pd.remove(CONVERT_DMG_UNTIL);
            pd.remove(CONVERT_DMG_MULT);
        }

        // 玩家造成的 火焰/冰冻/凋零/中毒 伤害加成
        var source = event.getSource();
        for (String key : flags.getAllKeys()) {
            if (!key.startsWith("dmg_element_")) continue;
            String kind = key.substring("dmg_element_".length());
            if (!matchesElementDamage(kind, source, target)) continue;
            event.setNewDamage(event.getNewDamage() * flags.getFloat(key));
        }

        for (String key : flags.getAllKeys()) {
            if (!key.startsWith("dmg_mod_")) continue;
            String setId = key.substring("dmg_mod_".length());
            if (setId.equals("boss_barrage")) {
                if (target.getMaxHealth() < 200.0f) continue;
            } else if (!PhotoSetRegistry.isInSet(target, setId)) {
                continue;
            }
            float mult = Float.parseFloat(flags.getString(key));
            event.setNewDamage(event.getNewDamage() * mult);
        }
    }

    /**
     * 判定某次伤害是否属于「火焰 / 冰冻 / 凋零 / 中毒」四类。
     * <p>
     * 原版的中毒跳伤用的是 {@code magic} 伤害类型，无法只用类型区分，因此
     * 「中毒」额外要求目标身上有中毒效果；「凋零」同理兼容凋零效果。
     */
    private static boolean matchesElementDamage(String kind, net.minecraft.world.damagesource.DamageSource source, LivingEntity target) {
        return switch (kind) {
            case "fire" -> source.is(DamageTypeTags.IS_FIRE);
            case "freeze" -> source.is(DamageTypes.FREEZE);
            case "wither" -> source.is(DamageTypes.WITHER) || source.is(DamageTypes.WITHER_SKULL)
                    || target.hasEffect(MobEffects.WITHER);
            case "poison" -> source.is(DamageTypes.MAGIC) && target.hasEffect(MobEffects.POISON);
            default -> false;
        };
    }

    /**
     * 套装元素 DoT 增伤乘数（无对应套装效果时为 1.0）。由 {@code SoulDotHandler} 结算每跳时读取。
     */
    public static float getDotMultiplier(ServerPlayer player, ElementDamage element) {
        if (player == null || element == null) return 1.0f;
        CompoundTag flags = player.getPersistentData().getCompound(FLAGS);
        String key = "dot_mult_" + element.getSerializedName();
        if (!flags.contains(key)) return 1.0f;
        float mult = flags.getFloat(key);
        return mult <= 0.0f ? 1.0f : mult;
    }

    private static void applySetTakenDamage(ServerPlayer player, LivingDamageEvent.Pre event) {
        CompoundTag flags = player.getPersistentData().getCompound(FLAGS);

        // 闪避（photo 固有 + 套装效果均通过 DODGE_CHANCE 属性叠加，封顶 90%）
        var dodgeAttr = player.getAttribute(com.plumejade.lensouls.attribute.ModAttributes.DODGE_CHANCE);
        if (dodgeAttr != null) {
            float dodge = (float) Math.min(0.9, dodgeAttr.getValue());
            if (dodge > 0 && player.level().random.nextFloat() < dodge) {
                event.setNewDamage(0f);
                return;
            }
        }

        var src = event.getSource();
        if (flags.getBoolean("immune_explosion") && src.is(DamageTypeTags.IS_EXPLOSION)) {
            event.setNewDamage(0f);
            return;
        }
        if (flags.getBoolean("immune_projectile") && src.is(DamageTypeTags.IS_PROJECTILE)) {
            event.setNewDamage(0f);
            return;
        }
        if (flags.getBoolean("immune_fall") && src.is(DamageTypes.FALL)) {
            event.setNewDamage(0f);
            return;
        }
        if (flags.getBoolean("immune_fire") && (src.is(DamageTypes.ON_FIRE) || src.is(DamageTypes.IN_FIRE))) {
            event.setNewDamage(0f);
            return;
        }

        for (String key : flags.getAllKeys()) {
            if (!key.startsWith("dmg_taken_")) continue;
            String setId = key.substring("dmg_taken_".length());
            if (setId.equals("boss_barrage")) {
                if (event.getEntity().getMaxHealth() < 200.0f) continue;
            } else if (!PhotoSetRegistry.isInSet(event.getEntity(), setId)) {
                continue;
            }
            float mult = Float.parseFloat(flags.getString(key));
            event.setNewDamage(event.getNewDamage() * mult);
        }
    }

    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.HIGH)
    public static void onEffectApplicable(MobEffectEvent.Applicable event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var inst = event.getEffectInstance();
        if (inst == null) return;
        String effectId = BuiltInRegistries.MOB_EFFECT.getKey(inst.getEffect().value()).toString();
        CompoundTag flags = player.getPersistentData().getCompound(FLAGS);
        // 零冲突铁律 1：优先判定 convert_eff 转化，再判免疫，确保转化永不被自身免疫吞掉
        if (flags.contains("convert", Tag.TAG_LIST)) {
            ListTag conv = flags.getList("convert", Tag.TAG_STRING);
            for (int i = 0; i < conv.size(); i++) {
                String row = conv.getString(i);
                if (!row.startsWith(effectId) || row.indexOf('|') != effectId.length()) continue;
                String[] kv = row.split("\\|", -1);
                if (kv.length < 5) continue;

                event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);

                Holder<MobEffect> to = convEffect(kv[1]);
                if (to != null) {
                    player.addEffect(new MobEffectInstance(to, inst.getDuration(), inst.getAmplifier(),
                            inst.isAmbient(), inst.isVisible(), inst.showIcon()));
                }
                try {
                    double heal = Double.parseDouble(kv[2]);
                    if (heal > 0) player.heal((float) heal);
                } catch (NumberFormatException ignored) {}
                try {
                    double mult = Double.parseDouble(kv[3]);
                    int seconds = Integer.parseInt(kv[4]);
                    if (mult > 1.0 && seconds > 0) {
                        var pd = player.getPersistentData();
                        pd.putFloat(CONVERT_DMG_MULT, (float) mult);
                        pd.putLong(CONVERT_DMG_UNTIL, player.level().getGameTime() + seconds * 20L);
                    }
                } catch (NumberFormatException ignored) {}
                return;
            }
        }
        if (flags.getBoolean("immune_poison") && effectId.equals("minecraft:poison")) {
            event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
            return;
        } else if (flags.getBoolean("immune_wither") && effectId.equals("minecraft:wither")) {
            event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
            return;
        }
    }

    /** 效果名 → MobEffect（用于 convert_eff 目标） */
    private static Holder<MobEffect> convEffect(String name) {
        return switch (name) {
            case "healing" -> MobEffects.REGENERATION;
            case "speed" -> MobEffects.MOVEMENT_SPEED;
            case "strength" -> MobEffects.DAMAGE_BOOST;
            case "fire_resist" -> MobEffects.FIRE_RESISTANCE;
            case "invis" -> MobEffects.INVISIBILITY;
            case "jump" -> MobEffects.JUMP;
            case "night_vision" -> MobEffects.NIGHT_VISION;
            case "resistance" -> MobEffects.DAMAGE_RESISTANCE;
            case "water_breath" -> MobEffects.WATER_BREATHING;
            case "haste" -> MobEffects.DIG_SPEED;
            case "slow" -> MobEffects.MOVEMENT_SLOWDOWN;
            case "weak" -> MobEffects.WEAKNESS;
            case "blind" -> MobEffects.BLINDNESS;
            case "poison" -> MobEffects.POISON;
            case "wither" -> MobEffects.WITHER;
            default -> null;
        };
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.isCreative() || player.isSpectator()) return;
        CompoundTag dr = player.getPersistentData().getCompound(DEATH);
        int max = dr.contains("max") ? dr.getInt("max") : 0;
        int charges = dr.contains("charges") ? dr.getInt("charges") : 0;
        int cd = dr.contains("cd") ? dr.getInt("cd") : 0;
        if (max <= 0 || charges <= 0) return;

        long last = dr.contains("last") ? dr.getLong("last") : 0;
        long now = player.level().getGameTime();
        if (last != 0 && now - last < cd) return;

        dr.putInt("charges", charges - 1);
        dr.putLong("last", now);
        player.getPersistentData().put(DEATH, dr);

        player.setHealth(player.getMaxHealth());
        player.removeAllEffects();
        event.setCanceled(true);
    }
}


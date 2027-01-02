package com.plumejade.lensouls.attribute;

import com.plumejade.lensouls.LenSouls;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

/**
 * 照片饰品自定义属性。
 * <p>
 * 每个元素一个"弱点"属性，值 = 佩戴照片提供的该元素弱点系数（加法），
 * 供 {@code DamageHandler} 在元素追伤结算时读取（受伤时只读属性，避免遍历照片查询）。
 * 通过 {@link EntityAttributeModificationEvent} 添加到玩家实体。
 */
public class ModAttributes {

    public static final DeferredRegister<Attribute> ATTRIBUTES =
            DeferredRegister.create(Registries.ATTRIBUTE, LenSouls.MODID);

    public static final DeferredHolder<Attribute, Attribute> FIRE_WEAKNESS =
            register("fire_weakness");
    public static final DeferredHolder<Attribute, Attribute> WATER_WEAKNESS =
            register("water_weakness");
    public static final DeferredHolder<Attribute, Attribute> EARTH_WEAKNESS =
            register("earth_weakness");
    public static final DeferredHolder<Attribute, Attribute> ENDER_WEAKNESS =
            register("ender_weakness");

    /** 闪避率：照片固有 + 套装效果均通过 ADD_VALUE 修饰符叠加，伤害处理时读取属性值掷骰 */
    public static final DeferredHolder<Attribute, Attribute> DODGE_CHANCE =
            register("dodge_chance", 0.0, 0.0, 1.0);

    /**
     * 命中率：玩家造成伤害的概率。默认 100%，上限 100%。
     * <p>
     * 基值为 1.0 且照片用 {@link net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation#ADD_MULTIPLIED_BASE}
     * 加减（如 -0.24 表示 -24%）：这样 Curios/原版属性行会原生渲染成百分比
     * （{@code 命中率 -24%}），无需自定义 tooltip 格式。
     * <p>
     * 语义上以「惩罚」为主、其余照片给正向加成用于抵扣：弹幕类照片 -24%，
     * 小白/唤魔者 -6%，其余按功能性弱强给 +7%~+14%（越弱给越多）。
     * 因上限为 100%，单独佩戴正向照片不会超过 100%，其价值体现在抵扣惩罚。
     */
    public static final DeferredHolder<Attribute, Attribute> HIT_CHANCE =
            register("hit_chance", 1.0, 0.0, 1.0);

    // ── 流派与构筑核心属性（照片 / 套装 / 装备统一挂载） ──

    /** 物理护甲穿透（0..0.85，按比例忽视目标护甲） */
    public static final DeferredHolder<Attribute, Attribute> ARMOR_PEN =
            register("armor_pen", 0.0, 0.0, 0.85);
    /** 非物理韧性穿透（0..0.85，按比例忽视目标韧性） */
    public static final DeferredHolder<Attribute, Attribute> TOUGHNESS_PEN =
            register("toughness_pen", 0.0, 0.0, 0.85);
    /** 单次削韧伤害加成（无玩法硬上限，主要由 4 张核心 BOSS 照片提供，加算到削韧点数） */
    public static final DeferredHolder<Attribute, Attribute> TOUGHNESS_HITS_BONUS =
            register("toughness_hits_bonus", 0.0, -10.0, 100.0);
    /** 破韧定身时长倍率（基础 1.0，无玩法硬上限，主要由 4 张核心 BOSS 照片提供） */
    public static final DeferredHolder<Attribute, Attribute> TOUGHNESS_STUN_BONUS =
            register("toughness_stun_bonus", 1.0, 0.1, 10.0);
    /** 削韧白霸体间隔倍率（基础 1.0，越小越短，主要由 4 张核心 BOSS 照片提供） */
    public static final DeferredHolder<Attribute, Attribute> TOUGHNESS_INTERVAL_MULT =
            register("toughness_interval_mult", 1.0, 0.1, 5.0);
    /** 单次攻击最大弹幕并发数（默认 1，上限 6） */
    public static final DeferredHolder<Attribute, Attribute> BARRAGE_SLOTS =
            register("barrage_slots", 1.0, 1.0, 6.0);
    /** 弹幕精力消耗倍率（默认 1.0，最低 0.25） */
    public static final DeferredHolder<Attribute, Attribute> BARRAGE_STAMINA_COST =
            register("barrage_stamina_cost", 1.0, 0.25, 2.0);
    /** 弹幕伤害倍率（默认 1.0） */
    public static final DeferredHolder<Attribute, Attribute> BARRAGE_DAMAGE =
            register("barrage_damage", 1.0, 0.1, 10.0);
    /** 持续伤害倍率（默认 1.0） */
    public static final DeferredHolder<Attribute, Attribute> DOT_DAMAGE =
            register("dot_damage", 1.0, 0.1, 10.0);
    /** 持续伤害跳伤频率倍率（默认 1.0） */
    public static final DeferredHolder<Attribute, Attribute> DOT_TICK_RATE =
            register("dot_tick_rate", 1.0, 0.25, 4.0);
    /** 镜魂幻灵伤害倍率（默认 1.0） */
    public static final DeferredHolder<Attribute, Attribute> PHANTOM_DAMAGE =
            register("phantom_damage", 1.0, 0.1, 10.0);
    /** 虚与实双武器切换技冷却倍率（默认 1.0，最低 0.25） */
    public static final DeferredHolder<Attribute, Attribute> SWITCH_COOLDOWN =
            register("switch_cooldown", 1.0, 0.25, 2.0);
    /** 最大精力额外加成（滑翔伞精力单位，默认 0） */
    public static final DeferredHolder<Attribute, Attribute> MAX_STAMINA_BONUS =
            register("max_stamina_bonus", 0.0, -500.0, 5000.0);
    /** 精力回复额外加成（每秒/滑翔伞精力单位，默认 0） */
    public static final DeferredHolder<Attribute, Attribute> STAMINA_REGEN_BONUS =
            register("stamina_regen_bonus", 0.0, -100.0, 500.0);

    // ── 浪人剑技专属照片词条属性 ──

    /** 浪人剑技蓄力/疾行加速倍率（默认 1.0） */
    public static final DeferredHolder<Attribute, Attribute> RONIN_CHARGE_SPEED =
            register("ronin_charge_speed", 1.0, 0.25, 4.0);
    /** 浪人剑技力击完美窗伤害倍率（默认 1.0） */
    public static final DeferredHolder<Attribute, Attribute> RONIN_PERFECT_MULT =
            register("ronin_perfect_mult", 1.0, 0.5, 3.0);
    /** 浪人剑技迅击移速转伤倍率（默认 1.0） */
    public static final DeferredHolder<Attribute, Attribute> RONIN_SPEED_DAMAGE =
            register("ronin_speed_damage", 1.0, 0.25, 4.0);
    /** 浪人剑技架势精力消耗倍率（默认 1.0，最低 0.25） */
    public static final DeferredHolder<Attribute, Attribute> RONIN_STANCE_COST =
            register("ronin_stance_cost", 1.0, 0.25, 2.0);

    // ── 第三方小流派（gytrinket 无人机 / 护盾）专属属性 ──

    /** gytrinket 构造体（无人机/蜂群/僚机）伤害倍率（默认 1.0） */
    public static final DeferredHolder<Attribute, Attribute> GY_CONSTRUCT_DAMAGE =
            register("gy_construct_damage", 1.0, 0.25, 4.0);
    /** gytrinket 护盾池上限倍率（默认 1.0） */
    public static final DeferredHolder<Attribute, Attribute> GY_SHIELD_CAPACITY =
            register("gy_shield_capacity", 1.0, 0.5, 3.0);
    /** gytrinket 护盾冷却时间倍率（默认 1.0，越小越快） */
    public static final DeferredHolder<Attribute, Attribute> GY_SHIELD_COOLDOWN =
            register("gy_shield_cooldown", 1.0, 0.25, 2.0);

    // ── 镜魂召唤流新增属性 ──

    /** 镜魂幻灵持续时长倍率（默认 1.0） */
    public static final DeferredHolder<Attribute, Attribute> PHANTOM_DURATION =
            register("phantom_duration", 1.0, 0.5, 3.0);
    /** 镜魂冷却倍率（默认 1.0，越小越快） */
    public static final DeferredHolder<Attribute, Attribute> PHANTOM_COOLDOWN =
            register("phantom_cooldown", 1.0, 0.25, 2.0);
    /** 同场最大活跃幻灵数（默认 1，上限 3；>=2 时每多 1 只额外 ×0.85 协同衰减） */
    public static final DeferredHolder<Attribute, Attribute> PHANTOM_MAX_ACTIVE =
            register("phantom_max_active", 1.0, 1.0, 3.0);
    /** 幻灵入场冲击波伤害与范围倍率（范围按开方封顶 1.5x，默认 1.0） */
    public static final DeferredHolder<Attribute, Attribute> PHANTOM_AOE_MULT =
            register("phantom_aoe_mult", 1.0, 0.5, 3.0);
    /** 幻灵继承元素活性时的额外等级加成（默认 0，上限 3） */
    public static final DeferredHolder<Attribute, Attribute> PHANTOM_ELEM_BONUS =
            register("phantom_elem_bonus", 0.0, 0.0, 3.0);
    /** 幻灵继承召唤者攻击面板的比例（默认 0，上限 2.0；仅通过高投入照片/套装堆叠） */
    public static final DeferredHolder<Attribute, Attribute> PHANTOM_PANEL_RATIO =
            register("phantom_panel_ratio", 0.0, 0.0, 2.0);

    // ── 虚与实切换流新增属性 ──

    /** 虚与实切换技伤害倍率（默认 1.0） */
    public static final DeferredHolder<Attribute, Attribute> SWITCH_SKILL_DAMAGE =
            register("switch_skill_damage", 1.0, 0.5, 4.0);
    /** 虚与实红槽增伤窗时长倍率（默认 1.0） */
    public static final DeferredHolder<Attribute, Attribute> SWITCH_RED_DURATION =
            register("switch_red_duration", 1.0, 0.5, 3.0);
    /** 虚与实蓝槽弹反窗口与回血增幅倍率（默认 1.0） */
    public static final DeferredHolder<Attribute, Attribute> SWITCH_PARRY_BONUS =
            register("switch_parry_bonus", 1.0, 0.5, 2.5);

    // ── 次元枪流新增属性 ──

    /** 次元枪子弹伤害倍率（默认 1.0） */
    public static final DeferredHolder<Attribute, Attribute> DG_DAMAGE =
            register("dg_damage", 1.0, 0.5, 4.0);
    /** 次元枪射速与蓄力耗时倍率（默认 1.0，越小越快） */
    public static final DeferredHolder<Attribute, Attribute> DG_FIRE_RATE =
            register("dg_fire_rate", 1.0, 0.35, 2.0);
    /** 次元枪回弹速度倍率（默认 1.0，越大越快） */
    public static final DeferredHolder<Attribute, Attribute> DG_AMMO_REGEN =
            register("dg_ammo_regen", 1.0, 0.5, 4.0);

    private static DeferredHolder<Attribute, Attribute> register(String name) {
        // 默认 1.0：弱点以 ADD_MULTIPLIED_BASE 百分比修饰叠加（0.12 → 显示 +12%），
        // 实际系数 = 属性值 - 1.0
        return ATTRIBUTES.register(name, () ->
                new RangedAttribute("attribute.name.lensouls." + name, 1.0, 0.0, 10.0).setSyncable(true));
    }

    private static DeferredHolder<Attribute, Attribute> register(String name, double base, double min, double max) {
        return ATTRIBUTES.register(name, () ->
                new RangedAttribute("attribute.name.lensouls." + name, base, min, max).setSyncable(true));
    }

    public static void register(IEventBus modEventBus) {
        ATTRIBUTES.register(modEventBus);
        modEventBus.addListener(ModAttributes::onEntityAttributeModification);
    }

    /** 给玩家实体添加元素弱点属性 */
    private static void onEntityAttributeModification(EntityAttributeModificationEvent event) {
        for (DeferredHolder<Attribute, ? extends Attribute> holder : ATTRIBUTES.getEntries()) {
            event.add(EntityType.PLAYER, (Holder<Attribute>) (Holder<?>) holder);
        }
    }
}

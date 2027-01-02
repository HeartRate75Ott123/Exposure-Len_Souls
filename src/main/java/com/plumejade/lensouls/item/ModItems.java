package com.plumejade.lensouls.item;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.ability.AbilityType;
import com.plumejade.lensouls.damage.ElementDamage;
import com.plumejade.lensouls.entity.BossPhantomType;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.EnumMap;
import java.util.Map;

/**
 * 模组物品注册表。
 */
public class ModItems {

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(LenSouls.MODID);

    public static final DeferredItem<Item> COMMISSION_CAMERA = ITEMS.register("commission_camera",
            () -> net.neoforged.fml.ModList.get().isLoaded("exposure_polaroid")
                    ? new com.plumejade.lensouls.flow.CommissionCamera(new Item.Properties().stacksTo(1))
                    : new Item(new Item.Properties().stacksTo(1)));

    public static final DeferredItem<Item> NCORP_DOSSIER = ITEMS.register("ncorp_dossier",
            () -> new com.plumejade.lensouls.flow.SideStarterItem(com.plumejade.lensouls.flow.SideSite.POST, "king.wish1", new Item.Properties().stacksTo(1)));

    public static final DeferredItem<Item> NCORP_ARCHIVE_KEYCARD = ITEMS.register("ncorp_archive_keycard",
            () -> new com.plumejade.lensouls.flow.SideStarterItem(com.plumejade.lensouls.flow.SideSite.ARCHIVE, "a.post", new Item.Properties().stacksTo(1)));

    public static final DeferredItem<Item> NCORP_DISPATCH_ORDER = ITEMS.register("ncorp_dispatch_order",
            () -> new com.plumejade.lensouls.flow.SideStarterItem(com.plumejade.lensouls.flow.SideSite.FIELD, "a.archive", new Item.Properties().stacksTo(1)));

    public static final DeferredItem<Item> FEAST_FLYER = ITEMS.register("feast_flyer",
            () -> new com.plumejade.lensouls.flow.SideStarterItem(com.plumejade.lensouls.flow.SideSite.SHELTER, "king.wish1", new Item.Properties().stacksTo(1)));

    public static final DeferredItem<Item> FEAST_PAWN_RECEIPT = ITEMS.register("feast_pawn_receipt",
            () -> new com.plumejade.lensouls.flow.SideStarterItem(com.plumejade.lensouls.flow.SideSite.SHOP, "b.shelter", new Item.Properties().stacksTo(1)));

    public static final DeferredItem<Item> INVERTED_TEMPLE_FILM = ITEMS.register("inverted_temple_film",
            () -> new com.plumejade.lensouls.flow.SideStarterItem(com.plumejade.lensouls.flow.SideSite.TEMPLE, "b.shop", new Item.Properties().stacksTo(1)));

    // ---- 虚与实（双武器切换本体） ----
    public static final DeferredItem<Item> XU_YU_SHI = ITEMS.register("xu_yu_shi",
            () -> new com.plumejade.lensouls.combat.xuyushi.XuYuShiItem(new Item.Properties().stacksTo(1).fireResistant()));

    // ---- 基础元素镜魂 ----
    public static final DeferredItem<Item> FIRE_SOUL = ITEMS.register("fire_soul",
            () -> new LensoulItem(ElementDamage.FIRE, new Item.Properties().stacksTo(1)));

    public static final DeferredItem<Item> WATER_SOUL = ITEMS.register("water_soul",
            () -> new LensoulItem(ElementDamage.WATER, new Item.Properties().stacksTo(1)));

    public static final DeferredItem<Item> EARTH_SOUL = ITEMS.register("earth_soul",
            () -> new LensoulItem(ElementDamage.EARTH, new Item.Properties().stacksTo(1)));

    public static final DeferredItem<Item> ENDER_SOUL = ITEMS.register("ender_soul",
            () -> new LensoulItem(ElementDamage.ENDER, new Item.Properties().stacksTo(1)));

    // ---- BOSS 专属镜魂（冷却 120 秒，等级对齐星级） ----
    /** 焰魔镜魂（火 — 5星级 → 等级 V） */
    public static final DeferredItem<Item> IGNIS_SOUL = ITEMS.register("ignis_soul",
            () -> new LensoulItem(ElementDamage.FIRE, 3.0f, false, 120, new Item.Properties().stacksTo(1)));

    /** 云筑魔像镜魂（冰/水，攻击减速 — 3星级 → 等级 III） */
    public static final DeferredItem<Item> CLOUD_GOLEM_SOUL = ITEMS.register("cloud_golem_soul",
            () -> new LensoulItem(ElementDamage.WATER, 1.5f, true, 120, new Item.Properties().stacksTo(1)));

    /** 堕落圣骑镜魂（土 — 3星级 → 等级 III） */
    public static final DeferredItem<Item> POSSESSED_PALADIN_SOUL = ITEMS.register("possessed_paladin_soul",
            () -> new LensoulItem(ElementDamage.EARTH, 1.5f, false, 120, new Item.Properties().stacksTo(1)));

    /** 湮灭构造体镜魂（末影 — 5星级 → 等级 V） */
    public static final DeferredItem<Item> OBLITERATOR_SOUL = ITEMS.register("obliterator_soul",
            () -> new LensoulItem(ElementDamage.ENDER, 3.0f, false, 120, new Item.Properties().stacksTo(1)));

    /** 末影守卫镜魂（末影 — 4星级 → 等级 IV） */
    public static final DeferredItem<Item> ENDER_GUARDIAN_SOUL = ITEMS.register("ender_guardian_soul",
            () -> new LensoulItem(ElementDamage.ENDER, 2.0f, false, 120, new Item.Properties().stacksTo(1)));

    /** 下界合金巨兽镜魂（土 — 2星级 → 等级 II） */
    public static final DeferredItem<Item> NETHERITE_MONSTROSITY_SOUL = ITEMS.register("netherite_monstrosity_soul",
            () -> new LensoulItem(ElementDamage.EARTH, 1.2f, false, 120, new Item.Properties().stacksTo(1)));

    // ---- 暮色 BOSS 镜魂 ----
    public static final DeferredItem<Item> HYDRA_SOUL = ITEMS.register("hydra_soul",
            () -> new LensoulItem(ElementDamage.FIRE, 1.0f, false, 120, new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> KNIGHT_PHANTOM_SOUL = ITEMS.register("knight_phantom_soul",
            () -> new LensoulItem(ElementDamage.ENDER, 1.0f, false, 120, new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> ALPHA_YETI_SOUL = ITEMS.register("alpha_yeti_soul",
            () -> new LensoulItem(ElementDamage.WATER, 1.0f, false, 120, new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> NAGA_SOUL = ITEMS.register("naga_soul",
            () -> new LensoulItem(ElementDamage.EARTH, 1.0f, false, 120, new Item.Properties().stacksTo(1)));
    // ---- 传奇怪物 ----
    public static final DeferredItem<Item> LAVA_EATER_SOUL = ITEMS.register("lava_eater_soul",
            () -> new LensoulItem(ElementDamage.FIRE, 1.2f, false, 120, new Item.Properties().stacksTo(1)));
    // ---- 灾变 ----
    public static final DeferredItem<Item> THE_LEVIATHAN_SOUL = ITEMS.register("the_leviathan_soul",
            () -> new LensoulItem(ElementDamage.ENDER, 2.5f, false, 120, new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> SCYLLA_SOUL = ITEMS.register("scylla_soul",
            () -> new LensoulItem(ElementDamage.WATER, 1.8f, false, 120, new Item.Properties().stacksTo(1)));

    /** 全量 73 只 BOSS 镜魂注册映射（含原有 13 只 + 新增 60 只）。 */
    public static final Map<BossPhantomType, DeferredItem<Item>> BOSS_SOULS = new EnumMap<>(BossPhantomType.class);

    static {
        BOSS_SOULS.put(BossPhantomType.IGNIS, IGNIS_SOUL);
        BOSS_SOULS.put(BossPhantomType.CLOUD_GOLEM, CLOUD_GOLEM_SOUL);
        BOSS_SOULS.put(BossPhantomType.POSSESSED_PALADIN, POSSESSED_PALADIN_SOUL);
        BOSS_SOULS.put(BossPhantomType.OBLITERATOR, OBLITERATOR_SOUL);
        BOSS_SOULS.put(BossPhantomType.ENDER_GUARDIAN, ENDER_GUARDIAN_SOUL);
        BOSS_SOULS.put(BossPhantomType.NETHERITE_MONSTROSITY, NETHERITE_MONSTROSITY_SOUL);
        BOSS_SOULS.put(BossPhantomType.HYDRA, HYDRA_SOUL);
        BOSS_SOULS.put(BossPhantomType.KNIGHT_PHANTOM, KNIGHT_PHANTOM_SOUL);
        BOSS_SOULS.put(BossPhantomType.ALPHA_YETI, ALPHA_YETI_SOUL);
        BOSS_SOULS.put(BossPhantomType.NAGA, NAGA_SOUL);
        BOSS_SOULS.put(BossPhantomType.LAVA_EATER, LAVA_EATER_SOUL);
        BOSS_SOULS.put(BossPhantomType.THE_LEVIATHAN, THE_LEVIATHAN_SOUL);
        BOSS_SOULS.put(BossPhantomType.SCYLLA, SCYLLA_SOUL);
        for (BossPhantomType type : BossPhantomType.values()) {
            if (BOSS_SOULS.containsKey(type)) continue;
            final BossPhantomType t = type;
            BOSS_SOULS.put(t, ITEMS.register(t.getItemId(),
                    () -> new LensoulItem(t.getElement(), t.getDamageMultiplier(),
                            t.shouldApplySlowness(), t.getBaseCooldownSeconds(), true,
                            new Item.Properties().stacksTo(1))));
        }
    }

    // ---- 转换器 ----
    public static final DeferredItem<Item> CONVERTER = ITEMS.register("converter",
            () -> new ConverterItem(new Item.Properties().stacksTo(1)));

    // ---- 次元锤（右键打开次元强化界面） ----
    public static final DeferredItem<Item> DIMENSIONAL_HAMMER = ITEMS.register("dimensional_hammer",
            () -> new DimensionalHammerItem(new Item.Properties().stacksTo(1)));

    // ---- 饰品相册（9 格照片容器） ----
    public static final DeferredItem<Item> PHOTO_ALBUM = ITEMS.register("photo_album", () -> {
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        tag.putBoolean("lensouls:photograph_curio", true);
        return new PhotoAlbumItem(new Item.Properties().stacksTo(1)
                .component(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                        net.minecraft.world.item.component.CustomData.of(tag))
                .component(net.minecraft.core.component.DataComponents.CONTAINER,
                        net.minecraft.world.item.component.ItemContainerContents.EMPTY));
    });

    // ---- 能力球 ----
    /** 随机能力球：右键获得随机能力 */
    public static final DeferredItem<Item> SKILL_BALL = ITEMS.register("skill_ball",
            () -> new SkillBallItem(new Item.Properties().stacksTo(64)));

    /** 弱点透镜能力球 */
    public static final DeferredItem<Item> WEAKNESS_LENS_BALL = ITEMS.register("weakness_lens_ball",
            () -> new SkillBallItem(AbilityType.WEAKNESS_LENS, new Item.Properties().stacksTo(64)));

    /** 空间扭曲能力球 */
    public static final DeferredItem<Item> SPATIAL_WARP_BALL = ITEMS.register("spatial_warp_ball",
            () -> new SkillBallItem(AbilityType.SPATIAL_WARP, new Item.Properties().stacksTo(64)));

    /** 时空回溯能力球 */
    public static final DeferredItem<Item> TEMPORAL_RECALL_BALL = ITEMS.register("temporal_recall_ball",
            () -> new SkillBallItem(AbilityType.TEMPORAL_RECALL, new Item.Properties().stacksTo(64)));

    /** 时间定格能力球 */
    public static final DeferredItem<Item> TIME_STOP_BALL = ITEMS.register("time_stop_ball",
            () -> new SkillBallItem(AbilityType.TIME_STOP, new Item.Properties().stacksTo(64)));

    /** 要害打击能力球 */
    public static final DeferredItem<Item> VITAL_STRIKE_BALL = ITEMS.register("vital_strike_ball",
            () -> new SkillBallItem(AbilityType.VITAL_STRIKE, new Item.Properties().stacksTo(64)));

    /** 夺魂索命能力球 */
    public static final DeferredItem<Item> SOUL_SEVER_BALL = ITEMS.register("soul_sever_ball",
            () -> new SkillBallItem(AbilityType.SOUL_SEVER, new Item.Properties().stacksTo(64)));

    /** 能力窃取能力球 */
    public static final DeferredItem<Item> ABILITY_STEAL_BALL = ITEMS.register("ability_steal_ball",
            () -> new SkillBallItem(AbilityType.ABILITY_STEAL, new Item.Properties().stacksTo(64)));

    /** 见微知著能力球 */
    public static final DeferredItem<Item> WILD_GLIMPSE_BALL = ITEMS.register("wild_glimpse_ball",
            () -> new SkillBallItem(AbilityType.WILD_GLIMPSE, new Item.Properties().stacksTo(64)));

    // ---- 次元枪 ----
    public static final DeferredItem<Item> DIMENSIONAL_GUN = ITEMS.register("dimensional_gun",
            () -> new DimensionalGunItem(new Item.Properties().stacksTo(1).fireResistant()));

    // ---- 引力枪 ----
    public static final DeferredItem<Item> GRAVITY_GUN = ITEMS.register("gravity_gun",
            () -> new GravityGunItem(new Item.Properties().stacksTo(1)));

    // ---- 相机镜头配件 ----
    public static final DeferredItem<LensItem> LENS_TIER_1 = ITEMS.register("lens_tier_1",
            () -> new LensItem(1, new Item.Properties().stacksTo(1)));
    public static final DeferredItem<LensItem> LENS_TIER_2 = ITEMS.register("lens_tier_2",
            () -> new LensItem(2, new Item.Properties().stacksTo(1)));
    public static final DeferredItem<LensItem> LENS_TIER_3 = ITEMS.register("lens_tier_3",
            () -> new LensItem(3, new Item.Properties().stacksTo(1)));
    public static final DeferredItem<LensItem> LENS_TIER_4 = ITEMS.register("lens_tier_4",
            () -> new LensItem(4, new Item.Properties().stacksTo(1)));

    /**
     * 机械眼：Exposure 相机配件，装在<b>闪光灯槽</b>（靠 {@code data/exposure/tags/item/flashes.json} 登记）。
     * 唯一效果 = 白霸体挡下削韧时，把默认那枚 18px 原版虚弱小图标换成原本的赛博朋克故障叉号。
     */
    public static final DeferredItem<MechanicalEyeItem> MECHANICAL_EYE = ITEMS.register("mechanical_eye",
            () -> new MechanicalEyeItem(new Item.Properties().stacksTo(1)));

    // ---- 实体照片饰品 ----
    public static final DeferredItem<EntityPhotographItem> ENTITY_PHOTOGRAPH =
            ITEMS.register("entity_photograph", () -> new EntityPhotographItem(new Item.Properties().stacksTo(1)));

    // ---- 回复药水 ----
    public static final DeferredItem<HealPotionItem> HEAL_POTION = ITEMS.register("heal_potion",
            () -> new HealPotionItem(new Item.Properties()));

    // ---- 经验罐头（右键消耗 1 个，召唤 N公司2级员工；不可堆叠，一罐一召） ----
    public static final DeferredItem<ExperienceCanItem> EXPERIENCE_CAN = ITEMS.register("experience_can",
            () -> new ExperienceCanItem(new Item.Properties().stacksTo(1)));

    // ---- 复制之魂 ----
    public static final DeferredItem<CopySoulItem> COPY_SOUL = ITEMS.register("copy_soul",
            () -> new CopySoulItem(new Item.Properties()));

    // ---- 减速铁板（躺在物品栏里就 -10% 移速/块，见 SlowIronPlateHandler） ----
    public static final DeferredItem<SlowIronPlateItem> SLOW_IRON_PLATE = ITEMS.register("slow_iron_plate",
            () -> new SlowIronPlateItem(new Item.Properties()));

    // ---- 7 款诅咒道具：统一用 FeatherCurseItem（差异全在 CurseDefs + lang 键里；7 槽全开、可同时佩戴） ----
    public static final DeferredItem<FeatherCurseItem> FEATHER_ELEMENTRISE =
            ITEMS.register("feather_elementrise", () -> new FeatherCurseItem(com.plumejade.lensouls.feather.CurseDefs.ELEMENTRISE));
public static final DeferredItem<FeatherCurseItem> FEATHER_TWITCHER =
ITEMS.register("feather_twitcher", () -> new FeatherCurseItem(com.plumejade.lensouls.feather.CurseDefs.TWITCHER));
public static final DeferredItem<FeatherCurseItem> FEATHER_HARDMAN =
ITEMS.register("feather_hardman", () -> new FeatherCurseItem(com.plumejade.lensouls.feather.CurseDefs.HARDMAN));
public static final DeferredItem<FeatherCurseItem> FEATHER_ABYSS =
ITEMS.register("feather_abyss", () -> new FeatherCurseItem(com.plumejade.lensouls.feather.CurseDefs.ABYSS));

    // ---- ⑤ 羽·断时炉心 / ⑥ 羽·终焉秘仪 / ⑦ 羽·零号誓炉（诅咒三件套；7 槽全开、可同时佩戴） ----
public static final DeferredItem<FeatherCurseItem> FEATHER_TIMECORE =
ITEMS.register("feather_timecore", () -> new FeatherCurseItem(com.plumejade.lensouls.feather.CurseDefs.TIMECORE));
public static final DeferredItem<FeatherCurseItem> FEATHER_FINALRITE =
ITEMS.register("feather_finalrite", () -> new FeatherCurseItem(com.plumejade.lensouls.feather.CurseDefs.FINALRITE));
public static final DeferredItem<FeatherCurseItem> FEATHER_ZEROFORGE =
ITEMS.register("feather_zeroforge", () -> new FeatherCurseItem(com.plumejade.lensouls.feather.CurseDefs.ZEROFORGE));

    // ---- 石之心（Curios 任意槽位饰品） ----
    public static final DeferredItem<HeartOfStoneItem> HEART_OF_STONE =
            ITEMS.register("heart_of_stone", () -> new HeartOfStoneItem(new Item.Properties()));

    // ---- 虚影核心（Curios 任意槽位饰品） / 虚影残像（死亡掉落托管容器） ----
    public static final DeferredItem<PhantomCoreItem> PHANTOM_CORE =
            ITEMS.register("phantom_core", () -> new PhantomCoreItem(new Item.Properties()));

    public static final DeferredItem<PhantomRemnantItem> PHANTOM_REMNANT =
            ITEMS.register("phantom_remnant", () -> new PhantomRemnantItem(new Item.Properties()));

    // ---- 测绘签券（补给测绘抽卡通货，可堆叠 64，右键打开抽卡界面） ----
    public static final DeferredItem<Item> GACHA_TICKET = ITEMS.register("gacha_ticket",
            () -> new com.plumejade.lensouls.gacha.GachaTicketItem(new Item.Properties().stacksTo(64)));

    // ---- 子弹物品（仅用于渲染弹射物模型） ----
    public static final DeferredItem<Item> OVERWORLD_BULLET = ITEMS.register("overworld_bullet",
            () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> HELL_BULLET = ITEMS.register("hell_bullet",
            () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> ENDER_BULLET = ITEMS.register("ender_bullet",
            () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> TWILIGHT_BULLET = ITEMS.register("twilight_bullet",
            () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> STARLIGHT_BULLET = ITEMS.register("starlight_bullet",
            () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> SIFT_BULLET = ITEMS.register("sift_bullet",
            () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> RADIATION_BULLET = ITEMS.register("radiation_bullet",
            () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> CALDERA_BULLET = ITEMS.register("caldera_bullet",
            () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> OTHERSIDE_BULLET = ITEMS.register("otherside_bullet",
            () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> DARKFORCE_BULLET = ITEMS.register("darkforce_bullet",
            () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> DRAG_BULLET = ITEMS.register("drag_bullet",
            () -> new Item(new Item.Properties()));

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
    }
}

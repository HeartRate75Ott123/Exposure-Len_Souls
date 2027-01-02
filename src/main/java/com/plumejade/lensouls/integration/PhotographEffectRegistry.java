package com.plumejade.lensouls.integration;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.config.AttackerElementLoader;
import com.plumejade.lensouls.config.BossEntityLoader;
import com.plumejade.lensouls.damage.ElementDamage;
import com.plumejade.lensouls.effect.ModEffects;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 照片饰品效果注册表（描述层 + 药水层）。
 * <p>
 * 职责：
 * <ul>
 *   <li>集中维护每张照片的 tooltip 描述（§a 正面 / §c 负面，多行）</li>
 *   <li>注册常驻药水效果（potion）</li>
 *   <li>按 {@code attacker_element} 数据包给佩戴者赋予元素活性灌注（等级与数据包匹配）</li>
 *   <li>动态生成元素活性 tooltip（数据包改动后自动跟随）</li>
 * </ul>
 * 属性 / 减伤 / 免疫 / 特殊机制的实际逻辑在 {@link PhotoSpecialEffects}。
 */
public class PhotographEffectRegistry {

    /** entityId -> 描述行列表（每行可带 §a/§c/§7） */
    private static final Map<String, List<String>> DESCRIPTIONS = new ConcurrentHashMap<>();

    /** entityId -> 常驻药水条目 */
    private static final Map<String, List<PotionEntry>> POTIONS = new ConcurrentHashMap<>();

    public record PotionEntry(Holder<MobEffect> effect, int amplifier) {}

    // ========== 注册 API ==========

    /** 注册描述（多行，每行独立渲染，§ 颜色码生效） */
    private static void add(String entityId, String... lines) {
        List<String> list = DESCRIPTIONS.computeIfAbsent(entityId, k -> new ArrayList<>());
        Collections.addAll(list, lines);
    }

    /** 注册描述 + 一个常驻药水效果 */
    private static void potion(String entityId, String effectId, int amplifier, String... lines) {
        add(entityId, lines);
        BuiltInRegistries.MOB_EFFECT.getHolder(ResourceLocation.parse(effectId)).ifPresent(h ->
                POTIONS.computeIfAbsent(entityId, k -> new ArrayList<>()).add(new PotionEntry(h, amplifier)));
    }

    /** 注册描述 + 一个元素灌注（等级从数据包动态读取，这里只声明元素） */
    private static void infusion(String entityId, String... lines) {
        add(entityId, lines);
    }

    // ========== 效果数据（描述与 PhotoSpecialEffects 逻辑一一对应） ==========

    static {
        // ── Boss 十连（弹幕 + 被动） ──
        add("cataclysm:ender_guardian",
                "§a挥击/远程命中时 15% 概率在视线前方地面升起 虚空符文",
                "§a虚空符文：1.5 秒后引爆；对范围内目标造成 等同攻击面板 的魔法伤害",
                "§a佩戴时受到的所有来源伤害 -15%");
        add("cataclysm:ignis",
                "§a挥击/远程命中时 15% 概率连发 3 颗 烈焰轰击（不破坏方块）",
                "§a烈焰轰击：命中造成 6 点 + 目标最大生命 2% 的火焰伤害",
                "§a烈焰轰击命中时赋予目标 炽焰烙印2 效果（防具/韧性 -20%）",
                "§a挥击/远程命中时 20% 概率直接赋予目标 炽焰烙印1 效果",
                "§a佩戴时赋予 火焰免疫 效果");
        add("cataclysm:netherite_monstrosity",
                "§a挥击/远程命中时 12% 概率在目标脚下喷发 熔岩火柱阵（十字 5 道）",
                "§a熔岩火柱：单次造成 攻击面板 ×1.35 的火焰伤害（不击飞、不破坏方块）",
                "§a佩戴时受到的近战伤害 -12%");
        add("cataclysm:the_harbinger",
                "§a挥击/远程命中时 12% 概率锁定敌人射出 死亡激光",
                "§a死亡激光：1 秒蓄力后朝锁定目标射出 30 格贯穿射线，持续约 1.5 秒",
                "§a单次判定造成 攻击面板 ×1.65 的伤害",
                "§a佩戴时受到的凋零伤害 -50%",
                "§a佩戴时远程攻击伤害 +12%",
                "§c佩戴时近战伤害 -12%");
        add("cataclysm:the_leviathan",
                "§a挥击/远程命中时 10% 概率在视线前方地面裂开 深渊裂缝",
                "§a深渊裂缝：2 秒后射出激光柱；造成 等同攻击面板 + 目标最大生命 5% 的魔法伤害",
                "§a佩戴时赋予 水下呼吸 效果",
                "§a被命中时 20% 概率获得 海豚恩惠3 效果（持续 5 秒）",
                "");
        add("cataclysm:ancient_remnant",
                "§a挥击/远程命中时 12% 概率朝目标扇形推出 3 道 沙暴龙卷",
                "§a沙暴龙卷：贴地贯穿前进，单次造成 攻击面板 ×0.90 的伤害",
                "§a佩戴时受到的近战伤害 -12%");
        add("cataclysm:maledictus",
                "§a挥击/远程命中时 15% 概率朝视线方向散射 3 支 追踪灵魂箭",
                "§a灵魂箭：追踪目标；每支造成 等同攻击面板 的幽灵伤害",
                // 文案必须与 PhotoSpecialEffects.CURSE_EFFECTS 逐条对应：
                // cataclysm:abyssal_curse(深渊诅咒) / cataclysm:curse_of_desert(沙漠诅咒)
                // / legendary_monsters:curse_of_desert(沙漠诅咒，与灾变同名)
                "§a佩戴时免疫 深渊诅咒、沙漠诅咒 效果",
                "§a佩戴时受到的魔法伤害 -12%");
        add("cataclysm:scylla",
                "§a挥击/远程命中时 15% 概率掀起 3 道水波（扇形扩散）",
                "§a水波：命中造成 等同攻击面板 的伤害、赋予 湿润1 效果并扑灭目标身上的火（击退已大幅减弱）",
                "§a佩戴时受到的魔法伤害 -12%",
                "");
        add("legendary_monsters:posessed_paladin",
                "§a挥击/远程命中时 15% 概率在目标脚下逐排升起 3 根灵魂尖刺",
                "§a灵魂尖刺：命中造成 等同攻击面板 的幽灵伤害",
                "§a佩戴时赋予 抗性提升1 效果",
                "§c佩戴时近战伤害 -12%");
        add("legendary_monsters:cloud_golem",
                "§a挥击/远程命中时 10% 概率从胸口射出 天穹激光",
                "§a天穹激光：贯穿视线方向 30 格；每 0.25 秒单次造成 等同攻击面板 的伤害",
                "§a佩戴时免疫 摔落 伤害",
                "§a佩戴时赋予 跳跃提升2 效果",
                "§c佩戴时受到的所有来源伤害 +12%");

        // ── 原版 战斗类 ──
        add("minecraft:zombie", "", "");
        add("minecraft:husk", "§a免疫 饥饿 效果", "");
        add("minecraft:drowned", "§a赋予 水下呼吸 效果；§a水下攻击 +10%", "");
        add("minecraft:skeleton", "§a挥击/远程命中时 15% 概率朝视线方向射出 3 支弓箭", "§a弓箭：每支造成 等同攻击面板 的伤害");
        add("minecraft:stray","§a免疫 冰冻 伤害", "");
        add("minecraft:bogged","§a免疫 中毒 效果", "");
        add("minecraft:creeper", "§a免疫 爆炸 伤害；§a受到所有来源伤害 -10%", "");
        add("minecraft:enderman", "§a末影人不主动攻击；§a免疫 末影珍珠 伤害", "§c你受到的 魔法 伤害 +12%");
        add("minecraft:endermite", "§a你受到的魔法伤害 -12%；§a免疫 末影珍珠 伤害", "");
        add("minecraft:blaze", "§a赋予 火焰免疫 效果", "§c你受到的 冰冻 伤害 +12%");
        add("minecraft:magma_cube", "§a赋予 火焰免疫 效果；§a免疫 摔落 伤害", "§c你受到的 冰冻 伤害 +12%");
        // 恶魂：代码一直是「爆炸伤害 ×0.8 = -20%」，描述里那句「免疫 爆炸 伤害」是谎报 ⇒ 只留真实的那半句
        // （要真免疫的话改的是 PhotoSpecialEffects:127 的倍率，不是这行文本）
        add("minecraft:ghast", "§a你受到的爆炸伤害 -20%", "§c你受到的 火 伤害 +12%");
        add("minecraft:witch", "§a负面效果持续时间 -50%；§a药水效果时长 +20%", "");
        add("minecraft:cave_spider", "§a免疫 中毒 效果", "§c你受到的近战伤害 +5%");
        add("minecraft:spider", "", "§c你受到的近战伤害 +5%");
        add("minecraft:silverfish", "", "");
        add("minecraft:warden","§a免疫 黑暗 效果", "");
        add("minecraft:wither","§a免疫 凋零 伤害", "§c你受到的治疗量 -20%");
        add("minecraft:wither_skeleton","§a免疫 凋零 伤害", "");
        add("minecraft:skeleton_horse", "", "");
        add("minecraft:zombie_horse", "", "");
        add("minecraft:slime", "§a免疫 摔落 伤害", "");
        add("minecraft:zombified_piglin", "§a赋予 火焰免疫 效果", "§c你受到的魔法伤害 +10%");
        add("minecraft:piglin", "§a赋予 火焰免疫 效果", "§c你受到的魔法伤害 +10%");
        add("minecraft:piglin_brute");
        add("minecraft:hoglin", "§c你受到的魔法伤害 +12%");
        add("minecraft:zoglin", "§c你受到的魔法伤害 +12%");
        add("minecraft:strider","§a赋予 火焰免疫 效果；§a免疫 熔岩 伤害", "");
        add("minecraft:ravager");
        add("minecraft:vindicator", "§a佩戴时额外获得 1 个照片饰品栏位", "");
        add("minecraft:evoker", "§a魔法攻击 +15%；§a你受到的魔法伤害 -12%", "§c近战伤害 -12%", "§a挥击/远程命中时 15% 概率在目标方向钻出 5 道尖牙", "§a尖牙：单次造成 攻击面板 ×0.85 的魔法伤害");
        // 末影龙：赐福水晶（"免疫摔落"不是新加的 —— PhotoSpecialEffects 里早有
        // addRule("minecraft:ender_dragon", FALL, 0.0f)，这里只是把既有行为写进文案）
        add("minecraft:ender_dragon",
                "§a挥击/远程命中时 10% 概率在自身周围召唤 3 枚 末影水晶（持续 2 秒）",
                "§a末影水晶：存在期间每 tick 恢复 0.5% 最大生命（单次合计 20%）",
                "§a末影水晶无法被破坏，也不会爆炸伤到你或地形",
                "§a佩戴时免疫 摔落 伤害",
                "§a削韧伤害 +3.0");
        // 幻术师：幻影围攻。刻意与唤魔者零重叠（唤魔者 = 魔法增伤/减伤 + 近战减伤 + 尖牙弹幕）
        potion("minecraft:illusioner", "minecraft:night_vision", 0,
                "§a挥击/远程命中时 12% 概率在敌人身边召唤 3 只 幻影幻翼（持续 5 秒）",
                "§a幻翼锁定最近的敌人并主动追击，每次接触造成 等同攻击面板 的伤害",
                "§a你打到新的敌人时，幻翼会改扑那个新目标",
                "§a幻翼在消散前会逐渐变淡，直至完全透明",
                "§a幻翼不会被你或你的弹幕误伤",
                "§a佩戴时免疫 黑暗 效果，并自带 夜视",
                "§a佩戴时 幻翼/幻术师 进入 6 格会现形 3 秒",
                "§c佩戴时 你的攻击有 12% 概率落空");
        add("minecraft:pillager");
        add("minecraft:vex");
        add("minecraft:shulker", "", "");
        add("minecraft:guardian", "§a赋予 水下呼吸 效果", "");
        add("minecraft:elder_guardian", "§a赋予 海豚恩惠3 效果；§a游泳 +30%", "");

        // ── 原版 动物/中立 ──
        add("minecraft:pig", "§a每秒恢复 0.5 点 饥饿值", "");
        add("minecraft:cow", "§a赋予 再生1 效果", "");
        add("minecraft:mooshroom", "§a赋予 再生1 效果", "");
        add("minecraft:sheep", "§a免疫 细雪 减速效果", "");
        add("minecraft:chicken", "§a免疫 摔落 伤害", "");
        add("minecraft:rabbit", "", "");
        add("minecraft:wolf");
        add("minecraft:fox", "§c受到所有来源伤害 +5%");
        add("minecraft:cat", "§a周围 8 格内的 爬行者/幻翼 不会靠近", "");
        add("minecraft:ocelot");
        add("minecraft:parrot", "§a跳跃提升 + 免疫 摔落 伤害", "");
        add("minecraft:bat", "§a创造飞行§c（飞行时造成的伤害 -90%）", "");
        add("minecraft:bee");
        add("minecraft:allay", "§a 8 格内的掉落物自动吸向玩家", "");
        add("minecraft:armadillo", "", "");
        add("minecraft:turtle", "§a赋予 水下呼吸 效果", "");
        add("minecraft:axolotl", "§a赋予 水下呼吸 效果；§a水下受到伤害 -10%", "");
        add("minecraft:dolphin", "§a赋予 海豚恩惠3 效果；§a游泳 +30%", "");
        add("minecraft:pufferfish", "", "");
        add("minecraft:squid", "§a赋予 水下呼吸 效果；§a游泳 +10%", "");
        add("minecraft:glow_squid", "§a赋予 水下呼吸 效果；§a游泳 +10%", "");
        add("minecraft:goat", "", "");
        add("minecraft:horse");
        add("minecraft:donkey");
        add("minecraft:mule");
        add("minecraft:polar_bear");
        add("minecraft:panda", "", "");
        add("minecraft:snow_golem", "§a免疫 冰冻 伤害", "§c你受到的 火 伤害 +12%");
        add("minecraft:iron_golem", "§a免疫 箭矢/弹射物 伤害", "");
        add("minecraft:llama", "", "");
        add("minecraft:trader_llama", "", "");
        add("minecraft:phantom", "§a创造飞行§c（飞行时造成的伤害 -90%）", "");
        add("minecraft:cod", "§a赋予 水下呼吸 效果；§a游泳 +10%", "");
        add("minecraft:salmon", "§a赋予 水下呼吸 效果；§a游泳 +10%", "");
        add("minecraft:tropical_fish", "§a赋予 水下呼吸 效果；§a游泳 +10%", "");
        add("minecraft:tadpole", "§a游泳 +15%", "");
        add("minecraft:frog", "", "");
        add("minecraft:camel");
        add("minecraft:sniffer", "", "");
        add("minecraft:villager", "§a交易价格优惠 +10%", "");
        add("minecraft:wandering_trader");

        // ── 暮色森林（重点） ──
        add("twilightforest:hydra", "§a赋予 火焰免疫 效果；§a你受到的远程伤害 -12%", "§c你受到的 冰冻 伤害 +12%");
        add("twilightforest:alpha_yeti","§a免疫 冰冻 伤害", "");
        add("twilightforest:naga", "§a荆棘（受近战攻击反伤）", "");
        add("twilightforest:snow_queen", "§a创造飞行§c（飞行时造成的伤害 -90%）", "§c你受到的 火 伤害 +12%");
        add("twilightforest:ur_ghast", "§a创造飞行§c（飞行时造成的伤害 -90%）", "");
        add("twilightforest:lich", "§a魔法攻击 +12%；§a你受到的魔法伤害 -12%", "§c近战伤害 -12%");
        add("twilightforest:minotaur");
        add("twilightforest:troll");
        add("twilightforest:wraith","§a潜行速度 +20%", "");
        add("twilightforest:yeti","§a免疫 冰冻 伤害", "");
        add("twilightforest:knight_phantom", "§a你受到的凋零伤害 -25%", "");
        add("twilightforest:armored_giant", "", "");
        add("twilightforest:death_tome", "§a魔法攻击 +10%", "");
        add("twilightforest:minoshroom");
        add("twilightforest:helmet_crab", "", "");
        add("twilightforest:quest_ram", "", "");
        add("twilightforest:squirrel", "", "");
        add("twilightforest:hedge_spider", "", "§c你受到的近战伤害 +5%");
        add("twilightforest:swarm_spider", "", "§c你受到的近战伤害 +5%");
        add("twilightforest:king_spider", "", "§c你受到的近战伤害 +5%");
        add("twilightforest:hostile_wolf");
        add("twilightforest:winter_wolf");
        add("twilightforest:mist_wolf");
        add("twilightforest:fire_beetle", "§a赋予 火焰免疫 效果", "§c你受到的 冰冻 伤害 +12%");
        add("twilightforest:ice_crystal", "§a免疫 冰冻 伤害", "");
        add("twilightforest:stable_ice_core", "§a免疫 冰冻 伤害", "");
        add("twilightforest:unstable_ice_core", "§a免疫 冰冻 伤害", "");
        add("twilightforest:snow_guardian", "§a免疫 冰冻 伤害", "");
        add("twilightforest:maze_slime", "§a免疫 摔落 伤害", "");
        add("twilightforest:pinch_beetle", "", "");
        add("twilightforest:redcap");
        add("twilightforest:redcap_sapper");
        add("twilightforest:lower_goblin_knight");
        add("twilightforest:upper_goblin_knight");
        add("twilightforest:blockchain_goblin");
        add("twilightforest:carminite_ghastguard", "§a免疫 爆炸 伤害；§a免疫 弹射物 伤害", "");
        add("twilightforest:carminite_ghastling", "§a免疫 摔落 伤害", "");
        add("twilightforest:carminite_broodling", "§a免疫 摔落 伤害", "");
        add("twilightforest:carminite_golem", "§a免疫 爆炸 伤害；§a免疫 弹射物 伤害", "");
        add("twilightforest:kobold");
        add("twilightforest:slime_beetle", "", "");
        add("twilightforest:skeleton_druid", "§a魔法攻击 +10%", "");
        add("twilightforest:bighorn_sheep", "§a免疫 细雪 减速", "");
        add("twilightforest:boar");
        add("twilightforest:deer");
        add("twilightforest:dwarf_rabbit", "", "");
        add("twilightforest:giant_miner", "", "");
        add("twilightforest:lich_minion", "§a魔法攻击 +5%", "");
        add("twilightforest:loyal_zombie", "", "");
        add("twilightforest:mosquito_swarm");
        add("twilightforest:penguin", "§a游泳 +15%", "");
        add("twilightforest:raven");
        add("twilightforest:rising_zombie");
        add("twilightforest:tiny_bird", "§a免疫 摔落 伤害", "");
        add("twilightforest:towerwood_borer", "", "");

        // ── 灾变（重点 + Boss 外） ──
        add("cataclysm:amethyst_crab", "", "");
        add("cataclysm:coral_golem", "", "");
        add("cataclysm:deepling", "§a赋予 水下呼吸 效果", "");
        add("cataclysm:deepling_angler", "§a游泳 +15%", "");
        add("cataclysm:deepling_brute");
        add("cataclysm:deepling_priest", "§a你受到的魔法伤害 -12%", "§c近战伤害 -5%");
        add("cataclysm:deepling_warlock", "§a魔法攻击 +10%", "");
        add("cataclysm:draugr","§a免疫 凋零 伤害", "");
        add("cataclysm:elite_draugr","§a免疫 凋零 伤害", "");
        add("cataclysm:royal_draugr","§a免疫 凋零 伤害", "");
        add("cataclysm:drowned_host");
        add("cataclysm:ender_golem", "§a免疫 弹射物 伤害", "");
        add("cataclysm:endermaptera", "§a你受到的魔法伤害 -12%", "");
        add("cataclysm:hippocamtus", "§a游泳 +20%", "");
        add("cataclysm:ignited_revenant","§a赋予 火焰免疫 效果", "§c你受到的 冰冻 伤害 +12%");
        add("cataclysm:ignited_berserker","§a赋予 火焰免疫 效果", "§c你受到的 冰冻 伤害 +12%");
        add("cataclysm:koboleton");
        add("cataclysm:kobolediator");
        add("cataclysm:lionfish", "§a赋予 水下呼吸 效果；§a游泳 +20%", "§c你受到的近战伤害 +5%");
        add("cataclysm:the_watcher", "§c近战伤害 -12%");
        add("cataclysm:the_prowler","§a你受到的远程伤害 -12%", "");
        add("cataclysm:urchinkin", "", "§c你受到的近战伤害 +5%");
        add("cataclysm:symbiocto", "§a赋予 水下呼吸 效果", "");
        add("cataclysm:wadjet", "§a魔法攻击 +10%；§a你受到的魔法伤害 -12%", "");
        add("cataclysm:clawdian");
        add("cataclysm:cindaria");
        add("cataclysm:coralssus");
        add("cataclysm:aptrgangr");
        add("cataclysm:modern_remnant", "", "");
        add("cataclysm:netherite_ministrosity", "", "");
        add("cataclysm:the_baby_leviathan", "§a赋予 水下呼吸 效果；§a游泳 +20%", "");

        // ── 传奇怪物（重点） ──
        add("legendary_monsters:lava_eater", "§a赋予 火焰免疫 效果", "§c你受到的 冰冻 伤害 +12%");
        add("legendary_monsters:overgrown_colossus", "§a赋予 再生1 效果", "");
        add("legendary_monsters:endersent", "§a你受到的魔法伤害 -12%", "§c近战伤害 -5%");
        add("legendary_monsters:the_obliterator", "§a你受到的所有来源伤害 -10%", "§a挥击/远程命中时 15% 概率向视线方向发射 湮灭激光", "§a湮灭激光：30 格贯穿射线，持续 1.5 秒；单次判定造成 攻击面板 ×1.75 的伤害", "§a削韧白霸体间隔 -15%");
        add("legendary_monsters:frostbitten_golem", "§a免疫 冰冻 伤害", "§c你受到的 火 伤害 +12%");
        add("legendary_monsters:withered_abomination","§a免疫 凋零 伤害", "§c你受到的治疗量 -10%");
        add("legendary_monsters:skeletosaurus", "§a免疫 箭矢/弹射物 伤害", "");
        add("legendary_monsters:dune_sentinel");
        add("legendary_monsters:shulker_mimic", "§a免疫 弹射物 伤害（反弹弹射物）", "");
        add("legendary_monsters:ancient_guardian", "§a你受到的魔法伤害 -12%", "");
        add("legendary_monsters:annihilation_pursuer", "§a你受到的近战伤害 -12%", "");
        add("legendary_monsters:flame_drifter", "§a赋予 火焰免疫 效果", "§c你受到的 冰冻 伤害 +12%");
        add("legendary_monsters:flameborn_guard","§a赋予 火焰免疫 效果", "§c你受到的 冰冻 伤害 +12%");
        add("legendary_monsters:flameborn_warrior","§a赋予 火焰免疫 效果", "§c你受到的 冰冻 伤害 +12%");
        add("legendary_monsters:ambusher");
        add("legendary_monsters:beheaded_knight");
        add("legendary_monsters:chorusling", "§a免疫 末影珍珠 伤害", "§c你受到的魔法伤害 +12%");
        add("legendary_monsters:knights_armor", "", "");
        add("legendary_monsters:mossy_golem", "", "");
        add("legendary_monsters:resurrected_knight","§a免疫 凋零 伤害", "");
        add("legendary_monsters:skeloraptor");
        add("legendary_monsters:spiky_bug", "", "§c你受到的近战伤害 +5%");
        add("legendary_monsters:fractured","§a你受到的魔法伤害 -12%", "");
        add("legendary_monsters:fractured_apostle","§a你受到的魔法伤害 -12%", "");
        add("legendary_monsters:guard");
        add("legendary_monsters:haunted_guard");
        add("legendary_monsters:haunted_knight");
        add("legendary_monsters:hovering_hurricane");
        add("legendary_monsters:stratling");
        add("legendary_monsters:wandering_eye");
        add("legendary_monsters:warped_fungussus", "§a赋予 再生1 效果", "");
        add("legendary_monsters:bomber", "§a免疫 爆炸 伤害", "");

        // ── 永恒星光（重点） ──
        add("eternal_starlight:lunar_monstrosity","§a你受到的魔法伤害 -12%", "");
        add("eternal_starlight:the_gatekeeper", "§a你受到的所有来源伤害 -12%；§a魔法攻击 +10%", "");
        add("eternal_starlight:starlight_golem", "", "");
        add("eternal_starlight:aethersent_golem", "", "");
        add("eternal_starlight:grimstone_golem", "", "");
        add("eternal_starlight:ent", "§a赋予 再生1 效果", "");
        add("eternal_starlight:freeze", "§a免疫 冰冻 伤害", "");
        add("eternal_starlight:permafrost", "§a免疫 冰冻 伤害", "");
        add("eternal_starlight:stranghoul");
        add("eternal_starlight:lonestar_skeleton");
        add("eternal_starlight:nightfall_spider", "", "§c你受到的近战伤害 +5%");
        add("eternal_starlight:seeker");
        add("eternal_starlight:tangled");
        add("eternal_starlight:tangled_skull");
        add("eternal_starlight:thirst_walker");
        add("eternal_starlight:ratlin");
        add("eternal_starlight:zombified_ratlin");
        add("eternal_starlight:gleech");
        add("eternal_starlight:aurora_deer");
        add("eternal_starlight:creteor", "§a你受到的魔法伤害 -12%", "");
        add("eternal_starlight:tiny_creteor", "§a你受到的魔法伤害 -12%", "");
        add("eternal_starlight:crystallized_moth", "§a免疫 摔落 伤害", "");
        add("eternal_starlight:luminaris", "§a赋予 水下呼吸 效果；§a游泳 +15%", "");
        add("eternal_starlight:luminofish", "§a赋予 水下呼吸 效果；§a游泳 +15%", "");
        add("eternal_starlight:rookfish", "§a赋予 水下呼吸 效果；§a游泳 +15%", "");
        add("eternal_starlight:shadow_snail", "", "");
        add("eternal_starlight:shimmer_lacewing");
        add("eternal_starlight:starfire_bird", "§a免疫 摔落 伤害", "");
        add("eternal_starlight:twilight_gaze");
        add("eternal_starlight:yeti","§a免疫 冰冻 伤害", "");

        // ── 首领崛起（重点） ──
        add("block_factorys_bosses:yeti", "§a免疫 冰冻 伤害；§a赋予 力量1 效果", "");
        add("block_factorys_bosses:underworld_knight", "§a赋予 火焰免疫 效果；§a免疫 凋零 伤害", "");
        add("block_factorys_bosses:kraken","§a赋予 水下呼吸 效果；§a游泳 +30%", "");
        add("block_factorys_bosses:infernal_dragon","§a赋予 火焰免疫 效果；§a免疫 弹射物 伤害", "§c你受到的 冰冻 伤害 +12%");
        add("block_factorys_bosses:sandworm", "", "");
        add("block_factorys_bosses:soul_knight_wither_skeleton","§a免疫 凋零 伤害", "");
        add("block_factorys_bosses:soul_skeleton","§a免疫 凋零 伤害", "");
        add("block_factorys_bosses:crossbow_pirate");
        add("block_factorys_bosses:dragon_guard_sword");
        add("block_factorys_bosses:flaming_skeleton_guard_fireball","§a赋予 火焰免疫 效果", "§c你受到的 冰冻 伤害 +12%");
        add("block_factorys_bosses:flaming_skeleton_guard_sword","§a赋予 火焰免疫 效果", "§c你受到的 冰冻 伤害 +12%");
        add("block_factorys_bosses:kraken_tentacle");
        add("block_factorys_bosses:pile_of_bones", "", "");
        add("block_factorys_bosses:pirate_captain");
        add("block_factorys_bosses:pirate_rook");

        // ── lensouls 自身 ──
        add("lensouls:twitcher");
        add("lensouls:level2_staff_boss",
                "§a佩戴时受到的所有来源伤害 -10%",
                "§a挥击/远程命中时 15% 概率触发【定格取证】：赋予目标短暂 迟缓2 与 虚弱1");

        // ── 逆卡巴拉：觉醒（archaion）──
        add("archaion:brave");
        add("archaion:deepslate_sentinel");
        add("archaion:grimoray");
        add("archaion:haunter");
        add("archaion:last_of_deepslate",
                "§a挥击/远程命中时 12% 概率发射 回声之星",
                "§a回声之星：沿视线飞向被打中的敌人，命中处 3 格范围爆炸，造成 等同攻击面板 的伤害",
                "");
        add("archaion:slated");
        add("archaion:wight");
        // ── 逆卡巴拉：觉醒 fdbosses ──
        add("fdbosses:chesed",
                "§a挥击/远程命中时 12% 概率在被打中的敌人位置竖起 动能力场",
                "§a动能力场：困住目标，每 0.25 秒对其造成 攻击面板×0.5 的电击伤害（共 6 次），1.5 秒后消散",
                "");
        add("fdbosses:malkuth",
                "§a挥击/远程命中时 12% 概率在自身位置拔起 巨剑（面朝被打中的敌人）",
                "§a巨剑：短暂蓄力后朝敌人方向大范围竖劈，对敌人造成 等同攻击面板 的伤害（不伤自己）",
                "");
        add("fdbosses:geburah",
                "§a挥击/远程命中时 12% 概率在身前浮现 青色法阵",
                "§a法阵：短暂蓄力后朝锁定的敌人射出 20 格贯穿射线，造成 等同攻击面板 的伤害",
                "");
    }

    // ========== 药水常驻条目（与描述对应） ==========

    static {
        potion("minecraft:blaze", "minecraft:fire_resistance", 0);
        potion("minecraft:magma_cube", "minecraft:fire_resistance", 0);
        potion("minecraft:zombified_piglin", "minecraft:fire_resistance", 0);
        potion("minecraft:piglin", "minecraft:fire_resistance", 0);
        potion("minecraft:strider", "minecraft:fire_resistance", 0);
        potion("minecraft:cow", "minecraft:regeneration", 0);
        potion("minecraft:mooshroom", "minecraft:regeneration", 0);
        potion("minecraft:spider", "minecraft:jump_boost", 0);
        potion("minecraft:guardian", "minecraft:water_breathing", 0);
        potion("minecraft:dolphin", "minecraft:dolphins_grace", 2);
        potion("minecraft:elder_guardian", "minecraft:dolphins_grace", 2);
        potion("minecraft:axolotl", "minecraft:water_breathing", 0);
        potion("minecraft:turtle", "minecraft:water_breathing", 0);
        potion("minecraft:drowned", "minecraft:water_breathing", 0);
        potion("minecraft:squid", "minecraft:water_breathing", 0);
        potion("minecraft:glow_squid", "minecraft:water_breathing", 0);
        potion("minecraft:cod", "minecraft:water_breathing", 0);
        potion("minecraft:salmon", "minecraft:water_breathing", 0);
        potion("minecraft:tropical_fish", "minecraft:water_breathing", 0);
        potion("minecraft:parrot", "minecraft:jump_boost", 0);
        potion("minecraft:frog", "minecraft:jump_boost", 1);
        potion("twilightforest:hydra", "minecraft:fire_resistance", 0);
        potion("twilightforest:fire_beetle", "minecraft:fire_resistance", 0);
        potion("cataclysm:ignis", "minecraft:fire_resistance", 0);
        potion("cataclysm:ignited_revenant", "minecraft:fire_resistance", 0);
        potion("cataclysm:ignited_berserker", "minecraft:fire_resistance", 0);
        potion("cataclysm:the_leviathan", "minecraft:water_breathing", 0);
        potion("cataclysm:the_leviathan", "minecraft:dolphins_grace", 1);
        potion("cataclysm:deepling", "minecraft:water_breathing", 0);
        potion("cataclysm:lionfish", "minecraft:water_breathing", 0);
        potion("cataclysm:symbiocto", "minecraft:water_breathing", 0);
        potion("cataclysm:the_baby_leviathan", "minecraft:water_breathing", 0);
        potion("legendary_monsters:lava_eater", "minecraft:fire_resistance", 0);
        potion("legendary_monsters:flame_drifter", "minecraft:fire_resistance", 0);
        potion("legendary_monsters:flameborn_guard", "minecraft:fire_resistance", 0);
        potion("legendary_monsters:flameborn_warrior", "minecraft:fire_resistance", 0);
        potion("legendary_monsters:overgrown_colossus", "minecraft:regeneration", 0);
        potion("legendary_monsters:warped_fungussus", "minecraft:regeneration", 0);
        potion("legendary_monsters:posessed_paladin", "minecraft:resistance", 0);
        potion("legendary_monsters:cloud_golem", "minecraft:jump_boost", 1);
        potion("eternal_starlight:ent", "minecraft:regeneration", 0);
        potion("block_factorys_bosses:yeti", "minecraft:strength", 0);
        potion("block_factorys_bosses:underworld_knight", "minecraft:fire_resistance", 0);
        potion("block_factorys_bosses:infernal_dragon", "minecraft:fire_resistance", 0);
        potion("block_factorys_bosses:kraken", "minecraft:water_breathing", 0);
        potion("block_factorys_bosses:flaming_skeleton_guard_fireball", "minecraft:fire_resistance", 0);
        potion("block_factorys_bosses:flaming_skeleton_guard_sword", "minecraft:fire_resistance", 0);
    }

    // ========== 应用逻辑 ==========

    /** 应用该照片的常驻药水 + 元素活性灌注（等级与数据包匹配）。由 PhotoSpecialEffects 每 tick 调用。 */
    public static void applyEffects(LivingEntity player, String entityId) {
        var pd = com.plumejade.lensouls.config.PhotoDefLoader.get(entityId);
        if (pd != null) {
            for (var p : pd.potions()) {
                var rl = ResourceLocation.tryParse(p.effectId());
                if (rl == null) continue;
                BuiltInRegistries.MOB_EFFECT.getHolder(rl).ifPresent(h -> {
                    var inst = player.getEffect(h);
                    if (inst == null || inst.getDuration() < 100) {
                        player.addEffect(new MobEffectInstance(h, 300, p.amplifier(), false, false, true));
                    }
                });
            }
        } else {
            List<PotionEntry> pots = POTIONS.get(entityId);
            if (pots != null) {
                for (PotionEntry p : pots) {
                    var inst = player.getEffect(p.effect());
                    if (inst == null || inst.getDuration() < 100) {
                        player.addEffect(new MobEffectInstance(p.effect(), 300, p.amplifier(), false, false, true));
                    }
                }
            }
        }

        // 元素活性灌注：等级 = attacker_element 数据包等级（药水 amplifier = level - 1）
        var id = ResourceLocation.parse(entityId);
        ElementDamage elem = AttackerElementLoader.getElement(id);
        if (elem != null) {
            int level = AttackerElementLoader.getLevel(id, elem);
            if (level > 0) {
                Holder<MobEffect> effect = switch (elem) {
                    case FIRE -> ModEffects.FIRE_INFUSION;
                    case WATER -> ModEffects.WATER_INFUSION;
                    case EARTH -> ModEffects.EARTH_INFUSION;
                    case ENDER -> ModEffects.ENDER_INFUSION;
                    default -> null;
                };
                if (effect != null) {
                    int amp = Math.max(0, level - 1);
                    // ⚠ 判据不能看可见等级：它被元素活性修整过（4 → 2），
                    // 用 `getAmplifier() != amp` 会让这份来源**每 tick** 都认为没生效 ⇒ 无限重发、
                    // 时长永远卡在 300（15 秒）。服务端玩家交给活性账本判定，其它情况退回旧判据。
                    boolean need;
                    if (player instanceof net.minecraft.server.level.ServerPlayer sp) {
                        need = com.plumejade.lensouls.handler.ElementActivityMath.needSource(
                                sp, com.plumejade.lensouls.handler.ElementActivityMath.indexOf(effect), level);
                    } else {
                    var inst = player.getEffect(effect);
                        need = inst == null || inst.getDuration() < 100 || inst.getAmplifier() != amp;
                    }
                    if (need) {
                        player.addEffect(new MobEffectInstance(effect, 300, amp, false, false, true));
                    }
                }
            }
        }
    }

    // ========== tooltip ==========

    public static String getStolenEntity(ItemStack stack) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return null;
        var tag = data.getUnsafe();
        return tag.contains("lensouls:stolen_entity") ? tag.getString("lensouls:stolen_entity") : null;
    }

    /** 普通 exposure 照片记录的帧内活性实体 id（拍照时注入） */
    public static String getElementEntity(ItemStack stack) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return null;
        var tag = data.getUnsafe();
        return tag.contains("lensouls:element_entity") ? tag.getString("lensouls:element_entity") : null;
    }

    /** 照片记录的实体 id：能力窃取照片取 stolen_entity，普通照片取 element_entity */
    public static String getPhotoEntity(ItemStack stack) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return null;
        var tag = data.getUnsafe();
        if (tag.contains("lensouls:stolen_entity")) return tag.getString("lensouls:stolen_entity");
        return tag.contains("lensouls:element_entity") ? tag.getString("lensouls:element_entity") : null;
    }

    /**
     * 仅读取不可变的字符串和布尔值，绝不修改或保留 CustomData 内部的标签引用。
     * 注意优先判断键是否存在，stolen 为空串也不能回退到 element。
     */
    public static PhotoEntity readPhotoEntity(ItemStack stack) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return null;
        if (data.contains("lensouls:stolen_entity")) {
            return new PhotoEntity(data.getUnsafe().getString("lensouls:stolen_entity"), true);
        }
        if (data.contains("lensouls:element_entity")) {
            return new PhotoEntity(data.getUnsafe().getString("lensouls:element_entity"), false);
        }
        return null;
    }

    /** 照片记录的实体 id（{@code stolen} = 来自能力窃取的 {@code stolen_entity} 键） */
    public record PhotoEntity(String id, boolean stolen) {
    }

    /**
     * <b>照片记录元素的唯一读取口径</b>：先认能力窃取照片的 {@code stolen_entity}，再认普通照片的
     * {@code element_entity}，然后按 id 到 {@code attacker_element} 数据包现查等级。
     * <p>
     * <b>不要往照片上写等级快照</b>（历史包袱：{@code lensouls:element_levels} 曾是一份无人读取的第二真值，
     * 会与数据包热重载脱节，已删）。等级的唯一真值是数据包，照片只负责记「拍到了哪个活性实体」。
     */
    public static Map<ElementDamage, Integer> photoElementLevels(ItemStack stack) {
        String id = getPhotoEntity(stack);
        if (id == null) return Map.of();
        ResourceLocation rl;
        try {
            rl = ResourceLocation.parse(id);
        } catch (Exception ignored) {
            return Map.of();
        }
        return AttackerElementLoader.getLevels(rl);
    }

    /**
     * 由「去重后的装备实体列表」统计各元素抑制等级。
     * 每元素等级 = 该元素活性生物数 / 2（≥2 张同元素才构成 1 级）。
     */
    public static Map<ElementDamage, Integer> countElementLevels(List<String> ids) {
        Map<ElementDamage, Integer> counts = new EnumMap<>(ElementDamage.class);
        for (String id : ids) {
            ResourceLocation rl;
            try {
                rl = ResourceLocation.parse(id);
            } catch (Exception ignored) {
                continue;
            }
            for (ElementDamage el : ElementDamage.ALL) {
                if (AttackerElementLoader.getLevel(rl, el) > 0) counts.merge(el, 1, Integer::sum);
            }
        }
        Map<ElementDamage, Integer> levels = new EnumMap<>(ElementDamage.class);
        for (Map.Entry<ElementDamage, Integer> e : counts.entrySet()) {
            int lvl = e.getValue() / 2;
            if (lvl > 0) levels.put(e.getKey(), lvl);
        }
        return levels;
    }

    /** 照片主体是否为 Boss：拍摄时打的 lensouls:is_boss 标记，或实体 id 命中首领清单（JEI/创造栏照片亦可识别） */
    public static boolean isBossPhoto(ItemStack stack) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return false;
        var tag = data.getUnsafe();
        if (tag.contains("lensouls:is_boss") && tag.getBoolean("lensouls:is_boss")) return true;
        String ent = tag.contains("lensouls:stolen_entity") ? tag.getString("lensouls:stolen_entity") : null;
        if (ent == null) ent = tag.contains("lensouls:element_entity") ? tag.getString("lensouls:element_entity") : null;
        return ent != null && BossEntityLoader.isBoss(ent);
    }

    public static boolean hasEffect(String entityId) {
        if (entityId == null) return false;
        return com.plumejade.lensouls.config.PhotoDefLoader.get(entityId) != null
                || DESCRIPTIONS.containsKey(entityId)
                || POTIONS.containsKey(entityId);
    }

    public static Set<String> getAllEntityIds() {
        Set<String> s = new HashSet<>(DESCRIPTIONS.keySet());
        s.addAll(POTIONS.keySet());
        s.addAll(com.plumejade.lensouls.config.PhotoDefLoader.allIds());
        return s;
    }

    /** 供图鉴和 JEI 展示的现行候选，旧照片仍可按 ID 访问其定义。 */
    public static Set<String> getRegisteredEntityIds() {
        Set<String> ids = getAllEntityIds();
        ids.removeIf(id -> {
            ResourceLocation key = ResourceLocation.tryParse(id);
            return key == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(key);
        });
        return ids;
    }

    /**
     * 该照片的有效描述行数（非空行）。
     */
    public static int meaningfulLineCount(String entityId) {
        var pd = com.plumejade.lensouls.config.PhotoDefLoader.get(entityId);
        List<String> lines = pd != null && !pd.lines().isEmpty() ? pd.lines() : DESCRIPTIONS.get(entityId);
        int count = 0;
        if (lines != null) {
            for (String line : lines) {
                if (line != null && !line.isEmpty()) count++;
            }
        }
        // 手写描述只保留「独特实现」，属性行由 PhotoSpecialEffects 自动生成并渲染 ⇒
        // 属性块按 1 行计入功能强度，否则删文案会静默改变命中率分档。
        if (count == 0 && !PhotoSpecialEffects.attributeEntries(entityId).isEmpty()) count = 1;
        return count;
    }

    /**
     * 该照片的**静态描述纯文本**（已剥掉 § 颜色码）——供图鉴「按 tooltip 搜索」使用。
     * <p>
     * 描述数组是本类私有静态表，外面读不到，所以这里开一个只读出口；
     * 不要图省事去反射 DESCRIPTIONS，也不要在图鉴里另抄一份文案（那就成了第二真值）。
     */
    public static String descriptionText(String entityId) {
        var pd = com.plumejade.lensouls.config.PhotoDefLoader.get(entityId);
        List<String> lines = pd != null && !pd.lines().isEmpty() ? pd.lines() : DESCRIPTIONS.get(entityId);
        if (lines == null || lines.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (String line : lines) {
            if (line == null || line.isEmpty()) continue;
            sb.append(' ').append(ChatFormatting.stripFormatting(formatPhotoLine(line, entityId)));
        }
        return sb.toString();
    }

    /** 将描述行中的 {entity} 占位符替换为当前语言下的实体译名。 */
    public static String formatPhotoLine(String line, String entityId) {
        if (line == null || !line.contains("{entity}")) return line == null ? "" : line;
        String name = Component.translatable(entityIdToTranslationKey(entityId)).getString();
        return line.replace("{entity}", name);
    }

    public static String entityIdToTranslationKey(String entityId) {
        int colon = entityId.indexOf(':');
        if (colon < 0) return "entity." + entityId;
        return "entity." + entityId.substring(0, colon) + "." + entityId.substring(colon + 1);
    }

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        String entityId = getStolenEntity(stack);
        if (entityId == null) return;

        event.getToolTip().add(Component.translatable("lensouls.photograph.entity_name",
                Component.translatable(entityIdToTranslationKey(entityId))));

        PhotoSetRegistry.appendTooltip(event, entityId);

        var pd = com.plumejade.lensouls.config.PhotoDefLoader.get(entityId);
        List<String> lines = pd != null && !pd.lines().isEmpty() ? pd.lines() : DESCRIPTIONS.get(entityId);
        String staticText = lines != null ? String.join("", lines) : "";
        List<Component> attrLines = PhotoSpecialEffects.describeAttributes(entityId, staticText);

        boolean hasDesc = lines != null && lines.stream().anyMatch(l -> l != null && !l.isEmpty());
        if (hasDesc) {
            for (String line : lines) {
                if (line == null || line.isEmpty()) continue;
                event.getToolTip().add(Component.literal(formatPhotoLine(line, entityId)));
            }
        } else if (attrLines.isEmpty()) {
            event.getToolTip().add(Component.literal("§7无特殊效果").withStyle(ChatFormatting.GRAY));
        }

        // 弱属性照片组：额外照片栏位提示
        int slotBonus = PhotoSpecialEffects.getWeakSlotBonus(entityId);
        if (slotBonus > 0) {
            event.getToolTip().add(Component.literal("§a佩戴时额外获得 " + slotBonus + " 个照片饰品栏位"));
        }

        // 动态元素活性：等级随数据包变化，tooltip 实时跟随
        try {
            var id = ResourceLocation.parse(entityId);
            ElementDamage elem = AttackerElementLoader.getElement(id);
            if (elem != null) {
                int level = AttackerElementLoader.getLevel(id, elem);
                if (level > 0) {
                    String elemName = elementCnName(elem);
                    event.getToolTip().add(Component.literal(
                            "§a佩戴时赋予 " + elemName + "活性" + level + " 效果"));
                }
            }
        } catch (Exception ignored) {
        }

        // 动态属性/元素弱点摘要：改由 Curios 原生渲染（照片槽位装备后自动显示"装备在照片栏位时"
        // 及其修饰符），此处不再手动重复输出同一份修饰符。

        // 动态元素弱点行（旧手动弱点摘要入口保留点：describeAttributes 仍用于上方"无特殊效果"回退判断）
    }

    private static String elementCnName(ElementDamage e) {
        return switch (e) {
            case FIRE -> "火";
            case WATER -> "水";
            case EARTH -> "土";
            case ENDER -> "末影";
            default -> e.getSerializedName();
        };
    }
}

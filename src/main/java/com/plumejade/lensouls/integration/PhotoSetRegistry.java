package com.plumejade.lensouls.integration;

import com.plumejade.lensouls.config.AttackerElementLoader;
import com.plumejade.lensouls.config.PhotoSetDefs;
import com.plumejade.lensouls.config.PhotoSetLoader;
import com.plumejade.lensouls.damage.ElementDamage;
import com.plumejade.lensouls.item.PhotoAlbumItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 套装查询与 tooltip 辅助。结合成员归属（{@link PhotoSetLoader}）与定义（{@link PhotoSetDefs}）。
 */
public class PhotoSetRegistry {

    /** 某实体所属套装 id 列表 */
    public static List<String> getSets(String entityId) {
        try {
            return PhotoSetLoader.getSets(ResourceLocation.parse(entityId));
        } catch (Exception e) {
            return List.of();
        }
    }

    /**
     * 计算玩家当前「满足张数要求」的所有档位（含 when 变体的全部档位；无 when 的套装只取最高档）。
     * 档位内的条件（when / cond:）由 {@link PhotoSetEffects#applyPlan} 每 tick 求值，故此处不做时间相关过滤。
     */
    /**
     * 计算玩家当前「满足张数要求」的所有档位（含 when 变体的全部档位；无 when 的套装只取最高档）。
     * 档位内的条件（when / cond:）由 {@link PhotoSetEffects#applyPlan} 每 tick 求值，故此处不做时间相关过滤。
     */
    public record ActiveSet(String setId, PhotoSetDefs.Tier tier) {}

    public static List<ActiveSet> getActiveSets(Player player, List<String> gear, int bossCount) {
        Map<String, Integer> counts = new HashMap<>();
        for (String id : gear) {
            for (String setId : getSets(id)) {
                if ("boss_barrage".equals(setId)) continue; // 首领套由照片的 Boss 标记驱动，不依赖手工清单
                counts.merge(setId, 1, Integer::sum);
            }
        }
        if (bossCount > 0) counts.merge("boss_barrage", bossCount, Integer::sum);
        List<ActiveSet> result = new ArrayList<>();
        Map<String, List<PhotoSetDefs.Tier>> bySet = new HashMap<>();
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            PhotoSetDefs.SetDef def = PhotoSetDefs.get(e.getKey());
            if (def == null) continue;
            for (PhotoSetDefs.Tier t : def.tiers()) {
                if (e.getValue() >= PhotoSetDefs.effectiveCount(e.getKey(), t)) {
                    bySet.computeIfAbsent(e.getKey(), k -> new ArrayList<>()).add(t);
                }
            }
        }
        for (Map.Entry<String, List<PhotoSetDefs.Tier>> e : bySet.entrySet()) {
            List<PhotoSetDefs.Tier> qs = e.getValue();
            boolean hasWhen = false;
            for (PhotoSetDefs.Tier t : qs) {
                if (t.when() != null) { hasWhen = true; break; }
            }
            if (hasWhen) {
                for (PhotoSetDefs.Tier t : qs) result.add(new ActiveSet(e.getKey(), t));
            } else {
                PhotoSetDefs.Tier best = null;
                for (PhotoSetDefs.Tier t : qs) {
                    if (best == null || t.count() > best.count()) best = t;
                }
                if (best != null) result.add(new ActiveSet(e.getKey(), best));
            }
        }
        return result;
    }

    public static List<PhotoSetDefs.Tier> getActiveTiers(Player player, List<String> gear, int bossCount) {
        return getActiveSets(player, gear, bossCount).stream().map(ActiveSet::tier).toList();
    }

    /** 单个档位 → 逐行带配色 Component（供背包照片效果页渲染），处理 when / cond: 前缀 */
    public static List<Component> formatTier(PhotoSetDefs.Tier t) {
        List<Component> out = new ArrayList<>();
        String whenPrefix = t.when() != null ? "§e" + condCn(t.when()) + "：" : "";
        for (String eff : t.effects()) {
            Component line = effectLine(eff);
            if (!whenPrefix.isEmpty()) line = Component.literal(whenPrefix).append(line);
            out.add(line);
        }
        return out;
    }

    /** 目标实体是否属于某套装（用于 dmg_mod 判定） */
    public static boolean isInSet(Entity entity, String setId) {
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        if (id == null) return false;
        return PhotoSetLoader.getSets(id).contains(setId);
    }

    /** 反查某套装包含的实体 id 列表（tooltip 表头用） */
    public static List<String> getMembers(String setId) {
        return new ArrayList<>(PhotoSetLoader.members(setId));
    }

    /**
     * 收集玩家「已安装」的照片主体实体 id（Curios 照片栏 + 相册内容物，按实体去重）。
     * <p>
     * 与「照片效果」面板同口径（相册里收着的照片也算已装）。原实现是
     * {@code client.tabs.PhotoSetClient#collectGearEntities} 的方法体，为了让 common 侧的
     * tooltip（{@link #appendTooltip}）复用同一份逻辑而搬到这里，客户端那边改为转发——
     * <b>不要再写第二份</b>，否则 tooltip 与面板的「已装」口径会漂移。
     */
    public static List<String> collectInstalledEntities(Player player) {
        List<String> ids = new ArrayList<>();
        if (player == null) return ids;
        try {
            CuriosApi.getCuriosInventory(player).ifPresent(handler -> {
                for (var stacksHandler : handler.getCurios().values()) {
                    IDynamicStackHandler stackHandler = stacksHandler.getStacks();
                    for (int i = 0; i < stackHandler.getSlots(); i++) {
                        ItemStack stack = stackHandler.getStackInSlot(i);
                        if (stack.isEmpty()) continue;
                        if (stack.getItem() instanceof PhotoAlbumItem) {
                            ItemContainerContents contents =
                                    stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
                            for (ItemStack photo : contents.nonEmptyItems()) addPhotoEntity(ids, photo);
                            continue;
                        }
                        addPhotoEntity(ids, stack);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
        return ids;
    }

    private static void addPhotoEntity(List<String> ids, ItemStack photo) {
        // 一次 copyTag 读两个键（stolen 优先、其次 element），口径见 PhotographEffectRegistry.readPhotoEntity
        var pe = PhotographEffectRegistry.readPhotoEntity(photo);
        if (pe == null) return;
        String n = norm(pe.id());
        if (!ids.contains(n)) ids.add(n);
    }

    /** 玩家已安装的 Boss 照片<b>种类</b>数（同 Boss 多张只算一次，与首领套张数统计同口径） */
    public static int countInstalledBossPhotos(Player player) {
        if (player == null) return 0;
        Set<String> seen = new HashSet<>();
        int n = 0;
        try {
            var handlerOpt = CuriosApi.getCuriosInventory(player);
            if (handlerOpt.isEmpty()) return 0;
            for (var sh : handlerOpt.get().getCurios().values()) {
                IDynamicStackHandler stacks = sh.getStacks();
                for (int i = 0; i < stacks.getSlots(); i++) {
                    ItemStack stack = stacks.getStackInSlot(i);
                    if (stack.isEmpty()) continue;
                    if (stack.getItem() instanceof PhotoAlbumItem) {
                        ItemContainerContents contents =
                                stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
                        for (ItemStack photo : contents.nonEmptyItems()) {
                            if (bossPhotoSeen(photo, seen)) n++;
                        }
                    } else if (bossPhotoSeen(stack, seen)) {
                        n++;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return n;
    }

    private static boolean bossPhotoSeen(ItemStack stack, Set<String> seen) {
        if (!PhotographEffectRegistry.isBossPhoto(stack)) return false;
        String ent = PhotographEffectRegistry.getPhotoEntity(stack);
        return ent != null ? seen.add(norm(ent)) : true;
    }

    /** 实体 id 归一化（补默认命名空间 / 统一写法），供「成员清单 ↔ 已安装照片」比对 */
    private static String norm(String id) {
        if (id == null) return "";
        try {
            return ResourceLocation.parse(id).toString();
        } catch (Exception e) {
            return id;
        }
    }

    /** 在照片 tooltip 中追加套装归属（含四元素抑制顶部块、译名表头、逐行配色） */
    public static void appendTooltip(ItemTooltipEvent event, String entityId) {
        Set<String> setIds = new LinkedHashSet<>(getSets(entityId));
        ItemStack stack = event.getItemStack();
        if (stack != null && PhotographEffectRegistry.isBossPhoto(stack)) {
            setIds.add("boss_barrage");
        }

        boolean shift = false;
        try {
            shift = net.minecraft.client.gui.screens.Screen.hasShiftDown();
        } catch (Exception ignored) {}

        // 四元素抑制顶部块（仅当本照片含活性时提示该元素规则；独立于套装归属，先显示）
        try {
            var id = ResourceLocation.parse(entityId);
            ElementDamage elem = AttackerElementLoader.getElement(id);
            if (elem != null) {
                int lvl = AttackerElementLoader.getLevel(id, elem);
                if (lvl > 0) {
                    String name = elementCn(elem);
                    event.getToolTip().add(Component.literal("§5每 2 张" + name + "活性照片提供 " + name
                            + "元素抑制 1 级（每 +2 张再 +1 级）；造成伤害时每种元素独立 3% 概率施加 5 秒该元素抑制")
                            .withStyle(ChatFormatting.DARK_PURPLE));
                }
            }
        } catch (Exception ignored) {}

        if (setIds.isEmpty()) return;

        event.getToolTip().add(Component.literal("§6套装：").withStyle(ChatFormatting.GOLD));
        for (String setId : setIds) {
            PhotoSetDefs.SetDef def = PhotoSetDefs.get(setId);
            if (def == null) continue;
            event.getToolTip().add(Component.literal("§a[ " + def.name() + " ]").withStyle(ChatFormatting.GREEN));
            if (!shift) continue;
            // 成员译名表头（首领套按实际张数显示）+ 动态识别：已安装的成员名绿色、未安装灰色，行尾给进度
            List<String> members = getMembers(setId);
            Player viewer = event.getEntity();
            Set<String> owned = Set.of();
            boolean dynamic = false;
            try {
                if (viewer != null) {
                    owned = new HashSet<>(collectInstalledEntities(viewer));
                    dynamic = true;
                }
            } catch (Throwable ignored) {
            }
            // 严格口径（1.5.20 用户纠偏）：染色与「已装 X/N」都只用**真实已装**
            // （Curios 照片栏 + 相册内容物）。**不要**退回「正在悬停的这张也算已装」的预览写法
            // （1.5.7 曾这么写）——那会让 JEI / 背包里任何一张还没装的照片，自己那一格永远点绿，
            // 等于谎报已装；JEI 那条路径 `getEntity()` 常常是 null，连进度行都不显示，绿得更没道理。
            // 张数走 effectiveCount：没写 count 的套装 = 动态取成员数（首领套另有口径）
            int need = def.tiers().stream().mapToInt(t -> PhotoSetDefs.effectiveCount(setId, t)).min().orElse(1);
            MutableComponent head = Component.literal("  ").withStyle(ChatFormatting.GRAY)
                    .append(Component.literal("集齐 ").withStyle(ChatFormatting.GRAY));
            if (setId.equals("boss_barrage")) {
                need = def.tiers().stream().mapToInt(t -> PhotoSetDefs.effectiveCount(setId, t)).max().orElse(1);
                head.append(Component.literal(need + " 张首领").withStyle(ChatFormatting.GRAY));
            } else {
                for (int i = 0; i < members.size(); i++) {
                    if (i > 0) head.append(Component.literal("/").withStyle(ChatFormatting.DARK_GRAY));
                    String memberId = members.get(i);
                    head.append(Component.literal(entityName(memberId))
                            .withStyle(owned.contains(norm(memberId)) ? ChatFormatting.GREEN : ChatFormatting.GRAY));
                }
            }
            head.append(Component.literal(" 照片，触发效果").withStyle(ChatFormatting.GRAY));
            if (dynamic) {
                int have;
                if (setId.equals("boss_barrage")) {
                    have = countInstalledBossPhotos(viewer);
                } else {
                    have = 0;
                    for (String memberId : members) {
                        if (owned.contains(norm(memberId))) have++;
                    }
                }
                have = Math.min(have, need);
                // 硬编码中文 → lang 键（与图鉴套装页共用一条进度口径，文案不会再各写一份）
                head.append(Component.translatable("gui.lensouls.photos.prog.equipped", have, need)
                        .withStyle(have >= need ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY));
            }
            event.getToolTip().add(head);
            for (PhotoSetDefs.Tier t : def.tiers()) {
                String whenPrefix = t.when() != null ? "§e" + condCn(t.when()) + "：" : "";
                for (String eff : t.effects()) {
                    Component line = effectLine(eff);
                    if (!whenPrefix.isEmpty()) line = Component.literal(whenPrefix).append(line);
                    event.getToolTip().add(Component.literal("  ").append(line));
                }
            }
        }
        if (!shift) {
            event.getToolTip().add(Component.literal("§7（Shift 查看套装效果）").withStyle(ChatFormatting.GRAY));
        }
    }

    /** 实体 id → 译名（取官方 entity 描述） */
    private static String entityName(String id) {
        try {
            ResourceLocation rl = ResourceLocation.parse(id);
            EntityType<?> et = BuiltInRegistries.ENTITY_TYPE.getOptional(rl).orElse(null);
            if (et != null) return et.getDescription().getString();
            return Component.translatable("entity." + id.replace(':', '.')).getString();
        } catch (Exception e) {
            return id;
        }
    }

    /** 单个效果 token → 带配色的 Component（处理 cond: 前缀） */
    private static Component effectLine(String token) {
        String cond = null;
        String inner = token;
        if (token.startsWith("cond:")) {
            int bar = token.indexOf('|');
            if (bar >= 0) {
                cond = token.substring(5, bar);
                inner = token.substring(bar + 1);
            }
        }
        ChatFormatting color = effectColor(inner);
        Component base = Component.literal(effectText(inner)).withStyle(color);
        if (cond != null) {
            return Component.literal("§e" + condCn(cond) + "：").append(base);
        }
        return base;
    }

    /** 效果中文文本 */
    private static String effectText(String inner) {
        String[] p = inner.split(":");
        if (p.length == 0) return inner;
        // 兼容 defs 里 immune_fire / immune_explosion（无冒号）写法
        if (p[0].startsWith("immune_")) {
            String flag = p[0].substring("immune_".length());
            return "你免疫" + switch (flag) {
                case "fire" -> "火焰";
                case "explosion" -> "爆炸";
                case "poison" -> "中毒";
                case "wither" -> "凋零";
                case "projectile" -> "抛射物";
                case "fall" -> "摔落";
                default -> flag;
            } + "伤害";
        }
        try {
            return switch (p[0]) {
                case "maxhp" -> "最大生命值 +" + pct(Double.parseDouble(p[1]));
                case "speed" -> "移动速度 +" + pct(Double.parseDouble(p[1]));
                case "armor" -> "护甲值 +" + pct(Double.parseDouble(p[1]));
                case "kb_resist" -> "击退抗性 +" + pct(Double.parseDouble(p[1]));
                case "elem_activity" -> elementCn(ElementDamage.byName(p[1])) + "元素活性 +" + p[2];
                case "immune" -> "你免疫" + switch (p[1]) {
                    case "fire" -> "火焰";
                    case "explosion" -> "爆炸";
                    case "poison" -> "中毒";
                    case "wither" -> "凋零";
                    case "projectile" -> "抛射物";
                    case "fall" -> "摔落";
                    default -> p[1];
                } + "伤害";
                case "env" -> switch (p[1]) {
                    case "water_breath" -> "赋予水下呼吸效果";
                    case "swim" -> "赋予海豚恩典效果";
                    case "dark_invis" -> "赋予隐身效果";
                    case "flight" -> "获得创造飞行（飞行时受到伤害增加）";
                    default -> "环境效果:" + p[1];
                };
                case "death_revive" -> p[1] + " 次不死图腾机会";
                case "dodge" -> "受击 " + pct(Double.parseDouble(p[1])) + " 概率闪避这次伤害";
                case "on_hit_effect" -> "造成伤害时 " + pct(Double.parseDouble(p[2])) + " 概率附加"
                        + effectNameCn(p[1]) + ampCn(Integer.parseInt(p[4])) + "效果";
                case "on_hit_suppress" -> "造成伤害时 " + pct(Double.parseDouble(p[2])) + " 概率施加"
                        + elementCn(ElementDamage.byName(p[1])) + "元素抑制";
                case "dmg_mod" -> "boss_barrage".equals(p[1])
                        ? "对 200 血以上的生物造成伤害 +" + pct(Double.parseDouble(p[2]) - 1.0)
                        : "对套装所需的这几种生物造成伤害 +" + pct(Double.parseDouble(p[2]) - 1.0);
                case "dmg_taken" -> "boss_barrage".equals(p[1])
                        ? "受到 200 血以上的生物伤害 -" + pct(1.0 - Double.parseDouble(p[2]))
                        : "受到套装所需的这几种生物伤害 -" + pct(1.0 - Double.parseDouble(p[2]));
                case "infusion_boost" -> "元素活性等级 +" + p[1];
                case "speed_mult" -> "移动速度 ×" + p[1] + "（独立乘区）";
                case "dmg_element" -> "你造成的" + elementKindCn(p[1]) + "伤害 ×" + p[2];
                case "dot_mult" -> elementCn(ElementDamage.byName(p[1])) + "元素 DoT 伤害 ×" + p[2];
                case "convert_eff" -> "获得" + effectNameCn(p[1]) + "时转为" + effectNameCn(p[2]) + "效果";
                case "convert_heal" -> "获得" + effectNameCn(p[1]) + "时回复 " + p[2] + " 点生命";
                case "convert_buff" -> "获得" + effectNameCn(p[1]) + "时获得 "
                        + pct(Double.parseDouble(p[2])) + " 增伤（" + p[3] + " 秒）";
                case "barrage_trigger" -> "弹幕额外触发 " + p[1] + " 次";
                case "barrage_dmg" -> "弹幕伤害 ×" + p[1];
                case "barrage_mutator" -> "弹幕变体：" + mutatorCn(p[1]);
                case "waive_drawback" -> "豁免 " + entityName(inner.substring(inner.indexOf(':') + 1)) + " 照片的负面词条";
                case "armor_pen" -> "物理护甲穿透 " + signedPct(Double.parseDouble(p[1]));
                case "toughness_pen" -> "非物理韧性穿透 " + signedPct(Double.parseDouble(p[1]));
                case "barrage_slots" -> "弹幕并发上限 " + signedNum(Double.parseDouble(p[1]));
                case "barrage_stamina_cost" -> "弹幕精力消耗 " + signedPct(Double.parseDouble(p[1]));
                case "barrage_damage" -> "弹幕伤害 " + signedPct(Double.parseDouble(p[1]));
                case "dot_damage" -> "持续伤害 " + signedPct(Double.parseDouble(p[1]));
                case "dot_tick_rate" -> "持续伤害跳频 " + signedPct(Double.parseDouble(p[1]));
                case "phantom_damage" -> "镜魂幻灵伤害 " + signedPct(Double.parseDouble(p[1]));
                case "phantom_duration" -> "镜魂幻灵持续时长 " + signedPct(Double.parseDouble(p[1]));
                case "phantom_cooldown" -> "镜魂冷却 " + signedPct(Double.parseDouble(p[1]));
                case "phantom_max_active" -> "幻灵并发上限 " + signedNum(Double.parseDouble(p[1]));
                case "phantom_aoe_mult" -> "幻灵入场冲击 " + signedPct(Double.parseDouble(p[1]));
                case "phantom_elem_bonus" -> "幻灵元素活性等级 " + signedNum(Double.parseDouble(p[1]));
                case "phantom_owner_dmg" -> {
                    double v = Double.parseDouble(p[1]);
                    yield "场上有自家幻灵存活时，自身伤害 +" + pct(v > 1.0 ? v / 100.0 : v);
                }
                case "phantom_hit_cdr" -> "集火自家幻灵目标时，所有冷却中镜魂缩减 " + p[1] + " 秒（内置冷却 1 秒）";
                case "phantom_taunt" -> "幻灵入场 " + String.format(java.util.Locale.ROOT, "%.1f", Integer.parseInt(p[1]) / 20.0) + " 秒内强制嘲讽周围非首领敌怪（16 格）";
                case "phantom_phase2_sync" -> "同源二阶段觉醒：佩戴同源 Boss 照片时直接以二阶段降临（无二阶段则驻场 +20%、入场冲击 +25%）";
                case "phantom_panel_ratio" -> "幻灵继承攻击面板 " + signedPct(Double.parseDouble(p[1]));
                case "phantom_inherit_dot" -> "幻灵命中可触发召唤者的持续伤害效果（单目标冷却 0.5 秒）";
                case "phantom_inherit_suppress" -> "幻灵命中可触发召唤者的元素抑制与命中减益（单目标冷却 0.5 秒）";
                case "phantom_inherit_barrage" -> "幻灵命中可协同触发 1 发召唤者的照片弹幕（冷却 1.5 秒）";
                case "phantom_inherit_pen" -> "幻灵攻击继承召唤者的护甲穿透与韧性穿透";
                case "switch_cooldown" -> "虚与实切换冷却 " + signedPct(Double.parseDouble(p[1]));
                case "switch_skill_damage" -> "虚与实切换技伤害 " + signedPct(Double.parseDouble(p[1]));
                case "switch_red_duration" -> "虚与实红槽增伤时长 " + signedPct(Double.parseDouble(p[1]));
                case "switch_parry_bonus" -> "虚与实蓝槽弹反增幅 " + signedPct(Double.parseDouble(p[1]));
                case "dg_damage" -> "次元枪伤害 " + signedPct(Double.parseDouble(p[1]));
                case "dg_fire_rate" -> "次元枪射速与蓄力耗时 " + signedPct(Double.parseDouble(p[1]));
                case "dg_ammo_regen" -> "次元枪回弹速度 " + signedPct(Double.parseDouble(p[1]));
                case "max_stamina_bonus" -> "最大精力 " + signedNum(Double.parseDouble(p[1]));
                case "stamina_regen_bonus" -> "精力回复 " + signedNum(Double.parseDouble(p[1]));
                case "ronin_charge_speed" -> "浪人剑技蓄力速率 " + signedPct(Double.parseDouble(p[1]));
                case "ronin_perfect_mult" -> "浪人力击完美倍率 " + signedPct(Double.parseDouble(p[1]));
                case "ronin_speed_damage" -> "浪人迅击移速转伤 " + signedPct(Double.parseDouble(p[1]));
                case "ronin_stance_cost" -> "浪人架势精力消耗 " + signedPct(Double.parseDouble(p[1]));
                case "gy_construct_damage" -> "构造体伤害 " + signedPct(Double.parseDouble(p[1]));
                case "gy_shield_capacity" -> "光点护盾上限 " + signedPct(Double.parseDouble(p[1]));
                case "gy_shield_cooldown" -> "光点护盾冷却 " + signedPct(Double.parseDouble(p[1]));
                case "irons_artifice" -> p.length >= 3
                        ? formatDynamicAttrText("irons_artifice", p[1], Double.parseDouble(p[2]), p.length >= 4 ? p[3] : null)
                        : inner;
                case "attr" -> p.length >= 4
                        ? formatDynamicAttrText(p[1], p[2], Double.parseDouble(p[3]), p.length >= 5 ? p[4] : null)
                        : inner;
                default -> inner;
            };
        } catch (Exception e) {
            return inner;
        }
    }

    /**
     * 效果行配色按「对玩家自己有利 / 有害」判定：§a 有利、§7 中性。
     * 「进攻类」词条（造成的元素伤害、元素 DoT、弹幕强化、给敌人挂负面/元素抑制、
     * 对特定生物增伤、受到它们伤害减少）全部是<b>玩家打出去或吃到的增益</b>，因此统一绿色；
     * §c 只留给真正对玩家有害的条目。§9 机动/增益与 §5 转化仍是分类色，不参与利弊判定。
     */
    private static ChatFormatting effectColor(String inner) {
        String[] p = inner.split(":");
        if (p[0].startsWith("immune_")) return ChatFormatting.GREEN;
        try {
            if ("irons_artifice".equals(p[0]) && p.length >= 3) {
                double amt = Double.parseDouble(p[2]);
                if ("force_auto_fire".equals(p[1])) return amt > 0 ? ChatFormatting.GREEN : ChatFormatting.RED;
                boolean lowerIsBetter = isLowerBetterIronAttr(p[1]);
                return (lowerIsBetter ? amt < 0 : amt > 0) ? ChatFormatting.GREEN : ChatFormatting.RED;
            }
            if ("attr".equals(p[0]) && p.length >= 4) {
                double amt = Double.parseDouble(p[3]);
                if ("irons_artifice".equals(p[1])) {
                    if ("force_auto_fire".equals(p[2])) return amt > 0 ? ChatFormatting.GREEN : ChatFormatting.RED;
                    boolean lowerIsBetter = isLowerBetterIronAttr(p[2]);
                    return (lowerIsBetter ? amt < 0 : amt > 0) ? ChatFormatting.GREEN : ChatFormatting.RED;
                }
                return amt >= 0 ? ChatFormatting.GREEN : ChatFormatting.RED;
            }
            if (isLowerBetterLensoulsAttr(p[0]) && p.length >= 2) {
                return Double.parseDouble(p[1]) <= 0 ? ChatFormatting.GREEN : ChatFormatting.RED;
            }
            if (isHigherBetterLensoulsAttr(p[0]) && p.length >= 2) {
                return Double.parseDouble(p[1]) >= 0 ? ChatFormatting.GREEN : ChatFormatting.RED;
            }
        } catch (NumberFormatException ignored) {}
        return switch (p[0]) {
            case "dmg_mod", "dmg_taken", "barrage_trigger", "barrage_dmg", "barrage_mutator", "waive_drawback",
                 "on_hit_effect", "on_hit_suppress", "dmg_element", "dot_mult",
                 "phantom_owner_dmg", "phantom_hit_cdr", "phantom_taunt", "phantom_phase2_sync",
                 "phantom_inherit_dot", "phantom_inherit_suppress", "phantom_inherit_barrage", "phantom_inherit_pen" -> ChatFormatting.GREEN;
            case "maxhp", "armor", "kb_resist", "immune", "dodge", "death_revive" -> ChatFormatting.GREEN;
            case "speed", "speed_mult", "env", "infusion_boost", "elem_activity" -> ChatFormatting.BLUE;
            case "convert_eff", "convert_heal", "convert_buff" -> ChatFormatting.DARK_PURPLE;
            default -> ChatFormatting.GRAY;
        };
    }

    private static boolean isLowerBetterLensoulsAttr(String key) {
        return switch (key) {
            case "phantom_cooldown", "switch_cooldown", "barrage_stamina_cost",
                 "ronin_stance_cost", "gy_shield_cooldown", "dg_fire_rate" -> true;
            default -> false;
        };
    }

    private static boolean isHigherBetterLensoulsAttr(String key) {
        return switch (key) {
            case "armor_pen", "toughness_pen", "barrage_slots", "barrage_damage",
                 "dot_damage", "dot_tick_rate", "phantom_damage", "phantom_duration",
                 "phantom_max_active", "phantom_aoe_mult", "phantom_elem_bonus", "phantom_panel_ratio",
                 "switch_skill_damage", "switch_red_duration", "switch_parry_bonus",
                 "dg_damage", "dg_ammo_regen", "max_stamina_bonus", "stamina_regen_bonus",
                 "ronin_charge_speed", "ronin_perfect_mult", "ronin_speed_damage",
                 "gy_construct_damage", "gy_shield_capacity" -> true;
            default -> false;
        };
    }

    private static boolean isLowerBetterIronAttr(String path) {
        return switch (path) {
            case "spread", "camera_recoil_multiplier", "in_air_penalty",
                 "ammo_consume_chance", "character_blowback" -> true;
            default -> false;
        };
    }

    private static String formatDynamicAttrText(String ns, String path, double amount, String opStr) {
        if ("irons_artifice".equals(ns) && "force_auto_fire".equals(path)) {
            return amount > 0 ? "火器强制开启全自动开火" : "火器关闭强制全自动开火";
        }
        String name;
        if ("irons_artifice".equals(ns)) {
            name = ironAttrCn(path);
        } else {
            ResourceLocation rl = ResourceLocation.tryParse(ns + ":" + path);
            var holderOpt = rl != null ? BuiltInRegistries.ATTRIBUTE.getHolder(rl) : java.util.Optional.<net.minecraft.core.Holder.Reference<net.minecraft.world.entity.ai.attributes.Attribute>>empty();
            name = holderOpt.map(h -> Component.translatable(h.value().getDescriptionId()).getString())
                    .orElse(ns + ":" + path);
        }
        boolean isAdd = opStr != null
                ? ("add".equalsIgnoreCase(opStr) || "add_value".equalsIgnoreCase(opStr))
                : ("irons_artifice".equals(ns) && isIronAddValueDefault(path));
        return name + " " + (isAdd ? signedNum(amount) : signedPct(amount));
    }

    private static boolean isIronAddValueDefault(String path) {
        return switch (path) {
            case "projectile_count", "piercing", "ricochet", "leech", "force_auto_fire", "breaks_blocks" -> true;
            default -> false;
        };
    }

    private static String ironAttrCn(String path) {
        return switch (path) {
            case "reload_speed_multiplier" -> "火器装填速度";
            case "fire_rate" -> "火器射速";
            case "camera_recoil_multiplier" -> "火器后坐力";
            case "spread" -> "火器散布";
            case "in_air_penalty" -> "火器空中射击惩罚";
            case "character_blowback" -> "火器开火击退反作用";
            case "damage" -> "火器弹丸伤害";
            case "projectile_count" -> "火器单发弹丸数";
            case "ammo_consume_chance" -> "火器耗弹概率";
            case "bullet_speed" -> "火器弹速";
            case "piercing" -> "火器弹丸穿透";
            case "ricochet" -> "火器弹丸跳弹";
            case "seeking" -> "火器弹丸追踪强度";
            case "leech" -> "火器吸血弹上限";
            case "force_auto_fire" -> "火器强制全自动开火";
            default -> "irons_artifice:" + path;
        };
    }

    private static String mutatorCn(String id) {
        return switch (id) {
            case "split_fan" -> "扇形分裂";
            case "homing_lock" -> "追踪锁定";
            case "ricochet" -> "弹道跳弹";
            case "orbital_guard" -> "环绕护卫";
            case "echo_aftershock" -> "余震回响";
            case "overcharge" -> "过载增幅";
            case "siphon_stamina" -> "吸精回复";
            case "focus_volley" -> "聚焦齐射";
            case "elemental_imbue" -> "元素附魔";
            case "frostfire_fusion" -> "霜焰共鸣";
            case "switch_salvo" -> "切换齐射";
            case "counter_riposte" -> "弹反破招";
            default -> id;
        };
    }

    private static String pct(double x) {
        return ((int) Math.round(x * 100)) + "%";
    }

    private static String signedPct(double x) {
        int v = (int) Math.round(x * 100);
        return (v >= 0 ? "+" : "") + v + "%";
    }

    private static String signedNum(double x) {
        if (Math.abs(x - Math.rint(x)) < 1e-6) {
            long v = Math.round(x);
            return (v >= 0 ? "+" : "") + v;
        }
        return String.format(java.util.Locale.ROOT, "%+.2f", x);
    }

    /** dmg_element 的四类伤害中文名 */
    private static String elementKindCn(String kind) {
        return switch (kind) {
            case "fire" -> "火焰";
            case "freeze" -> "冰冻";
            case "wither" -> "凋零";
            case "poison" -> "中毒";
            default -> kind;
        };
    }

    private static String ampCn(int amp) {
        return amp <= 0 ? "" : (amp + 1) + "";
    }

    /** 条件中文 */
    private static String condCn(String c) {
        String[] kv = c.split(":");
        return switch (kv[0]) {
            case "night" -> "夜间";
            case "day" -> "白昼";
            case "water" -> "水中";
            case "fire" -> "燃烧时";
            case "flying" -> "飞行时";
            case "armor_gt" -> "护甲>" + kv[1];
            case "hp_gt" -> "生命>" + kv[1];
            case "has_eff" -> "持有" + effectNameCn(kv[1]);
            default -> c;
        };
    }

    private static String elementCn(ElementDamage e) {
        return switch (e) {
            case FIRE -> "火";
            case WATER -> "水";
            case EARTH -> "土";
            case ENDER -> "末影";
            default -> e.getSerializedName();
        };
    }

    private static String effectNameCn(String name) {
        return switch (name) {
            case "weak" -> "虚弱";
            case "slow" -> "缓慢";
            case "poison" -> "中毒";
            case "wither" -> "凋零";
            case "blind" -> "失明";
            case "healing" -> "再生";
            case "speed" -> "迅捷";
            case "strength" -> "力量";
            case "fire_resist" -> "抗火";
            case "invis" -> "隐身";
            case "jump" -> "跳跃";
            case "night_vision" -> "夜视";
            case "resistance" -> "抗性提升";
            case "water_breath" -> "水下呼吸";
            case "haste" -> "急迫";
            case "fire" -> "火";
            default -> name;
        };
    }
}

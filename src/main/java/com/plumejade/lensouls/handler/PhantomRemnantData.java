package com.plumejade.lensouls.handler;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;
import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.item.ModItems;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotAttribute;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 虚影残像的数据层：捕获玩家全部物品/经验 → 写进容器物品；以及按**原槽位**归还。
 * <p>
 * 复刻自 Enigmatic Legacy 的 Extradimensional Vessel（1.20.X 源码），并按 1.21.1 与需求调整：
 * <ul>
 *   <li><b>1.21.1 适配</b>：EL 用 {@code ItemStack.serializeNBT()} 存子物品（该方法已移除）。
 *       这里改用原版 {@link DataComponents#CONTAINER}（{@link ItemContainerContents}）承载物品本体
 *       —— 序列化交给原版自己的组件编解码器，不需要手动碰 {@code NbtOps}/注册表上下文；
 *       槽位归属另存为与物品<b>同序</b>的字符串表（{@code inv:12} / {@code curio:ring:1} / {@code drop}）。</li>
 *   <li><b>槽位精确归位</b>：EL 只用 {@code inventory.add()} 随便塞；这里优先放回<b>原槽位</b>
 *       （含 Curios 槽位），原槽位被占用才退回背包，再放不下才掉在原地 —— 对应
 *       「自动回归当时的物品栏，饰品等的状态」。</li>
 *   <li><b>扩栏饰品优先装备</b>（1.7.95 修复）：见 {@link #restore} 的分轮归还说明 ——
 *       先装「会加饰品栏位」的饰品并把栏位加成当场结算，再装其余饰品，
 *       避免按记忆栏位放时因为槽位数还没长出来而被拦回背包。</li>
 *   <li><b>经验全部收走</b>（EL 只存一部分）。</li>
 * </ul>
 */
public final class PhantomRemnantData {

    private static final String TAG_XP = "lensouls:remnant_xp";
    private static final String TAG_LEVEL = "lensouls:remnant_level";
    private static final String TAG_PROGRESS = "lensouls:remnant_progress";
    private static final String TAG_SLOTS = "lensouls:remnant_slots";
    /** 死亡瞬间各 Curios 容器的实际槽位数（identifier → slots） */
    private static final String TAG_SIZES = "lensouls:remnant_sizes";
    private static final String TAG_OWNER = "lensouls:remnant_owner";
    private static final String TAG_PRESENT = "lensouls:remnant_present";

    /** 原版 ItemContainerContents 的容量上限 */
    public static final int MAX_STORED = 256;

    private PhantomRemnantData() {
    }

    // ==================== 槽位表读写 ====================

    private static List<String> readSlots(ItemStack remnant) {
        List<String> slots = new ArrayList<>();
        CustomData data = remnant.get(DataComponents.CUSTOM_DATA);
        if (data == null) return slots;
        ListTag list = data.getUnsafe().getList(TAG_SLOTS, Tag.TAG_STRING);
        for (int i = 0; i < list.size(); i++) slots.add(list.getString(i));
        return slots;
    }

    private static void writeSlots(ItemStack remnant, List<String> slots) {
        CustomData data = remnant.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        CompoundTag tag = data.copyTag();
        ListTag list = new ListTag();
        for (String slot : slots) list.add(StringTag.valueOf(slot));
        tag.put(TAG_SLOTS, list);
        remnant.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    private static List<ItemStack> readItems(ItemStack remnant) {
        // 1.21.1 的 nonEmptyItems() 返回 Iterable（顺序与写入一致）
        List<ItemStack> items = new ArrayList<>();
        for (ItemStack stored : remnant.getOrDefault(DataComponents.CONTAINER,
                ItemContainerContents.EMPTY).nonEmptyItems()) {
            items.add(stored);
        }
        return items;
    }

    // ==================== 捕获 ====================

    /**
     * 把玩家的全部物品与全部经验打包成一个虚影残像物品。
     * <p>
     * 物品来源有三处，互不重叠（Curios 掉落时会<b>先把物品从槽位取出</b>，
     * 所以「槽位还有的」与「掉落列表里有的」不可能同时命中同一个物品）：
     * <ol>
     *   <li>玩家 Inventory（1.21 的 {@code Inventory} 已包含主背包 0-35、盔甲 36-39、副手 40）；</li>
     *   <li>Curios 全部槽位（记录槽位标识符 + 下标，用于归位；并记录<b>各容器当时的尺寸</b>
     *       —— 那些「按已装备内容推导」的加成（如照片栏位 +8）在死亡后会随之归零，
     *       只有尺寸能当归还时的凭据）；</li>
     *   <li>{@code LivingDropsEvent} 的掉落列表（Curios 已先行丢出的饰品等）。</li>
     * </ol>
     *
     * @param extraDrops 死亡掉落列表（可为 null）
     */
    public static ItemStack capture(ServerPlayer player, Collection<ItemEntity> extraDrops) {
        List<ItemStack> items = new ArrayList<>();
        List<String> slots = new ArrayList<>();
        CompoundTag sizes = new CompoundTag();

        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.isEmpty()) continue;
            items.add(stack.copy());
            slots.add("inv:" + i);
            inv.setItem(i, ItemStack.EMPTY);
        }

        CuriosApi.getCuriosInventory(player).ifPresent(handler -> {
            for (var entry : handler.getCurios().entrySet()) {
                var stacks = entry.getValue().getStacks();
                // 记下此刻的容器尺寸（含「按内容/状态推导」的那部分加成，例如照片栏位 +8）：
                // 归还时这些加成可能已经不在（照片被搬空 ⇒ 推导值归零），只有尺寸能当凭据
                int slotsNow = stacks.getSlots();
                if (slotsNow > 0) sizes.putInt(entry.getKey(), slotsNow);
                for (int i = 0; i < slotsNow; i++) {
                    ItemStack stack = stacks.getStackInSlot(i);
                    if (stack.isEmpty()) continue;
                    // 虚影核心自身「死亡不掉落」（ALWAYS_KEEP）：不搬进容器、也不清空该槽位，
                    // 否则 Curios 的保留规则会被这里的清空动作抵消。
                    if (stack.is(ModItems.PHANTOM_CORE.get())) continue;
                    items.add(stack.copy());
                    slots.add("curio:" + entry.getKey() + ":" + i);
                    stacks.setStackInSlot(i, ItemStack.EMPTY);
                }
            }
        });

        if (extraDrops != null) {
            for (ItemEntity drop : extraDrops) {
                ItemStack stack = drop.getItem();
                if (stack.isEmpty()) continue;
                items.add(stack.copy());
                slots.add("drop");
                drop.setItem(ItemStack.EMPTY);
            }
        }

        ItemStack remnant = new ItemStack(ModItems.PHANTOM_REMNANT.get());
        remnant.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));

        CompoundTag tag = new CompoundTag();
        ListTag slotList = new ListTag();
        for (String slot : slots) slotList.add(StringTag.valueOf(slot));
        tag.put(TAG_SLOTS, slotList);
        if (!sizes.isEmpty()) tag.put(TAG_SIZES, sizes);
        // 经验：以「等级 + 当前级进度」为权威（玩家看到的就是等级），总额备用
        tag.putInt(TAG_LEVEL, player.experienceLevel);
        tag.putFloat(TAG_PROGRESS, player.experienceProgress);
        tag.putInt(TAG_XP, player.totalExperience);
        tag.putUUID(TAG_OWNER, player.getUUID());
        tag.putBoolean(TAG_PRESENT, true);
        remnant.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));

        // 经验全部收进容器
        int storedXp = player.totalExperience;
        player.totalExperience = 0;
        player.experienceLevel = 0;
        player.experienceProgress = 0.0F;

        LenSouls.LOGGER.info("[PhantomRemnant] 缓存 {} 件物品 / 等级 {} (+{}%) / totalXP {}",
                items.size(), tag.getInt(TAG_LEVEL), tag.getFloat(TAG_PROGRESS), storedXp);

        return remnant;
    }

    // ==================== 归还 ====================

    /**
     * 把容器内容按原槽位归还给玩家。
     * <p>
     * <b>归还分轮（顺序就是这次修复的核心，别随手改回单轮）：</b>
     * <ol>
     *   <li><b>槽位准备</b>（{@link #reserveCurioCapacity}）：先让「推导型」槽位加成回来
     *       （照片栏位按已装备照片推导、⑦e12 首饰栏按诅咒状态推导），再把容器临时顶到
     *       死亡时的尺寸 —— 死亡会把容器搬空，推导值随之归零、容器缩回基础尺寸，
     *       不做这一步「记忆槽位」就是空的。</li>
     *   <li><b>先装「会加饰品栏位」的饰品</b>（Curios 的 {@link SlotAttribute} 加成 &gt; 0，
     *       例如「+1 戒指栏」的戒指）。这类饰品的栏位加成是
     *       <b>「写进槽位 → 下一个玩家刻由 CuriosEventHandler 结算」</b>的：
     *       {@code DynamicStackHandler.setStackInSlot} 只写物品，{@code addTransientSlotModifiers} +
     *       {@code update()}（→ {@code resize()} → {@code grow()}）要等到下一刻才发生。
     *       所以单轮归还时，后一件戒指面对的仍是旧槽位数 ⇒ 越界/校验失败 ⇒ 退回背包，
     *       正是「按记忆栏位放，却因为槽位不够被拦回背包」的成因。</li>
     *   <li>装完一件扩栏饰品就 <b>当场结算一次</b>（{@link #applySlotExpansionNow}），让下一件饰品
     *       立刻看到长出来的新槽位；连续多件扩栏饰品也能逐个叠加。</li>
     *   <li>再装<b>其余饰品</b>（原槽 → 同组空位 → 跨容器兜底），然后放<b>原版槽位</b>的物品。</li>
     *   <li><b>重试轮</b>：前几轮没落位的饰品再试一次（万一某件扩栏饰品是在第 3 轮才装上的）。</li>
     *   <li>最后才塞背包，背包也塞不下才掉在原地 —— 绝不会因为顺序问题丢东西。</li>
     *   <li><b>槽位收尾</b>：物品就位后重算推导型加成，再撤掉临时顶开的尺寸（顺序不可颠倒）。</li>
     * </ol>
     *
     * @return 是否确实归还了一次（false = 这是个空容器/已被领取过）
     */
    public static boolean restore(ServerPlayer player, ItemStack remnant) {
        CustomData data = remnant.get(DataComponents.CUSTOM_DATA);
        if (data == null) return false;
        CompoundTag tag = data.copyTag();
        if (!tag.getBoolean(TAG_PRESENT)) return false;

        List<ItemStack> items = readItems(remnant);
        List<String> slots = readSlots(remnant);

        // ── 1) 先发经验 ──
        // 必须放在物品循环之前：万一某件物品归还时抛异常，经验也不会被整段跳过
        //（这正是上一版「物品回来了、经验没回来」最可能的机制）。
        int level = tag.getInt(TAG_LEVEL);
        float progress = tag.getFloat(TAG_PROGRESS);
        int xp = xpForLevel(level, progress);
        if (xp <= 0) xp = tag.getInt(TAG_XP);   // 等级为 0 时退回总额备用值
        if (xp > 0) {
            try {
                player.giveExperiencePoints(xp);
            } catch (Exception e) {
                LenSouls.LOGGER.error("[PhantomRemnant] 经验发放失败（{} 点）", xp, e);
            }
        }

        // ── 2) 按原槽位归还物品；逐件兜底，单件失败不影响其余 ──
        Inventory inv = player.getInventory();
        int failed = 0;
        int expanders = 0;
        boolean[] placed = new boolean[items.size()];

        // 2.0 槽位准备（本批修复的核心，别删）——
        // Curios 里有一类槽位加成**不是饰品物品给出的**，而是「按玩家当前状态/已装备内容推导」的
        // （照片栏位按已装备照片推导，⑦e12 首饰栏按诅咒状态推导）。死亡瞬间容器被搬空 ⇒
        // 推导值归零 ⇒ 容器缩回基础尺寸（照片栏 11 → 3），几秒后拾取归还时按记忆槽位放就装不下，
        // 越界的照片被挤回背包（实测症状）。所以先把尺寸还原成「死亡那一刻的样子」：
        //   ① refresh：让与内容无关的推导加成先回来（e12 首饰栏、e14 照片栏偏移）；
        //   ② growTo：仍不够的容器用临时槽位修饰符顶到记忆尺寸，让物品先进得去。
        int capacityFilled = 0;
        try {
            CurioSlotBonuses.refresh(player);
            capacityFilled = reserveCurioCapacity(player, tag, items, slots);
        } catch (Exception e) {
            failed++;
            LenSouls.LOGGER.warn("[PhantomRemnant] 槽位准备失败，按当前尺寸继续归还", e);
        }

        // 2.1 扩栏饰品优先（每装上一件就立刻把栏位加成结算掉）
        for (int i = 0; i < items.size(); i++) {
            String slot = slotOf(slots, i);
            ItemStack stack = items.get(i);
            if (stack.isEmpty() || !isCurioSlot(slot) || !expandsCurioSlots(player, slot, stack)) continue;
            try {
                CurioPlacement at = placeInCurio(player, slot, stack);
                if (at != null) {
                    placed[i] = true;
                    applySlotExpansionNow(player, at, stack);
                    expanders++;
                }
            } catch (Exception e) {
                failed++;
                LenSouls.LOGGER.warn("[PhantomRemnant] 扩栏饰品「{}」提前装备失败，稍后重试",
                        stack.getHoverName().getString(), e);
            }
        }

        // 2.2 其余饰品（此时扩栏带来的新槽位已经存在）
        for (int i = 0; i < items.size(); i++) {
            String slot = slotOf(slots, i);
            ItemStack stack = items.get(i);
            if (stack.isEmpty() || placed[i] || !isCurioSlot(slot)) continue;
            try {
                // 万一某件扩栏饰品只在这一轮才装上，同样立刻结算，给重试轮铺路
                boolean expander = expandsCurioSlots(player, slot, stack);
                CurioPlacement at = placeInCurio(player, slot, stack);
                if (at != null) {
                    placed[i] = true;
                    if (expander) applySlotExpansionNow(player, at, stack);
                }
            } catch (Exception e) {
                failed++;
                LenSouls.LOGGER.warn("[PhantomRemnant] 第 {} 件饰品归位失败，稍后重试", i, e);
            }
        }

        // 2.3 原版槽位（背包 / 盔甲 / 副手）—— 优先原槽位，其次背包空位
        for (int i = 0; i < items.size(); i++) {
            String slot = slotOf(slots, i);
            ItemStack stack = items.get(i);
            if (stack.isEmpty() || placed[i] || isCurioSlot(slot)) continue;
            try {
                // 注意：原槽位放回时放进去的是 stack 本身，不能再用 stack.isEmpty() 当判据
                placed[i] = placeInInventory(inv, slot, stack);
            } catch (Exception e) {
                failed++;
                LenSouls.LOGGER.warn("[PhantomRemnant] 第 {} 件物品归位失败，最后兜底", i, e);
            }
        }

        // 2.4 重试轮：仍没落位的饰品再试一次（扩栏在 2.2 才生效的情形）
        for (int i = 0; i < items.size(); i++) {
            String slot = slotOf(slots, i);
            ItemStack stack = items.get(i);
            if (stack.isEmpty() || placed[i] || !isCurioSlot(slot)) continue;
            try {
                boolean expander = expandsCurioSlots(player, slot, stack);
                CurioPlacement at = placeInCurio(player, slot, stack);
                if (at != null) {
                    placed[i] = true;
                    if (expander) applySlotExpansionNow(player, at, stack);
                }
            } catch (Exception e) {
                failed++;
            }
        }

        // 2.5 最后兜底：塞背包，背包也塞不下才掉在原地
        for (int i = 0; i < items.size(); i++) {
            ItemStack stack = items.get(i);
            if (stack.isEmpty() || placed[i]) continue;
            try {
                // Inventory.add 会就地减少堆数量；返回 false 表示还有剩余
                if (inv.add(stack) || stack.isEmpty()) continue;
            } catch (Exception e) {
                failed++;
                LenSouls.LOGGER.warn("[PhantomRemnant] 第 {} 件物品未能放入背包", i, e);
            }
            if (!stack.isEmpty()) {
                ItemEntity drop = new ItemEntity(player.level(),
                        player.getX(), player.getY() + 0.5, player.getZ(), stack);
                player.level().addFreshEntity(drop);
            }
        }

        // 2.6 收尾：物品已就位 → 让推导型加成按「新的内容」重算一遍，再撤掉临时顶开的尺寸。
        // 顺序不能颠倒：先撤再 refresh 会让容器瞬间缩回基础尺寸，越界的饰品被 Curios 的
        // loseStacks 甩进背包（正是 2.0 要修的症状）。撤完之后尺寸应停在「按内容推导」的真实值上。
        int released = 0;
        try {
            CurioSlotBonuses.refresh(player);
            released = CurioSlotBonuses.releaseTemporary(player);
        } catch (Exception e) {
            LenSouls.LOGGER.warn("[PhantomRemnant] 槽位收尾失败（临时扩栏可能残留，下次重算会清）", e);
        }

        // ── 3) 清空载荷，避免二次领取 ──
        CompoundTag cleared = tag.copy();
        cleared.putBoolean(TAG_PRESENT, false);
        cleared.remove(TAG_SLOTS);
        cleared.remove(TAG_SIZES);
        cleared.putInt(TAG_XP, 0);
        cleared.putInt(TAG_LEVEL, 0);
        cleared.putFloat(TAG_PROGRESS, 0.0F);
        remnant.set(DataComponents.CUSTOM_DATA, CustomData.of(cleared));
        remnant.remove(DataComponents.CONTAINER);

        LenSouls.LOGGER.info("[PhantomRemnant] 归还 {} 件物品（扩栏优先 {} 件 / 临时顶开 {} 个容器 / 失败 {}）/ {} 点经验（缓存等级 {}+{}%）",
                items.size(), expanders, capacityFilled, failed, xp, level, progress);
        return true;
    }

    // ==================== 经验换算 ====================

    /**
     * 等级 + 当前级进度 → 经验总量。
     * <p>
     * 曲线常数与 {@code Player.getXpNeededForNextLevel()} 的字节码一致
     * （{@code ≥30: 112+(L-30)*9}、{@code ≥15: 37+(L-15)*5}、否则 {@code 7+2L}），
     * 累计量用原版经典公式；自检：16 级=352、30 级=1395、50 级=5345。
     */
    public static int xpForLevel(int level, float progress) {
        if (level < 0) level = 0;
        int total = totalXpToReach(level);
        if (progress > 0.0F) {
            float p = Math.min(1.0F, progress);
            total += Math.round(p * xpNeededForNext(level));
        }
        return total;
    }

    /** 从 0 级升到 level 级所需的累计经验 */
    private static int totalXpToReach(int level) {
        if (level <= 16) return level * level + 6 * level;
        if (level <= 31) return (int) (2.5 * level * level - 40.5 * level + 360);
        return (int) (4.5 * level * level - 162.5 * level + 2220);
    }

    /** 从 level 级升到下一级所需经验 */
    private static int xpNeededForNext(int level) {
        if (level >= 30) return 112 + (level - 30) * 9;
        if (level >= 15) return 37 + (level - 15) * 5;
        return 7 + level * 2;
    }

    // ==================== 归还：槽位解析 / 落位 / 扩栏 ====================

    /** 槽位表取下标（表长不匹配时按空串处理） */
    private static String slotOf(List<String> slots, int i) {
        return i >= 0 && i < slots.size() ? slots.get(i) : "";
    }

    private static boolean isCurioSlot(String slot) {
        return slot != null && slot.startsWith("curio:");
    }

    private static boolean isInventorySlot(String slot) {
        return slot != null && slot.startsWith("inv:");
    }

    /**
     * 把各 Curios 容器<b>临时顶到「死亡那一刻的尺寸」</b>，让物品装得进原槽位。
     * <p>
     * 需要的尺寸 = max（死亡时记录的尺寸, 该容器里最靠后的记忆下标 + 1）。
     * 旧版本产出的容器没有尺寸记录（{@link #TAG_SIZES}），靠下标也能兜住 ——
     * 推导型加成的容器尺寸一定 ≥ 其中任何一件物品的下标 + 1。
     * <p>
     * <b>这里只顶不撤</b>：必须等物品装完、{@link CurioSlotBonuses#refresh} 让推导值按新内容
     * 重算之后，再由 {@link CurioSlotBonuses#releaseTemporary} 收掉（见 {@link #restore} 的 2.0 / 2.6）。
     *
     * @return 实际被顶开的容器数量（供日志）
     */
    private static int reserveCurioCapacity(ServerPlayer player, CompoundTag tag,
                                           List<ItemStack> items, List<String> slots) {
        Map<String, Integer> need = new HashMap<>();
        if (tag.contains(TAG_SIZES, Tag.TAG_COMPOUND)) {
            CompoundTag sizes = tag.getCompound(TAG_SIZES);
            for (String identifier : sizes.getAllKeys()) {
                int size = sizes.getInt(identifier);
                if (size > 0) need.merge(identifier, size, Math::max);
            }
        }
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).isEmpty()) continue;
            String slot = slotOf(slots, i);
            if (!isCurioSlot(slot)) continue;
            String identifier = curioIdentifier(slot);
            int idx = curioIndex(slot);
            if (identifier == null || idx < 0) continue;
            need.merge(identifier, idx + 1, Math::max);
        }

        int grown = 0;
        for (Map.Entry<String, Integer> entry : need.entrySet()) {
            try {
                if (CurioSlotBonuses.growTo(player, entry.getKey(), entry.getValue())) {
                    grown++;
                    LenSouls.LOGGER.debug("[PhantomRemnant] 容器 {} 临时顶到 {} 格（归还用）",
                            entry.getKey(), entry.getValue());
                }
            } catch (Exception e) {
                // 扩不出来也只是退回「进背包」，不能连累其余容器
                LenSouls.LOGGER.warn("[PhantomRemnant] 容器 {} 扩容失败，其中的越界物品会进背包",
                        entry.getKey(), e);
            }
        }
        return grown;
    }

    /**
     * {@code curio:<identifier>:<index>} → identifier。
     * <p>
     * 标识符可能自带冒号（如 {@code lensouls:photograph}），所以<b>从最后一个冒号倒着切</b>：
     * 旧实现 {@code split(":")} 取 {@code parts[1]}，遇到带命名空间的标识符会解析成
     * {@code lensouls} → {@code getCurios().get()} 返回 null → 整段饰品归还失败、物品漏进背包。
     */
    private static String curioIdentifier(String slot) {
        int last = slot.lastIndexOf(':');
        if (last <= "curio:".length()) return null;
        return slot.substring("curio:".length(), last);
    }

    private static int curioIndex(String slot) {
        int last = slot.lastIndexOf(':');
        if (last < 0) return -1;
        return parseInt(slot.substring(last + 1));
    }

    /** 落位结果：落在哪个槽位的哪一格（扩栏结算要用真实槽位当 SlotContext） */
    private record CurioPlacement(String identifier, int index) {
    }

    /**
     * 优先放回原槽位；原槽位被新拾取的东西占用时，退回该容器内的空位，
     * 再不行就<b>跨容器</b>兜底（照片可落到另一个模组提供的 photograph 槽）。
     * <p>
     * 每一步放回前都过 {@code stacks.isItemValid()}（Curios 内部会走
     * {@code CuriosApi.isStackValid} + 注册谓词 + {@code CurioCanEquipEvent}），不再无脑塞
     * —— 避免把照片塞进戒指之类的错误槽位。
     *
     * @return 实际落点；null = 没有任何 Curios 槽位收下（调用方再决定进背包还是重试）
     */
    private static CurioPlacement placeInCurio(ServerPlayer player, String slot, ItemStack stack) {
        if (!isCurioSlot(slot)) return null;
        String identifier = curioIdentifier(slot);
        int idx = curioIndex(slot);
        if (identifier == null || idx < 0) return null;

        var curios = CuriosApi.getCuriosInventory(player);
        if (curios.isEmpty()) return null;
        var inventory = curios.get();

        // 1) 原槽位（空 + 校验通过）→ 2) 同组内的空位
        var handler = inventory.getCurios().get(identifier);
        if (handler != null) {
            var stacks = handler.getStacks();
            if (idx < stacks.getSlots() && stacks.getStackInSlot(idx).isEmpty()
                    && stacks.isItemValid(idx, stack)) {
                stacks.setStackInSlot(idx, stack);
                return new CurioPlacement(identifier, idx);
            }
            for (int i = 0; i < stacks.getSlots(); i++) {
                if (stacks.getStackInSlot(i).isEmpty() && stacks.isItemValid(i, stack)) {
                    stacks.setStackInSlot(i, stack);
                    return new CurioPlacement(identifier, i);
                }
            }
        }
        // 3) 跨容器兜底：任何其它 Curios 槽位，校验通过即收
        for (var entry : inventory.getCurios().entrySet()) {
            if (entry.getKey().equals(identifier)) continue;
            var otherStacks = entry.getValue().getStacks();
            for (int i = 0; i < otherStacks.getSlots(); i++) {
                if (otherStacks.getStackInSlot(i).isEmpty() && otherStacks.isItemValid(i, stack)) {
                    otherStacks.setStackInSlot(i, stack);
                    return new CurioPlacement(entry.getKey(), i);
                }
            }
        }
        return null;
    }

    /** 原版槽位（背包 / 盔甲 / 副手）：原槽位空着就放回原处，否则交给 {@link Inventory#add} */
    private static boolean placeInInventory(Inventory inv, String slot, ItemStack stack) {
        if (isInventorySlot(slot)) {
            int idx = parseInt(slot.substring(4));
            if (idx >= 0 && idx < inv.getContainerSize() && inv.getItem(idx).isEmpty()) {
                inv.setItem(idx, stack);
                return true;
            }
        }
        return inv.add(stack);
    }

    /**
     * 取一件饰品在指定槽位上下文里提供的<b>栏位加成</b>（Curios 的 {@link SlotAttribute}）。
     * <p>
     * 与 {@code CuriosEventHandler} / {@code CurioStacksHandler.activateSlot} 同口径：
     * 走 {@link CuriosApi#getAttributeModifiers}，所以「物品自带属性组件」与
     * 「{@code ICurio#getAttributeModifiers} 动态返回」两种写法都能识别。
     *
     * @return identifier → 栏位修饰符；空表 = 这件饰品不加栏位
     */
    private static Multimap<String, AttributeModifier> slotModifiersOf(ServerPlayer player,
                                                                      String identifier, int index,
                                                                      ItemStack stack) {
        Multimap<String, AttributeModifier> slots = HashMultimap.create();
        if (stack.isEmpty()) return slots;
        try {
            SlotContext ctx = new SlotContext(identifier == null ? "" : identifier,
                    player, Math.max(0, index), false, false);
            ResourceLocation slotId = CuriosApi.getSlotId(ctx);
            Multimap<Holder<Attribute>, AttributeModifier> map =
                    CuriosApi.getAttributeModifiers(ctx, slotId, stack);
            for (var entry : map.entries()) {
                if (entry.getKey().value() instanceof SlotAttribute wrapper) {
                    slots.put(wrapper.getIdentifier(), entry.getValue());
                }
            }
        } catch (Exception e) {
            // 恶性的 ICurio#getAttributeModifiers 实现不能把整次归还带崩：当作「不加栏位」继续
            LenSouls.LOGGER.warn("[PhantomRemnant] 读取「{}」的栏位加成失败（按不加栏位处理）",
                    stack.getHoverName().getString(), e);
            slots.clear();
        }
        return slots;
    }

    /** 这件饰品是否会「加饰品栏位」（任一栏位修饰符为正） */
    private static boolean expandsCurioSlots(ServerPlayer player, String slot, ItemStack stack) {
        if (stack.isEmpty() || !isCurioSlot(slot)) return false;
        Multimap<String, AttributeModifier> slots =
                slotModifiersOf(player, curioIdentifier(slot), curioIndex(slot), stack);
        for (AttributeModifier modifier : slots.values()) {
            if (modifier.amount() > 0.0D) return true;
        }
        return false;
    }

    /**
     * 把刚装上的饰品所提供的栏位加成<b>当场结算</b>（不等下一个玩家刻）。
     * <p>
     * 正常流程是 {@code CuriosEventHandler} 在玩家刻里对比 {@code previousStacks} 发现变化 →
     * {@code addTransientSlotModifiers} → {@code flagUpdate()} → 之后某个 {@code update()} 里
     * {@code resize()} → {@code grow()}。这里直接做同样两步：
     * <ol>
     *   <li>{@code handler.addTransientSlotModifiers(...)}：按 {@code AttributeModifier.id()} 存放，
     *       同 id 重复写入只是覆盖 ⇒ 与随后正常流程的写入<b>幂等</b>，不会把栏位加两遍；</li>
     *   <li>{@code ICurioStacksHandler#update()}：立刻按新修饰符重算槽位并 {@code grow()}
     *       （{@code update()} 由 {@code flagUpdate()} 置位，仅在真正有变化时生效）。</li>
     * </ol>
     * 不加这一步的话，同一次归还循环里「后一件戒指」看到的仍是旧槽位数，会被拦回背包。
     */
    private static void applySlotExpansionNow(ServerPlayer player, CurioPlacement at, ItemStack stack) {
        Multimap<String, AttributeModifier> slots =
                slotModifiersOf(player, at.identifier(), at.index(), stack);
        if (slots.isEmpty()) return;
        CuriosApi.getCuriosInventory(player).ifPresent(handler -> {
            handler.addTransientSlotModifiers(slots);
            for (String id : slots.keySet()) {
                handler.getStacksHandler(id).ifPresent(ICurioStacksHandler::update);
            }
        });
    }

    private static int parseInt(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    // ==================== 追加（兜底） ====================

    /**
     * 把额外掉落并入<b>已有</b>的容器（用于 {@code LivingDropsEvent} 兜底：
     * 其它模组在本模组打包之后才往掉落列表里塞东西，例如 Curios 的独立掉落实现）。
     *
     * @return 实际并入的物品数量；超过原版容器上限的部分留在原地（返回未并入数）
     */
    public static int append(ItemStack remnant, Collection<ItemEntity> extraDrops) {
        if (remnant == null || extraDrops == null || extraDrops.isEmpty()) return 0;
        if (!hasPayload(remnant)) return 0;

        List<ItemStack> items = readItems(remnant);
        List<String> slots = readSlots(remnant);
        int added = 0;
        for (ItemEntity drop : extraDrops) {
            ItemStack stack = drop.getItem();
            if (stack.isEmpty()) continue;
            if (items.size() >= MAX_STORED) break;
            items.add(stack.copy());
            slots.add("drop");
            drop.setItem(ItemStack.EMPTY);
            added++;
        }
        if (added == 0) return 0;

        remnant.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
        writeSlots(remnant, slots);
        return added;
    }

    // ==================== 查询 ====================

    /** 是否还装着东西（空容器没必要弹提示/归还） */
    public static boolean hasPayload(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.getUnsafe().getBoolean(TAG_PRESENT);
    }

    /** 该容器的所有者（仅其本人可拾取） */
    public static UUID getOwner(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return null;
        CompoundTag tag = data.getUnsafe();
        return tag.hasUUID(TAG_OWNER) ? tag.getUUID(TAG_OWNER) : null;
    }
}

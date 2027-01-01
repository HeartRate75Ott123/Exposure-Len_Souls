package com.plumejade.lensouls.gacha;

import com.plumejade.lensouls.combat.TierSuppressionHandler;
import com.plumejade.lensouls.gacha.GachaDrawResultPacket.RolledItem;
import com.plumejade.lensouls.gacha.GachaOpenPacket.EntrySnapshot;
import com.plumejade.lensouls.gacha.GachaOpenPacket.PoolSnapshot;
import com.plumejade.lensouls.gacha.GachaPityAttachments.PityState;
import com.plumejade.lensouls.item.ModItems;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 补给测绘服务端核心引擎：单次快照评估、原子扣券、双层保底与防吞单直发。
 */
public final class GachaService {

    private GachaService() {}

    public record ResolvedEntry(
            GachaEntryDef def,
            ItemStack previewStack,
            int weight,
            GachaRarity rarity,
            float chancePct,
            boolean locked
    ) {}

    public static void openScreen(ServerPlayer player) {
        int stage = Math.max(1, Math.min(5, TierSuppressionHandler.unlockedStage(player)));
        int tickets = countTickets(player);
        HolderLookup.Provider registries = player.registryAccess();

        List<PoolSnapshot> snapshots = new ArrayList<>();
        for (GachaPoolDef pool : GachaPoolLoader.getAllPools()) {
            PityState pity = GachaPityAttachments.get(player, pool.id());
            List<ResolvedEntry> resolved = evaluatePool(pool, stage, registries);
            List<EntrySnapshot> entrySnaps = new ArrayList<>(resolved.size());
            for (ResolvedEntry re : resolved) {
                entrySnaps.add(new EntrySnapshot(
                        re.def().id(),
                        re.previewStack(),
                        re.def().minCount(),
                        re.def().maxCount(),
                        re.def().minStage(),
                        re.def().maxStage(),
                        re.weight(),
                        re.chancePct(),
                        re.rarity().ordinal(),
                        re.locked()
                ));
            }
            snapshots.add(new PoolSnapshot(
                    pool.id(),
                    pool.titleKey(),
                    pool.subtitleKey(),
                    pool.singleCost(),
                    pool.tenCost(),
                    pity.epic(),
                    pool.epicPityThreshold(),
                    pity.legendary(),
                    pool.legendaryPityThreshold(),
                    pity.total(),
                    entrySnaps
            ));
        }

        if (snapshots.isEmpty()) {
            player.sendSystemMessage(Component.translatable("message.lensouls.gacha.empty_pool"));
            return;
        }
        PacketDistributor.sendToPlayer(player, new GachaOpenPacket(stage, tickets, snapshots));
    }

    public static void handleDraw(ServerPlayer player, String poolId, int drawCount) {
        if (drawCount != 1 && drawCount != 10) {
            sendFail(player, poolId, "message.lensouls.gacha.invalid_request");
            return;
        }
        GachaPoolDef pool = GachaPoolLoader.getPool(poolId);
        if (pool == null) {
            sendFail(player, poolId, "message.lensouls.gacha.empty_pool");
            return;
        }

        int stage = Math.max(1, Math.min(5, TierSuppressionHandler.unlockedStage(player)));
        List<ResolvedEntry> all = evaluatePool(pool, stage, player.registryAccess());
        List<ResolvedEntry> active = all.stream().filter(e -> !e.locked() && e.weight() > 0).toList();
        if (active.isEmpty()) {
            sendFail(player, poolId, "message.lensouls.gacha.empty_pool");
            return;
        }

        int cost = drawCount == 10 ? pool.tenCost() : pool.singleCost();
        int available = countTickets(player);
        if (available < cost) {
            sendFail(player, poolId, "message.lensouls.gacha.not_enough_tickets");
            return;
        }

        // 原子扣券
        if (!consumeTickets(player, cost)) {
            sendFail(player, poolId, "message.lensouls.gacha.not_enough_tickets");
            return;
        }

        List<ResolvedEntry> legPool = active.stream().filter(e -> e.rarity() == GachaRarity.LEGENDARY).toList();
        List<ResolvedEntry> epicPlusPool = active.stream().filter(e -> e.rarity().level() >= GachaRarity.EPIC.level()).toList();
        GachaRarity highest = active.stream().map(ResolvedEntry::rarity)
                .max(Comparator.comparingInt(GachaRarity::level)).orElse(GachaRarity.COMMON);
        List<ResolvedEntry> highestPool = active.stream().filter(e -> e.rarity() == highest).toList();

        PityState pity = GachaPityAttachments.get(player, poolId);
        int epicCount = pity.epic();
        int legCount = pity.legendary();
        int totalCount = pity.total();
        RandomSource rng = player.getRandom();
        HolderLookup.Provider registries = player.registryAccess();

        List<RolledItem> results = new ArrayList<>(drawCount);
        for (int i = 0; i < drawCount; i++) {
            epicCount++;
            legCount++;
            totalCount++;

            ResolvedEntry picked;
            int pityKind = 0;

            if (pool.legendaryPityThreshold() > 0 && legCount >= pool.legendaryPityThreshold()) {
                List<ResolvedEntry> sub = !legPool.isEmpty() ? legPool : highestPool;
                picked = weightedPick(sub, rng);
                pityKind = 2;
            } else if (pool.epicPityThreshold() > 0 && epicCount >= pool.epicPityThreshold()) {
                List<ResolvedEntry> sub = !epicPlusPool.isEmpty() ? epicPlusPool : highestPool;
                picked = weightedPick(sub, rng);
                pityKind = 1;
            } else {
                picked = weightedPick(active, rng);
            }

            if (picked.rarity() == GachaRarity.LEGENDARY) {
                legCount = 0;
                epicCount = 0;
            } else if (picked.rarity() == GachaRarity.EPIC) {
                epicCount = 0;
            } else if (pityKind == 2) {
                legCount = 0;
                epicCount = 0;
            } else if (pityKind == 1) {
                epicCount = 0;
            }

            int minC = picked.def().minCount();
            int maxC = picked.def().maxCount();
            int count = maxC > minC ? minC + rng.nextInt(maxC - minC + 1) : minC;
            ItemStack reward = picked.def().buildStack(registries, count);
            if (reward.isEmpty()) {
                reward = picked.previewStack().copy();
                reward.setCount(Math.max(1, Math.min(reward.getMaxStackSize(), count)));
            }

            // 服务端直接安全入包（满包丢脚下），彻底避免动画中途退出吞单
            ItemStack toGive = reward.copy();
            if (!player.getInventory().add(toGive)) {
                player.drop(toGive, false);
            }

            results.add(new RolledItem(picked.def().id(), reward, count, picked.rarity().ordinal(), pityKind));
        }

        player.getInventory().setChanged();
        GachaPityAttachments.set(player, poolId, new PityState(epicCount, legCount, totalCount));

        PacketDistributor.sendToPlayer(player, new GachaDrawResultPacket(
                poolId, true, "", countTickets(player), epicCount, legCount, totalCount, results
        ));
    }

    public static List<ResolvedEntry> evaluatePool(GachaPoolDef pool, int stage, HolderLookup.Provider registries) {
        List<GachaEntryDef> activeDefs = new ArrayList<>();
        List<ItemStack> activeStacks = new ArrayList<>();
        List<Integer> activeWeights = new ArrayList<>();
        List<GachaRarity> activeOverrides = new ArrayList<>();

        List<GachaEntryDef> futureDefs = new ArrayList<>();
        List<ItemStack> futureStacks = new ArrayList<>();
        List<Integer> futureWeights = new ArrayList<>();
        List<GachaRarity> futureOverrides = new ArrayList<>();

        long totalWeight = 0L;
        for (GachaEntryDef def : pool.entries()) {
            if (def.isUnlockedAt(stage)) {
                ItemStack stack = def.buildStack(registries, 1);
                if (stack.isEmpty()) continue;
                int w = def.weightForStage(stage);
                activeDefs.add(def);
                activeStacks.add(stack);
                activeWeights.add(w);
                activeOverrides.add(def.rarityOverride());
                totalWeight += w;
            } else if (def.isFuturePreviewAt(stage)) {
                ItemStack stack = def.buildStack(registries, 1);
                if (stack.isEmpty()) continue;
                int w = def.weightForStage(def.minStage());
                futureDefs.add(def);
                futureStacks.add(stack);
                futureWeights.add(w);
                futureOverrides.add(def.rarityOverride());
            }
        }

        List<GachaRarity> activeRarities = GachaRarity.assignRelative(activeWeights, activeOverrides);
        List<GachaRarity> futureRarities = GachaRarity.assignRelative(futureWeights, futureOverrides);

        List<ResolvedEntry> out = new ArrayList<>(activeDefs.size() + futureDefs.size());
        for (int i = 0; i < activeDefs.size(); i++) {
            int w = activeWeights.get(i);
            float pct = totalWeight > 0 ? (w * 100.0f / totalWeight) : 0f;
            out.add(new ResolvedEntry(activeDefs.get(i), activeStacks.get(i), w, activeRarities.get(i), pct, false));
        }
        // 已解锁池内按品级降序、概率升序排列（传说/史诗优先展示）
        out.sort(Comparator.comparingInt((ResolvedEntry e) -> e.rarity().level()).reversed()
                .thenComparingDouble(ResolvedEntry::chancePct)
                .thenComparing(e -> e.def().id()));

        List<ResolvedEntry> futureOut = new ArrayList<>(futureDefs.size());
        for (int i = 0; i < futureDefs.size(); i++) {
            futureOut.add(new ResolvedEntry(futureDefs.get(i), futureStacks.get(i),
                    futureWeights.get(i), futureRarities.get(i), 0f, true));
        }
        futureOut.sort(Comparator.comparingInt((ResolvedEntry e) -> e.def().minStage())
                .thenComparing(Comparator.comparingInt((ResolvedEntry e) -> e.rarity().level()).reversed())
                .thenComparing(e -> e.def().id()));

        out.addAll(futureOut);
        return out;
    }

    private static ResolvedEntry weightedPick(List<ResolvedEntry> list, RandomSource rng) {
        long sum = 0L;
        for (ResolvedEntry e : list) sum += Math.max(0, e.weight());
        if (sum <= 0L) return list.get(0);
        long ticket = (sum <= Integer.MAX_VALUE) ? rng.nextInt((int) sum) : Math.floorMod(rng.nextLong(), sum);
        for (ResolvedEntry e : list) {
            int w = Math.max(0, e.weight());
            if (ticket < w) return e;
            ticket -= w;
        }
        return list.get(list.size() - 1);
    }

    public static int countTickets(ServerPlayer player) {
        Inventory inv = player.getInventory();
        int total = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (!st.isEmpty() && st.is(ModItems.GACHA_TICKET.get())) {
                total += st.getCount();
            }
        }
        return total;
    }

    private static boolean consumeTickets(ServerPlayer player, int amount) {
        if (countTickets(player) < amount) return false;
        Inventory inv = player.getInventory();
        int remain = amount;
        for (int i = 0; i < inv.getContainerSize() && remain > 0; i++) {
            ItemStack st = inv.getItem(i);
            if (!st.isEmpty() && st.is(ModItems.GACHA_TICKET.get())) {
                int take = Math.min(remain, st.getCount());
                st.shrink(take);
                remain -= take;
            }
        }
        inv.setChanged();
        return remain == 0;
    }

    private static void sendFail(ServerPlayer player, String poolId, String errorKey) {
        GachaPoolDef pool = GachaPoolLoader.getPool(poolId);
        PityState pity = pool != null ? GachaPityAttachments.get(player, poolId) : new PityState(0, 0, 0);
        PacketDistributor.sendToPlayer(player, new GachaDrawResultPacket(
                poolId == null ? "" : poolId, false, errorKey,
                countTickets(player), pity.epic(), pity.legendary(), pity.total(), List.of()
        ));
    }
}

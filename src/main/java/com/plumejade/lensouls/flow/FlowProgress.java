package com.plumejade.lensouls.flow;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.mindworld.MindWorldUnlockService;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.UUID;

/**
 * 玩家个人流程进度唯一事实源（{@code lensouls:flow} 版本 1）。
 * 展示进度（advancement）永不反向授予合成或准入权限。
 */
public final class FlowProgress {
    private static final String KEY = "lensouls:flow";
    private static final ResourceLocation DISPLAY = ResourceLocation.parse("lensouls:flow/king_wish1");
    static final int MAX_TICKETS = 64;

    private FlowProgress() {}

    public static CompoundTag read(Player player) {
        return player.getPersistentData().getCompound(KEY);
    }

    public static boolean supported(Player player) {
        return !player.getPersistentData().contains(KEY) || read(player).getInt("version") == 1;
    }

    public static void save(Player player, CompoundTag state) {
        if (!supported(player)) throw new IllegalStateException("Unknown commission version");
        state.putInt("version", 1);
        player.getPersistentData().put(KEY, state);
    }

    static void copy(Player from, Player to) {
        if (from.getPersistentData().contains(KEY, Tag.TAG_COMPOUND)) {
            to.getPersistentData().put(KEY, read(from).copy());
        }
    }

    /** 兼容第 1 批：旧 completed 标记等价于 king.wish1 已完成。 */
    public static boolean completed(Player player) {
        return hasNode(player, "king.wish1");
    }

    public static boolean hasNode(Player player, String nodeId) {
        if (player == null || nodeId == null || nodeId.isBlank()) return false;
        CompoundTag state = read(player);
        if (state.getInt("version") != 1) return false;
        if ("king.wish1".equals(nodeId) && state.getBoolean("completed") && state.hasUUID("delivered")) {
            return true;
        }
        return state.getCompound("nodes").getBoolean(nodeId);
    }

    /** 幂等记录节点完成，同时同步至一切唯心（若启用）及展示进度。 */
    public static boolean completeNode(ServerPlayer player, String nodeId) {
        if (player == null || nodeId == null || nodeId.isBlank() || !supported(player)) return false;
        CompoundTag state = read(player).copy();
        CompoundTag nodes = state.getCompound("nodes").copy();
        boolean first = !nodes.getBoolean(nodeId);
        if ("king.wish1".equals(nodeId) && state.getBoolean("completed") && state.hasUUID("delivered")) {
            first = false;
        }
        if (first) {
            nodes.putBoolean(nodeId, true);
            state.put("nodes", nodes);
            if ("king.wish1".equals(nodeId)) {
                state.putBoolean("completed", true);
                if (!state.hasUUID("delivered")) state.putUUID("delivered", UUID.randomUUID());
                if (state.getInt("wish_stage") < 1) state.putInt("wish_stage", 1);
            } else if ("king.wish2".equals(nodeId)) {
                if (state.getInt("wish_stage") < 2) state.putInt("wish_stage", 2);
            } else if ("king.wish3".equals(nodeId)) {
                if (state.getInt("wish_stage") < 3) state.putInt("wish_stage", 3);
            }
            save(player, state);
            MindWorldUnlockService.grantByAdvancement(player, nodeId, false);
        }
        projectNode(player, nodeId);
        return first;
    }

    public static boolean revokeNode(ServerPlayer player, String nodeId) {
        if (player == null || nodeId == null || !supported(player)) return false;
        CompoundTag state = read(player).copy();
        CompoundTag nodes = state.getCompound("nodes").copy();
        boolean removed = nodes.contains(nodeId);
        nodes.remove(nodeId);
        state.put("nodes", nodes);
        if ("king.wish1".equals(nodeId)) {
            state.putBoolean("completed", false);
            state.remove("delivered");
        }
        save(player, state);
        return removed;
    }

    /** 老国王第一单完成奖励「虚与实」的独立领取标记，保证每个玩家只发一次。 */
    public static boolean claimXuYuShiReward(ServerPlayer player) {
        if (player == null || !supported(player)) return false;
        CompoundTag state = read(player).copy();
        if (state.getBoolean("xuyushi_reward")) return false;
        state.putBoolean("xuyushi_reward", true);
        save(player, state);
        return true;
    }

    /** 老国王第三单完成奖励（摄魂镜头 I + 胶卷）的独立领取标记，保证每个玩家只发一次。 */
    public static boolean claimWish3LensReward(ServerPlayer player) {
        if (player == null || !supported(player)) return false;
        CompoundTag state = read(player).copy();
        if (state.getBoolean("wish3_lens_reward")) return false;
        state.putBoolean("wish3_lens_reward", true);
        save(player, state);
        return true;
    }

    /** 个人元素融合权限：击败季沧癸（tw.jicanggui）或身处教学关临时演练时可用。 */
    public static boolean canUseElementFusion(Player player) {
        if (player == null) return false;
        if (!HookPermission.enabled()) return true;
        if (com.plumejade.lensouls.training.TrainingDimension.in(player.level())) return true;
        return hasNode(player, "tw.jicanggui");
    }

    /** 当前正在进行的老国王委托编号：1 / 2 / 3 / 4(循环)。 */
    public static int currentWishStage(Player player) {
        if (!hasNode(player, "king.wish1")) return 1;
        if (!hasNode(player, "king.wish2")) return 2;
        if (!hasNode(player, "king.wish3")) return 3;
        return 4;
    }

    public static boolean active(Player player) {
        if (!supported(player)) return false;
        CompoundTag state = read(player);
        return state.hasUUID("round") && !state.getBoolean("round_done");
    }

    static boolean issue(ServerPlayer player, CompoundTag proof) {
        if (!active(player) || !proof.hasUUID("round")
                || !read(player).getUUID("round").equals(proof.getUUID("round"))) return false;
        CompoundTag state = read(player).copy();
        CompoundTag tickets = state.getCompound("tickets").copy();
        if (tickets.size() >= MAX_TICKETS) {
            KingCommission.tell(player, "full");
            return false;
        }
        UUID ticket = UUID.randomUUID();
        proof.putUUID("ticket", ticket);
        tickets.put(ticket.toString(), proof.copy());
        state.put("tickets", tickets);
        save(player, state);
        return true;
    }

    static boolean deliver(ServerPlayer player, ItemStack photo, int wishStage) {
        if (!player.serverLevel().getServer().isSameThread() || !active(player)
                || photo != player.getMainHandItem() || photo.getCount() != 1) return false;
        CompoundTag before = read(player);
        CompoundTag proof = RecordCapture.verifiedProof(player, photo, wishStage);
        if (proof == null || !proof.hasUUID("ticket") || !proof.hasUUID("round")
                || !before.getUUID("round").equals(proof.getUUID("round"))) return false;
        UUID ticket = proof.getUUID("ticket");
        if (!before.getCompound("tickets").getCompound(ticket.toString()).equals(proof)) return false;
        CompoundTag after = before.copy();
        after.remove("tickets");
        after.remove("round");
        after.remove("loan");
        after.putBoolean("round_done", true);
        if (wishStage == 1) {
            after.putBoolean("completed", true);
            after.putUUID("delivered", ticket);
            after.putInt("wish_stage", Math.max(1, after.getInt("wish_stage")));
            CompoundTag nodes = after.getCompound("nodes").copy();
            nodes.putBoolean("king.wish1", true);
            after.put("nodes", nodes);
        } else if (wishStage == 2) {
            after.putInt("wish_stage", Math.max(2, after.getInt("wish_stage")));
            CompoundTag nodes = after.getCompound("nodes").copy();
            nodes.putBoolean("king.wish2", true);
            after.put("nodes", nodes);
        } else if (wishStage == 3) {
            after.putInt("wish_stage", Math.max(3, after.getInt("wish_stage")));
            CompoundTag nodes = after.getCompound("nodes").copy();
            nodes.putBoolean("king.wish3", true);
            after.put("nodes", nodes);
        } else {
            String doneTarget = after.getString("repeat_target");
            if (!doneTarget.isEmpty()) after.putString("last_repeat_target", doneTarget);
            after.putInt("repeat_count", after.getInt("repeat_count") + 1);
            after.remove("repeat_target");
        }
        ItemStack original = photo.copy();
        try {
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            save(player, after);
        } catch (RuntimeException failure) {
            save(player, before);
            player.setItemInHand(InteractionHand.MAIN_HAND, original);
            LenSouls.LOGGER.error("Failed to deliver king commission stage {}", wishStage, failure);
            return false;
        }
        player.getInventory().setChanged();
        if (wishStage == 1) {
            MindWorldUnlockService.grantByAdvancement(player, "king.wish1", false);
            projectNode(player, "king.wish1");
        } else if (wishStage == 2) {
            MindWorldUnlockService.grantByAdvancement(player, "king.wish2", false);
            projectNode(player, "king.wish2");
        } else if (wishStage == 3) {
            MindWorldUnlockService.grantByAdvancement(player, "king.wish3", false);
            projectNode(player, "king.wish3");
        }
        return true;
    }

    static void project(ServerPlayer player) {
        if (!HookPermission.enabled()) return;
        if (hasNode(player, "king.wish1")) projectNode(player, "king.wish1");
        CompoundTag nodes = read(player).getCompound("nodes");
        for (String nodeId : nodes.getAllKeys()) {
            if (nodes.getBoolean(nodeId)) projectNode(player, nodeId);
        }
    }

    private static void projectNode(ServerPlayer player, String nodeId) {
        if (!HookPermission.enabled()) return;
        MindWorldUnlockService.grantByAdvancement(player, nodeId, false);
        try {
            ResourceLocation advId = "king.wish1".equals(nodeId)
                    ? DISPLAY
                    : ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "flow/" + nodeId.replace('.', '_'));
            var display = player.serverLevel().getServer().getAdvancements().get(advId);
            if (display != null && !player.getAdvancements().getOrStartProgress(display).isDone()) {
                for (String criterion : display.value().criteria().keySet()) {
                    player.getAdvancements().award(display, criterion);
                }
            }
        } catch (RuntimeException failure) {
            LenSouls.LOGGER.warn("Flow display pending for {} node={}", player.getUUID(), nodeId, failure);
        }
    }
}

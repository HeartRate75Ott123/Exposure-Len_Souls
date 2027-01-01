package com.plumejade.lensouls.flow;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.plumejade.lensouls.LenSouls;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.SectionPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureCheckResult;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * 普通矮人村（{@code dwarfs_tyranny:village}）定向地图与换村恢复服务。
 * <p>
 * 约束：
 * <ul>
 *   <li>不固定坐标、不搜索 {@code dwarfs_tyranny:abandoned_village}、不提供任何传送能力。</li>
 *   <li>所有结构检查与区块访问均严格在服务端主线程 {@link ServerTickEvent.Post} 中按预算分片执行，
 *       不在单 tick 内做大范围同步搜索，也不从工作线程访问世界对象。</li>
 *   <li>持久化状态独立存放于玩家持久化数据 {@code lensouls:wish_map}，随死亡/返回克隆复制，
 *       不写入 {@code lensouls:flow}。</li>
 *   <li>仅在 {@link HookPermission#enabled()} 为 true（加载测试标记数据包）时启用。</li>
 * </ul>
 * 由 GPT 在主入口执行 {@code NeoForge.EVENT_BUS.register(VillageMapService.class)} 接入。
 */
public final class VillageMapService {

    public static final String DATA_KEY = "lensouls:wish_map";
    private static final int DATA_VERSION = 1;

    private static final String ITEM_FLAG_KEY = "lensouls:wish_map_item";
    private static final String ITEM_TARGET_X_KEY = "lensouls:wish_map_target_x";
    private static final String ITEM_TARGET_Z_KEY = "lensouls:wish_map_target_z";
    private static final String ITEM_GEN_KEY = "lensouls:wish_map_gen";
    private static final String ITEM_OWNER_KEY = "lensouls:wish_map_owner";

    private static final ResourceLocation VILLAGE_ID =
            ResourceLocation.fromNamespaceAndPath("dwarfs_tyranny", "village");
    private static final ResourceLocation ABANDONED_VILLAGE_ID =
            ResourceLocation.fromNamespaceAndPath("dwarfs_tyranny", "abandoned_village");
    private static final ResourceLocation DWARF_KING_ID =
            ResourceLocation.fromNamespaceAndPath("dwarfs_tyranny", "dwarf_king");
    private static final TagKey<Structure> ON_VILLAGE_MAPS_TAG =
            TagKey.create(Registries.STRUCTURE,
                    ResourceLocation.fromNamespaceAndPath("dwarfs_tyranny", "on_village_maps"));

    /** 单 tick 全局搜索预算：严格限制主线程耗时与区块加载次数 */
    private static final int MAX_CHECKS_PER_TICK = 4;
    private static final int MAX_CHUNK_LOADS_PER_TICK = 2;
    private static final long MAX_NANOS_PER_TICK = 2_000_000L; // 2.0 ms

    /** 同心方环搜索半径（单位：structure_set spacing=18 区块，20 环 ≈ ±360 区块 ≈ ±5760 格） */
    private static final int MAX_SEARCH_RINGS = 20;
    /** 排除列表判定半径（切比雪夫区块距离，8 区块 = 128 格） */
    private static final int EXCLUSION_CHUNK_RADIUS = 8;
    /** 排除列表上限（FIFO 淘汰最早条目，避免 NBT 膨胀） */
    private static final int MAX_EXCLUDED_CHUNKS = 32;
    /** 国王存活探测水平半径（格） */
    private static final int KING_CHECK_RADIUS = 96;
    /** 已加载候选村无王跳过半径（对齐结构 max_distance_from_center=116） */
    private static final int CANDIDATE_KING_RADIUS = 116;
    /** 冷却时间（tick） */
    private static final long SEARCH_COOLDOWN_TICKS = 300L;  // 15 秒
    private static final long REISSUE_COOLDOWN_TICKS = 200L; // 10 秒
    private static final byte MAP_SCALE = 2;

    private static final Map<UUID, SearchJob> ACTIVE_SEARCHES = new HashMap<>();
    private static final Deque<UUID> SEARCH_ORDER = new ArrayDeque<>();
    private static final Deque<PendingBiomePreview> PENDING_BIOME_PREVIEWS = new ArrayDeque<>();

    private VillageMapService() {
    }

    // ==================== 事件订阅 ====================

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("lensouls_wish_map")
                .executes(VillageMapService::cmdSelfService)
                .then(Commands.literal("grant")
                        .requires(src -> src.hasPermission(2))
                        .executes(ctx -> cmdGrant(ctx, ctx.getSource().getPlayerOrException()))
                        .then(Commands.argument("target", EntityArgument.player())
                                .executes(ctx -> cmdGrant(ctx, EntityArgument.getPlayer(ctx, "target")))))
                .then(Commands.literal("reissue")
                        .executes(VillageMapService::cmdReissue))
                .then(Commands.literal("next")
                        .executes(VillageMapService::cmdNext))
                .then(Commands.literal("reset_excluded")
                        .executes(VillageMapService::cmdResetExcluded))
                .then(Commands.literal("status")
                        .executes(VillageMapService::cmdStatus))
                .then(Commands.literal("cancel")
                        .executes(VillageMapService::cmdCancel)));
    }

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getLevel().isClientSide()) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!HookPermission.enabled()) return;

        ItemStack stack = event.getItemStack();
        if (!isWishMapItem(stack) || !player.isShiftKeyDown()) return;

        CompoundTag data = getData(player);
        if (!data.getBoolean("granted")) {
            player.sendSystemMessage(Component.translatableWithFallback(
                    "message.lensouls.wish_map.not_granted",
                    "尚未获得普通矮人村地图资格，请先领取「新手装备」任务奖励。").withStyle(ChatFormatting.YELLOW));
            cancelRightClick(event);
            return;
        }

        CustomData custom = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        CompoundTag tag = custom.copyTag();
        int tx = tag.contains(ITEM_TARGET_X_KEY, Tag.TAG_INT)
                ? tag.getInt(ITEM_TARGET_X_KEY) : data.getInt("target_x");
        int tz = tag.contains(ITEM_TARGET_Z_KEY, Tag.TAG_INT)
                ? tag.getInt(ITEM_TARGET_Z_KEY) : data.getInt("target_z");

        ServerLevel overworld = player.server.getLevel(Level.OVERWORLD);
        if (overworld != null && player.serverLevel().dimension().equals(Level.OVERWORLD)) {
            double distSq = horizontalDistSq(player.getX(), player.getZ(), tx + 0.5D, tz + 0.5D);
            if (distSq <= (double) KING_CHECK_RADIUS * KING_CHECK_RADIUS) {
                if (!hasLivingDwarfKing(overworld, tx, tz, KING_CHECK_RADIUS)) {
                    player.sendSystemMessage(Component.translatableWithFallback(
                            "message.lensouls.wish_map.no_king_auto_next",
                            "当前标记区域附近未检测到存活的矮人国王，正在排除此地点并搜索下一座普通矮人村……")
                            .withStyle(ChatFormatting.GOLD));
                    requestNextVillage(player, true);
                } else {
                    player.sendSystemMessage(Component.translatableWithFallback(
                            "message.lensouls.wish_map.king_present",
                            "附近检测到存活的矮人国王（普通矮人村位于地下 Y=-32 至 -20）。")
                            .withStyle(ChatFormatting.GREEN));
                    player.sendSystemMessage(actionButton(
                            Component.translatableWithFallback("message.lensouls.wish_map.btn_next", "[仍要换下一座村]"),
                            "/lensouls_wish_map next",
                            Component.translatableWithFallback("message.lensouls.wish_map.hover_next", "排除当前标记并寻找下一座普通矮人村"),
                            ChatFormatting.AQUA));
                }
                cancelRightClick(event);
                return;
            }
            int dist = (int) Math.sqrt(distSq);
            player.sendSystemMessage(Component.translatableWithFallback(
                    "message.lensouls.wish_map.distance_hint",
                    "距目标普通矮人村水平约 %s 格（目标：%s, %s；请向地下 Y=-32 至 -20 探索）。",
                    dist, tx, tz).withStyle(ChatFormatting.GRAY));
        } else {
            player.sendSystemMessage(Component.translatableWithFallback(
                    "message.lensouls.wish_map.overworld_only",
                    "请返回主世界查看或切换普通矮人村地图（目标：%s, %s）。",
                    tx, tz).withStyle(ChatFormatting.YELLOW));
        }
        player.sendSystemMessage(actionButton(
                Component.translatableWithFallback("message.lensouls.wish_map.btn_next", "[换下一座村]"),
                "/lensouls_wish_map next",
                Component.translatableWithFallback("message.lensouls.wish_map.hover_next", "排除当前标记并寻找下一座普通矮人村"),
                ChatFormatting.AQUA));
        cancelRightClick(event);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (!HookPermission.enabled()) {
            if (!ACTIVE_SEARCHES.isEmpty() || !PENDING_BIOME_PREVIEWS.isEmpty()) {
                clearAll();
            }
            return;
        }

        ServerLevel overworld = server.getLevel(Level.OVERWORLD);
        if (overworld == null) return;

        // 每 tick 最多渲染 1 张待处理群系底图，与结构定位错峰执行
        processOneBiomePreview(server, overworld);

        if (SEARCH_ORDER.isEmpty()) return;

        long deadline = System.nanoTime() + MAX_NANOS_PER_TICK;
        int checks = 0;
        int chunkLoads = 0;
        int maxRotations = SEARCH_ORDER.size();
        int visited = 0;

        while (!SEARCH_ORDER.isEmpty()
                && checks < MAX_CHECKS_PER_TICK
                && chunkLoads < MAX_CHUNK_LOADS_PER_TICK
                && System.nanoTime() < deadline
                && visited < maxRotations) {
            UUID playerId = SEARCH_ORDER.pollFirst();
            if (playerId == null) break;
            SearchJob job = ACTIVE_SEARCHES.get(playerId);
            if (job == null) continue;

            ServerPlayer player = server.getPlayerList().getPlayer(playerId);
            if (player == null) {
                ACTIVE_SEARCHES.remove(playerId);
                continue;
            }

            StepResult result = stepSearchJob(overworld, job);
            if (result.didCheck) checks++;
            if (result.didChunkLoad) chunkLoads++;
            visited++;

            if (result.finished) {
                ACTIVE_SEARCHES.remove(playerId);
                if (result.foundPos != null) {
                    completeSearchSuccess(overworld, player, job, result.foundPos);
                } else {
                    completeSearchEmpty(player);
                }
            } else {
                SEARCH_ORDER.addLast(playerId);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        CompoundTag original = event.getOriginal().getPersistentData();
        if (original.contains(DATA_KEY, Tag.TAG_COMPOUND)) {
            event.getEntity().getPersistentData().put(DATA_KEY, original.getCompound(DATA_KEY).copy());
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!HookPermission.enabled()) return;
        CompoundTag data = getData(player);
        if (data.getBoolean("granted") && !data.getBoolean("initial_delivered")) {
            player.sendSystemMessage(Component.translatableWithFallback(
                    "message.lensouls.wish_map.pending_login",
                    "你有一张尚未完成定位的普通矮人村地图。").withStyle(ChatFormatting.GOLD)
                    .append(" ")
                    .append(actionButton(
                            Component.translatableWithFallback("message.lensouls.wish_map.btn_retry", "[开始/继续定位]"),
                            "/lensouls_wish_map reissue",
                            Component.translatableWithFallback("message.lensouls.wish_map.hover_retry", "重新启动普通矮人村地图定位"),
                            ChatFormatting.AQUA)));
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        ACTIVE_SEARCHES.remove(id);
        SEARCH_ORDER.removeIf(id::equals);
        PENDING_BIOME_PREVIEWS.removeIf(p -> p.ownerId.equals(id));
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        clearAll();
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        clearAll();
    }

    public static void clearAll() {
        ACTIVE_SEARCHES.clear();
        SEARCH_ORDER.clear();
        PENDING_BIOME_PREVIEWS.clear();
    }

    // ==================== 命令处理器 ====================

    private static int cmdSelfService(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) {
            ctx.getSource().sendFailure(Component.literal("该指令需要玩家执行。"));
            return 0;
        }

        CompoundTag data = getData(player);
        if (!data.getBoolean("granted")) {
            player.sendSystemMessage(Component.translatableWithFallback(
                    "message.lensouls.wish_map.not_granted",
                    "尚未获得普通矮人村地图资格，请先领取「新手装备」任务奖励。").withStyle(ChatFormatting.YELLOW));
            return 0;
        }
        if (!data.getBoolean("initial_delivered") || !data.getBoolean("has_target")) {
            return startSearch(player, false, false) ? 1 : 0;
        }
        if (!hasMatchingWishMapInInventory(player, data.getInt("target_x"), data.getInt("target_z"), data.getInt("generation"))) {
            return reissueCurrentMap(player, data) ? 1 : 0;
        }
        return cmdStatus(ctx);
    }

    private static int cmdGrant(CommandContext<CommandSourceStack> ctx, ServerPlayer target) {
        CommandSourceStack source = ctx.getSource();

        // 真实执行身份校验：非 OP 玩家经 FTB CommandReward（permission_level: 2）触发时，只能授权本人
        if (source.getEntity() instanceof ServerPlayer caller) {
            boolean isRealOp = source.getServer().getPlayerList().isOp(caller.getGameProfile());
            if (!isRealOp && !caller.getUUID().equals(target.getUUID())) {
                source.sendFailure(Component.translatableWithFallback(
                        "message.lensouls.wish_map.grant_denied",
                        "仅服主/管理员可为其他玩家授予普通矮人村地图资格。"));
                LenSouls.LOGGER.warn("[WishMap] 拒绝越权 grant 请求: caller={} target={}",
                        caller.getGameProfile().getName(), target.getGameProfile().getName());
                return 0;
            }
        }

        CompoundTag data = getData(target);
        boolean newlyGranted = !data.getBoolean("granted");
        data.putBoolean("granted", true);
        saveData(target, data);

        if (data.getBoolean("initial_delivered") && data.getBoolean("has_target")) {
            target.sendSystemMessage(Component.translatableWithFallback(
                    "message.lensouls.wish_map.already_delivered",
                    "你已领取过普通矮人村地图（当前目标：%s, %s）。",
                    data.getInt("target_x"), data.getInt("target_z")).withStyle(ChatFormatting.GRAY));
            sendActionBar(target);
            return 1;
        }

        if (newlyGranted) {
            target.sendSystemMessage(Component.translatableWithFallback(
                    "message.lensouls.wish_map.granted",
                    "已解锁普通矮人村地图资格，正在分片定位附近的普通矮人村……").withStyle(ChatFormatting.GREEN));
        }
        return startSearch(target, false, true) ? 1 : 0;
    }

    private static int cmdReissue(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) {
            ctx.getSource().sendFailure(Component.literal("该指令需要玩家执行。"));
            return 0;
        }

        CompoundTag data = getData(player);
        if (!data.getBoolean("granted")) {
            player.sendSystemMessage(Component.translatableWithFallback(
                    "message.lensouls.wish_map.not_granted",
                    "尚未获得普通矮人村地图资格，请先领取「新手装备」任务奖励。").withStyle(ChatFormatting.YELLOW));
            return 0;
        }
        if (!data.getBoolean("has_target")) {
            return startSearch(player, false, false) ? 1 : 0;
        }
        return reissueCurrentMap(player, data) ? 1 : 0;
    }

    private static int cmdNext(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) {
            ctx.getSource().sendFailure(Component.literal("该指令需要玩家执行。"));
            return 0;
        }
        return requestNextVillage(player, false) ? 1 : 0;
    }

    private static int cmdResetExcluded(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) {
            ctx.getSource().sendFailure(Component.literal("该指令需要玩家执行。"));
            return 0;
        }

        CompoundTag data = getData(player);
        if (!data.getBoolean("granted")) {
            player.sendSystemMessage(Component.translatableWithFallback(
                    "message.lensouls.wish_map.not_granted",
                    "尚未获得普通矮人村地图资格，请先领取「新手装备」任务奖励。").withStyle(ChatFormatting.YELLOW));
            return 0;
        }
        data.putLongArray("excluded_chunks", new long[0]);
        saveData(player, data);
        player.sendSystemMessage(Component.translatableWithFallback(
                "message.lensouls.wish_map.excluded_reset",
                "已清空已排除的村落记录，可重新搜索。").withStyle(ChatFormatting.GREEN));
        sendActionBar(player);
        return 1;
    }

    private static int cmdStatus(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) {
            ctx.getSource().sendFailure(Component.literal("该指令需要玩家执行。"));
            return 0;
        }

        CompoundTag data = getData(player);
        boolean granted = data.getBoolean("granted");
        boolean hasTarget = data.getBoolean("has_target");
        int excludedCount = data.getLongArray("excluded_chunks").length;
        SearchJob active = ACTIVE_SEARCHES.get(player.getUUID());

        if (active != null) {
            player.sendSystemMessage(Component.translatableWithFallback(
                    "message.lensouls.wish_map.status_searching",
                    "地图状态：正在定位普通矮人村（当前第 %s/%s 环，已排除 %s 处）。",
                    active.ring, MAX_SEARCH_RINGS, excludedCount).withStyle(ChatFormatting.AQUA));
        } else if (!granted) {
            player.sendSystemMessage(Component.translatableWithFallback(
                    "message.lensouls.wish_map.not_granted",
                    "尚未获得普通矮人村地图资格，请先领取「新手装备」任务奖励。").withStyle(ChatFormatting.YELLOW));
            return 1;
        } else if (hasTarget) {
            int tx = data.getInt("target_x");
            int tz = data.getInt("target_z");
            player.sendSystemMessage(Component.translatableWithFallback(
                    "message.lensouls.wish_map.status_target",
                    "当前目标普通矮人村：%s, %s（地下 Y=-32 至 -20；已排除 %s 处）。",
                    tx, tz, excludedCount).withStyle(ChatFormatting.GREEN));
            ServerLevel overworld = player.server.getLevel(Level.OVERWORLD);
            if (overworld != null && player.serverLevel().dimension().equals(Level.OVERWORLD)
                    && horizontalDistSq(player.getX(), player.getZ(), tx + 0.5D, tz + 0.5D)
                    <= (double) KING_CHECK_RADIUS * KING_CHECK_RADIUS) {
                boolean kingAlive = hasLivingDwarfKing(overworld, tx, tz, KING_CHECK_RADIUS);
                player.sendSystemMessage(kingAlive
                        ? Component.translatableWithFallback("message.lensouls.wish_map.king_present",
                        "附近检测到存活的矮人国王（普通矮人村位于地下 Y=-32 至 -20）。").withStyle(ChatFormatting.GREEN)
                        : Component.translatableWithFallback("message.lensouls.wish_map.king_missing",
                        "附近未检测到存活的矮人国王，建议换下一座村。").withStyle(ChatFormatting.GOLD));
            }
        } else {
            player.sendSystemMessage(Component.translatableWithFallback(
                    "message.lensouls.wish_map.status_none",
                    "地图状态：已获得资格，尚无当前目标（已排除 %s 处）。",
                    excludedCount).withStyle(ChatFormatting.GRAY));
        }
        sendActionBar(player);
        return 1;
    }

    private static int cmdCancel(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) {
            ctx.getSource().sendFailure(Component.literal("该指令需要玩家执行。"));
            return 0;
        }
        UUID id = player.getUUID();
        SearchJob removed = ACTIVE_SEARCHES.remove(id);
        SEARCH_ORDER.removeIf(id::equals);
        if (removed != null) {
            player.sendSystemMessage(Component.translatableWithFallback(
                    "message.lensouls.wish_map.cancelled",
                    "已取消本次地图定位，未消耗领取资格。").withStyle(ChatFormatting.GRAY));
            return 1;
        }
        player.sendSystemMessage(Component.translatableWithFallback(
                "message.lensouls.wish_map.no_active_search",
                "当前没有进行中的地图定位。").withStyle(ChatFormatting.GRAY));
        return 0;
    }

    // ==================== 核心逻辑 ====================

    private static boolean requestNextVillage(ServerPlayer player, boolean fromMapInteract) {
        CompoundTag data = getData(player);
        if (!data.getBoolean("granted")) {
            player.sendSystemMessage(Component.translatableWithFallback(
                    "message.lensouls.wish_map.not_granted",
                    "尚未获得普通矮人村地图资格，请先领取「新手装备」任务奖励。").withStyle(ChatFormatting.YELLOW));
            return false;
        }
        long now = player.server.overworld().getGameTime();
        long nextAllowed = data.getLong("next_search_allowed_tick");
        if (now < nextAllowed && !ACTIVE_SEARCHES.containsKey(player.getUUID())) {
            long waitSec = Math.max(1L, (nextAllowed - now + 19L) / 20L);
            player.sendSystemMessage(Component.translatableWithFallback(
                    "message.lensouls.wish_map.cooldown",
                    "搜索冷却中，请 %s 秒后再试。", waitSec).withStyle(ChatFormatting.YELLOW));
            return false;
        }

        List<Long> excluded = readExcludedList(data);
        boolean added = false;
        if (data.getBoolean("has_target")) {
            ChunkPos targetChunk = new ChunkPos(data.getInt("target_chunk_x"), data.getInt("target_chunk_z"));
            added |= addExcluded(excluded, targetChunk.toLong());
        }

        // 若玩家当前正身处某座普通矮人村结构内，一并排除避免反复指回原地
        ServerLevel overworld = player.server.getLevel(Level.OVERWORLD);
        if (overworld != null && player.serverLevel().dimension().equals(Level.OVERWORLD)) {
            Holder<Structure> villageHolder = resolveVillageHolder(overworld);
            if (villageHolder != null) {
                StructureStart inside = overworld.structureManager()
                        .getStructureAt(player.blockPosition(), villageHolder.value());
                if (inside != null && inside.isValid()) {
                    added |= addExcluded(excluded, inside.getChunkPos().toLong());
                }
            }
        }

        if (added) {
            writeExcludedList(data, excluded);
        }
        data.putBoolean("has_target", false);
        data.putInt("generation", data.getInt("generation") + 1);
        saveData(player, data);

        if (!fromMapInteract) {
            player.sendSystemMessage(Component.translatableWithFallback(
                    "message.lensouls.wish_map.switching",
                    "已排除原村落位置，正在定位下一座普通矮人村……").withStyle(ChatFormatting.AQUA));
        }
        return startSearch(player, true, false);
    }

    private static boolean startSearch(ServerPlayer player, boolean skipCooldownCheck, boolean bypassExistingNotice) {
        UUID id = player.getUUID();
        SearchJob existing = ACTIVE_SEARCHES.get(id);
        if (existing != null) {
            if (!bypassExistingNotice) {
                player.sendSystemMessage(Component.translatableWithFallback(
                        "message.lensouls.wish_map.already_searching",
                        "已有正在进行的地图定位（第 %s/%s 环），请稍候。",
                        existing.ring, MAX_SEARCH_RINGS).withStyle(ChatFormatting.GRAY));
            }
            return true;
        }

        ServerLevel overworld = player.server.getLevel(Level.OVERWORLD);
        if (overworld == null) return false;
        if (!overworld.getServer().getWorldData().worldGenOptions().generateStructures()) {
            player.sendSystemMessage(Component.translatableWithFallback(
                    "message.lensouls.wish_map.structures_disabled",
                    "当前存档关闭了结构生成，无法定位普通矮人村。").withStyle(ChatFormatting.RED));
            return false;
        }
        if (!player.serverLevel().dimension().equals(Level.OVERWORLD)) {
            player.sendSystemMessage(Component.translatableWithFallback(
                    "message.lensouls.wish_map.need_overworld",
                    "请在主世界执行普通矮人村定位（领取资格已保留）。").withStyle(ChatFormatting.YELLOW));
            return false;
        }

        CompoundTag data = getData(player);
        long now = overworld.getGameTime();
        if (!skipCooldownCheck) {
            long nextAllowed = data.getLong("next_search_allowed_tick");
            if (now < nextAllowed) {
                long waitSec = Math.max(1L, (nextAllowed - now + 19L) / 20L);
                player.sendSystemMessage(Component.translatableWithFallback(
                        "message.lensouls.wish_map.cooldown",
                        "搜索冷却中，请 %s 秒后再试。", waitSec).withStyle(ChatFormatting.YELLOW));
                return false;
            }
        }

        Holder<Structure> villageHolder = resolveVillageHolder(overworld);
        if (villageHolder == null) {
            player.sendSystemMessage(Component.translatableWithFallback(
                    "message.lensouls.wish_map.missing_structure",
                    "未找到普通矮人村结构定义（dwarfs_tyranny:village），请联系整合包作者检查。").withStyle(ChatFormatting.RED));
            return false;
        }

        ChunkGeneratorStructureState genState = overworld.getChunkSource().getGeneratorState();
        List<StructurePlacement> placements = genState.getPlacementsForStructure(villageHolder);
        RandomSpreadStructurePlacement spread = null;
        for (StructurePlacement p : placements) {
            if (p instanceof RandomSpreadStructurePlacement r) {
                spread = r;
                break;
            }
        }
        if (spread == null) {
            player.sendSystemMessage(Component.translatableWithFallback(
                    "message.lensouls.wish_map.unsupported_placement",
                    "普通矮人村的放置器不是 RandomSpreadStructurePlacement，当前无法执行分片搜索。")
                    .withStyle(ChatFormatting.RED));
            return false;
        }

        data.putLong("next_search_allowed_tick", now + SEARCH_COOLDOWN_TICKS);
        saveData(player, data);

        BlockPos origin = player.blockPosition();
        int originChunkX = SectionPos.blockToSectionCoord(origin.getX());
        int originChunkZ = SectionPos.blockToSectionCoord(origin.getZ());
        List<Long> excluded = readExcludedList(data);

        SearchJob job = new SearchJob(
                id,
                villageHolder,
                spread,
                genState.getLevelSeed(),
                originChunkX,
                originChunkZ,
                excluded,
                data.getInt("generation"));
        ACTIVE_SEARCHES.put(id, job);
        SEARCH_ORDER.addLast(id);
        return true;
    }

    private static StepResult stepSearchJob(ServerLevel overworld, SearchJob job) {
        if (job.ring > MAX_SEARCH_RINGS) {
            return StepResult.empty();
        }

        int dx = job.dx;
        int dz = job.dz;
        advanceRingCursor(job);

        int spacing = job.placement.spacing();
        int sampleChunkX = job.originChunkX + spacing * dx;
        int sampleChunkZ = job.originChunkZ + spacing * dz;
        ChunkPos candidate = job.placement.getPotentialStructureChunk(job.seed, sampleChunkX, sampleChunkZ);

        if (isExcluded(job.excludedChunks, candidate)) {
            return StepResult.continuing(true, false);
        }

        StructureManager manager = overworld.structureManager();
        StructureCheckResult presence = manager.checkStructurePresence(
                candidate, job.villageHolder.value(), job.placement, false);

        if (presence == StructureCheckResult.START_NOT_PRESENT) {
            return StepResult.continuing(true, false);
        }

        if (presence == StructureCheckResult.START_PRESENT) {
            BlockPos locatePos = job.placement.getLocatePos(candidate);
            if (overworld.hasChunk(candidate.x, candidate.z)
                    && !hasLivingDwarfKing(overworld, locatePos.getX(), locatePos.getZ(), CANDIDATE_KING_RADIUS)) {
                // 已加载且范围内无存活矮人国王，跳过该废弃/无王村落
                return StepResult.continuing(true, false);
            }
            return StepResult.found(locatePos, true, false);
        }

        // CHUNK_LOAD_NEEDED：仅加载 STRUCTURE_STARTS，确认命中的是普通矮人村而非 abandoned_village
        ChunkAccess chunk = overworld.getChunk(candidate.x, candidate.z, ChunkStatus.STRUCTURE_STARTS);
        StructureStart start = manager.getStartForStructure(
                SectionPos.bottomOf(chunk), job.villageHolder.value(), chunk);
        if (start != null && start.isValid()) {
            BlockPos locatePos = job.placement.getLocatePos(start.getChunkPos());
            if (overworld.hasChunk(candidate.x, candidate.z)
                    && !hasLivingDwarfKing(overworld, locatePos.getX(), locatePos.getZ(), CANDIDATE_KING_RADIUS)) {
                return StepResult.continuing(true, true);
            }
            return StepResult.found(locatePos, true, true);
        }
        return StepResult.continuing(true, true);
    }

    private static void advanceRingCursor(SearchJob job) {
        int r = job.ring;
        if (r == 0) {
            job.ring = 1;
            job.dx = -1;
            job.dz = -1;
            return;
        }
        while (true) {
            job.dz++;
            if (job.dz > job.ring) {
                job.dz = -job.ring;
                job.dx++;
                if (job.dx > job.ring) {
                    job.ring++;
                    if (job.ring > MAX_SEARCH_RINGS) {
                        return;
                    }
                    job.dx = -job.ring;
                    job.dz = -job.ring;
                    return;
                }
            }
            if (job.dx == -job.ring || job.dx == job.ring || job.dz == -job.ring || job.dz == job.ring) {
                return;
            }
        }
    }

    private static void completeSearchSuccess(ServerLevel overworld, ServerPlayer player, SearchJob job, BlockPos pos) {
        CompoundTag data = getData(player);
        ChunkPos targetChunk = new ChunkPos(pos);
        int gen = Math.max(data.getInt("generation"), job.generation);
        if (gen <= 0) gen = 1;

        data.putBoolean("initial_delivered", true);
        data.putBoolean("has_target", true);
        data.putInt("target_x", pos.getX());
        data.putInt("target_z", pos.getZ());
        data.putInt("target_chunk_x", targetChunk.x);
        data.putInt("target_chunk_z", targetChunk.z);
        data.putInt("generation", gen);
        saveData(player, data);

        giveVillageMap(overworld, player, pos, gen);

        int dist = (int) Math.sqrt(horizontalDistSq(player.getX(), player.getZ(), pos.getX() + 0.5D, pos.getZ() + 0.5D));
        player.sendSystemMessage(Component.translatableWithFallback(
                "message.lensouls.wish_map.found",
                "已发放普通矮人村地图：目标 %s, %s（距你约 %s 格）。请向地下 Y=-32 至 -20 探索。",
                pos.getX(), pos.getZ(), dist).withStyle(ChatFormatting.GREEN));
    }

    private static void completeSearchEmpty(ServerPlayer player) {
        player.sendSystemMessage(Component.translatableWithFallback(
                "message.lensouls.wish_map.empty",
                "当前半径内未找到符合条件的普通矮人村（未消耗领取资格）。可换个方向移动后重试，或清空已排除列表。")
                .withStyle(ChatFormatting.RED));
        player.sendSystemMessage(actionButton(
                Component.translatableWithFallback("message.lensouls.wish_map.btn_retry", "[重新搜索]"),
                "/lensouls_wish_map reissue",
                Component.translatableWithFallback("message.lensouls.wish_map.hover_retry", "重新启动普通矮人村地图定位"),
                ChatFormatting.AQUA)
                .append(" ")
                .append(actionButton(
                        Component.translatableWithFallback("message.lensouls.wish_map.btn_reset", "[清空排除列表]"),
                        "/lensouls_wish_map reset_excluded",
                        Component.translatableWithFallback("message.lensouls.wish_map.hover_reset", "清空已排除的村落记录"),
                        ChatFormatting.YELLOW)));
    }

    private static boolean reissueCurrentMap(ServerPlayer player, CompoundTag data) {
        ServerLevel overworld = player.server.getLevel(Level.OVERWORLD);
        if (overworld == null) return false;

        long now = overworld.getGameTime();
        long nextReissue = data.getLong("next_reissue_allowed_tick");
        if (now < nextReissue) {
            long waitSec = Math.max(1L, (nextReissue - now + 19L) / 20L);
            player.sendSystemMessage(Component.translatableWithFallback(
                    "message.lensouls.wish_map.reissue_cooldown",
                    "补领冷却中，请 %s 秒后再试。", waitSec).withStyle(ChatFormatting.YELLOW));
            return false;
        }

        int tx = data.getInt("target_x");
        int tz = data.getInt("target_z");
        int gen = Math.max(1, data.getInt("generation"));
        if (hasMatchingWishMapInInventory(player, tx, tz, gen)) {
            player.sendSystemMessage(Component.translatableWithFallback(
                    "message.lensouls.wish_map.already_have",
                    "你背包中已有当前目标的普通矮人村地图（%s, %s）。如需换村请潜行右键地图或点击下方按钮。",
                    tx, tz).withStyle(ChatFormatting.GRAY));
            sendActionBar(player);
            return false;
        }

        data.putLong("next_reissue_allowed_tick", now + REISSUE_COOLDOWN_TICKS);
        saveData(player, data);

        giveVillageMap(overworld, player, new BlockPos(tx, -24, tz), gen);
        player.sendSystemMessage(Component.translatableWithFallback(
                "message.lensouls.wish_map.reissued",
                "已补领普通矮人村地图（目标：%s, %s；地下 Y=-32 至 -20）。", tx, tz)
                .withStyle(ChatFormatting.GREEN));
        return true;
    }

    private static void giveVillageMap(ServerLevel overworld, ServerPlayer player, BlockPos pos, int generation) {
        ItemStack map = MapItem.create(overworld, pos.getX(), pos.getZ(), MAP_SCALE, true, true);
        MapItemSavedData.addTargetDecoration(map, pos, "+", MapDecorationTypes.PLAINS_VILLAGE);

        map.set(DataComponents.ITEM_NAME, Component.translatableWithFallback(
                "filled_map.lensouls.dwarf_village", "普通矮人村地图"));
        map.set(DataComponents.LORE, new ItemLore(List.of(
                Component.translatableWithFallback(
                        "tooltip.lensouls.wish_map.line1",
                        "仅定位普通矮人村（地下 Y=-32 至 -20）").withStyle(ChatFormatting.GOLD),
                Component.translatableWithFallback(
                        "tooltip.lensouls.wish_map.line2",
                        "标记为结构中心，不一定直接指到老国王").withStyle(ChatFormatting.GRAY),
                Component.translatableWithFallback(
                        "tooltip.lensouls.wish_map.line3",
                        "潜行右键：无王时自动排除并换下一座村").withStyle(ChatFormatting.AQUA)
        )));

        UUID ownerId = player.getUUID();
        CustomData.update(DataComponents.CUSTOM_DATA, map, tag -> {
            tag.putBoolean(ITEM_FLAG_KEY, true);
            tag.putInt(ITEM_TARGET_X_KEY, pos.getX());
            tag.putInt(ITEM_TARGET_Z_KEY, pos.getZ());
            tag.putInt(ITEM_GEN_KEY, generation);
            tag.putUUID(ITEM_OWNER_KEY, ownerId);
        });

        // 复制一份引用供下一 tick 单独渲染群系底图（共享 MapId，自动同步）
        PENDING_BIOME_PREVIEWS.addLast(new PendingBiomePreview(ownerId, map.copy()));

        if (!player.getInventory().add(map)) {
            player.drop(map, false);
            player.sendSystemMessage(Component.translatableWithFallback(
                    "message.lensouls.wish_map.dropped",
                    "背包已满，普通矮人村地图已掉落在脚下。").withStyle(ChatFormatting.YELLOW));
        }
    }

    private static void processOneBiomePreview(MinecraftServer server, ServerLevel overworld) {
        while (!PENDING_BIOME_PREVIEWS.isEmpty()) {
            PendingBiomePreview preview = PENDING_BIOME_PREVIEWS.pollFirst();
            if (preview == null) return;
            if (server.getPlayerList().getPlayer(preview.ownerId) == null) continue;
            MapItemSavedData saved = MapItem.getSavedData(preview.mapCopy, overworld);
            if (saved != null && saved.dimension.equals(Level.OVERWORLD)) {
                MapItem.renderBiomePreviewMap(overworld, preview.mapCopy);
                return;
            }
        }
    }

    // ==================== 辅助工具 ====================

    @Nullable
    private static Holder<Structure> resolveVillageHolder(ServerLevel overworld) {
        Registry<Structure> registry = overworld.registryAccess().registryOrThrow(Registries.STRUCTURE);
        Optional<HolderSet.Named<Structure>> tagged = registry.getTag(ON_VILLAGE_MAPS_TAG);
        if (tagged.isPresent()) {
            for (Holder<Structure> holder : tagged.get()) {
                ResourceLocation key = holder.unwrapKey().map(k -> k.location()).orElse(null);
                if (VILLAGE_ID.equals(key) && !ABANDONED_VILLAGE_ID.equals(key)) {
                    return holder;
                }
            }
        }
        return null;
    }

    private static boolean hasLivingDwarfKing(ServerLevel overworld, int centerX, int centerZ, int radius) {
        Optional<EntityType<?>> kingOpt = BuiltInRegistries.ENTITY_TYPE.getOptional(DWARF_KING_ID);
        if (kingOpt.isEmpty()) return false;
        EntityType<?> kingType = kingOpt.get();
        AABB box = new AABB(
                centerX - radius, -64.0D, centerZ - radius,
                centerX + radius, 64.0D, centerZ + radius);
        List<LivingEntity> found = overworld.getEntitiesOfClass(
                LivingEntity.class, box,
                e -> e.isAlive() && e.getType() == kingType);
        return !found.isEmpty();
    }

    private static boolean isWishMapItem(ItemStack stack) {
        if (stack.isEmpty() || !stack.is(Items.FILLED_MAP)) return false;
        CustomData data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        return data.copyTag().getBoolean(ITEM_FLAG_KEY);
    }

    private static boolean hasMatchingWishMapInInventory(ServerPlayer player, int tx, int tz, int generation) {
        int size = player.getInventory().getContainerSize();
        for (int i = 0; i < size; i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (!isWishMapItem(stack)) continue;
            CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
            if (tag.getInt(ITEM_TARGET_X_KEY) == tx
                    && tag.getInt(ITEM_TARGET_Z_KEY) == tz
                    && tag.getInt(ITEM_GEN_KEY) == generation) {
                return true;
            }
        }
        return false;
    }

    private static CompoundTag getData(ServerPlayer player) {
        CompoundTag root = player.getPersistentData();
        if (!root.contains(DATA_KEY, Tag.TAG_COMPOUND)) {
            CompoundTag created = new CompoundTag();
            created.putInt("version", DATA_VERSION);
            return created;
        }
        CompoundTag data = root.getCompound(DATA_KEY).copy();
        if (!data.contains("version", Tag.TAG_INT)) {
            data.putInt("version", DATA_VERSION);
        }
        return data;
    }

    private static void saveData(ServerPlayer player, CompoundTag data) {
        data.putInt("version", DATA_VERSION);
        player.getPersistentData().put(DATA_KEY, data);
    }

    private static List<Long> readExcludedList(CompoundTag data) {
        long[] arr = data.getLongArray("excluded_chunks");
        List<Long> list = new ArrayList<>(arr.length);
        for (long v : arr) list.add(v);
        return list;
    }

    private static void writeExcludedList(CompoundTag data, List<Long> list) {
        long[] arr = new long[list.size()];
        for (int i = 0; i < list.size(); i++) arr[i] = list.get(i);
        data.putLongArray("excluded_chunks", arr);
    }

    private static boolean addExcluded(List<Long> excluded, long chunkKey) {
        if (excluded.contains(chunkKey)) return false;
        while (excluded.size() >= MAX_EXCLUDED_CHUNKS) {
            excluded.remove(0);
        }
        excluded.add(chunkKey);
        return true;
    }

    private static boolean isExcluded(List<Long> excluded, ChunkPos candidate) {
        for (long key : excluded) {
            ChunkPos ex = new ChunkPos(key);
            if (Math.abs(ex.x - candidate.x) <= EXCLUSION_CHUNK_RADIUS
                    && Math.abs(ex.z - candidate.z) <= EXCLUSION_CHUNK_RADIUS) {
                return true;
            }
        }
        return false;
    }

    private static double horizontalDistSq(double x1, double z1, double x2, double z2) {
        double dx = x1 - x2;
        double dz = z1 - z2;
        return dx * dx + dz * dz;
    }

    private static void cancelRightClick(PlayerInteractEvent.RightClickItem event) {
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    private static void sendActionBar(ServerPlayer player) {
        player.sendSystemMessage(actionButton(
                Component.translatableWithFallback("message.lensouls.wish_map.btn_reissue", "[补领当前地图]"),
                "/lensouls_wish_map reissue",
                Component.translatableWithFallback("message.lensouls.wish_map.hover_reissue", "重新领取当前标记的地图（无结构搜索）"),
                ChatFormatting.GREEN)
                .append(" ")
                .append(actionButton(
                        Component.translatableWithFallback("message.lensouls.wish_map.btn_next", "[换下一座普通矮人村]"),
                        "/lensouls_wish_map next",
                        Component.translatableWithFallback("message.lensouls.wish_map.hover_next", "排除当前标记并寻找下一座普通矮人村"),
                        ChatFormatting.AQUA)));
    }

    private static MutableComponent actionButton(Component label, String command, Component hover, ChatFormatting color) {
        return label.copy().withStyle(Style.EMPTY
                .withColor(color)
                .withUnderlined(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, hover)));
    }

    // ==================== 内部状态 ====================

    private static final class SearchJob {
        final UUID playerId;
        final Holder<Structure> villageHolder;
        final RandomSpreadStructurePlacement placement;
        final long seed;
        final int originChunkX;
        final int originChunkZ;
        final List<Long> excludedChunks;
        final int generation;
        int ring = 0;
        int dx = 0;
        int dz = 0;

        SearchJob(UUID playerId,
                  Holder<Structure> villageHolder,
                  RandomSpreadStructurePlacement placement,
                  long seed,
                  int originChunkX,
                  int originChunkZ,
                  List<Long> excludedChunks,
                  int generation) {
            this.playerId = playerId;
            this.villageHolder = villageHolder;
            this.placement = placement;
            this.seed = seed;
            this.originChunkX = originChunkX;
            this.originChunkZ = originChunkZ;
            this.excludedChunks = excludedChunks;
            this.generation = generation;
        }
    }

    private record PendingBiomePreview(UUID ownerId, ItemStack mapCopy) {
    }

    private record StepResult(boolean finished, @Nullable BlockPos foundPos, boolean didCheck, boolean didChunkLoad) {
        static StepResult continuing(boolean didCheck, boolean didChunkLoad) {
            return new StepResult(false, null, didCheck, didChunkLoad);
        }

        static StepResult found(BlockPos pos, boolean didCheck, boolean didChunkLoad) {
            return new StepResult(true, pos, didCheck, didChunkLoad);
        }

        static StepResult empty() {
            return new StepResult(true, null, false, false);
        }
    }
}

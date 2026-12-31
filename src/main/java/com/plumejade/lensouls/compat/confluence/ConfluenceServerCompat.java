package com.plumejade.lensouls.compat.confluence;

import com.mojang.brigadier.CommandDispatcher;
import com.plumejade.lensouls.LenSouls;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.List;
import java.util.Set;

/**
 * 汇流来世服务端精简兼容层（仅在已加载 {@code confluence} 时注册）：
 * <ol>
 *   <li>旧存档 {@code ExtraInventory} 无损迁移（登录自动转入主背包，背包满则原地保留绝不丢弃）。</li>
 *   <li>补齐禁用 NPC / 全局肉后转化后的 Boss 替代召唤仪式（骷髅王、机械骷髅王、拜月教邪教徒）。</li>
 *   <li>注册 {@code /lensouls confluence retrieve_extra} 与 {@code status} 子指令。</li>
 * </ol>
 */
public final class ConfluenceServerCompat {

    private static final double DUPLICATE_CHECK_RADIUS = 256.0D;

    private static final Set<ResourceLocation> ALTAR_BLOCKS = Set.of(
            ResourceLocation.fromNamespaceAndPath("confluence", "demon_altar"),
            ResourceLocation.fromNamespaceAndPath("confluence", "crimson_altar")
    );

    private static final Set<ResourceLocation> DUNGEON_BRICK_BLOCKS = Set.of(
            ResourceLocation.fromNamespaceAndPath("confluence", "blue_bricks"),
            ResourceLocation.fromNamespaceAndPath("confluence", "green_bricks"),
            ResourceLocation.fromNamespaceAndPath("confluence", "pink_bricks"),
            ResourceLocation.fromNamespaceAndPath("confluence", "cracked_blue_bricks"),
            ResourceLocation.fromNamespaceAndPath("confluence", "cracked_green_bricks"),
            ResourceLocation.fromNamespaceAndPath("confluence", "cracked_pink_bricks")
    );

    private static final ResourceLocation SKELETRON_ID =
            ResourceLocation.fromNamespaceAndPath("confluence", "skeletron");
    private static final ResourceLocation SKELETRON_PRIME_ID =
            ResourceLocation.fromNamespaceAndPath("confluence", "skeletron_prime");
    private static final ResourceLocation LUNATIC_CULTIST_ID =
            ResourceLocation.fromNamespaceAndPath("confluence", "lunatic_cultist");

    private ConfluenceServerCompat() {
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ConfluenceReflectionBridge.logStartupAudit();
            migrateExtraInventory(player, false);
        }
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("lensouls")
                .then(Commands.literal("confluence")
                        .then(Commands.literal("retrieve_extra")
                                .executes(ctx -> {
                                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                                    int moved = migrateExtraInventory(player, true);
                                    return moved;
                                }))
                        .then(Commands.literal("status")
                                .requires(src -> src.hasPermission(2))
                                .executes(ctx -> {
                                    String version = ModList.get().getModContainerById("confluence")
                                            .map(c -> c.getModInfo().getVersion().toString())
                                            .orElse("unknown");
                                    String msg = "§6[汇流精简] §fconfluence=" + version
                                            + " §7| §f阶段=" + ConfluenceReflectionBridge.getGamePhaseName()
                                            + " §7| §f肉山=" + ConfluenceReflectionBridge.isFleshDefeated()
                                            + " §7| §f骷髅王=" + ConfluenceReflectionBridge.isEntityDefeated("confluence:skeletron")
                                            + " §7| §f机械三王=" + ConfluenceReflectionBridge.isAllMechBossDefeated()
                                            + " §7| §f世纪之花=" + ConfluenceReflectionBridge.isEntityDefeated("confluence:plantera")
                                            + " §7| §fHardmode(" + ConfluenceReflectionBridge.getHardmodeStatusSummary() + ")";
                                    ctx.getSource().sendSuccess(() -> Component.literal(msg), false);
                                    return 1;
                                }))));
    }

    /**
     * 安全迁移汇流 {@code ExtraInventory}（绝不触碰 Curios / {@code terra_curio} 饰品槽）。
     * 背包满时剩余物品原地留在原槽位，保证零丢失、零复制。
     */
    private static int migrateExtraInventory(ServerPlayer player, boolean reportIfEmpty) {
        Container extra = ConfluenceReflectionBridge.getExtraInventory(player);
        if (extra == null) {
            if (reportIfEmpty) {
                player.sendSystemMessage(Component.literal("§c无法访问汇流额外背包容器。"));
            }
            return 0;
        }
        int size = extra.getContainerSize();
        int movedStacks = 0;
        int remainingStacks = 0;
        boolean dirty = false;

        for (int i = 0; i < size; i++) {
            ItemStack stored = extra.getItem(i);
            if (stored.isEmpty()) {
                continue;
            }
            ItemStack copy = stored.copy();
            player.getInventory().add(copy);
            if (copy.isEmpty()) {
                extra.setItem(i, ItemStack.EMPTY);
                movedStacks++;
                dirty = true;
            } else {
                if (copy.getCount() < stored.getCount()) {
                    extra.setItem(i, copy);
                    dirty = true;
                }
                remainingStacks++;
            }
        }

        if (dirty) {
            extra.setChanged();
            player.inventoryMenu.broadcastChanges();
            ConfluenceReflectionBridge.syncExtraInventory(extra, player);
            LenSouls.LOGGER.info(
                    "[ConfluenceSlim] 玩家 {} ExtraInventory 迁移: 移出 {} 格, 留存 {} 格",
                    player.getGameProfile().getName(), movedStacks, remainingStacks);
        }

        if (movedStacks > 0 || remainingStacks > 0) {
            if (remainingStacks > 0) {
                player.sendSystemMessage(Component.literal(
                        "§6[汇流精简] §f已从旧版额外背包移出 §a" + movedStacks
                                + " §f组物品；背包已满，仍有 §e" + remainingStacks
                                + " §f组原地保留。腾出空位后输入 §b/lensouls confluence retrieve_extra §f取回。"));
            } else {
                player.sendSystemMessage(Component.literal(
                        "§6[汇流精简] §f已安全将旧版额外背包中的 §a" + movedStacks + " §f组物品全部移回背包。"));
            }
        } else if (reportIfEmpty) {
            player.sendSystemMessage(Component.literal("§7[汇流精简] 旧版额外背包为空，没有待取回的物品。"));
        }
        return movedStacks;
    }

    /**
     * 替代 Boss 召唤仪式：
     * <ul>
     *   <li>手持 {@code minecraft:skeleton_skull} 夜间右键汇流地牢砖/恶魔祭坛/猩红祭坛 → 骷髅王</li>
     *   <li>手持 {@code minecraft:wither_skeleton_skull} 夜间右键恶魔祭坛/猩红祭坛（肉山后） → 机械骷髅王</li>
     *   <li>手持 {@code minecraft:nether_star} 右键恶魔祭坛/猩红祭坛/地牢砖（世纪之花后） → 拜月教邪教徒</li>
     * </ul>
     * 严格遵循「先成功召唤，再扣除 1 个消耗品」。
     */
    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        if (!(event.getLevel() instanceof ServerLevel level)
                || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty()) {
            return;
        }
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        ResourceLocation blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        boolean isAltar = ALTAR_BLOCKS.contains(blockId);
        boolean isDungeonBrick = DUNGEON_BRICK_BLOCKS.contains(blockId);
        if (!isAltar && !isDungeonBrick) {
            return;
        }

        if (stack.is(Items.SKELETON_SKULL)) {
            tryRitualSummon(event, level, player, pos, stack,
                    SKELETRON_ID, "骷髅王", true, false, false);
        } else if (stack.is(Items.WITHER_SKELETON_SKULL) && isAltar) {
            tryRitualSummon(event, level, player, pos, stack,
                    SKELETRON_PRIME_ID, "机械骷髅王", true, true, false);
        } else if (stack.is(Items.NETHER_STAR)) {
            tryRitualSummon(event, level, player, pos, stack,
                    LUNATIC_CULTIST_ID, "拜月教邪教徒", false, false, true);
        }
    }

    private static void tryRitualSummon(
            PlayerInteractEvent.RightClickBlock event,
            ServerLevel level,
            ServerPlayer player,
            BlockPos pos,
            ItemStack stack,
            ResourceLocation bossId,
            String displayName,
            boolean nightOnly,
            boolean requireFlesh,
            boolean requirePlantera
    ) {
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.CONSUME);

        if (requireFlesh && !ConfluenceReflectionBridge.isFleshDefeated()) {
            player.displayClientMessage(Component.literal("§c需先击败血肉墙或血肉之丘后才可召唤" + displayName + "。"), true);
            return;
        }
        if (requirePlantera && !ConfluenceReflectionBridge.isEntityDefeated("confluence:plantera")) {
            player.displayClientMessage(Component.literal("§c需先击败世纪之花后才可召唤" + displayName + "。"), true);
            return;
        }
        if (nightOnly && !isConfluenceNight(level)) {
            player.displayClientMessage(Component.literal("§e" + displayName + "仅能在夜间召唤。"), true);
            return;
        }
        if (!BuiltInRegistries.ENTITY_TYPE.containsKey(bossId)) {
            player.displayClientMessage(Component.literal("§c未找到实体: " + bossId), true);
            return;
        }
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(bossId);
        AABB box = new AABB(pos).inflate(DUPLICATE_CHECK_RADIUS);
        List<Entity> existing = level.getEntities((Entity) null, box,
                e -> e.isAlive() && e.getType() == type);
        if (!existing.isEmpty()) {
            player.displayClientMessage(Component.literal("§e附近已存在存活的" + displayName + "，请勿重复召唤。"), true);
            return;
        }

        Entity created = type.create(level);
        if (!(created instanceof Mob boss)) {
            if (created != null) {
                created.discard();
            }
            player.displayClientMessage(Component.literal("§c创建" + displayName + "实体失败。"), true);
            return;
        }
        Vec3 spawnPos = ConfluenceReflectionBridge.getBossSpawnPosition(level, pos, true);
        boss.setPos(spawnPos.x, spawnPos.y, spawnPos.z);

        if (!ConfluenceReflectionBridge.summonBoss(level, boss, MobSpawnType.EVENT, player)) {
            player.displayClientMessage(Component.literal("§c召唤" + displayName + "失败，物品未消耗。"), true);
            return;
        }

        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        level.getServer().getPlayerList().broadcastSystemMessage(
                Component.literal("§6[仪式] §f" + player.getGameProfile().getName() + " 召唤了 §c" + displayName + "§f！"),
                false);
    }

    private static boolean isConfluenceNight(ServerLevel level) {
        long time = level.getDayTime() % 24000L;
        return time >= 12000L || time < 200L;
    }
}

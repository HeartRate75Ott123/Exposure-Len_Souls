package com.plumejade.lensouls.flow;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.plumejade.lensouls.mindworld.MindWorldManager;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.TreeSet;

/**
 * {@code /lensouls_flow} 进度查询、支线起始物领取与管理员测试入口。
 */
public final class FlowCommands {

    private FlowCommands() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("lensouls_flow")
                .then(Commands.literal("status").executes(ctx -> status(ctx.getSource())))
                .then(Commands.literal("stop_tracking").executes(ctx -> {
                    SideLocator.stop(ctx.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(Commands.literal("reselect")
                        .then(Commands.argument("side", StringArgumentType.word()).then(Commands.literal("confirm").executes(ctx -> {
                            ServerPlayer p=ctx.getSource().getPlayerOrException();
                            String side=StringArgumentType.getString(ctx,"side");
                            SideSite site=SideProgress.current(p,side);
                            if (site==null || !site.allowed(p)) return 0;
                            SideLocator.stop(p);
                            CompoundTag previous=SideProgress.read(p,site);
                            CompoundTag next=new CompoundTag();
                            if (previous.contains("start")) next.putLong("avoid",previous.getLong("start"));
                            SideProgress.save(p,site,next);
                            SideLocator.begin(p,site);
                            return 1;
                        }))))
                .then(Commands.literal("claim_side")
                        .then(Commands.argument("side", StringArgumentType.word())
                                .executes(ctx -> claimSide(ctx.getSource(), StringArgumentType.getString(ctx, "side")))))
                .then(Commands.literal("grant")
                        .requires(src -> src.hasPermission(2))
                        .then(Commands.argument("node", StringArgumentType.string())
                                .executes(ctx -> grant(ctx.getSource(), ctx.getSource().getPlayerOrException(),
                                        StringArgumentType.getString(ctx, "node")))
                                .then(Commands.argument("target", EntityArgument.player())
                                        .executes(ctx -> grant(ctx.getSource(), EntityArgument.getPlayer(ctx, "target"),
                                                StringArgumentType.getString(ctx, "node"))))))
                .then(Commands.literal("revoke")
                        .requires(src -> src.hasPermission(2))
                        .then(Commands.argument("node", StringArgumentType.string())
                                .executes(ctx -> revoke(ctx.getSource(), ctx.getSource().getPlayerOrException(),
                                        StringArgumentType.getString(ctx, "node")))
                                .then(Commands.argument("target", EntityArgument.player())
                                        .executes(ctx -> revoke(ctx.getSource(), EntityArgument.getPlayer(ctx, "target"),
                                                StringArgumentType.getString(ctx, "node"))))))
                .then(Commands.literal("unlock_ores")
                        .requires(src -> src.hasPermission(2))
                        .executes(ctx -> {
                            boolean changed = FlowWorldData.unlockOres(ctx.getSource().getServer());
                            ctx.getSource().sendSuccess(() -> Component.literal("[Flow] oresUnlocked=" + true + " (changed=" + changed + ")"), false);
                            return 1;
                        }))
                .then(Commands.literal("outpost_unlock")
                        .requires(src -> src.hasPermission(2))
                        .executes(ctx -> {
                            ServerPlayer p = ctx.getSource().getPlayerOrException();
                            MainlineProgressionHandler.grantOutpostPlaceholder(p);
                            return 1;
                        }))
        );
    }

    private static int status(CommandSourceStack src) {
        try {
            ServerPlayer player = src.getPlayerOrException();
            CompoundTag nodes = FlowProgress.read(player).getCompound("nodes");
            TreeSet<String> list = new TreeSet<>(nodes.getAllKeys());
            int stage = FlowProgress.currentWishStage(player);
            src.sendSuccess(() -> Component.literal("[Flow] enabled=" + HookPermission.enabled()
                    + " wishStage=" + stage
                    + " oresUnlocked=" + FlowWorldData.isOresUnlockedFast()
                    + " nodes=" + list), false);
            src.sendSuccess(() -> Component.literal(MindWorldManager.formatStatusSummary()), false);
            return 1;
        } catch (Exception e) {
            src.sendFailure(Component.literal(e.getMessage()));
            return 0;
        }
    }

    private static int claimSide(CommandSourceStack src, String rawSide) {
        try {
            ServerPlayer player = src.getPlayerOrException();
            if (!FlowProgress.hasNode(player, "king.wish1")) {
                player.sendSystemMessage(Component.translatable("message.lensouls.flow.claim_side_locked")
                        .withStyle(ChatFormatting.YELLOW));
                return 0;
            }
            String side = rawSide.toLowerCase();
            if (!side.equals("a") && !side.equals("b")) return 0;
            return SideProgress.claim(player,side) ? 1 : 0;
        } catch (Exception e) {
            src.sendFailure(Component.literal(e.getMessage()));
            return 0;
        }
    }

    private static int grant(CommandSourceStack src, ServerPlayer target, String node) {
        boolean first = FlowProgress.completeNode(target, node);
        if ("king.wish3".equals(node)) {
            FlowWorldData.unlockOres(src.getServer());
        }
        src.sendSuccess(() -> Component.literal("[Flow] grant " + node + " -> " + target.getGameProfile().getName() + " (first=" + first + ")"), true);
        return 1;
    }

    private static int revoke(CommandSourceStack src, ServerPlayer target, String node) {
        boolean removed = FlowProgress.revokeNode(target, node);
        src.sendSuccess(() -> Component.literal("[Flow] revoke " + node + " -> " + target.getGameProfile().getName() + " (removed=" + removed + ")"), true);
        return 1;
    }
}

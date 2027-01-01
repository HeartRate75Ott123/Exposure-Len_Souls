package com.plumejade.lensouls.combat.origin;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * {@code /lensouls_origin}、{@code /lensouls_origin ui}、{@code /lensouls_origin get} 与 {@code /lensouls_origin set <ronin|mecha|none>}。
 */
public final class OriginCommands {

    private OriginCommands() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("lensouls_origin")
                .executes(ctx -> openUi(ctx.getSource()))
                .then(Commands.literal("ui").executes(ctx -> openUi(ctx.getSource())))
                .then(Commands.literal("get").executes(ctx -> getOrigin(ctx.getSource())))
                .then(Commands.literal("set")
                        .then(Commands.argument("origin", StringArgumentType.word())
                                .suggests((ctx, builder) -> {
                                    builder.suggest("ronin");
                                    builder.suggest("mecha");
                                    builder.suggest("none");
                                    return builder.buildFuture();
                                })
                                .executes(ctx -> setOrigin(ctx.getSource(), StringArgumentType.getString(ctx, "origin"))))));
    }

    private static int openUi(CommandSourceStack src) {
        try {
            ServerPlayer player = src.getPlayerOrException();
            PacketDistributor.sendToPlayer(player, new OriginOpenScreenPacket());
            return 1;
        } catch (Exception e) {
            src.sendFailure(Component.literal(e.getMessage()));
            return 0;
        }
    }

    private static int getOrigin(CommandSourceStack src) {
        try {
            ServerPlayer player = src.getPlayerOrException();
            PlayerOrigin origin = OriginAttachments.get(player);
            src.sendSuccess(() -> Component.translatable("message.lensouls.origin.current",
                    Component.translatable("origin.lensouls." + origin.id())), false);
            return 1;
        } catch (Exception e) {
            src.sendFailure(Component.literal(e.getMessage()));
            return 0;
        }
    }

    private static int setOrigin(CommandSourceStack src, String raw) {
        try {
            ServerPlayer player = src.getPlayerOrException();
            PlayerOrigin origin = PlayerOrigin.byName(raw);
            OriginAttachments.set(player, origin);
            src.sendSuccess(() -> Component.translatable("message.lensouls.origin.changed",
                    Component.translatable("origin.lensouls." + origin.id()))
                    .withStyle(ChatFormatting.GOLD), false);
            return 1;
        } catch (Exception e) {
            src.sendFailure(Component.literal(e.getMessage()));
            return 0;
        }
    }
}

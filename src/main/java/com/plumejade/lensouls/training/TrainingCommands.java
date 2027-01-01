package com.plumejade.lensouls.training;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** {@code /lensouls_train}：打开可视化教学目录、一键进入 0..7 训练关或返回原处。 */
public final class TrainingCommands {

    private TrainingCommands() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("lensouls_train")
                .executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    TrainingManager.openCatalog(p);
                    return 1;
                })
                .then(Commands.literal("return").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    TrainingManager.returnToOrigin(p);
                    return 1;
                }))
                .then(Commands.literal("reset").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    TrainingManager.resetDummy(p);
                    return 1;
                }))
                .then(Commands.literal("enter")
                        .then(Commands.argument("module", IntegerArgumentType.integer(0, TrainingDimension.TrainingModule.values().length - 1))
                                .executes(ctx -> {
                                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                                    int idx = IntegerArgumentType.getInteger(ctx, "module");
                                    TrainingManager.enterModule(p, TrainingDimension.TrainingModule.byIndex(idx));
                                    return 1;
                                }))));
    }
}

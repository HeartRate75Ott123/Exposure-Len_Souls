package com.plumejade.lensouls.flow;

import com.plumejade.lensouls.mindworld.MindWorldUnlockService;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * 两条前期支线（N 公司员工 / 底片先生）的起始触发道具。
 * 右键消耗 1 件，立即解锁对应支线起点节点与结构 1 权限。
 */
public class SideStarterItem extends Item {
    private final String sideKey;
    private final String startNode;
    private final String unlockStage;

    public SideStarterItem(String sideKey, String startNode, String unlockStage, Properties properties) {
        super(properties);
        this.sideKey = sideKey;
        this.startNode = startNode;
        this.unlockStage = unlockStage;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            return InteractionResultHolder.consume(stack);
        }
        if (player instanceof ServerPlayer serverPlayer) {
            if (FlowProgress.hasNode(serverPlayer, startNode)) {
                serverPlayer.sendSystemMessage(Component.translatable("message.lensouls.flow.side_already", sideKey)
                        .withStyle(ChatFormatting.YELLOW));
                return InteractionResultHolder.pass(stack);
            }
            FlowProgress.completeNode(serverPlayer, startNode);
            MindWorldUnlockService.grantByQuest(serverPlayer, unlockStage, false);
            if (!serverPlayer.isCreative()) {
                stack.shrink(1);
            }
            serverPlayer.sendSystemMessage(Component.translatable("message.lensouls.flow.side_started_" + sideKey)
                    .withStyle(ChatFormatting.AQUA));
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.lensouls.flow.side_" + sideKey)
                .withStyle(ChatFormatting.GRAY));
    }
}

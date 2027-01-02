package com.plumejade.lensouls.item;

import com.plumejade.lensouls.ncorp.labyrinth.Labyrinth;
import com.plumejade.lensouls.ncorp.labyrinth.LabyrinthServer;
import com.plumejade.lensouls.sound.ModSounds;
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
 * 经验罐头：右键播放开罐音 + 拍摄取景框特效 + 渐强模糊，短暂后传送进入独立维度「镜像迷宫」挑战重制版 N公司2级员工，消耗 1 个。
 */
public class ExperienceCanItem extends Item {

    public ExperienceCanItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);

        // 右键：进入「镜像迷宫」维度
        if (Labyrinth.in(level)) {
            return InteractionResultHolder.fail(stack);
        }
        if (level.isClientSide) {
            player.playSound(ModSounds.EXPERIENCE_CAN_OPEN.get(), 1.0F, 1.0F);
            com.plumejade.lensouls.client.fx.CameraShake.trigger(false);
            return InteractionResultHolder.success(stack);
        }
        if (player instanceof ServerPlayer sp && !sp.isCreative()
                && !com.plumejade.lensouls.flow.FlowProgress.hasNode(sp, "a.field")) {
            sp.sendSystemMessage(Component.translatable("side.lensouls.need_field"));
            return InteractionResultHolder.fail(stack);
        }
        if (player instanceof ServerPlayer sp && LabyrinthServer.requestEnter(sp)) {
            stack.shrink(1);
            return InteractionResultHolder.consume(stack);
        }
        return InteractionResultHolder.fail(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.lensouls.experience_can.desc1"));
        tooltip.add(Component.translatable("item.lensouls.experience_can.desc2"));
        tooltip.add(Component.translatable("item.lensouls.experience_can.desc3"));
        tooltip.add(Component.translatable("item.lensouls.experience_can.desc4"));
    }
}

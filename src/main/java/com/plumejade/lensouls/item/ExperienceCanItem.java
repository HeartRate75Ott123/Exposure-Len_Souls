package com.plumejade.lensouls.item;

import com.plumejade.lensouls.entity.Level2StaffBossEntity;
import com.plumejade.lensouls.entity.ModEntities;
import com.plumejade.lensouls.ncorp.labyrinth.Labyrinth;
import com.plumejade.lensouls.ncorp.labyrinth.LabyrinthServer;
import com.plumejade.lensouls.sound.ModSounds;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 经验罐头：
 * <ul>
 *   <li><b>普通右键</b>：播放开罐音 + 拍摄取景框特效 + 渐强模糊，短暂后传送进入独立维度「镜像迷宫」挑战重制版 N公司2级员工，消耗 1 个；</li>
 *   <li><b>Shift+右键</b>：保留原地 {@code ^ ^ ^2} 直刷逻辑，方便测试与拍照。</li>
 * </ul>
 */
public class ExperienceCanItem extends Item {

    /** 召唤距离（格，水平）：命令里的 {@code ^ ^ ^2} */
    public static final double SUMMON_DISTANCE = 2.0D;

    public ExperienceCanItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);

        // Shift+右键：保留原地直刷
        if (player.isShiftKeyDown()) {
            if (level.isClientSide) {
                player.playSound(ModSounds.EXPERIENCE_CAN_OPEN.get(), 1.0F, 1.0F);
                com.plumejade.lensouls.client.fx.CameraShake.trigger(false);
                return InteractionResultHolder.success(stack);
            }
            if (!summon((ServerLevel) level, player)) {
                return InteractionResultHolder.fail(stack);
            }
            stack.shrink(1);
            return InteractionResultHolder.consume(stack);
        }

        // 普通右键：进入「镜像迷宫」维度
        if (Labyrinth.in(level)) {
            return InteractionResultHolder.fail(stack);
        }
        if (level.isClientSide) {
            player.playSound(ModSounds.EXPERIENCE_CAN_OPEN.get(), 1.0F, 1.0F);
            com.plumejade.lensouls.client.fx.CameraShake.trigger(false);
            return InteractionResultHolder.success(stack);
        }
        if (player instanceof ServerPlayer sp && LabyrinthServer.requestEnter(sp)) {
            stack.shrink(1);
            return InteractionResultHolder.consume(stack);
        }
        return InteractionResultHolder.fail(stack);
    }

    /** 按 {@code ^ ^ ^2} 的口径召唤一只 N公司2级员工；实体创建失败才返回 false */
    private static boolean summon(ServerLevel level, Player player) {
        Level2StaffBossEntity boss = ModEntities.LEVEL2_STAFF_BOSS.get().create(level);
        if (boss == null) return false;

        Vec3 forward = Vec3.directionFromRotation(0.0F, player.getYRot());
        Vec3 pos = player.position().add(forward.scale(SUMMON_DISTANCE));
        boss.moveTo(pos.x, pos.y, pos.z, player.getYRot(), 0.0F);
        boss.setYHeadRot(player.getYRot());
        level.addFreshEntity(boss);
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.lensouls.experience_can.desc1"));
        tooltip.add(Component.translatable("item.lensouls.experience_can.desc2"));
        tooltip.add(Component.translatable("item.lensouls.experience_can.desc3"));
        tooltip.add(Component.translatable("item.lensouls.experience_can.desc4"));
    }
}

package com.plumejade.lensouls.flow;

import com.plumejade.lensouls.ability.AbilityType;
import com.plumejade.lensouls.ability.CameraAbilityStore;
import com.plumejade.lensouls.ability.handler.PhotoInjectionHandler;
import io.github.mortuusars.exposure.neoforge.api.event.FrameAddedEvent;
import io.github.mortuusars.exposure.world.camera.frame.Frame;
import io.github.mortuusars.exposure.world.entity.CameraHolder;
import io.github.mortuusars.exposure_polaroid.world.item.InstantCameraItem;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.List;

/** A separate item, with no recipe, disenchantable loan enchantment or starter materials. */
public final class CommissionCamera extends InstantCameraItem {
    public CommissionCamera(Properties properties) {
        super(properties);
    }

    private static boolean usable(Player player, ItemStack camera) {
        return KingCommission.validLoan(player, camera) && (player.level().isClientSide
                || (FlowProgress.active(player) && CameraAbilityStore.getSelected(camera, player) == AbilityType.RECORD));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack camera = player.getItemInHand(hand);
        if (!usable(player, camera)) {
            if (!level.isClientSide) KingCommission.tell(player, "invalid_loan");
            return InteractionResultHolder.fail(camera);
        }
        return super.use(level, player, hand);
    }

    @Override
    public boolean canTakePhoto(CameraHolder holder, ItemStack stack) {
        return holder.asHolderEntity() instanceof Player player && usable(player, stack)
                && super.canTakePhoto(holder, stack);
    }

    @Override
    public void onFrameAdded(CameraHolder holder, ServerLevel level, ItemStack camera, Frame frame,
                             List<BlockPos> positions, List<LivingEntity> entities) {
        // addFrameToFilm already queued the print. Do not grant general photo rewards,
        // publish to combat listeners or put loan frames in the normal shooting history.
        if (holder.asHolderEntity() instanceof Player player && usable(player, camera)) {
            PhotoInjectionHandler.onFrameAdded(new FrameAddedEvent(holder, camera, frame, positions, entities));
        }
    }

    @Override
    public boolean canFitInsideContainerItems(ItemStack stack) {
        return false;
    }

    @Override
    public boolean onDroppedByPlayer(ItemStack stack, Player player) {
        return !KingCommission.validLoan(player, stack);
    }
}

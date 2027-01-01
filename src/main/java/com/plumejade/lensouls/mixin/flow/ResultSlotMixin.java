package com.plumejade.lensouls.mixin.flow;

import com.plumejade.lensouls.flow.HookPermission;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ResultSlot.class)
public abstract class ResultSlotMixin extends Slot {
    @Shadow @Final
    private Player player;

    protected ResultSlotMixin(Container container, int slot, int x, int y) {
        super(container, slot, x, y);
    }

    // Shift loops can move the result directly, before invoking onTake.
    @Override
    public ItemStack getItem() {
        ItemStack result = super.getItem();
        return lensouls$lockedHook(player, result) ? ItemStack.EMPTY : result;
    }

    @Override
    public boolean mayPickup(Player taker) {
        return super.mayPickup(taker) && !lensouls$lockedHook(taker, super.getItem());
    }

    @Inject(method = "remove", at = @At("HEAD"), cancellable = true, require = 1)
    private void lensouls$keepLockedResultInSlot(int amount, CallbackInfoReturnable<ItemStack> cir) {
        if (lensouls$lockedHook(player, super.getItem())) {
            cir.setReturnValue(ItemStack.EMPTY);
        }
    }

    @Unique
    private boolean lensouls$lockedHook(Player taker, ItemStack result) {
        return !taker.level().isClientSide()
                && (ResultSlot.class.equals(getClass()) || this instanceof HookPermission.GatedResultSlot)
                && !HookPermission.allows(taker, result);
    }
}

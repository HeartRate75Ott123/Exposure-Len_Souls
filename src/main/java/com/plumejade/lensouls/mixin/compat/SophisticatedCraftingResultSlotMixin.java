package com.plumejade.lensouls.mixin.compat;

import com.plumejade.lensouls.flow.HookPermission;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 精妙核心合成升级结果槽（{@code CraftingUpgradeContainer$2}）二次防护（可选兼容 Mixin）。
 * <p>
 * {@code CraftingUpgradeContainer$2} 重写了 {@code onTake(Player, ItemStack)} 且不调用 {@code super.onTake}，
 * 因此原版 {@code ResultSlotMixin} 无法覆盖此槽位。本 Mixin 在 {@code mayPickup} 与 {@code onTake} 头部
 * 阻断未授权取件，确保不会触发 {@code extractFromStorageOrPlayer} 补料或 {@code removeItem} 扣料。
 * 已登记在 {@code lensouls.compat.mixins.json} 的 {@code "mixins"} 数组，由 {@code CompatMixinPlugin}
 * 按 {@code sophisticatedcore} 是否存在决定是否加载，并实现 {@link HookPermission.GatedResultSlot}
 * 让原版 {@code ResultSlotMixin} 同样覆盖此槽位。
 */
@Mixin(targets = "net.p3pp3rf1y.sophisticatedcore.upgrades.crafting.CraftingUpgradeContainer$2", remap = false)
public abstract class SophisticatedCraftingResultSlotMixin extends ResultSlot
        implements HookPermission.GatedResultSlot {

    protected SophisticatedCraftingResultSlotMixin(
            Player player,
            CraftingContainer craftSlots,
            Container container,
            int slot,
            int xPosition,
            int yPosition) {
        super(player, craftSlots, container, slot, xPosition, yPosition);
    }

    @Override
    public boolean mayPickup(Player player) {
        if (HookPermission.enabled() && player != null && !player.level().isClientSide) {
            ItemStack current = this.getItem();
            if (!current.isEmpty() && !HookPermission.allows(player, current)) {
                this.set(ItemStack.EMPTY);
                return false;
            }
        }
        return super.mayPickup(player);
    }

    @Inject(method = "onTake", at = @At("HEAD"), cancellable = true, require = 0)
    private void lensouls$blockUnauthorizedTake(Player player, ItemStack stack, CallbackInfo ci) {
        if (!HookPermission.enabled() || player == null || player.level().isClientSide) {
            return;
        }
        ItemStack current = this.getItem();
        boolean blockCurrent = !current.isEmpty() && !HookPermission.allows(player, current);
        boolean blockArg = stack != null && !stack.isEmpty() && !HookPermission.allows(player, stack);
        if (blockCurrent || blockArg) {
            this.set(ItemStack.EMPTY);
            if (stack != null && !stack.isEmpty()) {
                stack.setCount(0);
            }
            ci.cancel();
        }
    }
}

package com.plumejade.lensouls.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.plumejade.lensouls.flow.HookPermission;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "com.wintercogs.beyonddimensions.common.menu.DimensionsCraftMenu", remap = false)
public abstract class DimensionsCraftMenuMixin {
    // Both the block and portable terminal assemble and synchronize results here.
    @ModifyExpressionValue(method = "slotChangedCraftingGrid", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/item/crafting/CraftingRecipe;assemble(Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/world/item/ItemStack;"), require = 1)
    private static ItemStack lensouls$checkDimensionsHookRecipe(
            ItemStack result, @Local(argsOnly = true) Player player, @Local(argsOnly = true) ResultContainer results) {
        if (HookPermission.allows(player, result)) {
            return result;
        }
        results.setRecipeUsed(null);
        return ItemStack.EMPTY;
    }

    @Pseudo
    @Mixin(targets = "com.wintercogs.beyonddimensions.common.menu.widget.slot.AutoRefillResultSlot", remap = false)
    public abstract static class AutoRefillResult extends net.minecraft.world.inventory.ResultSlot
            implements HookPermission.GatedResultSlot {
        protected AutoRefillResult(Player player, net.minecraft.world.inventory.CraftingContainer craftSlots,
                                  net.minecraft.world.Container container, int slot, int x, int y) {
            super(player, craftSlots, container, slot, x, y);
        }
    }
}

package com.plumejade.lensouls.mixin.flow;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.plumejade.lensouls.flow.HookPermission;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(CraftingMenu.class)
public abstract class CraftingMenuMixin {
    // The inventory's 2×2 grid and the table's 3×3 grid use this same result update.
    @ModifyExpressionValue(method = "slotChangedCraftingGrid", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/item/crafting/CraftingRecipe;assemble(Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/world/item/ItemStack;"), require = 1)
    private static ItemStack lensouls$checkHookRecipe(
            ItemStack result, @Local(argsOnly = true) Player player, @Local(argsOnly = true) ResultContainer results) {
        if (HookPermission.allows(player, result)) {
            return result;
        }
        results.setRecipeUsed(null);
        return ItemStack.EMPTY;
    }
}

package com.plumejade.lensouls.mixin.flow;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.plumejade.lensouls.flow.HookPermission;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.CrafterBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(CrafterBlock.class)
public abstract class CrafterBlockMixin {
    // The normal empty-output path stops the pulse before output, remainders or ingredient use.
    @ModifyExpressionValue(method = "dispenseFrom", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/item/crafting/CraftingRecipe;assemble(Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/world/item/ItemStack;"), require = 1)
    private ItemStack lensouls$checkAutomaticHookRecipe(ItemStack result) {
        return HookPermission.allows(null, result) ? result : ItemStack.EMPTY;
    }
}

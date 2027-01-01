package com.plumejade.lensouls.mixin.flow;

import com.plumejade.lensouls.flow.HookPermission;
import net.minecraft.world.inventory.CrafterMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(CrafterMenu.class)
public abstract class CrafterMenuMixin {
    @ModifyArg(method = "refreshRecipeResult", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/inventory/ResultContainer;setItem(ILnet/minecraft/world/item/ItemStack;)V"), index = 1, require = 1)
    private ItemStack lensouls$checkAutomaticHookPreview(ItemStack result) {
        return HookPermission.allows(null, result) ? result : ItemStack.EMPTY;
    }
}

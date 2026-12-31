package com.plumejade.lensouls.compat.confluence.mixin;

import net.minecraft.world.entity.player.Inventory;
import org.spongepowered.asm.mixin.Mixin;

/**
 * 触发类：以优先级 1500 在 {@link ConfluenceMixinPlugin#postApply} 中短路
 * 汇流 {@code InventoryMixin#add2Extra}，停止硬币/弹药自动吸取进 {@code ExtraInventory}。
 */
@Mixin(value = Inventory.class, priority = 1500)
public abstract class ConfluenceInventoryCleanupMixin {
}

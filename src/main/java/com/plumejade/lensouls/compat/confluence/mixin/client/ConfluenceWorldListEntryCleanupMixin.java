package com.plumejade.lensouls.compat.confluence.mixin.client;

import org.spongepowered.asm.mixin.Mixin;

/**
 * 触发类：以优先级 1500 在 {@code ConfluenceMixinPlugin#postApply} 中短路
 * 汇流 {@code WorldSelectionList$WorldListEntryMixin#loadSecretFlag} 与 {@code renderSecretFlagIcon}，
 * 消除选档界面逐存档打开 I/O 与 32×32 世界树图标。
 */
@Mixin(targets = "net.minecraft.client.gui.screens.worldselection.WorldSelectionList$WorldListEntry", priority = 1500)
public abstract class ConfluenceWorldListEntryCleanupMixin {
}

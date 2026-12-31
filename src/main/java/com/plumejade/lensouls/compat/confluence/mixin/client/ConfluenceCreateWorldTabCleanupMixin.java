package com.plumejade.lensouls.compat.confluence.mixin.client;

import org.spongepowered.asm.mixin.Mixin;

/**
 * 触发类：以优先级 1500 在 {@code ConfluenceMixinPlugin#postApply} 中短路
 * 汇流 {@code CreateWorldScreenMixin$WorldTabMixin#setSeedEditorWidthAndAddButton}，
 * 恢复种子输入框原宽并移除秘密种子按钮。
 */
@Mixin(targets = "net.minecraft.client.gui.screens.worldselection.CreateWorldScreen$WorldTab", priority = 1500)
public abstract class ConfluenceCreateWorldTabCleanupMixin {
}

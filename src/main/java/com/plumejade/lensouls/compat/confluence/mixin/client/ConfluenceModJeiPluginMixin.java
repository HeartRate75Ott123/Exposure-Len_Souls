package com.plumejade.lensouls.compat.confluence.mixin.client;

import com.plumejade.lensouls.compat.confluence.mixin.ConfluenceMixinPlugin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/**
 * 触发类：实际精简逻辑由 {@link ConfluenceMixinPlugin#postApply} 对 {@code ModJeiPlugin}
 * 的 5 个注册方法做字节码替换，仅保留 {@code AltarCategory} 并避免编译期依赖 JEI/汇流类。
 */
@Pseudo
@Mixin(targets = "org.confluence.mod.integration.jei.ModJeiPlugin", remap = false)
public abstract class ConfluenceModJeiPluginMixin {
}

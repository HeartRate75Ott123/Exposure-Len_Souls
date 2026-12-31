package com.plumejade.lensouls.compat.confluence.mixin.client;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;

/**
 * 触发类：以优先级 1500 在 {@code ConfluenceMixinPlugin#postApply} 中短路
 * 汇流 {@code MinecraftMixin#customTitle}（去除随机窗口标题后缀）和 {@code confluence$useQuickSoulArtifact}。
 */
@Mixin(value = Minecraft.class, priority = 1500)
public abstract class ConfluenceMinecraftCleanupMixin {
}

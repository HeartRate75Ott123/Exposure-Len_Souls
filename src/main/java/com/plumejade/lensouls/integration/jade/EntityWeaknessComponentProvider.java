package com.plumejade.lensouls.integration.jade;

import com.plumejade.lensouls.config.AttackerElementLoader;
import com.plumejade.lensouls.config.DataPackLoader;
import com.plumejade.lensouls.damage.ElementDamage;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import snownee.jade.api.EntityAccessor;
import snownee.jade.api.IEntityComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Jade 实体弱点信息提供器。
 * <p>
 * 格式：弱点：火, 水, 末影, 弹射物
 * 所有弱点显示在同一行，逗号分隔，绿色文字。
 * 仅显示在 {@code entity_weakness} 数据包中显式配置了弱点的实体。
 */
public enum EntityWeaknessComponentProvider implements IEntityComponentProvider {
    INSTANCE;

    private static final ResourceLocation UID =
            ResourceLocation.fromNamespaceAndPath("lensouls", "entity_weakness");

    @Override
    public void appendTooltip(ITooltip tooltip, EntityAccessor accessor, IPluginConfig config) {
        // 弱点 / 活性 / 生物韧性已迁入镜魂特化实体信息 HUD（EntityInfoHudOverlay），
        // 此处不再往 Jade 面板追加重复行（保留插件注册避免旧客户端 jade 配置报未知 UID）。
    }

    @Override
    public ResourceLocation getUid() {
        return UID;
    }
}

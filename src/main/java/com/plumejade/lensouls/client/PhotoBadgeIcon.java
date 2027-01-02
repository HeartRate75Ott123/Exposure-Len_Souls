package com.plumejade.lensouls.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.plumejade.lensouls.LenSouls;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.awt.Color;
import java.util.HashMap;
import java.util.Map;

/**
 * 照片角标图标解析：根据 lensouls:stolen_entity 解析出对应生物的小图标（刷怪蛋/代表物/自制双色兜底蛋）。
 * <p>
 * 额外校验模型是否缺失（{@link #isMissingModel(ItemStack)}），防止其他模组未打包刷怪蛋模型时出现青白/紫黑缺失贴图。
 */
public class PhotoBadgeIcon {

    private static final Map<ResourceLocation, ItemStack> CACHE = new HashMap<>();
    private static final ResourceLocation FALLBACK_EGG_BASE =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "textures/gui/fallback_egg_base.png");
    private static final ResourceLocation FALLBACK_EGG_SPOTS =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "textures/gui/fallback_egg_spots.png");

    /** 需要角标的能力照片：贴图直接用对应能力球物品（{@code textures/item/skill_ball/<id>.png}） */
    private static final java.util.Set<String> ABILITY_BADGES =
            java.util.Set.of("weakness_lens", "spatial_warp", "temporal_recall");

    public static void clearCache() {
        CACHE.clear();
    }

    /**
     * 空间扭曲 / 时空回溯照片的角标：返回对应能力球物品（渲染出来就是那张能力球贴图）。
     * 其它能力、空 id、物品不存在都返回 null（不画角标）。
     */
    @Nullable
    public static ItemStack getAbilityBadge(@Nullable String abilityId) {
        if (abilityId == null || !ABILITY_BADGES.contains(abilityId)) return null;
        com.plumejade.lensouls.ability.AbilityType type =
                com.plumejade.lensouls.ability.AbilityType.byId(abilityId);
        if (type == null) return null;
        Item item = BuiltInRegistries.ITEM.get(type.getIconItemId());
        if (item == Items.AIR) return null;
        return new ItemStack(item);
    }

    @Nullable
    public static ItemStack getEggStack(@Nullable ResourceLocation entityId) {
        if (entityId == null) return null;
        ItemStack cached = CACHE.get(entityId);
        if (cached != null) return cached;
        ItemStack result = compute(entityId);
        CACHE.put(entityId, result);
        return result;
    }

    /** 校验物品在当前资源管理器中是否缺失模型或粒子贴图指向 missingno。 */
    public static boolean isMissingModel(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return true;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return false;
        try {
            BakedModel model = mc.getItemRenderer().getModel(stack, mc.level, null, 0);
            if (model == null || model == mc.getModelManager().getMissingModel()) return true;
            var icon = model.getParticleIcon();
            if (icon == null) return false;
            var name = icon.contents().name();
            return MissingTextureAtlasSprite.getLocation().equals(name);
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * 为缺模型的生物在当前 PoseStack 原点（物品局部坐标 [-0.5, 0.5]）绘制双色兜底蛋图标。
     * 颜色优先取刷怪蛋本身注册色（非纯白），否则按实体 ID 哈希生成稳定双色。
     */
    public static void renderFallbackEgg(PoseStack poseStack, ResourceLocation entityId) {
        int[] colors = fallbackColors(entityId);
        int baseCol = colors[0];
        int spotCol = colors[1];

        Matrix4f mat = poseStack.last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);

        drawTexturedQuad(mat, FALLBACK_EGG_BASE, baseCol);
        drawTexturedQuad(mat, FALLBACK_EGG_SPOTS, spotCol);

        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
    }

    private static void drawTexturedQuad(Matrix4f mat, ResourceLocation tex, int rgb) {
        float r = ((rgb >> 16) & 0xFF) / 255.0f;
        float g = ((rgb >> 8) & 0xFF) / 255.0f;
        float b = (rgb & 0xFF) / 255.0f;
        RenderSystem.setShaderTexture(0, tex);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        buf.addVertex(mat, -0.5f, 0.5f, 0.0f).setUv(0.0f, 0.0f).setColor(r, g, b, 1.0f);
        buf.addVertex(mat, 0.5f, 0.5f, 0.0f).setUv(1.0f, 0.0f).setColor(r, g, b, 1.0f);
        buf.addVertex(mat, 0.5f, -0.5f, 0.0f).setUv(1.0f, 1.0f).setColor(r, g, b, 1.0f);
        buf.addVertex(mat, -0.5f, -0.5f, 0.0f).setUv(0.0f, 1.0f).setColor(r, g, b, 1.0f);
        BufferUploader.drawWithShader(buf.buildOrThrow());
    }

    private static int[] fallbackColors(ResourceLocation entityId) {
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(entityId).orElse(null);
        if (type != null) {
            Item egg = SpawnEggItem.byId(type);
            if (egg instanceof SpawnEggItem se) {
                int c0 = se.getColor(0) & 0xFFFFFF;
                int c1 = se.getColor(1) & 0xFFFFFF;
                if (c0 != 0xFFFFFF || c1 != 0xFFFFFF) {
                    return new int[]{c0, c1};
                }
            }
        }
        int h = entityId.toString().hashCode();
        float hue0 = ((h & 0xFFFF) / 65535.0f);
        float sat0 = 0.42f + (((h >>> 16) & 0xFF) / 255.0f) * 0.25f;
        float val0 = 0.62f + (((h >>> 24) & 0xFF) / 255.0f) * 0.22f;
        int c0 = Color.HSBtoRGB(hue0, sat0, val0) & 0xFFFFFF;
        float hue1 = (hue0 + 0.14f + (((h >>> 8) & 0x1F) / 31.0f) * 0.28f) % 1.0f;
        int c1 = Color.HSBtoRGB(hue1, Math.min(0.85f, sat0 + 0.18f), Math.max(0.35f, val0 - 0.18f)) & 0xFFFFFF;
        return new int[]{c0, c1};
    }

    private static ItemStack compute(ResourceLocation id) {
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
        if (type == null || type == EntityType.PLAYER) {
            return new ItemStack(Items.SPAWNER);
        }
        Item egg = SpawnEggItem.byId(type);
        if (egg != null) {
            ItemStack eggStack = new ItemStack(egg);
            if (!isMissingModel(eggStack)) return eggStack;
        }
        Level level = Minecraft.getInstance().level;
        if (level != null) {
            Entity entity = type.create(level);
            if (entity != null) {
                ItemStack pick = entity.getPickResult();
                if (pick != null && !pick.isEmpty() && !isMissingModel(pick)) return pick;
            }
        }
        return ItemStack.EMPTY;
    }
}

package com.plumejade.lensouls.handler;

import com.plumejade.lensouls.Config;
import com.plumejade.lensouls.damage.ElementDamage;
import com.plumejade.lensouls.entity.BossPhantomType;
import com.plumejade.lensouls.item.ModItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;

import java.util.HashSet;
import java.util.Set;

public class AcquisitionHandler {

    private static final Set<String> BOSS_ENTITY_IDS = new HashSet<>();

    static {
        for (BossPhantomType type : BossPhantomType.values()) {
            BOSS_ENTITY_IDS.add(type.getEntityTypeId().toString());
        }
    }

    @SubscribeEvent
    public static void onLivingDrops(LivingDropsEvent event) {
        if (event.getEntity().level().isClientSide) return;

        // ---- 相纸/胶片掉落 13%（只出这两种；玩家不掉） ----
        if (!(event.getEntity() instanceof net.minecraft.world.entity.player.Player)
                && event.getEntity().getRandom().nextFloat() < 0.13f) {
            String filmId = event.getEntity().getRandom().nextBoolean()
                    ? "exposure_polaroid:instant_color_slide"
                    : "exposure_expanded:hicap_black_and_white_film";
            var filmItem = BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(filmId));
            if (filmItem != null) {
                event.getDrops().add(createItemEntity(event, new ItemStack(filmItem)));
            }
        }

        if (Config.ENABLE_BASIC_SOUL_DROP.get()) {
            handleBasicSoulDrop(event);
        }

        if (Config.ENABLE_BOSS_SOUL_DROP.get() || Config.ENABLE_SKILL_BALL_BOSS_LOOT.get()) {
            handleBossDrop(event);
        }
    }

    // ========== 基础镜魂 ==========

    private static void handleBasicSoulDrop(LivingDropsEvent event) {
        // 只处理怪物（Monster），排除 BOSS
        if (!(event.getEntity() instanceof Monster)) return;
        String entityId = BuiltInRegistries.ENTITY_TYPE.getKey(event.getEntity().getType()).toString();
        if (BOSS_ENTITY_IDS.contains(entityId)) return;

        // 10% 概率
        if (event.getEntity().getRandom().nextFloat() >= 0.1f) return;

        // 随机出四个基础元素镜魂之一
        ElementDamage[] basics = { ElementDamage.FIRE, ElementDamage.WATER, ElementDamage.EARTH, ElementDamage.ENDER };
        ElementDamage randomElement = basics[event.getEntity().getRandom().nextInt(basics.length)];

        ItemStack soulStack = switch (randomElement) {
            case FIRE -> new ItemStack(ModItems.FIRE_SOUL.get());
            case WATER -> new ItemStack(ModItems.WATER_SOUL.get());
            case EARTH -> new ItemStack(ModItems.EARTH_SOUL.get());
            case ENDER -> new ItemStack(ModItems.ENDER_SOUL.get());
            default -> ItemStack.EMPTY;
        };

        if (!soulStack.isEmpty()) {
            event.getDrops().add(createItemEntity(event, soulStack));
        }
    }

    // ========== BOSS 镜魂 + 能力球 ==========

    private static void handleBossDrop(LivingDropsEvent event) {
        var entity = event.getEntity();
        String entityId = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();

        // 查找匹配的 BOSS 类型（O(1) 映射）
        BossPhantomType bossType = BossPhantomType.fromEntityId(entityId);
        if (bossType == null || !bossType.isModLoaded()) return;

        // ---- BOSS 镜魂（必定掉落） ----
        if (Config.ENABLE_BOSS_SOUL_DROP.get()) {
            ItemStack bossSoul = getBossSoulStack(bossType);
            if (!bossSoul.isEmpty()) {
                event.getDrops().add(createItemEntity(event, bossSoul));
            }
        }

        // ---- 能力球（概率由配置控制，默认 50%） ----
        if (Config.ENABLE_SKILL_BALL_BOSS_LOOT.get()
                && entity.getRandom().nextFloat() < (float) (double) Config.SKILL_BALL_DROP_CHANCE.get()) {
            event.getDrops().add(createItemEntity(event, new ItemStack(ModItems.SKILL_BALL.get())));
        }
    }

    /** 在死亡实体位置创建一个物品实体 */
    private static ItemEntity createItemEntity(LivingDropsEvent event, ItemStack stack) {
        var entity = event.getEntity();
        return new ItemEntity(entity.level(), entity.getX(), entity.getY() + 0.5, entity.getZ(), stack);
    }

    /** 根据 BOSS 类型返回对应的镜魂物品 */
    private static ItemStack getBossSoulStack(BossPhantomType type) {
        var itemHolder = ModItems.BOSS_SOULS.get(type);
        return itemHolder != null ? new ItemStack(itemHolder.get()) : ItemStack.EMPTY;
    }
}

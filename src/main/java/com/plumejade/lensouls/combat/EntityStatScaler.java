package com.plumejade.lensouls.combat;

import com.plumejade.lensouls.Config;
import com.plumejade.lensouls.entity.PhantomDamageHandler;
import com.plumejade.lensouls.ncorp.labyrinth.LabyrinthGuideEntity;
import com.plumejade.lensouls.training.TrainingDimension;
import com.plumejade.lensouls.util.AllyFilter;
import com.plumejade.lensouls.wenjing.mirage.MirageGuide;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.Npc;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.core.Holder;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/**
 * 实体阶位数值拉升器：让后期普通怪/精英怪/Boss 与前期怪形成明显梯度，
 * 避免高阶模组小怪保留原模组极低白板数值。
 * <p>
 * 仅在服务端首次加入世界时执行一次（写入 {@code lensouls:tier_scaled = 1}），
 * 且只在当前基础值低于该阶底线时用 {@link AttributeModifier} 向上补齐，不会削弱原生更强的 Boss。
 */
public final class EntityStatScaler {

    private static final String SCALED_TAG = "lensouls:tier_scaled";
    private static final int SCALED_VERSION = 2;

    private static final ResourceLocation MOD_HP = ResourceLocation.parse("lensouls:tier_scale_hp");
    private static final ResourceLocation MOD_ATK = ResourceLocation.parse("lensouls:tier_scale_atk");
    private static final ResourceLocation MOD_ARMOR = ResourceLocation.parse("lensouls:tier_scale_armor");
    private static final ResourceLocation MOD_TOUGH = ResourceLocation.parse("lensouls:tier_scale_tough");

    private EntityStatScaler() {}

    @SubscribeEvent
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (!Config.ENTITY_TIER_SCALING_ENABLED.get()) return;
        if (!(event.getEntity() instanceof LivingEntity living)) return;
        if (living instanceof Player) return;
        if (living instanceof TamableAnimal tamed && tamed.isTame()) return;
        if (PhantomDamageHandler.isPhantomEntity(living)) return;
        if (TrainingDimension.in(living.level())) return;
        if (living.getPersistentData().getBoolean(TrainingDimension.NBT_TRAINING_DUMMY)) return;
        if (AllyFilter.isFriendlyUnit(living)) return;
        if (living instanceof ArmorStand || living instanceof AbstractVillager || living instanceof Npc) return;
        if (living instanceof LabyrinthGuideEntity || living instanceof MirageGuide) return;

        var data = living.getPersistentData();
        if (data.getInt(SCALED_TAG) >= SCALED_VERSION) return;

        CombatTierLoader.ResolvedTier tier = CombatTierLoader.resolve(living);
        data.putInt(SCALED_TAG, SCALED_VERSION);

        // 生态/宠物类小动物保持脆弱可爱
        if ("critter".equals(tier.role())) return;

        float oldMax = living.getMaxHealth();
        float oldHp = living.getHealth();
        boolean wasFull = oldHp >= oldMax - 0.05f;
        float ratio = oldMax > 0f ? net.minecraft.util.Mth.clamp(oldHp / oldMax, 0f, 1f) : 1f;

        // 版本升级重算：先移除旧阶位缩放修饰符，再按最新底线重新补齐，避免重复叠加
        removeModifier(living, Attributes.MAX_HEALTH, MOD_HP);
        removeModifier(living, Attributes.ATTACK_DAMAGE, MOD_ATK);
        removeModifier(living, Attributes.ARMOR, MOD_ARMOR);
        removeModifier(living, Attributes.ARMOR_TOUGHNESS, MOD_TOUGH);

        boolean hpChanged = raiseFloor(living, Attributes.MAX_HEALTH, MOD_HP, tier.minHp());
        raiseFloor(living, Attributes.ATTACK_DAMAGE, MOD_ATK, tier.minAtk());
        raiseFloor(living, Attributes.ARMOR, MOD_ARMOR, tier.minArmor());
        raiseFloor(living, Attributes.ARMOR_TOUGHNESS, MOD_TOUGH, tier.minToughness());

        float newMax = living.getMaxHealth();
        if (hpChanged || Math.abs(newMax - oldMax) > 0.05f) {
            if (wasFull) {
                living.setHealth(newMax);
            } else {
                float targetHp = net.minecraft.util.Mth.clamp(newMax * ratio, 1f, newMax);
                // 保护季沧癸一阶段锁血线不被重算误触发转阶段
                if (living instanceof com.plumejade.lensouls.jicanggui.entity.JicangguiEntity jc
                        && !jc.hasEnteredPhase2()
                        && oldHp > oldMax * com.plumejade.lensouls.jicanggui.entity.JicangguiEntity.PHASE_2_THRESHOLD) {
                    float minSafe = newMax * (com.plumejade.lensouls.jicanggui.entity.JicangguiEntity.PHASE_2_THRESHOLD + 0.01f);
                    targetHp = Math.max(targetHp, minSafe);
                }
                living.setHealth(targetHp);
            }
        }
    }

    private static void removeModifier(LivingEntity entity, Holder<Attribute> attr, ResourceLocation modId) {
        AttributeInstance inst = entity.getAttribute(attr);
        if (inst != null && inst.getModifier(modId) != null) {
            inst.removeModifier(modId);
        }
    }

    private static boolean raiseFloor(LivingEntity entity, Holder<Attribute> attr, ResourceLocation modId, double floor) {
        if (floor <= 0.0) return false;
        AttributeInstance inst = entity.getAttribute(attr);
        if (inst == null) return false;
        if (inst.getModifier(modId) != null) return false;
        double current = inst.getValue();
        double delta = floor - current;
        if (delta <= 0.01) return false;
        inst.addPermanentModifier(new AttributeModifier(modId, delta, AttributeModifier.Operation.ADD_VALUE));
        return true;
    }
}

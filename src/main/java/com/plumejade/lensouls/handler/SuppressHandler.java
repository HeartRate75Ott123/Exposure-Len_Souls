package com.plumejade.lensouls.handler;

import com.plumejade.lensouls.effect.ModEffects;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.core.Holder;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

import java.util.Map;
import com.plumejade.lensouls.network.ElementStatePacket;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 元素抑制效果运行时逻辑。
 * <p>
 * 抑制规则（压制 ≤）：若某生物持有 {@code suppress_<元素>} 效果，等级为 N（amplifier+1），
 * 则：
 * <ol>
 *   <li>施加前拦截（{@link #onEffectApplicable}）：活性效果上身时若已持有同级或更高级抑制，
 *       直接拒绝施加——覆盖照片套装 / 照片饰品 / 羽毛等所有 tick 级活性来源，
 *       避免「事后移除 → 同 tick 重加」导致的活性不断闪烁。</li>
 *   <li>事后兜底（{@link #onLivingTick}）：目标已持有活性、后被打上抑制时移除其等级 ≤ N 的
 *       同元素活性灌注（fire/water/earth/ender_infusion）。</li>
 * </ol>
 */
public class SuppressHandler {

    @SuppressWarnings("unchecked")
    private static final Holder<MobEffect>[] SUPPRESS_EFFECTS = new Holder[]{
            ModEffects.SUPPRESS_WATER,
            ModEffects.SUPPRESS_EARTH,
            ModEffects.SUPPRESS_FIRE,
            ModEffects.SUPPRESS_ENDER
    };
    @SuppressWarnings("unchecked")
    private static final Holder<MobEffect>[] INFUSION_EFFECTS = new Holder[]{
            ModEffects.WATER_INFUSION,
            ModEffects.EARTH_INFUSION,
            ModEffects.FIRE_INFUSION,
            ModEffects.ENDER_INFUSION
    };

    /**
     * 活性施加前拦截：目标已持有同级或更高级的同元素抑制时，拒绝活性上身。
     * <p>
     * 判定方向与事后移除一致（抑制等级 ≥ 活性等级 则压制）。
     */
    @SubscribeEvent
    public static void onEffectApplicable(MobEffectEvent.Applicable event) {
        if (!(event.getEntity() instanceof LivingEntity entity)) return;
        if (entity.getActiveEffectsMap().isEmpty()) return;
        MobEffectInstance inst = event.getEffectInstance();
        if (inst == null) return;

        Holder<MobEffect> target = inst.getEffect();
        for (int i = 0; i < INFUSION_EFFECTS.length; i++) {
            if (INFUSION_EFFECTS[i] != target) continue;

            var supInst = entity.getEffect(SUPPRESS_EFFECTS[i]);
            if (supInst == null) return;
            int suppressLevel = supInst.getAmplifier() + 1;
            int activityLevel = inst.getAmplifier() + 1;
            if (activityLevel <= suppressLevel) {
                event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
            }
            return;
        }
    }

    private static final Map<LivingEntity, Integer> lastMasks = new java.util.WeakHashMap<>();

    @SubscribeEvent
    public static void onTracking(net.neoforged.neoforge.event.entity.player.PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer viewer
                && event.getTarget() instanceof LivingEntity le) {
            int mask = ElementStatePacket.capture(le);
            if (mask != 0) PacketDistributor.sendToPlayer(viewer, new ElementStatePacket(le.getId(), mask));
        }
    }

    private static void syncVisuals(LivingEntity entity) {
        int mask = ElementStatePacket.capture(entity);
        if (lastMasks.getOrDefault(entity, 0) == mask) return;
        if (mask == 0) lastMasks.remove(entity);
        else lastMasks.put(entity, mask);
        PacketDistributor.sendToPlayersTrackingEntity(entity, new ElementStatePacket(entity.getId(), mask));
    }

    @SubscribeEvent
    public static void onLivingTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity entity)) return;
        if (entity.level().isClientSide()) return;
        if (entity.getActiveEffectsMap().isEmpty()) {
            if (lastMasks.containsKey(entity)) syncVisuals(entity);
            return;
        }

        for (int i = 0; i < SUPPRESS_EFFECTS.length; i++) {
            var supInst = entity.getEffect(SUPPRESS_EFFECTS[i]);
            if (supInst == null) continue;

            int suppressLevel = supInst.getAmplifier() + 1;
            Holder<MobEffect> infusion = INFUSION_EFFECTS[i];
            var infInst = entity.getEffect(infusion);
            if (infInst != null && (infInst.getAmplifier() + 1) <= suppressLevel) {
                entity.removeEffect(infusion);
            }
        }
        syncVisuals(entity);
    }
}

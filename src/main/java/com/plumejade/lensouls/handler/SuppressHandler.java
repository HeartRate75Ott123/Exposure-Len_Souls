package com.plumejade.lensouls.handler;

import com.plumejade.lensouls.effect.ModEffects;
import com.plumejade.lensouls.network.ElementStatePacket;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * 元素抑制效果运行时逻辑与元素视觉状态/刷新同步器。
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
 * <p>
 * 视觉刷新通知：通过 {@link #onEffectAdded} 捕获燃魂 / 活性 / 抑制的真实新增、变级或有效续时
 * （剩余时长较自然衰减值净增 ≥15 tick）。客户端按当前活性显示燃魂。
 */
public class SuppressHandler {

    /** 剩余时长净增阈值（tick）：避免每 tick 续命的外部光环让非玩家特效变成永久常驻。 */
    private static final int MIN_DURATION_EXTEND_TICKS = 15;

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

    private static final class TrackedState {
        int mask;
        final int[] lastAmp = new int[8];
        final int[] lastDur = new int[8];
        final long[] lastTick = new long[8];
    }

    private static final Map<LivingEntity, TrackedState> TRACKED = new WeakHashMap<>();

    /** 读取目标当前指定元素的抑制等级（无抑制返回 0，否则返回 amplifier + 1）。 */
    public static int getSuppressLevel(LivingEntity entity, com.plumejade.lensouls.damage.ElementDamage element) {
        if (entity == null || element == null || entity.getActiveEffectsMap().isEmpty()) return 0;
        Holder<MobEffect> sup = switch (element) {
            case WATER -> ModEffects.SUPPRESS_WATER;
            case EARTH -> ModEffects.SUPPRESS_EARTH;
            case FIRE -> ModEffects.SUPPRESS_FIRE;
            case ENDER -> ModEffects.SUPPRESS_ENDER;
            default -> null;
        };
        if (sup == null) return 0;
        MobEffectInstance inst = entity.getEffect(sup);
        return inst == null ? 0 : (inst.getAmplifier() + 1);
    }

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

    /**
     * 捕获元素活性 / 镜魂 / 抑制药水的新增与有效刷新，向追踪客户端同步状态。
     */
    @SubscribeEvent
    public static void onEffectAdded(MobEffectEvent.Added event) {
        if (!(event.getEntity() instanceof LivingEntity entity)) return;
        if (entity.level().isClientSide()) return;
        MobEffectInstance inst = event.getEffectInstance();
        if (inst == null) return;

        int bit = ElementStatePacket.effectBit(inst.getEffect().value());
        if (bit == 0) return;

        int slot = Integer.numberOfTrailingZeros(bit);
        long now = entity.level().getGameTime();
        int newAmp = inst.getAmplifier();
        int newDur = inst.isInfiniteDuration() ? -1 : inst.getDuration();

        TrackedState st = TRACKED.computeIfAbsent(entity, k -> new TrackedState());
        boolean wasActive = (st.mask & bit) != 0;
        boolean refreshed;
        if (!wasActive) {
            refreshed = true;
        } else if (newAmp != st.lastAmp[slot]) {
            refreshed = true;
        } else if (newDur == -1 && st.lastDur[slot] != -1) {
            refreshed = true;
        } else if (newDur != -1 && st.lastDur[slot] != -1) {
            long elapsed = Math.max(0L, now - st.lastTick[slot]);
            int expected = (int) Math.max(0L, st.lastDur[slot] - elapsed);
            refreshed = (newDur - expected) >= MIN_DURATION_EXTEND_TICKS;
        } else {
            refreshed = false;
        }

        int mask = ElementStatePacket.capture(entity) | bit;
        boolean maskChanged = (mask != st.mask);
        if (!refreshed && !maskChanged) return;

        st.mask = mask;
        if (refreshed) {
            st.lastAmp[slot] = newAmp;
            st.lastDur[slot] = newDur;
            st.lastTick[slot] = now;
        }

        int refreshBits = (!(entity instanceof Player) && refreshed) ? bit : 0;
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(
                entity, new ElementStatePacket(entity.getId(), mask, refreshBits));
    }

    /**
     * 进视野或区块重载时同步当前状态，已有活性也会淡入。
     */
    @SubscribeEvent
    public static void onTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer viewer
                && event.getTarget() instanceof LivingEntity le) {
            int mask = ElementStatePacket.capture(le);
            if (mask != 0) {
                PacketDistributor.sendToPlayer(viewer, new ElementStatePacket(le.getId(), mask, 0));
            }
        }
    }

    private static void syncVisuals(LivingEntity entity) {
        int mask = ElementStatePacket.capture(entity);
        TrackedState st = TRACKED.get(entity);
        int prevMask = st != null ? st.mask : 0;
        if (prevMask == mask) return;

        if (mask == 0) {
            TRACKED.remove(entity);
        } else {
            if (st == null) st = TRACKED.computeIfAbsent(entity, k -> new TrackedState());
            // 清理已消失槽位的历史记录，下次重新施加可正常视为首次刷新
            int removed = prevMask & ~mask;
            if (removed != 0) {
                for (int i = 0; i < 8; i++) {
                    if ((removed & (1 << i)) != 0) {
                        st.lastAmp[i] = 0;
                        st.lastDur[i] = 0;
                        st.lastTick[i] = 0L;
                    }
                }
            }
            st.mask = mask;
        }

        // 若存在绕过 MobEffectEvent.Added 直接写入的罕见新增位，补记刷新；消失位则 refreshMask=0 触发立即淡出
        int newlyAdded = (!(entity instanceof Player)) ? (mask & ~prevMask) : 0;
        if (newlyAdded != 0 && st != null) {
            long now = entity.level().getGameTime();
            for (var inst : entity.getActiveEffects()) {
                int b = ElementStatePacket.effectBit(inst.getEffect().value());
                if ((newlyAdded & b) != 0) {
                    int s = Integer.numberOfTrailingZeros(b);
                    st.lastAmp[s] = inst.getAmplifier();
                    st.lastDur[s] = inst.isInfiniteDuration() ? -1 : inst.getDuration();
                    st.lastTick[s] = now;
                }
            }
        }
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(
                entity, new ElementStatePacket(entity.getId(), mask, newlyAdded));
    }

    @SubscribeEvent
    public static void onLivingTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity entity)) return;
        if (entity.level().isClientSide()) return;
        if (entity.getActiveEffectsMap().isEmpty()) {
            if (TRACKED.containsKey(entity)) syncVisuals(entity);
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

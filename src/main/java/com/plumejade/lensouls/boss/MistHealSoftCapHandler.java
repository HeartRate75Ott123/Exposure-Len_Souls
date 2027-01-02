package com.plumejade.lensouls.boss;

import com.plumejade.lensouls.Config;
import com.plumejade.lensouls.combat.CombatTierLoader;
import com.plumejade.lensouls.combat.TierSuppressionHandler;
import com.plumejade.lensouls.config.BossEntityLoader;
import com.plumejade.lensouls.effect.ModEffects;
import com.plumejade.lensouls.util.AllyFilter;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 全 Boss「浓雾的治愈」动态软 DPS 锁：
 * <ul>
 *   <li>允许玩家堆高数值、看到满屏高伤数字，但不允许 1 秒无视转阶段直接蒸发 Boss；</li>
 *   <li>以 3 秒（60 tick）滑动窗统计实际受击 DPS，超过目标基准 DPS 时平滑抬升 {@code boss_heal} 等级；</li>
 *   <li>单次超 18% 最大生命值的爆发（未破刹期间）转入 3 秒衰减的 {@code surgeHeat} 触发浓雾激增回血；</li>
 *   <li><b>破刹定身奖赏窗</b>：{@link StunPauseHelper#isToughnessBroken} 为真时暂停回血并清空激增热量。</li>
 * </ul>
 */
public final class MistHealSoftCapHandler {

    private static final long WINDOW_TICKS = 60L;
    private static final int EFFECT_DURATION_TICKS = 200;
    private static final int BASE_AMP = 1; // 等级 2 = 0.4% MaxHP / s
    private static final int MAX_EXTRA_LEVELS = 10; // 动态浓雾额外上限：+2.0% MaxHP/s，避免吃光破韧爆发收益

    private record DamageSample(long gameTime, float dmg) {}

    private static final class BossTrack {
        final Deque<DamageSample> samples = new ArrayDeque<>();
        float windowSum = 0f;
        float surgeHeat = 0f;
        long lastDecayTick = Long.MIN_VALUE;
        int dynamicAmp = BASE_AMP;
        long expiresAt = Long.MIN_VALUE;
    }

    private static final Map<UUID, BossTrack> TRACKS = new ConcurrentHashMap<>();

    private MistHealSoftCapHandler() {}

    @SubscribeEvent
    public static void onLivingDamagePost(LivingDamageEvent.Post event) {
        if (!Config.MIST_SOFT_DPS_LOCK_ENABLED.get()) return;
        LivingEntity rawTarget = event.getEntity();
        if (rawTarget.level().isClientSide()) return;
        float actualDmg = event.getNewDamage();
        if (actualDmg <= 0f) return;

        LivingEntity target = BossPartGroupResolver.resolveRootLiving(rawTarget);
        if (!isSoftLockBoss(target)) return;

        ServerPlayer attacker = resolvePlayerOwner(event.getSource());
        if (attacker == null) return;

        long now = target.level().getGameTime();
        if (StunPauseHelper.isToughnessBroken(target)) {
            resetOnToughnessBreak(target);
            return;
        }
        BossTrack track = TRACKS.computeIfAbsent(target.getUUID(), k -> new BossTrack());

        long windowTicks = com.plumejade.lensouls.combat.CombatFormulasLoader.mistWindowTicks();
        float windowSec = Math.max(1.0f, windowTicks / 20.0f);
        float surgeFrac = com.plumejade.lensouls.combat.CombatFormulasLoader.mistSurgeHpFraction();
        int baseAmpCfg = com.plumejade.lensouls.combat.CombatFormulasLoader.mistBaseAmp();
        float excessGain = com.plumejade.lensouls.combat.CombatFormulasLoader.mistExcessGain();

        // 衰减旧 surgeHeat
        if (track.lastDecayTick != Long.MIN_VALUE && now > track.lastDecayTick) {
            long dt = Math.min(windowTicks, now - track.lastDecayTick);
            track.surgeHeat *= Math.max(0f, 1f - dt / (float) windowTicks);
        }
        track.lastDecayTick = now;

        // 清理滑动窗口外样本
        while (!track.samples.isEmpty() && now - track.samples.peekFirst().gameTime > windowTicks) {
            track.windowSum -= track.samples.removeFirst().dmg;
        }
        if (track.windowSum < 0f) track.windowSum = 0f;

        track.samples.addLast(new DamageSample(now, actualDmg));
        track.windowSum += actualDmg;

        float maxHp = Math.max(1f, target.getMaxHealth());
        if (actualDmg > surgeFrac * maxHp) {
            track.surgeHeat += (actualDmg - surgeFrac * maxHp);
        }

        // 计算目标基准 DPS 与动态浓雾等级
        int targetTtk = CombatTierLoader.getTargetTtkSeconds(target);
        float targetDps = maxHp / Math.max(10f, (float) targetTtk);
        float windowDps = track.windowSum / windowSec;

        int baseAmp = baseAmpCfg;
        int gap = CombatTierLoader.getStage(target) - TierSuppressionHandler.unlockedStage(attacker);
        if (gap >= 1 && !attacker.isCreative()) {
            baseAmp = baseAmpCfg * 2 + 1; // 越级时基础浓雾回血翻倍以上
        }

        int effectiveAmp = baseAmp;
        if (windowDps > targetDps || track.surgeHeat > 1f) {
            float excessDps = Math.max(0f, windowDps - targetDps);
            float excessRatio = excessDps / Math.max(1f, targetDps);
            float healPerSec = excessDps * (1f - 1f / (1f + excessGain * excessRatio)) + track.surgeHeat / windowSec;
            int extraLevels = Math.min(MAX_EXTRA_LEVELS, (int) Math.ceil(((healPerSec / maxHp) * 100f) / 0.2f));
            effectiveAmp = Mth.clamp(baseAmp + extraLevels, baseAmp, 254);
        }

        track.dynamicAmp = effectiveAmp;
        track.expiresAt = now + Math.max(windowTicks, 40L);

        // 保证目标挂载浓雾治愈（即使被 KJS 刷新较低等级，BossHealEffect 也会读取本类的 dynamicAmp）
        MobEffectInstance cur = target.getEffect(ModEffects.BOSS_HEAL);
        if (cur == null || cur.getDuration() < 100 || cur.getAmplifier() < effectiveAmp) {
            target.addEffect(new MobEffectInstance(ModEffects.BOSS_HEAL, EFFECT_DURATION_TICKS, effectiveAmp, false, false, true));
        }
    }

    /** 供 {@link com.plumejade.lensouls.effect.BossHealEffect} 读取当前最高有效 amplifier（实时清理过期滑窗）。 */
    public static int resolveEffectiveAmplifier(LivingEntity entity, int effectAmp) {
        if (!Config.MIST_SOFT_DPS_LOCK_ENABLED.get()) return effectAmp;
        if (StunPauseHelper.isToughnessBroken(entity)) return 0;
        BossTrack track = TRACKS.get(entity.getUUID());
        if (track == null) return effectAmp;
        long now = entity.level().getGameTime();
        long windowTicks = com.plumejade.lensouls.combat.CombatFormulasLoader.mistWindowTicks();
        while (!track.samples.isEmpty() && now - track.samples.peekFirst().gameTime > windowTicks) {
            track.windowSum -= track.samples.removeFirst().dmg;
        }
        if (track.windowSum < 0f) track.windowSum = 0f;
        if (track.lastDecayTick != Long.MIN_VALUE && now > track.lastDecayTick) {
            long dt = Math.min(windowTicks, now - track.lastDecayTick);
            track.surgeHeat *= Math.max(0f, 1f - dt / (float) windowTicks);
            track.lastDecayTick = now;
        }
        int baseAmpCfg = com.plumejade.lensouls.combat.CombatFormulasLoader.mistBaseAmp();
        if (track.samples.isEmpty() && track.surgeHeat <= 1f) {
            track.dynamicAmp = baseAmpCfg;
            return Math.min(effectAmp, baseAmpCfg);
        }
        if (now > track.expiresAt) return Math.min(effectAmp, baseAmpCfg);
        return Math.min(Math.max(effectAmp, track.dynamicAmp), baseAmpCfg + MAX_EXTRA_LEVELS + 3);
    }

    /** 破刹定身奖赏窗调用：清空滑动窗口、激增热量与动态超额等级，醒后重新统计。 */
    public static void resetOnToughnessBreak(LivingEntity entity) {
        BossTrack track = TRACKS.get(entity.getUUID());
        if (track != null) {
            track.samples.clear();
            track.windowSum = 0f;
            track.surgeHeat = 0f;
            track.dynamicAmp = com.plumejade.lensouls.combat.CombatFormulasLoader.mistBaseAmp();
            track.expiresAt = Long.MIN_VALUE;
            track.lastDecayTick = Long.MIN_VALUE;
        }
    }

    /** 兼容旧调用点 */
    public static void clearSurgeHeat(LivingEntity entity) {
        resetOnToughnessBreak(entity);
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        TRACKS.remove(event.getEntity().getUUID());
    }

    public static void clearAll() {
        TRACKS.clear();
    }

    private static boolean isSoftLockBoss(LivingEntity entity) {
        return BossEntityLoader.isBoss(entity) && CombatTierLoader.hasMistSoftLock(entity);
    }

    private static ServerPlayer resolvePlayerOwner(DamageSource source) {
        if (source.getEntity() instanceof ServerPlayer sp) return sp;
        if (source.getDirectEntity() instanceof ServerPlayer sp) return sp;
        Player owner = AllyFilter.playerOwner(source.getEntity());
        if (owner == null) owner = AllyFilter.playerOwner(source.getDirectEntity());
        return owner instanceof ServerPlayer sp ? sp : null;
    }
}

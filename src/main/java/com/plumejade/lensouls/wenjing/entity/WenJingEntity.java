package com.plumejade.lensouls.wenjing.entity;

import com.plumejade.lensouls.boss.StunPauseHelper;
import com.plumejade.lensouls.wenjing.combat.WenJingActionManager;
import com.plumejade.lensouls.wenjing.network.WenJingVfxKind;
import com.plumejade.lensouls.wenjing.network.WenJingVfxPayload;
import com.plumejade.lensouls.wenjing.registry.WenJingSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 文镜·机誓·秘法·a面的残响 — 三阶段高机动体术/几何弹幕/重装构造体 Boss（含分阶段立体高度真实飞天引擎）。
 */
public class WenJingEntity extends Monster implements GeoEntity {

    public static final int CONSTRUCT_HIDDEN = 0;
    public static final int CONSTRUCT_ASSEMBLING = 1;
    public static final int CONSTRUCT_ACTIVE = 2;

    public static final int CAST_STYLE_DEFAULT = 0;
    public static final int CAST_STYLE_WOLF_PURPLE = 1;
    public static final int CAST_STYLE_WOLF_ENHANCED = 2;
    public static final int CONSTRUCT_WINGS_DEPLOYED = 3;

    public static final int DEATH_CONSTRUCT_DISINTEGRATE_TICKS = 18;
    public static final int DEATH_FADE_START_TICKS = 36;
    public static final int DEATH_TOTAL_TICKS = 56;
    public static final float PHASE_2_THRESHOLD = 0.70F;
    public static final float PHASE_3_THRESHOLD = 0.35F;
    public static final int AERIAL_SLAM_FORCE_TICKS = 400;
    public static final String TAG_GROUNDED_TICKS = "lensouls:wenjing_grounded_ticks";
    public static final String TAG_RESTORE_MAYFLY = "lensouls:wenjing_restore_mayfly";

    private static final EntityDataAccessor<Integer> DATA_PHASE =
            SynchedEntityData.defineId(WenJingEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> DATA_ACTION_ANIM =
            SynchedEntityData.defineId(WenJingEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> DATA_ACTION_NONCE =
            SynchedEntityData.defineId(WenJingEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_CONSTRUCT_STATE =
            SynchedEntityData.defineId(WenJingEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_OVERLOAD_TICKS =
            SynchedEntityData.defineId(WenJingEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_SHIELD_ACTIVE =
            SynchedEntityData.defineId(WenJingEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_SHIELD_TIER =
            SynchedEntityData.defineId(WenJingEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_GRAPPLE_TARGET_ID =
            SynchedEntityData.defineId(WenJingEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_VAULTING =
            SynchedEntityData.defineId(WenJingEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_FLYING_HIGH =
            SynchedEntityData.defineId(WenJingEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_TRANSITIONING =
            SynchedEntityData.defineId(WenJingEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> DATA_SWEEP_PITCH =
            SynchedEntityData.defineId(WenJingEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Optional<UUID>> DATA_BOSS_BAR_ID =
            SynchedEntityData.defineId(WenJingEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Integer> DATA_CAST_STYLE =
            SynchedEntityData.defineId(WenJingEntity.class, EntityDataSerializers.INT);

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private final ServerBossEvent bossEvent;
    private final WenJingActionManager actionManager;

    private int actionNonceCounter = 0;
    private int lastClientAnimNonce = -1;
    private String lastClientAnimName = "";
    private int lastClientConstructNonce = -1;
    private String lastClientConstructAnim = "";

    // 残影延迟模仿补射队列（开火前 5t 先投影激光预瞄丝！）
    private static final class DelayedAfterimageShot {
        final Vec3 origin;
        final Vec3 dir;
        final long fireGameTime;
        final float damage;
        boolean aimLineSent;

        DelayedAfterimageShot(Vec3 origin, Vec3 dir, long fireGameTime, float damage) {
            this.origin = origin;
            this.dir = dir;
            this.fireGameTime = fireGameTime;
            this.damage = damage;
        }
    }
    private final List<DelayedAfterimageShot> pendingAfterimageShots = new ArrayList<>();

    // 长弹幕反制窗口追踪
    @Nullable
    private UUID activeChannelBarrageUuid;
    private int activeChannelRequiredBreaks = 0;
    private int activeChannelBrokenCount = 0;
    private boolean barrageShieldReduction = false;
    private boolean p3OpenerDone = false;
    private boolean meteorUnlockedUsed = false;

    // 分阶段立体高度真实飞天控制器（双模式基准：地面高地态 / 无速度依赖空战追击态）
    private float targetHoverHeight = 0.0F;
    private boolean fallingFromOverload = false;
    private int targetAirborneTicks = 0;
    private boolean aerialChaseMode = false;
    private double lastTargetAirGap = 0.0D;
    private int aerialBlinkCooldownTicks = 0;
    private int aerialCombatTicks = 0;

    // 空闲期战术走位节拍控制（彻底消除每 tick moveTo 抽搐）
    private int strafeDir = 1;
    private int nextMovePlanTick = 0;
    private int nextAerialStrafeFlipTick = 0;

    // 战局态势统计 & 服务端真实目标速度追踪（彻底解决 ServerPlayer.getDeltaMovement() 恒为 0 导致的马枪！）
    private int targetKitingTicks = 0;
    private int targetCloseTicks = 0;
    private int phaseTransitionLockTicks = 0;
    // 三阶段终结技【坠星】动态压力追踪（连续挨打反制 / 连续空招与久未命中破局）
    private int p3ConsecutiveHitsTaken = 0;
    private float p3RecentDamageTaken = 0.0F;
    private long p3LastHurtGameTime = -200L;
    private int p3ConsecutiveWhiffActions = 0;
    private long lastHitTargetGameTime = -200L;
    @Nullable
    private UUID trackedTargetUuid;
    private Vec3 lastTrackedTargetPos = Vec3.ZERO;
    private Vec3 trackedTargetVel = Vec3.ZERO;
    private long lastLifestealTick = -40L;
    private long lastInvulnBlockTick = -10L;

    // 严格单调转阶段防护
    private boolean enteredPhase2 = false;
    private boolean enteredPhase3 = false;
    private boolean allowInternalSetHealth = false;

    public WenJingEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 180;
        this.bossEvent = new ServerBossEvent(
                Component.translatable("entity.lensouls.wen_jing"),
                BossEvent.BossBarColor.BLUE,
                BossEvent.BossBarOverlay.NOTCHED_10);
        this.entityData.set(DATA_BOSS_BAR_ID, Optional.of(this.bossEvent.getId()));
        this.actionManager = new WenJingActionManager(this);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 650.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.37D)
                .add(Attributes.ATTACK_DAMAGE, 10.0D)
                .add(Attributes.ARMOR, 12.0D)
                .add(Attributes.ARMOR_TOUGHNESS, 6.0D)
                .add(Attributes.FOLLOW_RANGE, 80.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.72D);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 24.0F));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, false));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_PHASE, 1);
        builder.define(DATA_ACTION_ANIM, "");
        builder.define(DATA_ACTION_NONCE, 0);
        builder.define(DATA_CONSTRUCT_STATE, CONSTRUCT_HIDDEN);
        builder.define(DATA_OVERLOAD_TICKS, 0);
        builder.define(DATA_SHIELD_ACTIVE, false);
        builder.define(DATA_SHIELD_TIER, 0);
        builder.define(DATA_GRAPPLE_TARGET_ID, -1);
        builder.define(DATA_VAULTING, false);
        builder.define(DATA_FLYING_HIGH, false);
        builder.define(DATA_TRANSITIONING, false);
        builder.define(DATA_SWEEP_PITCH, 0.0F);
        builder.define(DATA_BOSS_BAR_ID, Optional.empty());
        builder.define(DATA_CAST_STYLE, CAST_STYLE_DEFAULT);
    }

    // ------------------------------------------------------------------
    //  状态存取
    // ------------------------------------------------------------------

    public int getPhase() { return entityData.get(DATA_PHASE); }

    public void setPhase(int phase) {
        int target = Mth.clamp(phase, 1, 3);
        if (target <= getPhase()) return;
        entityData.set(DATA_PHASE, target);
        if (target >= 2) enteredPhase2 = true;
        if (target >= 3) enteredPhase3 = true;
    }

    public boolean isTransitioning() { return entityData.get(DATA_TRANSITIONING); }
    public void setTransitioning(boolean transitioning) { entityData.set(DATA_TRANSITIONING, transitioning); }

    public float getSweepCannonPitch() { return entityData.get(DATA_SWEEP_PITCH); }
    public void setSweepCannonPitch(float pitchY) { entityData.set(DATA_SWEEP_PITCH, Mth.clamp(pitchY, -0.68F, 0.68F)); }

    public void setTargetHoverHeight(float blocksAboveBase) {
        this.targetHoverHeight = Mth.clamp(blocksAboveBase, 0.0F, 8.0F);
    }
    public float getTargetHoverHeight() { return targetHoverHeight; }
    public boolean isFlyingHigh() { return entityData.get(DATA_FLYING_HIGH); }
    public void setFlyingHigh(boolean flyingHigh) { entityData.set(DATA_FLYING_HIGH, flyingHigh); }
    public boolean isAerialChaseMode() { return aerialChaseMode; }
    public double getLastTargetAirGap() { return lastTargetAirGap; }
    public int getTargetAirborneTicks() { return targetAirborneTicks; }
    public int getAerialCombatTicks() { return aerialCombatTicks; }
    public boolean isAerialSlamForced() { return aerialCombatTicks >= AERIAL_SLAM_FORCE_TICKS && lastTargetAirGap > 4.0D; }
    public void resetAerialCombatTicks(int value) { this.aerialCombatTicks = Math.max(0, value); }

    private void setHealthInternal(float hp) {
        this.allowInternalSetHealth = true;
        try {
            super.setHealth(hp);
        } finally {
            this.allowInternalSetHealth = false;
        }
    }

    private float getPhase2FloorHp() { return Math.max(1.0F, getMaxHealth() * PHASE_2_THRESHOLD); }
    private float getPhase3FloorHp() { return Math.max(1.0F, getMaxHealth() * PHASE_3_THRESHOLD); }

    private void beginPhase2Transition() {
        if (enteredPhase2) return;
        enteredPhase2 = true;
        setPhase(2);
        setTransitioning(true);
        StunPauseHelper.clearStunOnPhaseTransition(this);
        phaseTransitionLockTicks = 34;
        entityData.set(DATA_OVERLOAD_TICKS, 0);
        clearChannelBarrage();
        setHealthInternal(Math.max(getHealth(), getPhase2FloorHp()));
        actionManager.forceStartAction("phase_2_transition", getTarget());
    }

    private void beginPhase3Transition() {
        if (enteredPhase3) return;
        enteredPhase2 = true;
        enteredPhase3 = true;
        setPhase(3);
        setTransitioning(true);
        StunPauseHelper.clearStunOnPhaseTransition(this);
        phaseTransitionLockTicks = 44;
        entityData.set(DATA_OVERLOAD_TICKS, 0);
        clearChannelBarrage();
        setHealthInternal(Math.max(getHealth(), getPhase3FloorHp()));
        resetP3MeteorPressure();
        actionManager.forceStartAction("phase_3_transition", getTarget());
    }

    public boolean hasEnteredPhase2() { return enteredPhase2; }
    public boolean hasEnteredPhase3() { return enteredPhase3; }

    public int getConstructState() { return entityData.get(DATA_CONSTRUCT_STATE); }
    public void setConstructState(int state) { entityData.set(DATA_CONSTRUCT_STATE, state); }

    public int getOverloadTicks() { return entityData.get(DATA_OVERLOAD_TICKS); }
    public boolean isOverloaded() { return getOverloadTicks() > 0; }

    public boolean isShieldActive() { return entityData.get(DATA_SHIELD_ACTIVE); }
    public int getShieldTier() { return entityData.get(DATA_SHIELD_TIER); }
    public int getGrappleTargetId() { return entityData.get(DATA_GRAPPLE_TARGET_ID); }
    public void setGrappleTargetId(int id) { entityData.set(DATA_GRAPPLE_TARGET_ID, id); }
    public boolean isVaulting() { return entityData.get(DATA_VAULTING); }
    public void setVaulting(boolean v) { entityData.set(DATA_VAULTING, v); }
    @Nullable
    public UUID getBossBarId() { return entityData.get(DATA_BOSS_BAR_ID).orElse(null); }

    public String getActiveActionAnim() { return entityData.get(DATA_ACTION_ANIM); }
    public int getActiveActionNonce() { return entityData.get(DATA_ACTION_NONCE); }
    public int getCastStyle() { return entityData.get(DATA_CAST_STYLE); }
    public void setCastStyle(int style) { entityData.set(DATA_CAST_STYLE, style); }

    public void setActiveAction(String animName) {
        actionNonceCounter++;
        entityData.set(DATA_ACTION_ANIM, animName);
        entityData.set(DATA_ACTION_NONCE, actionNonceCounter);
        entityData.set(DATA_CAST_STYLE, CAST_STYLE_DEFAULT);
    }

    public void clearActiveAction() {
        entityData.set(DATA_ACTION_ANIM, "");
        entityData.set(DATA_CAST_STYLE, CAST_STYLE_DEFAULT);
    }

    public int getTargetKitingTicks() { return targetKitingTicks; }
    public int getTargetCloseTicks() { return targetCloseTicks; }
    public Vec3 getTrackedTargetVel() { return trackedTargetVel; }
    public boolean isP3OpenerDone() { return p3OpenerDone; }

    /** 百分比能源虹吸吸血（严格遵守阶段单调锁：回血绝不倒退已进入的阶段！）。 */
    public void onLifestealHit(float maxHpPercent, Vec3 victimPos) {
        if (!(level() instanceof ServerLevel sl) || !isAlive() || isTransitioning()) return;
        long gt = sl.getGameTime();
        if (gt - lastLifestealTick < 6L) return;
        lastLifestealTick = gt;
        float clampedPct = Mth.clamp(maxHpPercent, 0.01F, 0.15F);
        float healAmt = getMaxHealth() * clampedPct;
        float nextHp = Math.min(getMaxHealth(), getHealth() + healAmt);
        setHealthInternal(nextHp);
        float vfxScale = Mth.clamp(0.92F + clampedPct * 4.5F, 0.95F, 1.45F);
        broadcastVfx(sl, WenJingVfxKind.LIFESTEAL_SIPHON, victimPos, position().add(0, 1.35, 0), vfxScale, 0xFF2848, 24, getId());
        broadcastSound(sl, position(), WenJingSounds.LIFESTEAL_SIPHON.getId().getPath(), 1.04F, 1.35F);
    }
    public void markP3OpenerDone() { this.p3OpenerDone = true; }
    public boolean isMeteorUnlockedUsed() { return meteorUnlockedUsed; }
    public void markMeteorUsed() { this.meteorUnlockedUsed = true; }

    /** 文镜（或其弹幕/激光/流光狼/炮台）命中目标时回调：清零三阶段连续空招计数并刷新最近命中时间。 */
    public void onAttackHitTarget() {
        if (level().isClientSide) return;
        this.lastHitTargetGameTime = level().getGameTime();
        this.p3ConsecutiveWhiffActions = 0;
    }

    /** 三阶段进攻招式自然结束时回调：若整招期间未命中过任何伤害则累加连续空招计数。 */
    public void onP3OffensiveActionFinished(long actionStartGameTime) {
        if (level().isClientSide || getPhase() < 3) return;
        if (this.lastHitTargetGameTime < actionStartGameTime) {
            this.p3ConsecutiveWhiffActions++;
        }
    }

    /** 释放三阶段终结技【坠星】或刚入三阶段时重置压力计数。 */
    public void resetP3MeteorPressure() {
        this.p3ConsecutiveHitsTaken = 0;
        this.p3RecentDamageTaken = 0.0F;
        this.p3ConsecutiveWhiffActions = 0;
        if (level() != null && !level().isClientSide) {
            this.lastHitTargetGameTime = level().getGameTime();
        }
    }

    /** 三阶段连续受击反制条件：连续挨打 >= 5 次，或 3.5 秒窗口内累计承伤 >= 10% 最大生命值。 */
    public boolean isP3HeavyPressureTriggered() {
        return getPhase() >= 3 && (p3ConsecutiveHitsTaken >= 5 || p3RecentDamageTaken >= getMaxHealth() * 0.10F);
    }

    /** 三阶段空招/久未命中破局条件：连续 3 招进攻落空，或 >= 9 秒（180t）未命中目标。 */
    public boolean isP3WhiffBreakoutTriggered() {
        if (getPhase() < 3 || level() == null || level().isClientSide) return false;
        if (p3ConsecutiveWhiffActions >= 3) return true;
        return lastHitTargetGameTime > 0L && (level().getGameTime() - lastHitTargetGameTime) >= 180L;
    }

    /** 三阶段终结技【坠星】可解锁总判据：低血 (<22%) / 连续挨打反制 / 连续空招久未命中破局。 */
    public boolean canUnlockMeteor() {
        if (getPhase() < 3) return false;
        float ratio = getHealth() / Math.max(1.0F, getMaxHealth());
        return ratio < 0.22F || isP3HeavyPressureTriggered() || isP3WhiffBreakoutTriggered();
    }

    public void scheduleAfterimageShot(Vec3 origin, Vec3 dir, int delayTicks, float dmg) {
        pendingAfterimageShots.add(new DelayedAfterimageShot(origin, dir.normalize(), level().getGameTime() + delayTicks, dmg));
    }

    public void registerChannelBarrage(WenJingBarrageEntity barrage, int requiredBreaks, boolean grantShieldDR) {
        this.activeChannelBarrageUuid = barrage.getUUID();
        this.activeChannelRequiredBreaks = requiredBreaks;
        this.activeChannelBrokenCount = 0;
        this.barrageShieldReduction = grantShieldDR;
    }

    public void clearChannelBarrage() {
        this.activeChannelBarrageUuid = null;
        this.activeChannelRequiredBreaks = 0;
        this.activeChannelBrokenCount = 0;
        this.barrageShieldReduction = false;
    }

    private boolean hasShieldDrone(ServerLevel level, double range, Vec3 excluded) {
        var matches = new java.util.ArrayList<WenJingDroneEntity>(1);
        level.getEntities(net.minecraft.world.level.entity.EntityTypeTest.forClass(WenJingDroneEntity.class),
                getBoundingBox().inflate(range),
                d -> d.isAlive() && !d.isDeconstructing() && d.getVariant() == WenJingDroneEntity.VARIANT_SHIELD
                        && (excluded == null || d.distanceToSqr(excluded) > 0.25D), matches, 1);
        return !matches.isEmpty();
    }

    /** 护盾发生器被玩家击毁：护盾 0.45s 蜂巢崩解演出 + 对文镜 15 点反噬真伤！ */
    public void onShieldDroneDestroyed(Vec3 dronePos) {
        if (!(level() instanceof ServerLevel sl) || !isAlive()) return;
        boolean anotherShield = hasShieldDrone(sl, 32.0D, dronePos);
        if (!anotherShield && !barrageShieldReduction) {
            broadcastVfx(sl, WenJingVfxKind.SHIELD_SHATTER, position(), Vec3.ZERO, getPhase() >= 3 ? 2.15F : 1.40F, 0x00DCFF, 9, 0);
            broadcastVfx(sl, WenJingVfxKind.CAMERA_SHAKE, position(), Vec3.ZERO, 0.85F, 0, 8, 0);
            if (!isTransitioning()) {
                // 反噬真实伤害（受阶段锁血保护）
                float nextHp = Math.max(1.0F, getHealth() - 15.0F);
                setHealth(nextHp);
            }
        }
    }

    /** 供能无人机或三阶段六翼被玩家击毁时的回调：达到门槛立即打断长弹幕并进入 4 秒过载硬直！ */
    public void onSupportUnitDestroyed(int variant, Vec3 dronePos) {
        if (level().isClientSide || !isAlive()) return;
        if (activeChannelRequiredBreaks <= 0) return;
        if (variant != WenJingDroneEntity.VARIANT_ENERGY_NODE && variant != WenJingDroneEntity.VARIANT_SIX_WING) return;

        activeChannelBrokenCount++;
        if (activeChannelBrokenCount >= activeChannelRequiredBreaks) {
            triggerOverloadStun(80);
        }
    }

    public void triggerOverloadStun(int ticks) {
        if (!(level() instanceof ServerLevel sl) || isTransitioning()) return;
        if (activeChannelBarrageUuid != null) {
            Entity e = sl.getEntity(activeChannelBarrageUuid);
            if (e instanceof WenJingBarrageEntity barrage) {
                barrage.interruptAndClear();
            }
        }
        for (WenJingDroneEntity d : sl.getEntitiesOfClass(WenJingDroneEntity.class, getBoundingBox().inflate(48.0D))) {
            if (d.getVariant() == WenJingDroneEntity.VARIANT_ENERGY_NODE || d.getVariant() == WenJingDroneEntity.VARIANT_SIX_WING) {
                d.beginDeconstruct();
            }
        }
        boolean wasShielded = isShieldActive();
        clearChannelBarrage();
        actionManager.interruptCurrent();
        entityData.set(DATA_OVERLOAD_TICKS, ticks);
        setActiveAction("overload_stun");
        if (getPhase() >= 3) {
            setConstructState(CONSTRUCT_ACTIVE);
        }
        // 推进器熄火失升力，若正在空中则重重坠落地面！
        targetHoverHeight = 0.0F;
        setNoGravity(false);
        entityData.set(DATA_FLYING_HIGH, false);
        if (!onGround()) {
            fallingFromOverload = true;
            setDeltaMovement(0, -0.45D, 0);
            hurtMarked = true;
        }
        if (wasShielded) {
            broadcastVfx(sl, WenJingVfxKind.SHIELD_SHATTER, position(), Vec3.ZERO, getPhase() >= 3 ? 2.15F : 1.40F, 0xFFD426, 9, 0);
        }
        // 破防全屏先坍缩后爆开震荡波（extraInt = 1）
        broadcastVfx(sl, WenJingVfxKind.OVERLOAD_SPARKS, position().add(0, 1.4, 0), Vec3.ZERO, 2.2F, 0xFFD426, 18, 1);
        broadcastVfx(sl, WenJingVfxKind.CAMERA_SHAKE, position(), Vec3.ZERO, 1.25F, 0, 12, 0);
        broadcastSound(sl, position(), WenJingSounds.OVERLOAD_BREAK.getId().getPath());
    }

    public void syncBlinkPhantomWolves(LivingEntity target) {
        if (!(level() instanceof ServerLevel sl)) return;
        for (PhantomWolfEntity wolf : sl.getEntitiesOfClass(PhantomWolfEntity.class, getBoundingBox().inflate(42.0D))) {
            if (wolf.isAlive()) {
                wolf.syncBlinkAround(target);
            }
        }
    }

    // ------------------------------------------------------------------
    //  每 Tick 战斗循环 + 分阶段立体高度真实飞天引擎
    // ------------------------------------------------------------------

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;
        ServerLevel sl = (ServerLevel) level();

        updateBossBar();
        if (!isAlive()) return;

        // 1. 处理残影 0.8s 延迟补射队列（开火前 0.25s 先投射激光预瞄丝！）
        long gt = sl.getGameTime();
        if (com.plumejade.lensouls.wenjing.mirage.MirageServer.waiting(this)) return;
        Iterator<DelayedAfterimageShot> shotIt = pendingAfterimageShots.iterator();
        while (shotIt.hasNext()) {
            DelayedAfterimageShot shot = shotIt.next();
            if (!shot.aimLineSent && gt >= shot.fireGameTime - 5) {
                shot.aimLineSent = true;
                broadcastVfx(sl, WenJingVfxKind.AFTERIMAGE_AIM_LINE, shot.origin, shot.origin.add(shot.dir.scale(13.0)),
                        0.5F, 0x00E4FF, 5, 0);
            }
            if (gt >= shot.fireGameTime) {
                shotIt.remove();
                WenJingBoltEntity.spawn(sl, this, shot.origin, shot.dir.scale(1.72D),
                        WenJingBoltEntity.KIND_AFTERIMAGE, shot.damage, 0x00DCFF, false, 0.12F)
                        .setHoming(getTarget(), 4.5F, 12);
                broadcastVfx(sl, WenJingVfxKind.GUN_MUZZLE_TRACER, shot.origin, shot.origin.add(shot.dir.scale(11.0)),
                        0.72F, 0x00DCFF, 5, 0);
                broadcastSound(sl, shot.origin, WenJingSounds.PISTOL_SHOT.getId().getPath(), 1.15F, 0.80F);
            }
        }

        // 2. 更新护盾发生器 / 弹幕减伤状态与双等级同步
        boolean hasShieldDrone = hasShieldDrone(sl, 30.0D, null);
        boolean shieldOn = hasShieldDrone || barrageShieldReduction;
        entityData.set(DATA_SHIELD_ACTIVE, shieldOn);
        entityData.set(DATA_SHIELD_TIER, barrageShieldReduction ? 2 : (hasShieldDrone ? 1 : 0));

        // 3. 过载瘫痪倒计时 & 空中失升力砸地气浪 & 三阶段受击窗口衰减
        if (getPhase() >= 3 && p3ConsecutiveHitsTaken > 0 && gt - p3LastHurtGameTime > 80L) {
            p3ConsecutiveHitsTaken = 0;
            p3RecentDamageTaken = 0.0F;
        }
        if (isTransitioning() || getOverloadTicks() > 0) {
            if (lastHitTargetGameTime < gt - 40L) {
                lastHitTargetGameTime = gt - 40L;
            }
        }
        if (phaseTransitionLockTicks > 0) phaseTransitionLockTicks--;
        if (isTransitioning() && !actionManager.isBusy() && phaseTransitionLockTicks <= 0) {
            setTransitioning(false);
        }
        int ov = getOverloadTicks();
        if (ov > 0 && !isTransitioning()) {
            updateAerialChaseState(sl, getTarget());
            entityData.set(DATA_OVERLOAD_TICKS, ov - 1);
            if (isNoGravity()) {
                setNoGravity(false);
            }
            entityData.set(DATA_FLYING_HIGH, false);
            if (fallingFromOverload && onGround()) {
                fallingFromOverload = false;
                // extraInt = 2：过载失升力坠地附带小圈无损碎石反馈
                broadcastVfx(sl, WenJingVfxKind.METEOR_SHOCKWAVE, position().add(0, 0.15, 0), Vec3.ZERO, 4.2F, 0xFFD426, 12, 2);
                broadcastVfx(sl, WenJingVfxKind.CAMERA_SHAKE, position(), Vec3.ZERO, 0.9F, 0, 8, 0);
                broadcastSound(sl, position(), WenJingSounds.METEOR_IMPACT.getId().getPath(), 1.15F, 0.78F);
            }
            setDeltaMovement(0, onGround() ? 0 : Math.max(-0.65D, getDeltaMovement().y - 0.08D), 0);
            hurtMarked = true;
            if (ov % 9 == 0) {
                broadcastVfx(sl, WenJingVfxKind.OVERLOAD_SPARKS, position().add(0, 1.4, 0), Vec3.ZERO, 0.85F, 0x00DCFF, 8, 0);
            }
            if (ov == 1) {
                clearActiveAction();
            }
            return;
        }
        // 4. 阶段自动检查（70% 入二阶段，35% 入三阶段）
        float hpRatio = getHealth() / Math.max(1.0F, getMaxHealth());
        if (!enteredPhase2 && hpRatio <= PHASE_2_THRESHOLD + 0.001F) {
            beginPhase2Transition();
            return;
        }
        if (enteredPhase2 && !enteredPhase3 && !isTransitioning() && hpRatio <= PHASE_3_THRESHOLD + 0.001F) {
            beginPhase3Transition();
            return;
        }

        if (!isTransitioning() && StunPauseHelper.isStunPaused(this)) {
            if (lastHitTargetGameTime < gt - 40L) {
                lastHitTargetGameTime = gt - 40L;
            }
            updateAerialChaseState(sl, getTarget());
            actionManager.interruptCurrent();
            targetHoverHeight = 0.0F;
            if (isNoGravity()) {
                setNoGravity(false);
            }
            entityData.set(DATA_FLYING_HIGH, false);
            setDeltaMovement(0.0D, onGround() ? 0.0D : Math.max(-0.65D, getDeltaMovement().y - 0.08D), 0.0D);
            hurtMarked = true;
            return;
        }

        // 5. 索敌、态势统计与无速度依赖空战判定（优先识别服务端飞行标志 + fallDistance 过滤跳崖自由落体）
        if (aerialBlinkCooldownTicks > 0) aerialBlinkCooldownTicks--;
        LivingEntity target = getTarget();
        if (target == null || !target.isAlive() || distanceToSqr(target) > 76.0D * 76.0D) {
            Player nearest = sl.getNearestPlayer(this, 64.0D);
            if (nearest != null && !nearest.isCreative() && !nearest.isSpectator()) {
                setTarget(nearest);
                target = nearest;
            }
        }
        if (target != null && target.isAlive()) {
            // 服务端真实目标速度平滑差分（EMA 0.55，精准捕捉玩家奔跑/横移/起跳）
            if (!target.getUUID().equals(trackedTargetUuid)) {
                trackedTargetUuid = target.getUUID();
                lastTrackedTargetPos = target.position();
                trackedTargetVel = Vec3.ZERO;
            } else {
                Vec3 instant = target.position().subtract(lastTrackedTargetPos);
                lastTrackedTargetPos = target.position();
                if (instant.lengthSqr() < 9.0D) {
                    trackedTargetVel = trackedTargetVel.scale(0.45D).add(instant.scale(0.55D));
                } else {
                    trackedTargetVel = Vec3.ZERO;
                }
            }
            updateAerialChaseState(sl, target);

            double dist = distanceTo(target);
            if (dist > 11.0D) {
                targetKitingTicks++;
                targetCloseTicks = Math.max(0, targetCloseTicks - 2);
            } else if (dist <= 5.5D) {
                targetCloseTicks++;
                targetKitingTicks = Math.max(0, targetKitingTicks - 2);
            } else {
                targetKitingTicks = Math.max(0, targetKitingTicks - 1);
                targetCloseTicks = Math.max(0, targetCloseTicks - 1);
            }
        } else {
            updateAerialChaseState(sl, null);
            if (getPhase() >= 3) {
                // 脱战期间暂停三阶段未命中计时与受压计数，避免玩家离开后再回来瞬间白送触发坠星
                lastHitTargetGameTime = gt;
                p3ConsecutiveWhiffActions = 0;
                p3ConsecutiveHitsTaken = 0;
                p3RecentDamageTaken = 0.0F;
            }
        }

        // 6. 招式调度引擎步进
        actionManager.tick(target);

        // 7. 分阶段立体高度真实飞天 / 悬停物理控制（地面高地态 & 空战追击双基准面；架炮/转场稳住自身高度防猛抬/下坠；坠星及砸地硬直期禁止拉升）
        boolean firingCannon = "p3_sweeping_cannon".equals(getActiveActionAnim());
        boolean holdAltitude = firingCannon || isTransitioning();
        boolean inMeteorOrStunAnim = actionManager.isRunningAction("p3_overclock_meteor")
                || "p3_meteor_slam".equals(getActiveActionAnim())
                || "overload_stun".equals(getActiveActionAnim());
        if (!isVaulting() && !inMeteorOrStunAnim) {
            boolean hasTarget = target != null && target.isAlive();
            boolean needClimb = !holdAltitude && hasTarget && (aerialChaseMode || (target.getY() - getY() > 1.6D));
            float desiredHover;
            if (actionManager.isBusy()) {
                desiredHover = targetHoverHeight;
                if (aerialChaseMode && !holdAltitude && desiredHover < 0.85F) {
                    desiredHover = getPhase() >= 3 ? 1.35F : 0.95F;
                }
            } else if (aerialChaseMode) {
                desiredHover = getPhase() >= 3 ? 1.60F : 1.10F;
            } else {
                desiredHover = getPhase() >= 3 ? 1.35F : (needClimb ? 1.50F : 0.0F);
            }
            if (needClimb && !aerialChaseMode && desiredHover < 1.25F) {
                desiredHover = 1.45F;
            }
            stepFlightAltitude(sl, desiredHover, holdAltitude);
        }

        // 8. 空闲期战术走位（空战态每 tick 连续 3D 推进追击 + 空域折跃；地面态高地飞越/绕墙防抽搐）
        if (!actionManager.isBusy() && !isTransitioning() && target != null && target.isAlive()) {
            faceEntity(target, 22.0F);
            double dist = distanceTo(target);
            double dyToTarget = target.getY() - getY();
            Vec3 toT = target.position().subtract(position());
            Vec3 fwd = toT.horizontalDistanceSqr() > 1e-4 ? new Vec3(toT.x, 0, toT.z).normalize() : new Vec3(0, 0, 1);
            Vec3 side = new Vec3(-fwd.z * strafeDir, 0, fwd.x * strafeDir);

            if (aerialChaseMode) {
                getNavigation().stop();
                if (tickCount >= nextAerialStrafeFlipTick) {
                    nextAerialStrafeFlipTick = tickCount + 18 + random.nextInt(14);
                    if (random.nextFloat() < 0.45F) strafeDir = -strafeDir;
                }
                if ((Math.abs(dyToTarget) > 5.0D || dist > 15.0D) && dist <= 76.0D && aerialBlinkCooldownTicks <= 0) {
                    // 目标高空悬停拉扯：以目标位置为基准三维空域折跃至斜上方侧翼，避免隔树/隔屋檐原地空闪
                    aerialBlinkCooldownTicks = getPhase() >= 3 ? 38 : 52;
                    double aimH = Math.min(6.5D, Math.max(5.0D, dist * 0.45D));
                    double airYOff = lastTargetAirGap > 6.0D ? -1.4D : (getPhase() >= 3 ? 1.4D : 1.0D);
                    Vec3 rawAir = target.position()
                            .subtract(fwd.scale(aimH))
                            .add(side.scale(2.6D))
                            .add(0.0D, airYOff, 0.0D);
                    Vec3 airDest = findSafeAirPos(sl, target.position(), rawAir, 1.5D);
                    broadcastVfx(sl, WenJingVfxKind.BONE_AFTERIMAGE, position(), Vec3.ZERO, 1.0F, 0, 10, getId());
                    broadcastVfx(sl, WenJingVfxKind.WARP_RIFT, position().add(0, 1.15, 0), Vec3.ZERO, 1.1F, 0x00DCFF, 8, 0);
                    broadcastVfx(sl, WenJingVfxKind.WARP_RIFT, airDest.add(0, 1.15, 0), Vec3.ZERO, 1.1F, 0x00DCFF, 8, 0);
                    broadcastSound(sl, position(), WenJingSounds.BLINK_STEP.getId().getPath(), 1.08F, 0.95F);
                    teleportTo(airDest.x, airDest.y, airDest.z);
                    setDeltaMovement(Vec3.ZERO);
                    hurtMarked = true;
                    faceEntity(target, 180.0F);
                } else {
                    // 连续 3D 推进追击：每 tick 平滑混合推力，遇前上方障碍自动叠加爬升绕障
                    double horizDist = Math.hypot(toT.x, toT.z);
                    double chaseSpd = getPhase() >= 3 ? 0.48D : 0.40D;
                    Vec3 desiredH;
                    if (horizDist > 11.5D) {
                        desiredH = fwd.scale(chaseSpd).add(side.scale(0.12D));
                    } else if (horizDist < 5.0D) {
                        desiredH = fwd.scale(-0.16D).add(side.scale(0.22D));
                    } else {
                        double closeBias = horizDist > 8.5D ? 0.16D : 0.04D;
                        desiredH = fwd.scale(closeBias).add(side.scale(0.24D));
                    }
                    Vec3 curV = getDeltaMovement();
                    double nextVx = curV.x * 0.62D + desiredH.x * 0.38D;
                    double nextVz = curV.z * 0.62D + desiredH.z * 0.38D;
                    double nextVy = curV.y;
                    if (!sl.noCollision(this, getBoundingBox().move(fwd.x * 0.9D, 0.2D, fwd.z * 0.9D))) {
                        nextVy = Math.max(nextVy, 0.34D);
                    }
                    setDeltaMovement(nextVx, nextVy, nextVz);
                    hurtMarked = true;
                }
            } else if (tickCount >= nextMovePlanTick) {
                nextMovePlanTick = tickCount + 10;
                if (random.nextFloat() < 0.28F) strafeDir = -strafeDir;

                if (dyToTarget > 4.2D && dist > 5.0D && dist < 34.0D && random.nextFloat() < 0.55F) {
                    // 玩家站在明显高处地形：直接触发空间折跃瞬步登高贴脸压制！
                    Vec3 land = findSafeGroundPos(sl, target.position(), target.position().subtract(fwd.scale(5.5D)).add(side.scale(2.0D)));
                    broadcastVfx(sl, WenJingVfxKind.BONE_AFTERIMAGE, position(), Vec3.ZERO, 1.0F, 0, 10, getId());
                    broadcastVfx(sl, WenJingVfxKind.WARP_RIFT, position().add(0, 1.15, 0), Vec3.ZERO, 1.1F, 0x00DCFF, 8, 0);
                    broadcastVfx(sl, WenJingVfxKind.WARP_RIFT, land.add(0, 1.15, 0), Vec3.ZERO, 1.1F, 0x00DCFF, 8, 0);
                    broadcastSound(sl, position(), WenJingSounds.BLINK_STEP.getId().getPath(), 1.08F, 0.95F);
                    teleportTo(land.x, land.y + (getPhase() >= 3 ? 1.2D : 0.25D), land.z);
                    setDeltaMovement(Vec3.ZERO);
                    hurtMarked = true;
                    getNavigation().stop();
                } else if (getPhase() >= 3 || dyToTarget > 1.6D) {
                    // 空中推进器 3D 追击：主动朝高处玩家飞越地形，绝不在高地边缘傻站或主动掉崖！
                    getNavigation().stop();
                    Vec3 moveVec;
                    if (dist > 12.5D || dyToTarget > 1.6D) {
                        moveVec = fwd.scale(0.24D).add(side.scale(0.08D));
                    } else if (dist < 5.2D) {
                        moveVec = fwd.scale(-0.14D).add(side.scale(0.12D));
                    } else {
                        moveVec = side.scale(0.14D);
                    }
                    setDeltaMovement(moveVec.x, getDeltaMovement().y, moveVec.z);
                    hurtMarked = true;
                } else {
                    Vec3 desired;
                    if (dist > 13.0D) {
                        desired = position().add(fwd.scale(4.5D)).add(side.scale(2.0D));
                    } else if (dist < 4.8D) {
                        desired = position().subtract(fwd.scale(4.5D)).add(side.scale(2.5D));
                    } else {
                        desired = position().add(side.scale(4.8D));
                    }
                    Vec3 safe = findSafeGroundPos(sl, position(), desired);
                    if (safe.distanceToSqr(position()) < 2.5D) {
                        strafeDir = -strafeDir; // 撞墙自动反向绕行
                    } else {
                        getNavigation().moveTo(safe.x, safe.y, safe.z, 1.18D);
                    }
                }
            }
        }
    }

    /** 无速度依赖空战态势更新（过载/破防硬直期间亦保持刷新，退出衰减严格单调且切入瞬间补满 30t 滞回）。 */
    private void updateAerialChaseState(ServerLevel sl, @Nullable LivingEntity target) {
        if (target == null || !target.isAlive()) {
            targetAirborneTicks = Math.max(0, targetAirborneTicks - 2);
            aerialCombatTicks = Math.max(0, aerialCombatTicks - 4);
            if (targetAirborneTicks == 0) {
                aerialChaseMode = false;
            }
            lastTargetAirGap = 0.0D;
            return;
        }
        double airGap = probeAirGap(sl, target.getX(), target.getY(), target.getZ());
        lastTargetAirGap = airGap;
        boolean explicitFlight = (target instanceof Player pl && pl.getAbilities().flying)
                || target.isFallFlying()
                || target.hasEffect(MobEffects.LEVITATION);

        if (target.onGround() || airGap <= 1.5D) {
            targetAirborneTicks = Math.max(0, targetAirborneTicks - (aerialChaseMode ? 1 : 2));
        } else if (explicitFlight && airGap > 2.2D) {
            targetAirborneTicks = Math.min(30, targetAirborneTicks + 2);
        } else if (airGap > 3.0D && target.fallDistance < 3.0F) {
            targetAirborneTicks = Math.min(30, targetAirborneTicks + (airGap > 6.5D ? 2 : 1));
        } else if (aerialChaseMode) {
            if (airGap > 1.8D) {
                targetAirborneTicks = Math.max(15, targetAirborneTicks);
            } else {
                // 1.5~1.8 格与贴地同速平滑衰减，消除衰减倒挂
                targetAirborneTicks = Math.max(0, targetAirborneTicks - 1);
            }
        } else {
            targetAirborneTicks = Math.max(0, targetAirborneTicks - 2);
        }

        int enterThreshold = getPhase() >= 3 ? 18 : 30;
        if (!aerialChaseMode && targetAirborneTicks >= enterThreshold) {
            aerialChaseMode = true;
            targetAirborneTicks = 30;
        } else if (aerialChaseMode && targetAirborneTicks == 0) {
            aerialChaseMode = false;
        }

        boolean runningMeteor = actionManager.isRunningAction("p3_overclock_meteor");
        if (aerialChaseMode && airGap > 4.5D && !isTransitioning() && !isOverloaded() && !runningMeteor) {
            aerialCombatTicks = Math.min(AERIAL_SLAM_FORCE_TICKS + 40, aerialCombatTicks + 1);
        } else if (target.onGround() || airGap <= 3.5D) {
            aerialCombatTicks = Math.max(0, aerialCombatTicks - 4);
        }
    }

    /** 分阶段立体高度平滑垂直推力控制器（地面高地态 + 空战追击态双基准面；架炮/转场锁高防漂移；单次净空扫描复用）。 */
    private void stepFlightAltitude(ServerLevel sl, float desiredAboveBase, boolean stabilizeHold) {
        if (!stabilizeHold && desiredAboveBase <= 0.08F && !aerialChaseMode) {
            entityData.set(DATA_FLYING_HIGH, false);
            if (isNoGravity()) {
                setNoGravity(false);
            }
            // 若仍在半空则施加平滑受控下降推力直至稳稳落地，绝不滞空不下！
            if (!onGround()) {
                Vec3 curV = getDeltaMovement();
                setDeltaMovement(curV.x, Math.min(curV.y - 0.08D, -0.32D), curV.z);
                hurtMarked = true;
            }
            return;
        }
        double selfGap = probeAirGap(sl, getX(), getY(), getZ());
        boolean hasGround = selfGap < 48.0D;
        double groundY = hasGround ? (getY() - selfGap) : (getY() - 2.0D);

        if (stabilizeHold) {
            double targetY;
            if (isTransitioning()) {
                // 转场演出锁定当前高度（贴地转三阶段时温和抬升至 desiredAboveBase，高空转场原地悬停不上下拉扯）
                targetY = (!hasGround || selfGap > 2.5D || desiredAboveBase <= 0.08F)
                        ? getY()
                        : Math.max(getY(), groundY + desiredAboveBase);
            } else {
                targetY = (aerialChaseMode || selfGap > 4.0D)
                        ? getY()
                        : (groundY + desiredAboveBase);
            }
            double dy = targetY - getY();
            setNoGravity(true);
            Vec3 curV = getDeltaMovement();
            double vy = Mth.clamp(dy * 0.16D, -0.18D, 0.18D);
            setDeltaMovement(curV.x * 0.72D, vy, curV.z * 0.72D);
            hurtMarked = true;
            entityData.set(DATA_FLYING_HIGH, aerialChaseMode || selfGap > 3.5D);
            return;
        }

        LivingEntity tgt = getTarget();
        boolean hasTarget = tgt != null && tgt.isAlive();
        if (!hasTarget && !hasGround) {
            // 脱战且处于 48 格以上极高空（如 P3 脱战）：稳定可控缓降直至探测到地面，绝不永远滞空
            setNoGravity(true);
            Vec3 curV = getDeltaMovement();
            setDeltaMovement(curV.x * 0.85D, -0.38D, curV.z * 0.85D);
            hurtMarked = true;
            entityData.set(DATA_FLYING_HIGH, true);
            return;
        }

        boolean chasingAir = aerialChaseMode && hasTarget;
        double baseY = groundY;
        if (chasingAir) {
            // 空战追击态：解除离地 6.5 格天花板；高空缠斗时渐进下压站位，主动把玩家带向低空
            double safeFloor = hasGround ? groundY + 1.5D : (sl.getMinBuildHeight() + 8.0D);
            double descentBias = 0.0D;
            if (lastTargetAirGap > 4.5D) {
                double gapFactor = Mth.clamp((lastTargetAirGap - 4.5D) / 14.0D, 0.0D, 1.0D);
                double timeFactor = Mth.clamp(aerialCombatTicks / (double) AERIAL_SLAM_FORCE_TICKS, 0.0D, 1.0D);
                descentBias = 0.75D + gapFactor * 1.45D + timeFactor * 1.15D;
            }
            baseY = Math.max(safeFloor, tgt.getY() - 0.35D - descentBias);
        } else if (hasTarget) {
            double tgtGround = probeGroundY(sl, tgt.getX(), tgt.getY(), tgt.getZ());
            if (tgtGround > groundY + 0.5D) {
                // 玩家站在高处或 Boss 位于悬崖边缘：基准面锁定玩家高地，绝不主动往下掉！
                baseY = tgtGround;
            } else {
                // 防止飞过树顶/墙壁时无限越爬越高
                baseY = Math.min(groundY, tgtGround + 2.0D);
            }
        }
        double bob = Math.sin(tickCount * 0.14D) * 0.12D;
        double tacticalOffset = chasingAir
                ? (lastTargetAirGap > 4.5D
                    ? Mth.clamp(desiredAboveBase * 0.45F, 0.25F, actionManager.isBusy() ? 1.85F : 0.65F)
                    : Mth.clamp(desiredAboveBase, 0.25F, 5.0F))
                : desiredAboveBase;
        double maxAllowedY = sl.getMaxBuildHeight() - 4.0D;
        double targetY = Math.min(maxAllowedY, baseY + tacticalOffset + bob);
        double dy = targetY - getY();
        setNoGravity(true);
        Vec3 curV = getDeltaMovement();
        double maxUp = chasingAir ? (getPhase() >= 3 ? 0.72D : 0.62D) : 0.44D;
        double maxDown = chasingAir ? -0.58D : -0.44D;
        double gainUp = chasingAir ? 0.34D : 0.28D;
        double gainDown = chasingAir ? 0.32D : 0.30D;
        double vy = dy < 0.0D
                ? Mth.clamp(dy * gainDown, maxDown, 0.0D)
                : Mth.clamp(dy * gainUp, 0.0D, maxUp);
        // 空战施法期施加水平平滑制动，消除高速追击切入技能时的溜冰漂移
        double nextVx = curV.x;
        double nextVz = curV.z;
        if (chasingAir && actionManager.isBusy()) {
            nextVx *= 0.76D;
            nextVz *= 0.76D;
        }
        setDeltaMovement(nextVx, vy, nextVz);
        hurtMarked = true;
        entityData.set(DATA_FLYING_HIGH, chasingAir || desiredAboveBase >= 2.0F || dy > 0.65D);
    }

    /** 向下探测实体脚下至实心方块的净空高度（超过 48 格未触地则返回 48.0，避免高空误判为离地 2 格）。 */
    public static double probeAirGap(ServerLevel sl, double x, double curY, double z) {
        BlockPos.MutableBlockPos mp = BlockPos.containing(x, curY - 0.1D, z).mutable();
        for (int i = 0; i < 48; i++) {
            if (!sl.getBlockState(mp).isAir() && sl.getBlockState(mp).blocksMotion()) {
                return Math.max(0.0D, curY - (mp.getY() + 1.0D));
            }
            mp.move(0, -1, 0);
        }
        return 48.0D;
    }

    public static double probeGroundY(ServerLevel sl, double x, double curY, double z) {
        BlockPos.MutableBlockPos mp = BlockPos.containing(x, curY - 0.1D, z).mutable();
        for (int i = 0; i < 48; i++) {
            if (!sl.getBlockState(mp).isAir() && sl.getBlockState(mp).blocksMotion()) {
                return mp.getY() + 1.0D;
            }
            mp.move(0, -1, 0);
        }
        return curY - 2.0D;
    }

    /** 全深度砸地探测：从当前高度直扫至世界底界，找不到实心方块（无底虚空）返回 Double.NaN 以触发安全空爆降级。 */
    public static double probeSlamGroundY(ServerLevel sl, double x, double startY, double z) {
        int topY = Mth.clamp(Mth.floor(startY), sl.getMinBuildHeight() + 1, sl.getMaxBuildHeight() - 1);
        int minY = sl.getMinBuildHeight() + 1;
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos(Mth.floor(x), topY, Mth.floor(z));
        for (int y = topY; y >= minY; y--) {
            mp.setY(y);
            var st = sl.getBlockState(mp);
            if (!st.isAir() && st.blocksMotion()) {
                return y + 1.0D;
            }
        }
        return Double.NaN;
    }

    public static boolean isFlightSuppressed(Player player) {
        return player.getPersistentData().getInt(TAG_GROUNDED_TICKS) > 0;
    }

    /** 在无底虚空降级松手时缩短禁飞残留，避免玩家在无地面虚空上方被锁飞 5 秒必死。 */
    public static void capFlightSuppression(@Nullable LivingEntity victim, int maxRemainingTicks) {
        if (!(victim instanceof ServerPlayer sp)) return;
        CompoundTag pd = sp.getPersistentData();
        int cur = pd.getInt(TAG_GROUNDED_TICKS);
        if (cur > maxRemainingTicks) {
            pd.putInt(TAG_GROUNDED_TICKS, Math.max(1, maxRemainingTicks));
        }
    }

    /** 权威禁飞压制：立刻打断创造/照片/套装/鞘翅/漂浮飞行，生存模式锁定禁飞倒计时并在期满后无损恢复权限。 */
    public static void applyFlightSuppression(@Nullable LivingEntity victim, int durationTicks, boolean forceGroundCreative) {
        if (victim == null || !victim.isAlive()) return;
        victim.removeEffect(MobEffects.LEVITATION);
        victim.fallDistance = 0.0F;
        if (victim instanceof ServerPlayer sp) {
            if (sp.isSpectator()) return;
            if (sp.isFallFlying()) {
                sp.stopFallFlying();
            }
            if (sp.isCreative()) {
                if (forceGroundCreative && sp.getAbilities().flying) {
                    sp.getAbilities().flying = false;
                    sp.onUpdateAbilities();
                }
                return;
            }
            CompoundTag pd = sp.getPersistentData();
            int cur = pd.getInt(TAG_GROUNDED_TICKS);
            if (cur <= 0) {
                pd.putBoolean(TAG_RESTORE_MAYFLY, sp.getAbilities().mayfly);
            }
            pd.putInt(TAG_GROUNDED_TICKS, Math.max(cur, durationTicks));
            boolean changed = false;
            if (sp.getAbilities().flying) {
                sp.getAbilities().flying = false;
                changed = true;
            }
            if (sp.getAbilities().mayfly) {
                sp.getAbilities().mayfly = false;
                changed = true;
            }
            if (changed) {
                sp.onUpdateAbilities();
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPlayerTickPost(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) return;
        CompoundTag pd = sp.getPersistentData();
        int left = pd.getInt(TAG_GROUNDED_TICKS);
        if (left <= 0) return;
        if (sp.isCreative() || sp.isSpectator() || !sp.isAlive()) {
            pd.remove(TAG_GROUNDED_TICKS);
            pd.remove(TAG_RESTORE_MAYFLY);
            return;
        }
        if (sp.isFallFlying()) {
            sp.stopFallFlying();
        }
        sp.removeEffect(MobEffects.LEVITATION);
        int next = left - 1;
        if (next <= 0) {
            pd.remove(TAG_GROUNDED_TICKS);
            boolean restoreMayfly = pd.getBoolean(TAG_RESTORE_MAYFLY);
            pd.remove(TAG_RESTORE_MAYFLY);
            if (restoreMayfly && !sp.getAbilities().mayfly) {
                sp.getAbilities().mayfly = true;
                sp.onUpdateAbilities();
            }
        } else {
            pd.putInt(TAG_GROUNDED_TICKS, next);
            boolean changed = false;
            if (sp.getAbilities().flying) {
                sp.getAbilities().flying = false;
                changed = true;
            }
            if (sp.getAbilities().mayfly) {
                sp.getAbilities().mayfly = false;
                changed = true;
            }
            if (changed) {
                sp.onUpdateAbilities();
            }
        }
    }

    public void faceEntity(Entity target, float maxTurnDeg) {
        double dx = target.getX() - getX();
        double dz = target.getZ() - getZ();
        float desired = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
        faceYaw(desired, maxTurnDeg);
    }

    public void faceYaw(float desiredYawDeg, float maxTurnDeg) {
        float next = Mth.approachDegrees(getYRot(), desiredYawDeg, maxTurnDeg);
        setYRot(next);
        yBodyRot = next;
        yHeadRot = next;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        if (isTransitioning()) return true;
        return super.isInvulnerableTo(source);
    }

    @Override
    public void setHealth(float health) {
        if (level() != null && !level().isClientSide && !allowInternalSetHealth) {
            if (isTransitioning() && health < getHealth()) return;
            float maxHp = getMaxHealth();
            if (maxHp > 0.0F) {
                if (!enteredPhase2) {
                    float floor2 = getPhase2FloorHp();
                    if (health <= floor2 + 0.01F) {
                        setHealthInternal(floor2);
                        beginPhase2Transition();
                        return;
                    }
                } else if (!enteredPhase3) {
                    float floor3 = getPhase3FloorHp();
                    if (health <= floor3 + 0.01F) {
                        setHealthInternal(floor3);
                        beginPhase3Transition();
                        return;
                    }
                }
            }
        }
        super.setHealth(health);
    }

    /**
     * 伤害最终结算前截断跨阶段溢出伤害（EventPriority.LOWEST：在护甲、元素、韧性减伤全算完后执行），
     * 避免溢伤污染伤害数字与定身累计，同时绝不会因韧性减伤误判提前转阶段。
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDamagePre(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof WenJingEntity boss)) return;
        if (boss.level().isClientSide) return;
        if (boss.isTransitioning()) {
            event.setNewDamage(0.0F);
            return;
        }
        float dmg = event.getNewDamage();
        if (dmg <= 0.0F) return;
        float curHp = boss.getHealth();
        if (!boss.enteredPhase2) {
            float floor2 = boss.getPhase2FloorHp();
            float maxAllowed = Math.max(0.0F, curHp - floor2);
            if (dmg >= maxAllowed) {
                event.setNewDamage(maxAllowed);
                if (maxAllowed <= 0.001F) {
                    boss.setHealthInternal(floor2);
                    boss.beginPhase2Transition();
                }
            }
        } else if (!boss.enteredPhase3) {
            float floor3 = boss.getPhase3FloorHp();
            float maxAllowed = Math.max(0.0F, curHp - floor3);
            if (dmg >= maxAllowed) {
                event.setNewDamage(maxAllowed);
                if (maxAllowed <= 0.001F) {
                    boss.setHealthInternal(floor3);
                    boss.beginPhase3Transition();
                }
            }
        }
    }

    private void onTransitionInvulnBlocked(ServerLevel sl, DamageSource source) {
        long gt = sl.getGameTime();
        if (gt - lastInvulnBlockTick < 5L) return;
        lastInvulnBlockTick = gt;
        Vec3 chest = position().add(0.0D, getBbHeight() * 0.58D, 0.0D);
        Vec3 sparkPos = chest;
        Entity hitter = source.getDirectEntity() != null ? source.getDirectEntity() : source.getEntity();
        if (hitter != null) {
            Vec3 toHitter = hitter.position().add(0.0D, hitter.getBbHeight() * 0.5D, 0.0D).subtract(chest);
            if (toHitter.lengthSqr() > 1e-4) {
                sparkPos = chest.add(toHitter.normalize().scale(getPhase() >= 3 ? 1.35D : 0.90D));
            }
        }
        broadcastVfx(sl, WenJingVfxKind.BOLT_HIT_SPARK, sparkPos, Vec3.ZERO, 1.05F, 0xFFD426, 7, 2);
        broadcastSound(sl, sparkPos, WenJingSounds.GRAZE_SPARK.getId().getPath(), 1.22F, 1.12F);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.getEntity() instanceof PhantomWolfEntity || source.getEntity() instanceof WenJingDroneEntity) {
            return false;
        }
        if (isTransitioning()) {
            if (level() instanceof ServerLevel sl && amount > 0.0F) {
                onTransitionInvulnBlocked(sl, source);
            }
            return false;
        }
        if (!level().isClientSide && source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            if (!enteredPhase2) {
                setHealthInternal(getPhase2FloorHp());
                beginPhase2Transition();
                return true;
            }
            if (!enteredPhase3) {
                setHealthInternal(getPhase3FloorHp());
                beginPhase3Transition();
                return true;
            }
        }
        if (isOverloaded()) {
            amount *= 1.35F;
        } else if (barrageShieldReduction) {
            amount *= 0.50F;
        } else if (isShieldActive()) {
            amount *= 0.70F;
        }
        float hpBefore = getHealth();
        boolean hurtOk = super.hurt(source, amount);
        if (hurtOk && !level().isClientSide && level() instanceof ServerLevel sl
                && getPhase() >= 3 && !isTransitioning() && !isOverloaded() && source.getEntity() != null) {
            float dealt = Math.max(0.0F, hpBefore - getHealth());
            if (dealt > 0.01F) {
                long gt = sl.getGameTime();
                if (gt - p3LastHurtGameTime <= 70L) {
                    p3ConsecutiveHitsTaken++;
                    p3RecentDamageTaken += dealt;
                } else {
                    p3ConsecutiveHitsTaken = 1;
                    p3RecentDamageTaken = dealt;
                }
                p3LastHurtGameTime = gt;
            }
        }
        return hurtOk;
    }

    public void mirageOpeningVolley(LivingEntity target) {
        if (isAlive() && getPhase() == 1 && !isTransitioning() && !isOverloaded())
            actionManager.forceStartAction("gun_burst", target);
    }

    @Override
    public void die(DamageSource cause) {
        setTransitioning(false);
        setNoGravity(false);
        setGrappleTargetId(-1);
        targetHoverHeight = 0.0F;
        super.die(cause);
        if (dead && !level().isClientSide) com.plumejade.lensouls.wenjing.mirage.MirageServer.defeated(this);
        if (!level().isClientSide) {
            bossEvent.setProgress(0.0F);
            bossEvent.removeAllPlayers();
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("WenJingPhase", getPhase());
        tag.putBoolean("WenJingEnteredP2", enteredPhase2);
        tag.putBoolean("WenJingEnteredP3", enteredPhase3);
        tag.putBoolean("WenJingP3OpenerDone", p3OpenerDone);
        tag.putBoolean("WenJingMeteorUsed", meteorUnlockedUsed);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        int savedPhase = Mth.clamp(tag.getInt("WenJingPhase"), 1, 3);
        this.enteredPhase2 = tag.getBoolean("WenJingEnteredP2") || savedPhase >= 2;
        this.enteredPhase3 = tag.getBoolean("WenJingEnteredP3") || savedPhase >= 3;
        this.p3OpenerDone = tag.getBoolean("WenJingP3OpenerDone");
        this.meteorUnlockedUsed = tag.getBoolean("WenJingMeteorUsed");
        int effectivePhase = enteredPhase3 ? 3 : (enteredPhase2 ? 2 : savedPhase);
        entityData.set(DATA_PHASE, effectivePhase);
        setTransitioning(false);
        if (effectivePhase >= 3) {
            setConstructState(CONSTRUCT_ACTIVE);
            resetP3MeteorPressure();
        }
        bossEvent.setProgress(getHealth() / Math.max(1.0F, getMaxHealth()));
    }

    @Override
    public boolean isPushable() { return !isVaulting() && super.isPushable(); }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) { return false; }

    @Override
    protected void tickDeath() {
        this.deathTime++;
        if (!level().isClientSide && level() instanceof ServerLevel sl) {
            if (this.deathTime == 1) {
                actionManager.interruptCurrent();
                setActiveAction("death");
                setNoGravity(false);
                setGrappleTargetId(-1);
                boolean hasConstruct = getConstructState() != CONSTRUCT_HIDDEN;
                // 有构造体时先经历 18t 短路失能下坠与断续拉弧，再于本体倒地瞬间爆散瓦解
                broadcastVfx(sl, WenJingVfxKind.OVERLOAD_SPARKS, position().add(0, hasConstruct ? 1.55 : 1.05, 0),
                        Vec3.ZERO, hasConstruct ? 1.8F : 1.25F, 0xFFD426, 16, 1);
                broadcastSound(sl, position(), WenJingSounds.OVERLOAD_BREAK.getId().getPath());
                for (WenJingBarrageEntity b : sl.getEntitiesOfClass(WenJingBarrageEntity.class, getBoundingBox().inflate(64.0D))) {
                    if (!com.plumejade.lensouls.wenjing.mirage.MirageServer.sameBattle(this, b)) continue;
                    b.interruptAndClear();
                }
                for (WenJingDroneEntity d : sl.getEntitiesOfClass(WenJingDroneEntity.class, getBoundingBox().inflate(64.0D))) {
                    if (!com.plumejade.lensouls.wenjing.mirage.MirageServer.sameBattle(this, d)) continue;
                    d.beginDeconstruct();
                }
                for (PhantomWolfEntity w : sl.getEntitiesOfClass(PhantomWolfEntity.class, getBoundingBox().inflate(64.0D))) {
                    if (!com.plumejade.lensouls.wenjing.mirage.MirageServer.sameBattle(this, w)) continue;
                    w.discard();
                }
            } else if (this.deathTime == DEATH_CONSTRUCT_DISINTEGRATE_TICKS && getConstructState() != CONSTRUCT_HIDDEN) {
                setConstructState(CONSTRUCT_HIDDEN);
                broadcastVfx(sl, WenJingVfxKind.SHIELD_SHATTER, position(), Vec3.ZERO, 2.0F, 0x00DCFF, 10, 0);
                broadcastVfx(sl, WenJingVfxKind.PHASE_BURST, position().add(0, 0.90, 0), Vec3.ZERO, 2.0F, 0xFFD426, 16, 0);
                broadcastSound(sl, position(), WenJingSounds.SHIELD_BREAK.getId().getPath(), 0.92F, 1.15F);
            } else if (this.deathTime > DEATH_CONSTRUCT_DISINTEGRATE_TICKS
                    && this.deathTime < DEATH_FADE_START_TICKS
                    && this.deathTime % 6 == 0) {
                // 沿面朝下倒伏躯干轴线在肩背/背包体表上方（Y ≈ 0.68..0.80）偶发残电火花，避免发射器埋入体内被深度裁切，尸体淡出后立即停发
                float yawRad = this.yBodyRot * Mth.DEG_TO_RAD;
                double fwdX = -Mth.sin(yawRad);
                double fwdZ = Mth.cos(yawRad);
                double sideX = Mth.cos(yawRad);
                double sideZ = Mth.sin(yawRad);
                double along = 0.08D + random.nextDouble() * 0.58D;
                double across = (random.nextDouble() - 0.5D) * 0.56D;
                broadcastVfx(sl, WenJingVfxKind.GRAZE_SPARK, position().add(
                        fwdX * along + sideX * across,
                        0.68D + random.nextDouble() * 0.12D,
                        fwdZ * along + sideZ * across),
                        Vec3.ZERO, 0.55F, 0x00DCFF, 7, 0);
            }
            if (this.deathTime >= DEATH_TOTAL_TICKS) {
                this.remove(RemovalReason.KILLED);
            }
        }
    }

    /** 是否处于死亡初期的构造体短路瓦解演出窗口（1..18t 且构造体尚未隐藏）。 */
    public boolean isDyingConstructActive() {
        return (!isAlive() || deathTime > 0)
                && deathTime <= DEATH_CONSTRUCT_DISINTEGRATE_TICKS
                && getConstructState() != CONSTRUCT_HIDDEN;
    }

    public float getDeathCorpseAlpha(float partialTick) {
        if (deathTime < DEATH_FADE_START_TICKS) return 1.0F;
        float t = (deathTime + partialTick - DEATH_FADE_START_TICKS) / (float) (DEATH_TOTAL_TICKS - DEATH_FADE_START_TICKS);
        return Mth.clamp(1.0F - t, 0.0F, 1.0F);
    }

    private void updateBossBar() {
        bossEvent.setProgress(getHealth() / Math.max(1.0F, getMaxHealth()));
        int p = getPhase();
        if (isOverloaded()) {
            bossEvent.setColor(BossEvent.BossBarColor.RED);
        } else {
            bossEvent.setColor(p == 3 ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.BLUE);
        }
        bossEvent.setName(Component.translatable("entity.lensouls.wen_jing"));
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        bossEvent.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bossEvent.removePlayer(player);
    }

    // ------------------------------------------------------------------
    //  GeckoLib 4 双隔离轨道控制器（完整补齐构造体联动）
    // ------------------------------------------------------------------

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main_controller", 2, state -> {
            // 出生首帧 0t 瞬切入 idle_p1，消除从 bind pose（直立立正）过渡到待机姿态的 0.1~0.2s 僵直！
            state.getController().transitionLength(state.getController().getCurrentAnimation() == null ? 0 : 2);
            if (!isAlive() || deathTime > 0) {
                return state.setAndContinue(RawAnimation.begin().thenPlayAndHold("death"));
            }
            String act = getActiveActionAnim();
            int nonce = getActiveActionNonce();
            boolean inConstruct = getPhase() >= 3 && getConstructState() != CONSTRUCT_HIDDEN;
            if (!act.isEmpty()) {
                String resolved = act;
                if (inConstruct) {
                    resolved = switch (act) {
                        case "summon_cast" -> "p3_summon_cast";
                        case "cast_barrage" -> "p3_cast_barrage";
                        case "blink_z" -> "p3_blink_z";
                        case "overload_stun" -> "p3_overload_stun";
                        default -> act;
                    };
                }
                boolean looping = "overload_stun".equals(resolved) || "p3_overload_stun".equals(resolved)
                        || "cast_barrage".equals(resolved) || "p3_cast_barrage".equals(resolved);
                if (nonce != lastClientAnimNonce || !resolved.equals(lastClientAnimName)) {
                    lastClientAnimNonce = nonce;
                    lastClientAnimName = resolved;
                    state.getController().forceAnimationReset();
                }
                return state.setAndContinue(looping
                        ? RawAnimation.begin().thenLoop(resolved)
                        : RawAnimation.begin().thenPlayAndHold(resolved));
            }
            lastClientAnimName = "";
            if (getPhase() >= 3) {
                return state.setAndContinue(RawAnimation.begin().thenLoop("idle_p3"));
            }
            if (state.isMoving() || isFlyingHigh() || getDeltaMovement().horizontalDistanceSqr() > 0.004D) {
                return state.setAndContinue(RawAnimation.begin().thenLoop("move_hover"));
            }
            return state.setAndContinue(RawAnimation.begin().thenLoop("idle_p1"));
        }));

        controllers.add(new AnimationController<>(this, "construct_controller", 2, state -> {
            int cs = getConstructState();
            String act = getActiveActionAnim();
            int nonce = getActiveActionNonce();
            String clip;
            boolean looping = true;
            if (cs == CONSTRUCT_HIDDEN) {
                clip = "construct_hidden";
            } else if (cs == CONSTRUCT_ASSEMBLING) {
                clip = "construct_assemble";
                looping = false;
            } else if (cs == CONSTRUCT_WINGS_DEPLOYED) {
                clip = "construct_wings_deployed";
            } else if (!isAlive() || deathTime > 0) {
                // 死亡构造体瓦解窗口（1..18t）保持柔和基态，由 WenJingModel 驱动平滑失能下垂与坍缩，避免 construct_overload 折线抽搐
                clip = "construct_active";
            } else {
                if (isOverloaded() || "overload_stun".equals(act)) {
                    clip = "construct_overload";
                } else if ("p3_sweeping_cannon".equals(act)) {
                    clip = "construct_sweeping_cannon";
                    looping = false;
                } else if ("summon_cast".equals(act) || "cast_barrage".equals(act) || "blink_z".equals(act)) {
                    clip = "construct_cast";
                    looping = "cast_barrage".equals(act);
                } else {
                    clip = "construct_active";
                }
            }
            if (!looping && (nonce != lastClientConstructNonce || !clip.equals(lastClientConstructAnim))) {
                lastClientConstructNonce = nonce;
                lastClientConstructAnim = clip;
                state.getController().forceAnimationReset();
            } else if (looping) {
                lastClientConstructAnim = clip;
            }
            return state.setAndContinue(looping
                    ? RawAnimation.begin().thenLoop(clip)
                    : RawAnimation.begin().thenPlayAndHold(clip));
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }

    // ------------------------------------------------------------------
    //  通用网络特效 / 完整音轨广播（永不漏项，支持 pitch & volume）
    // ------------------------------------------------------------------

    public static void broadcastVfx(ServerLevel sl, WenJingVfxKind kind, Vec3 pos, Vec3 endPos,
                                    float scale, int color, int durationTicks, int extraInt) {
        WenJingVfxPayload payload = new WenJingVfxPayload(kind, pos, endPos, scale, color, durationTicks, extraInt);
        PacketDistributor.sendToPlayersNear(sl, null, pos.x, pos.y, pos.z, 96.0D, payload);
    }

    private static final String[] SOUND_INDEX = {
            "wen_jing.pistol_shot",
            "wen_jing.pistol_burst",
            "wen_jing.charged_execution",
            "wen_jing.grapple_fire",
            "wen_jing.grapple_hit",
            "wen_jing.thruster_sonic",
            "wen_jing.holo_construct",
            "wen_jing.railgun_charge",
            "wen_jing.railgun_fire",
            "wen_jing.construct_assemble",
            "wen_jing.matrix_cannon_sweep",
            "wen_jing.matrix_cannon_loop",
            "wen_jing.overload_break",
            "wen_jing.prism_snipe_fire",
            "wen_jing.shield_break",
            "wen_jing.book_flip",
            "wen_jing.petal_barrage_cast",
            "wen_jing.barrage_petal_emit",
            "wen_jing.barrage_split_bloom",
            "wen_jing.graze_spark",
            "wen_jing.lifesteal_siphon",
            "wen_jing.lance_charge",
            "wen_jing.lance_redirect",
            "wen_jing.wolf_summon",
            "wen_jing.wolf_lunge",
            "wen_jing.rune_telegraph",
            "wen_jing.rune_erupt",
            "wen_jing.danger_lock_ding",
            "wen_jing.blink_step",
            "wen_jing.meteor_dive",
            "wen_jing.meteor_impact",
            "wen_jing.phase_shift"
    };

    public static String soundPathByIndex(int idx) {
        return (idx >= 0 && idx < SOUND_INDEX.length) ? SOUND_INDEX[idx] : SOUND_INDEX[0];
    }

    public static void broadcastSound(ServerLevel sl, Vec3 pos, String soundPath) {
        broadcastSound(sl, pos, soundPath, 1.0F, 1.15F);
    }

    public static void broadcastSound(ServerLevel sl, Vec3 pos, String soundPath, float pitch, float volume) {
        int idx = 0;
        for (int i = 0; i < SOUND_INDEX.length; i++) {
            if (SOUND_INDEX[i].equals(soundPath)) {
                idx = i;
                break;
            }
        }
        int encodedVol = Mth.clamp(Math.round(volume * 1000.0F), 50, 4000);
        broadcastVfx(sl, WenJingVfxKind.CLIENT_SOUND, pos, Vec3.ZERO, pitch, encodedVol, 1, idx);
    }

    /** 三维空域安全点探测：射线防穿墙 + 抬高防撞顶 + 体积防嵌入，全部受阻时安全回退起点，绝不拍回地面或塞进方块。 */
    public static Vec3 findSafeAirPos(ServerLevel sl, Vec3 from, Vec3 desired, double minAboveGround) {
        double maxY = sl.getMaxBuildHeight() - 3.5D;
        double minY = sl.getMinBuildHeight() + 4.0D;
        Vec3 clampedDesired = new Vec3(desired.x, Mth.clamp(desired.y, minY, maxY), desired.z);
        Vec3 start = from.add(0.0D, 1.0D, 0.0D);
        Vec3 end = clampedDesired.add(0.0D, 1.0D, 0.0D);
        BlockHitResult hit = sl.clip(new ClipContext(
                start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                net.minecraft.world.phys.shapes.CollisionContext.empty()));
        Vec3 candidate = clampedDesired;
        if (hit.getType() == HitResult.Type.BLOCK) {
            Vec3 back = start.subtract(end);
            Vec3 pull = back.lengthSqr() > 1e-4 ? back.normalize().scale(1.1D) : Vec3.ZERO;
            Vec3 hp = hit.getLocation().add(pull);
            candidate = new Vec3(hp.x, Mth.clamp(hp.y - 1.0D, minY, maxY), hp.z);
        }
        double gap = probeAirGap(sl, candidate.x, candidate.y, candidate.z);
        if (gap < 48.0D) {
            double groundY = candidate.y - gap;
            if (candidate.y < groundY + minAboveGround) {
                double liftedY = Math.min(maxY, groundY + minAboveGround);
                AABB liftedBox = new AABB(
                        candidate.x - 0.45D, liftedY, candidate.z - 0.45D,
                        candidate.x + 0.45D, liftedY + 2.05D, candidate.z + 0.45D);
                BlockHitResult ceilCheck = sl.clip(new ClipContext(
                        candidate.add(0.0D, 1.0D, 0.0D),
                        new Vec3(candidate.x, liftedY + 1.0D, candidate.z),
                        ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                        net.minecraft.world.phys.shapes.CollisionContext.empty()));
                if (ceilCheck.getType() == HitResult.Type.MISS && sl.noCollision(liftedBox)) {
                    candidate = new Vec3(candidate.x, liftedY, candidate.z);
                }
            }
        }
        AABB bodyBox = new AABB(
                candidate.x - 0.45D, candidate.y, candidate.z - 0.45D,
                candidate.x + 0.45D, candidate.y + 2.05D, candidate.z + 0.45D);
        if (sl.noCollision(bodyBox)) {
            return candidate;
        }
        double[] offsets = {-0.5D, 0.5D, -1.0D, 1.0D, -1.5D, 1.5D, -2.0D, 2.0D};
        for (double dy : offsets) {
            double testY = Mth.clamp(candidate.y + dy, minY, maxY);
            if (dy > 0.0D) {
                BlockHitResult upClip = sl.clip(new ClipContext(
                        candidate.add(0.0D, 1.0D, 0.0D),
                        new Vec3(candidate.x, testY + 1.0D, candidate.z),
                        ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                        net.minecraft.world.phys.shapes.CollisionContext.empty()));
                if (upClip.getType() == HitResult.Type.BLOCK) continue;
            }
            AABB testBox = new AABB(
                    candidate.x - 0.45D, testY, candidate.z - 0.45D,
                    candidate.x + 0.45D, testY + 2.05D, candidate.z + 0.45D);
            if (sl.noCollision(testBox)) {
                return new Vec3(candidate.x, testY, candidate.z);
            }
        }
        return new Vec3(from.x, Mth.clamp(from.y, minY, maxY), from.z);
    }

    /** 水平射线检测防卡墙 + 向下探测安全地表吸附 Y 轴。 */
    public static Vec3 findSafeGroundPos(ServerLevel sl, Vec3 from, Vec3 desired) {
        Vec3 start = from.add(0, 1.0, 0);
        Vec3 end = desired.add(0, 1.0, 0);
        BlockHitResult hit = sl.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
        Vec3 clamped = desired;
        if (hit.getType() == HitResult.Type.BLOCK) {
            Vec3 back = start.subtract(end);
            Vec3 pull = back.lengthSqr() > 1e-4 ? back.normalize().scale(1.0D) : Vec3.ZERO;
            Vec3 hp = hit.getLocation().add(pull);
            clamped = new Vec3(hp.x, desired.y, hp.z);
        }
        BlockPos.MutableBlockPos mp = BlockPos.containing(clamped.x, clamped.y + 1.5D, clamped.z).mutable();
        for (int dy = 0; dy < 8; dy++) {
            if (!sl.getBlockState(mp).isAir() && sl.getBlockState(mp).blocksMotion()) {
                return new Vec3(clamped.x, mp.getY() + 1.0D, clamped.z);
            }
            mp.move(0, -1, 0);
        }
        return clamped;
    }

    @Override
    public boolean isAlliedTo(Entity entity) {
        return entity instanceof PhantomWolfEntity || entity instanceof WenJingDroneEntity || super.isAlliedTo(entity);
    }
}

package com.plumejade.lensouls.jicanggui.entity;

import com.plumejade.lensouls.boss.StunPauseHelper;
import com.plumejade.lensouls.jicanggui.combat.BossAction;
import com.plumejade.lensouls.jicanggui.combat.BossActionManager;
import com.plumejade.lensouls.jicanggui.combat.GrabController;
import com.plumejade.lensouls.jicanggui.combat.HitboxHelper;
import com.plumejade.lensouls.jicanggui.network.BossVfxPayload;
import com.plumejade.lensouls.jicanggui.network.TelegraphZonePayload;
import com.plumejade.lensouls.jicanggui.network.VfxKind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * 季沧癸·海洋族冒险家·扭曲（{@code lensouls:twilight_twisted_jicanggui}）。
 * <p>
 * 双阶段高机动巨剑 Boss：
 * <ul>
 *   <li><b>阶段一（100% ~ 50% HP）</b>：绿巨剑 × 炽焰右手 —— 高速剑术派生、火焰弹幕、几何红色判定阵、三大招牌投技；</li>
 *   <li><b>转阶段（50% HP 锁血无敌 60 tick）</b>：火焰右手擦过巨剑将烈焰尽数灌注成熔岩巨剑，右手骤结极冰，切换 stage2 贴图与发光层；</li>
 *   <li><b>阶段二（50% ~ 0% HP）</b>：熔岩放大巨剑（最高 3.5x 凌空挥舞）× 极光冰手 —— 超大范围火刃风暴、捶地破土冰刺与深度冰冻支配。</li>
 * </ul>
 */
public class JicangguiEntity extends Monster implements GeoEntity {

    public static final double MAX_HEALTH = 750.0D;
    public static final float PHASE_2_THRESHOLD = 0.50F;
    /** 季沧癸二阶段极冰锁喉穿透防冻免疫的 PersistentData 截止时间戳键名（供 ForcedFreezePenetrationMixin 读取）。 */
    public static final String FORCE_FREEZE_UNTIL_TAG = "lensouls:jcg_force_freeze_until";
    /** 尸体化灰渐隐起始 tick（对应 death 动画 2.0s 落地瞬间） */
    public static final int DEATH_FADE_START_TICKS = 40;
    /** 2.2s 自定义倒地死亡动画 (44t) + 1.0s 余烬化灰渐隐过渡，彻底避免突然消失 */
    public static final int DEATH_DURATION_TICKS = 64;
    /** 挑战者全数陨落时季沧癸自然淡出退场总时长（与结界烟雾消散 52t 同步）。 */
    public static final int RETREAT_FADE_DURATION_TICKS = 52;
    /** 服务端血条可见距离（带 6 格滞回防边界闪烁，避免超远距离触发原版血条或跨场残留） */
    private static final double BOSS_BAR_ENTER_RANGE_SQ = 60.0D * 60.0D;
    private static final double BOSS_BAR_EXIT_RANGE_SQ = 66.0D * 66.0D;

    private static final EntityDataAccessor<Integer> DATA_PHASE =
            SynchedEntityData.defineId(JicangguiEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> DATA_ACTION_ANIM =
            SynchedEntityData.defineId(JicangguiEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> DATA_ACTION_TICK =
            SynchedEntityData.defineId(JicangguiEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ACTION_SEQ =
            SynchedEntityData.defineId(JicangguiEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_TRAIL_ACTIVE =
            SynchedEntityData.defineId(JicangguiEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_GRABBED_ID =
            SynchedEntityData.defineId(JicangguiEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_TRANSITIONING =
            SynchedEntityData.defineId(JicangguiEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_GRAB_INVULNERABLE =
            SynchedEntityData.defineId(JicangguiEntity.class, EntityDataSerializers.BOOLEAN);
    /** 服务端权威战斗身体朝向（度）；NaN 表示脱战，恢复原版自然朝向。彻底解决客户端原地卡死 75° 与侧滑拧身问题。 */
    private static final EntityDataAccessor<Float> DATA_COMBAT_YAW =
            SynchedEntityData.defineId(JicangguiEntity.class, EntityDataSerializers.FLOAT);
    /** 同步给客户端的专属 BossBar UUID，用于多季沧癸同屏时精确 1 对 1 绑定阶段与受击残影状态。 */
    private static final EntityDataAccessor<Optional<UUID>> DATA_BOSS_BAR_ID =
            SynchedEntityData.defineId(JicangguiEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    /** 挑战者陨落撤场自然淡出计数（0 = 正常；1..52 = 站姿渐隐消散中）。 */
    private static final EntityDataAccessor<Integer> DATA_RETREAT_FADE_TICKS =
            SynchedEntityData.defineId(JicangguiEntity.class, EntityDataSerializers.INT);

    private final AnimatableInstanceCache animCache = GeckoLibUtil.createInstanceCache(this);
    private final BossActionManager actionManager = new BossActionManager(this);
    private final GrabController grabController = new GrabController(this);
    private final ServerBossEvent bossEvent = (ServerBossEvent) new ServerBossEvent(
            this.getDisplayName(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS)
            .setDarkenScreen(false);

    private static final class TelegraphGroup {
        int totalProjectiles;
        int remainingProjectiles;
        int earlyHitProjectiles;
        long expireGameTime;

        TelegraphGroup(long expireGameTime) {
            this.expireGameTime = expireGameTime;
        }
    }

    private boolean transitionedToP2;
    private boolean allowInternalSetHealth;
    private boolean cutsceneLocked;
    @Nullable
    private BlockPos arenaCenter;
    private float guardReduction;
    private boolean hurtThisTick;
    private int hurtRecentTicks;
    private int meleeHurtRecentTicks;
    private int rangedHurtRecentTicks;
    private int recentHitsTakenCount;
    private int recentMeleeHitsCount;
    private int recentHitWindowTicks;
    private int timeTargetKitingTicks;
    private int timeTargetHuggingTicks;
    private int phase2ElapsedTicks;
    private int lastCrimsonPattern = -1;
    @Nullable
    private UUID trackedTargetUuid;
    @Nullable
    private Vec3 lastTrackedTargetPos;
    private Vec3 measuredTargetVel = Vec3.ZERO;
    private String lastClientAnimKey = "";
    private int nextTelegraphZoneId = 1;
    private final Map<Integer, TelegraphGroup> trackedTelegraphs = new HashMap<>();
    private final Set<ServerPlayer> trackingPlayers = new HashSet<>();

    public JicangguiEntity(EntityType<? extends JicangguiEntity> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        this.xpReward = 800;
        if (!level.isClientSide) {
            this.entityData.set(DATA_BOSS_BAR_ID, Optional.of(this.bossEvent.getId()));
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, MAX_HEALTH)
                .add(Attributes.ARMOR, 14.0D)
                .add(Attributes.ARMOR_TOUGHNESS, 8.0D)
                .add(Attributes.ATTACK_DAMAGE, 12.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.90D)
                .add(Attributes.MOVEMENT_SPEED, 0.36D)
                .add(Attributes.FOLLOW_RANGE, 52.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_PHASE, 1);
        builder.define(DATA_ACTION_ANIM, "");
        builder.define(DATA_ACTION_TICK, 0);
        builder.define(DATA_ACTION_SEQ, 0);
        builder.define(DATA_TRAIL_ACTIVE, false);
        builder.define(DATA_GRABBED_ID, -1);
        builder.define(DATA_TRANSITIONING, false);
        builder.define(DATA_GRAB_INVULNERABLE, false);
        builder.define(DATA_COMBAT_YAW, Float.NaN);
        builder.define(DATA_BOSS_BAR_ID, Optional.empty());
        builder.define(DATA_RETREAT_FADE_TICKS, 0);
    }

    @Override
    protected BodyRotationControl createBodyControl() {
        return new BodyRotationControl(this) {
            @Override
            public void clientTick() {
                if (!Float.isNaN(getCombatYaw())) {
                    return;
                }
                super.clientTick();
            }
        };
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, false));
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    @Override
    public boolean canFreeze() {
        return false;
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        return false;
    }

    // ------------------------------------------------------------------
    //  同步状态访问器
    // ------------------------------------------------------------------

    public int getPhase() { return entityData.get(DATA_PHASE); }

    /** 一旦触发或进入二阶段即永久锁定，不可逆转回一阶段，也不再重复触发转阶段演出。 */
    public boolean hasEnteredPhase2() {
        return transitionedToP2 || getPhase() >= 2;
    }

    public void setPhase(int phase) {
        int clamped = Mth.clamp(phase, 1, 2);
        if (transitionedToP2 || getPhase() >= 2) {
            clamped = 2;
            transitionedToP2 = true;
        } else if (clamped >= 2) {
            transitionedToP2 = true;
        }
        entityData.set(DATA_PHASE, clamped);
    }

    public String getActionAnim() { return entityData.get(DATA_ACTION_ANIM); }
    public int getActionTick() { return entityData.get(DATA_ACTION_TICK); }
    public int getActionSeq() { return entityData.get(DATA_ACTION_SEQ); }

    public void setActiveAction(String animName, int tick) {
        entityData.set(DATA_ACTION_ANIM, animName == null ? "" : animName);
        entityData.set(DATA_ACTION_TICK, tick);
        entityData.set(DATA_ACTION_SEQ, entityData.get(DATA_ACTION_SEQ) + 1);
    }

    public void setActionTick(int tick) {
        entityData.set(DATA_ACTION_TICK, tick);
    }

    public void clearActiveAction() {
        entityData.set(DATA_ACTION_ANIM, "");
        entityData.set(DATA_ACTION_TICK, 0);
    }

    public boolean isSwordTrailActive() { return entityData.get(DATA_TRAIL_ACTIVE); }
    public void setSwordTrailActive(boolean active) { entityData.set(DATA_TRAIL_ACTIVE, active); }

    public int getGrabbedEntityId() { return entityData.get(DATA_GRABBED_ID); }
    public void setGrabbedEntityId(int id) { entityData.set(DATA_GRABBED_ID, id); }

    public boolean isTransitioning() { return entityData.get(DATA_TRANSITIONING); }
    public void setTransitioning(boolean transitioning) { entityData.set(DATA_TRANSITIONING, transitioning); }

    /** 开战电影演出期间锁定 Boss AI、无敌并暂缓挂载血条。 */
    public boolean isCutsceneLocked() { return cutsceneLocked; }

    /** 是否正在挑战者陨落后的自然淡出撤场中。 */
    public boolean isRetreatFading() { return entityData.get(DATA_RETREAT_FADE_TICKS) > 0; }

    public int getRetreatFadeTicks() { return entityData.get(DATA_RETREAT_FADE_TICKS); }

    /** 触发挑战者全灭后的站姿自然淡出退场（停止攻击、无敌、隐藏血条、不播死亡动画、不掉战利品）。 */
    public void beginRetreatFade() {
        if (isRetreatFading() || !isAlive() || isRemoved()) return;
        grabController.releaseGrab();
        actionManager.interruptCurrent();
        clearActiveAction();
        setSwordTrailActive(false);
        setTransitioning(false);
        setTarget(null);
        getNavigation().stop();
        setDeltaMovement(Vec3.ZERO);
        if (!level().isClientSide) {
            entityData.set(DATA_GRAB_INVULNERABLE, false);
            entityData.set(DATA_RETREAT_FADE_TICKS, 1);
            bossEvent.removeAllPlayers();
            trackingPlayers.clear();
            playLayeredSound(SoundEvents.SOUL_ESCAPE.value(), 1.15F, 0.90F);
        }
    }

    /** 撤场自然淡出期间不透明度（1.0 -> 0.0 平滑缓动）。 */
    public float getRetreatFadeAlpha(float partialTick) {
        int ticks = getRetreatFadeTicks();
        if (ticks <= 0) return 1.0F;
        float span = Math.max(1.0F, RETREAT_FADE_DURATION_TICKS - 1.0F);
        float u = Mth.clamp((ticks - 1.0F + partialTick) / span, 0.0F, 1.0F);
        return 1.0F - u * u * (3.0F - 2.0F * u);
    }

    /** 统一渲染不透明度（兼容撤场淡出与尸体化灰淡出）。 */
    public float getVisualFadeAlpha(float partialTick) {
        if (isRetreatFading()) {
            return getRetreatFadeAlpha(partialTick);
        }
        if (!isAlive() || this.deathTime > 0) {
            return getDeathCorpseAlpha(partialTick);
        }
        return 1.0F;
    }

    /** 五指悬庭遭遇绑定的广场中心坐标（写入 NBT，大退重进后可自动重绑结界与战后朝之核）。 */
    @Nullable
    public BlockPos getArenaCenter() { return arenaCenter; }

    public void setArenaCenter(@Nullable BlockPos center) {
        this.arenaCenter = center == null ? null : center.immutable();
    }

    public void setCutsceneLocked(boolean locked) {
        this.cutsceneLocked = locked;
        if (!level().isClientSide) {
            if (locked) {
                this.setTarget(null);
                this.getNavigation().stop();
                this.bossEvent.removeAllPlayers();
            } else {
                syncBossBarStatus();
                syncBossBarPlayers();
            }
        }
    }

    /** 投技起手至招式结束全程无敌（涵盖所有一/二阶段 GRAB 招式前摇、抓中演出与收尾；定身期间不生效）。 */
    public boolean isGrabInvulnerable() {
        if (StunPauseHelper.isStunPaused(this)) {
            return false;
        }
        if (level().isClientSide) {
            return entityData.get(DATA_GRAB_INVULNERABLE);
        }
        if (grabController != null && grabController.isGrabbing()) {
            return true;
        }
        BossAction cur = actionManager != null ? actionManager.getCurrent() : null;
        return cur != null && cur.getCategory() == BossAction.ActionCategory.GRAB;
    }

    private void syncGrabInvulnerableFlag() {
        if (!level().isClientSide) {
            boolean inv = isGrabInvulnerable();
            if (entityData.get(DATA_GRAB_INVULNERABLE) != inv) {
                entityData.set(DATA_GRAB_INVULNERABLE, inv);
            }
        }
    }

    public float getCombatYaw() { return entityData.get(DATA_COMBAT_YAW); }

    /** 服务端统一设置战斗朝向并同步至客户端（保证动作朝向、刀光、预警与火球弹道 100% 严丝合缝）。 */
    public void setCombatYaw(float yawDeg) {
        float wrapped = Mth.wrapDegrees(yawDeg);
        this.setYRot(wrapped);
        this.yBodyRot = wrapped;
        this.yHeadRot = wrapped;
        if (!level().isClientSide) {
            entityData.set(DATA_COMBAT_YAW, wrapped);
        }
    }

    public void clearCombatYaw() {
        if (!level().isClientSide && !Float.isNaN(entityData.get(DATA_COMBAT_YAW))) {
            entityData.set(DATA_COMBAT_YAW, Float.NaN);
        }
    }

    public Vec3 getMeasuredTargetVelocity() { return measuredTargetVel; }

    /** 目标相对 Boss 的径向速度（正值=拉远风筝，负值=贴脸突进，单位：格/tick）。 */
    public double getTargetRadialSpeed(@Nullable LivingEntity target) {
        if (target == null) return 0.0D;
        double dx = target.getX() - getX();
        double dz = target.getZ() - getZ();
        double len = Math.hypot(dx, dz);
        if (len < 1.0E-4D) return 0.0D;
        return (measuredTargetVel.x * dx + measuredTargetVel.z * dz) / len;
    }

    /** 目标相对 Boss 的切向绕侧速度（正值=向 Boss 右侧绕，负值=向 Boss 左侧绕，单位：格/tick）。 */
    public double getTargetLateralSpeed(@Nullable LivingEntity target) {
        if (target == null) return 0.0D;
        Vec3 fwd = HitboxHelper.horizontalForward(yBodyRot);
        Vec3 right = HitboxHelper.horizontalRight(fwd);
        return measuredTargetVel.x * right.x + measuredTargetVel.z * right.z;
    }

    public GrabController getGrabController() { return grabController; }
    public BossActionManager getActionManager() { return actionManager; }

    @Nullable
    public UUID getBossBarId() {
        if (!level().isClientSide) {
            return bossEvent.getId();
        }
        return entityData.get(DATA_BOSS_BAR_ID).orElse(null);
    }

    public void setGuardReduction(float reduction) {
        this.guardReduction = Mth.clamp(reduction, 0.0F, 0.95F);
    }

    /** 清空残留受击标记，防止刚起手架刀就误触弹刀。 */
    public void clearCounterHurt() {
        hurtThisTick = false;
        hurtRecentTicks = 0;
        meleeHurtRecentTicks = 0;
        rangedHurtRecentTicks = 0;
    }

    public boolean consumeHurtForCounter() {
        if (hurtThisTick || hurtRecentTicks > 0) {
            clearCounterHurt();
            return true;
        }
        return false;
    }

    /** 仅在近身非弹射物攻击命中架刀时触发弹刀反击。 */
    public boolean consumeMeleeHurtForCounter() {
        if (meleeHurtRecentTicks > 0) {
            clearCounterHurt();
            return true;
        }
        return false;
    }

    /** 远程弹射物或超距攻击命中架刀时触发格挡偏转。 */
    public boolean consumeRangedHurtForCounter() {
        if (rangedHurtRecentTicks > 0) {
            rangedHurtRecentTicks = 0;
            hurtThisTick = false;
            hurtRecentTicks = 0;
            return true;
        }
        return false;
    }

    public int getRecentHitsTakenCount() { return recentHitsTakenCount; }
    public int getRecentMeleeHitsCount() { return recentMeleeHitsCount; }
    public int getTimeTargetKitingTicks() { return timeTargetKitingTicks; }
    public int getTimeTargetHuggingTicks() { return timeTargetHuggingTicks; }
    public int getPhase2ElapsedTicks() { return phase2ElapsedTicks; }
    public int getLastCrimsonPattern() { return lastCrimsonPattern; }
    public void setLastCrimsonPattern(int pattern) { this.lastCrimsonPattern = pattern; }

    // ------------------------------------------------------------------
    //  主 Tick 与 AI 追击
    // ------------------------------------------------------------------

    @Override
    public void tick() {
        float prevBodyRot = this.yBodyRot;
        float prevHeadRot = this.yHeadRot;
        super.tick();
        if (level().isClientSide) {
            if (isRetreatFading()) {
                spawnClientRetreatParticles();
                return;
            }
            if (StunPauseHelper.isStunPaused(this)) {
                return;
            }
            float combatYaw = getCombatYaw();
            if (!Float.isNaN(combatYaw)) {
                float delta = Mth.wrapDegrees(combatYaw - prevBodyRot);
                // 瞬身绕背/大转角 (>110°) 同步重置 O 值实现零拖影瞬切；常规转向柔顺比例插值
                if (Math.abs(delta) > 110.0F) {
                    this.yBodyRotO = combatYaw;
                    this.yHeadRotO = combatYaw;
                    this.yRotO = combatYaw;
                    this.yBodyRot = combatYaw;
                    this.yHeadRot = combatYaw;
                    this.setYRot(combatYaw);
                } else {
                    this.yBodyRotO = prevBodyRot;
                    this.yHeadRotO = prevHeadRot;
                    this.yRotO = prevBodyRot;
                    float next = Mth.wrapDegrees(prevBodyRot + delta * 0.68F);
                    this.yBodyRot = next;
                    this.yHeadRot = next;
                    this.setYRot(next);
                }
            }
            return;
        }

        if (!isAlive()) {
            grabController.releaseGrab();
            if (!bossEvent.getPlayers().isEmpty()) {
                bossEvent.setProgress(0.0F);
                bossEvent.removeAllPlayers();
            }
            trackingPlayers.clear();
            return;
        }

        if (isRetreatFading()) {
            grabController.releaseGrab();
            if (!bossEvent.getPlayers().isEmpty()) {
                bossEvent.removeAllPlayers();
            }
            trackingPlayers.clear();
            getNavigation().stop();
            setZza(0.0F);
            setXxa(0.0F);
            setTarget(null);
            setDeltaMovement(0.0D, Math.min(0.0D, getDeltaMovement().y), 0.0D);
            setCombatYaw(this.yBodyRot);
            int nextTick = getRetreatFadeTicks() + 1;
            entityData.set(DATA_RETREAT_FADE_TICKS, nextTick);
            if (nextTick >= RETREAT_FADE_DURATION_TICKS && !isRemoved()) {
                if (level() instanceof ServerLevel sl) {
                    Vec3 c = position().add(0.0D, 1.15D, 0.0D);
                    sl.sendParticles(ParticleTypes.SOUL, c.x, c.y, c.z, 12, 0.55D, 0.70D, 0.55D, 0.04D);
                    sl.sendParticles(ParticleTypes.WHITE_ASH, c.x, c.y, c.z, 22, 0.65D, 0.85D, 0.65D, 0.025D);
                }
                this.discard();
            }
            return;
        }

        if (cutsceneLocked) {
            getNavigation().stop();
            setZza(0.0F);
            setXxa(0.0F);
            setTarget(null);
            setDeltaMovement(0.0D, getDeltaMovement().y, 0.0D);
            setCombatYaw(this.yBodyRot);
            return;
        }

        // 同步 Boss 血条名称、进度与可见距离（距离过远自动移除，避免超视距挂载原版血条）
        syncBossBarStatus();
        if ((this.tickCount & 3) == 0) {
            syncBossBarPlayers();
        }

        // 转阶段优先于暂停战斗，避免卡在锁血线。
        if (!hasEnteredPhase2() && !isTransitioning() && getHealth() <= getMaxHealth() * PHASE_2_THRESHOLD) {
            beginPhaseTransition();
        }

        // 破刹 / 时间定格定身：释放投技、打断当前招式、清除格挡减伤与反击受击残留，并暂停战斗逻辑
        if (!isTransitioning() && StunPauseHelper.isStunPaused(this)) {
            grabController.releaseGrab();
            actionManager.interruptCurrent();
            setGuardReduction(0.0F);
            clearCounterHurt();
            syncGrabInvulnerableFlag();
            getNavigation().stop();
            setZza(0.0F);
            setXxa(0.0F);
            return;
        }

        // 投技逐帧同步与防卡死检查
        grabController.tick();

        // 索敌（优先最近存活非旁观/非创造玩家）
        LivingEntity target = getTarget();
        if (target == null || !target.isAlive() || (target instanceof Player p && (p.isCreative() || p.isSpectator()))) {
            Player nearest = level().getNearestPlayer(this, 48.0D);
            if (nearest != null && !nearest.isCreative() && !nearest.isSpectator()) {
                setTarget(nearest);
                target = nearest;
            } else {
                setTarget(null);
                target = null;
            }
        }

        // 服务端真实测量目标位移速度（ServerPlayer.getDeltaMovement 在服务端恒为 0）
        if (target != null && target.isAlive()) {
            Vec3 curPos = target.position();
            if (trackedTargetUuid != null && trackedTargetUuid.equals(target.getUUID()) && lastTrackedTargetPos != null) {
                Vec3 raw = curPos.subtract(lastTrackedTargetPos);
                if (raw.horizontalDistanceSqr() < 16.0D) {
                    measuredTargetVel = new Vec3(
                            measuredTargetVel.x * 0.45D + raw.x * 0.55D,
                            0.0D,
                            measuredTargetVel.z * 0.45D + raw.z * 0.55D
                    );
                } else {
                    measuredTargetVel = Vec3.ZERO;
                }
            } else {
                measuredTargetVel = Vec3.ZERO;
            }
            trackedTargetUuid = target.getUUID();
            lastTrackedTargetPos = curPos;
        } else {
            trackedTargetUuid = null;
            lastTrackedTargetPos = null;
            measuredTargetVel = Vec3.ZERO;
        }

        // 统计战局态势（二阶段耗时、目标风筝/贴脸时长、近期受击衰减）
        if (getPhase() == 2 && !isTransitioning()) {
            phase2ElapsedTicks++;
        }
        if (target != null && target.isAlive()) {
            double d = distanceTo(target);
            if (d > 8.0D || getTargetRadialSpeed(target) > 0.12D) {
                timeTargetKitingTicks = Math.min(200, timeTargetKitingTicks + 1);
            } else {
                timeTargetKitingTicks = Math.max(0, timeTargetKitingTicks - 2);
            }
            if (d < 3.6D) {
                timeTargetHuggingTicks = Math.min(200, timeTargetHuggingTicks + 1);
            } else {
                timeTargetHuggingTicks = Math.max(0, timeTargetHuggingTicks - 2);
            }
        } else {
            timeTargetKitingTicks = 0;
            timeTargetHuggingTicks = 0;
        }

        // 招式引擎驱动
        actionManager.tick(target);
        syncGrabInvulnerableFlag();

        // 非出招、非转阶段期间：完全禁止步行/跑步滑行，所有位移交由专属方向垫步、大闪与招式突进完成
        getNavigation().stop();
        setZza(0.0F);
        setXxa(0.0F);
        if (!actionManager.isBusy() && !isTransitioning()) {
            if (target != null) {
                BossAction.faceTarget(this, target, 34.0F);
            } else {
                clearCombatYaw();
            }
        } else {
            // 确保任何招式内对 yBodyRot 的调整每 tick 精准同步给客户端
            setCombatYaw(this.yBodyRot);
        }

        if (hurtRecentTicks > 0) hurtRecentTicks--;
        if (meleeHurtRecentTicks > 0) meleeHurtRecentTicks--;
        if (rangedHurtRecentTicks > 0) rangedHurtRecentTicks--;
        if (recentHitWindowTicks > 0) {
            recentHitWindowTicks--;
            if (recentHitWindowTicks == 0) {
                recentHitsTakenCount = 0;
                recentMeleeHitsCount = 0;
            }
        }
        hurtThisTick = false;
    }

    private void beginPhaseTransition() {
        if (hasEnteredPhase2() || isTransitioning()) return;
        transitionedToP2 = true;
        setTransitioning(true);
        StunPauseHelper.clearStunOnPhaseTransition(this);
        setNoGravity(false);
        allowInternalSetHealth = true;
        try {
            super.setHealth(getMaxHealth() * PHASE_2_THRESHOLD);
        } finally {
            allowInternalSetHealth = false;
        }
        grabController.releaseGrab();
        actionManager.resetCooldowns();
        actionManager.forceStartAction("phase_trans_1_to_2", getTarget());
    }

    public void finishPhaseTransition() {
        transitionedToP2 = true;
        setPhase(2);
        if (!isTransitioning()) return;
        setTransitioning(false);
        phase2ElapsedTicks = 0;
        clearCounterHurt();
        recentHitsTakenCount = 0;
        recentMeleeHitsCount = 0;
        actionManager.resetCooldowns();
    }

    // ------------------------------------------------------------------
    //  受击、锁血、格挡与原版凋零/末影龙音效
    // ------------------------------------------------------------------

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        if (isTransitioning() || cutsceneLocked) {
            return true; // 转阶段或开战电影演出期间绝对无敌
        }
        if ((isGrabInvulnerable() || isRetreatFading()) && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return true;
        }
        return super.isInvulnerableTo(source);
    }

    @Override
    public boolean isPushable() {
        return !isRetreatFading() && super.isPushable();
    }

    @Override
    public void setHealth(float health) {
        if (!level().isClientSide && !allowInternalSetHealth) {
            // 转阶段、演出锁定、撤场淡出或投技无敌期间拦截外部直接削减血量（允许回血及内部显式流程）
            if ((isTransitioning() || cutsceneLocked || isRetreatFading() || isGrabInvulnerable()) && health < this.getHealth()) {
                return;
            }
            // 一阶段尚未转阶段前，任何扣血途径（含 /kill 或增伤倍率）均不得越过 50% 锁血线直接致死
            if (!hasEnteredPhase2()) {
                float floorHp = getMaxHealth() * PHASE_2_THRESHOLD;
                if (health <= floorHp && health < getHealth() && StunPauseHelper.isStunPaused(this)) {
                    beginPhaseTransition();
                    return;
                }
                if (health < floorHp) {
                    health = floorHp;
                }
            }
        }
        super.setHealth(health);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (isTransitioning() || cutsceneLocked) {
            return false; // 转阶段或电影演出期间绝对无敌
        }
        boolean bypassInvuln = source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
        if ((isGrabInvulnerable() || isRetreatFading()) && !bypassInvuln) {
            return false; // 投技无敌或挑战者陨落撤场期间免疫伤害
        }
        if (amount <= 0.0F) return false;

        boolean stunPaused = StunPauseHelper.isStunPaused(this);
        if (!stunPaused) {
            hurtThisTick = true;
            hurtRecentTicks = 3;
            recentHitWindowTicks = 45;
            recentHitsTakenCount = Math.min(12, recentHitsTakenCount + 1);

            var attacker = source.getEntity();
            boolean isIndirectOrProjectile = source.getDirectEntity() != null && source.getDirectEntity() != attacker;
            if (attacker instanceof LivingEntity && !isIndirectOrProjectile && distanceTo(attacker) <= 5.5D) {
                meleeHurtRecentTicks = 3;
                recentMeleeHitsCount = Math.min(12, recentMeleeHitsCount + 1);
            } else if (attacker != null) {
                rangedHurtRecentTicks = 3;
            }
        }

        // 剑脊格挡减伤（定身期间不生效）
        float actual = stunPaused ? amount : amount * (1.0F - guardReduction);

        // 首次 50% HP 锁血防一击跳过二阶段演出（含第一次 /kill：锁血至 50% 进入转阶段无敌，二阶段第二次 /kill 才击杀）
        float floorHp = getMaxHealth() * PHASE_2_THRESHOLD;
        if (!hasEnteredPhase2() && getHealth() - actual <= floorHp) {
            actual = Math.max(0.0F, getHealth() - floorHp);
            boolean res;
            if (actual > 0.0F) {
                // 允许普通受击结算（setHealth 已兜底不低于 floorHp，防止增伤词条把第一次 /kill 抬成致死）
                res = super.hurt(source, actual);
            } else {
                res = true;
            }
            allowInternalSetHealth = true;
            try {
                super.setHealth(floorHp);
            } finally {
                allowInternalSetHealth = false;
            }
            beginPhaseTransition();
            return res;
        }
        if (bypassInvuln) {
            allowInternalSetHealth = true;
            try {
                return super.hurt(source, actual);
            } finally {
                allowInternalSetHealth = false;
            }
        }
        return super.hurt(source, actual);
    }

    /** 死亡化灰过渡期尸体透明度（0..40t 恒为 1.0，40..63t 平滑缓动归零）。 */
    public float getDeathCorpseAlpha(float partialTick) {
        float dt = this.deathTime + partialTick;
        if (dt <= DEATH_FADE_START_TICKS) return 1.0F;
        float span = Math.max(1.0F, (DEATH_DURATION_TICKS - 1) - DEATH_FADE_START_TICKS);
        float u = Mth.clamp((dt - DEATH_FADE_START_TICKS) / span, 0.0F, 1.0F);
        return 1.0F - u * u * (3.0F - 2.0F * u);
    }

    @Override
    protected void tickDeath() {
        ++this.deathTime;
        // 死亡倒地演出期间阻尼水平滑行，避免尸体被最后一击推飞导致动画错位
        Vec3 dm = this.getDeltaMovement();
        this.setDeltaMovement(dm.x * 0.55D, dm.y, dm.z * 0.55D);

        // 客户端（38..62t）：沿仰卧尸身持续飘起余烬、魂火与霜灰粒子，配合模型半透明淡出
        if (this.level().isClientSide()) {
            if (this.deathTime >= DEATH_FADE_START_TICKS - 2 && this.deathTime < DEATH_DURATION_TICKS) {
                spawnClientDissolveParticles();
            }
            return;
        }

        // 服务端（T=40t）：落地开始化灰瞬间触发轻柔魂散音效与贴地光环
        if (this.deathTime == DEATH_FADE_START_TICKS) {
            playBossSound(SoundEvents.SOUL_ESCAPE.value(), 1.35F, 0.85F);
            Vec3 back = HitboxHelper.horizontalForward(this.yBodyRot).scale(-0.75D);
            Vec3 spot = this.position().add(back);
            if (getPhase() >= 2) {
                broadcastVfx(VfxKind.FROST_RING, spot, this.yBodyRot, 0.0F, 3.2F, 0xFF5CF4FF, 22);
            } else {
                broadcastVfx(VfxKind.SHOCKWAVE_RING, spot, this.yBodyRot, 0.0F, 3.0F, 0xFF54FF9A, 22);
            }
        }

        // 服务端（T=64t）：尸体已完全透明，改为一缕魂烬升腾收尾（替代原版生硬大白烟），再平滑移除实体
        if (this.deathTime >= DEATH_DURATION_TICKS && !this.isRemoved()) {
            if (this.level() instanceof ServerLevel sl) {
                Vec3 back = HitboxHelper.horizontalForward(this.yBodyRot).scale(-0.75D);
                Vec3 c = this.position().add(back).add(0.0D, 0.45D, 0.0D);
                sl.sendParticles(ParticleTypes.SOUL, c.x, c.y, c.z, 14, 0.75D, 0.35D, 0.75D, 0.05D);
                sl.sendParticles(ParticleTypes.WHITE_ASH, c.x, c.y, c.z, 26, 0.90D, 0.30D, 0.90D, 0.03D);
                sl.sendParticles(getPhase() >= 2 ? ParticleTypes.SNOWFLAKE : ParticleTypes.FLAME,
                        c.x, c.y, c.z, 18, 0.80D, 0.28D, 0.80D, 0.04D);
            }
            this.remove(RemovalReason.KILLED);
        }
    }

    private void spawnClientRetreatParticles() {
        var rand = this.level().random;
        int ticks = getRetreatFadeTicks();
        if (ticks <= 0 || ticks >= RETREAT_FADE_DURATION_TICKS) return;
        float progress = Mth.clamp(ticks / (float) RETREAT_FADE_DURATION_TICKS, 0.0F, 1.0F);
        int count = 2 + (int) Math.round(Math.sin(progress * Math.PI) * 4.0D);
        boolean p2 = getPhase() >= 2;
        for (int i = 0; i < count; i++) {
            double ox = (rand.nextDouble() - 0.5D) * 0.95D;
            double oy = 0.20D + rand.nextDouble() * 1.95D;
            double oz = (rand.nextDouble() - 0.5D) * 0.95D;
            double vx = (rand.nextDouble() - 0.5D) * 0.02D;
            double vy = 0.035D + rand.nextDouble() * 0.06D;
            double vz = (rand.nextDouble() - 0.5D) * 0.02D;
            int roll = rand.nextInt(10);
            if (roll < 5) {
                this.level().addParticle(ParticleTypes.WHITE_ASH, getX() + ox, getY() + oy, getZ() + oz, vx, vy * 0.75D, vz);
            } else if (roll < 8) {
                this.level().addParticle(ParticleTypes.SOUL, getX() + ox, getY() + oy, getZ() + oz, vx, vy, vz);
            } else {
                this.level().addParticle(p2 ? ParticleTypes.SNOWFLAKE : ParticleTypes.SOUL_FIRE_FLAME,
                        getX() + ox, getY() + oy, getZ() + oz, vx, vy * 0.9D, vz);
            }
        }
    }

    private void spawnClientDissolveParticles() {
        var rand = this.level().random;
        Vec3 fwd = HitboxHelper.horizontalForward(this.yBodyRot);
        Vec3 right = HitboxHelper.horizontalRight(fwd);
        float progress = Mth.clamp((this.deathTime - (DEATH_FADE_START_TICKS - 2))
                / (float) (DEATH_DURATION_TICKS - (DEATH_FADE_START_TICKS - 2)), 0.0F, 1.0F);
        // 中段消散最密，首尾平滑起落
        int count = 3 + (int) Math.round(Math.sin(progress * Math.PI) * 6.0D);
        boolean p2 = getPhase() >= 2;
        for (int i = 0; i < count; i++) {
            // death 动画向后仰卧：沿 -fwd 分布约 2.1 格躯干范围
            double along = -0.25D + rand.nextDouble() * 2.15D;
            double side = (rand.nextDouble() - 0.5D) * 1.15D;
            double px = this.getX() - fwd.x * along + right.x * side;
            double py = this.getY() + 0.14D + rand.nextDouble() * 0.48D;
            double pz = this.getZ() - fwd.z * along + right.z * side;
            double vx = (rand.nextDouble() - 0.5D) * 0.025D;
            double vy = 0.045D + rand.nextDouble() * 0.075D;
            double vz = (rand.nextDouble() - 0.5D) * 0.025D;

            int roll = rand.nextInt(10);
            if (roll < 4) {
                this.level().addParticle(ParticleTypes.WHITE_ASH, px, py, pz, vx, vy * 0.75D, vz);
            } else if (roll < 7) {
                this.level().addParticle(p2 ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.FLAME, px, py, pz, vx, vy, vz);
            } else if (roll < 9) {
                this.level().addParticle(p2 ? ParticleTypes.SNOWFLAKE : ParticleTypes.SOUL_FIRE_FLAME, px, py, pz, vx, vy * 0.85D, vz);
            } else {
                this.level().addParticle(ParticleTypes.SOUL, px, py, pz, vx, vy * 1.15D, vz);
            }
        }
    }

    @Override
    public void die(DamageSource damageSource) {
        grabController.releaseGrab();
        actionManager.interruptCurrent();
        setSwordTrailActive(false);
        setTransitioning(false);
        if (!level().isClientSide) {
            entityData.set(DATA_GRAB_INVULNERABLE, false);
        }
        setActiveAction("death", 0);
        // 保持 bossEvent.isVisible() 在 super.die 期间有效，确保 CopySoulDropHandler 正常识别 Boss 掉落
        super.die(damageSource);
        if (!level().isClientSide) {
            bossEvent.setProgress(0.0F);
            bossEvent.removeAllPlayers();
            trackingPlayers.clear();
        }
    }

    @Override
    public void remove(RemovalReason reason) {
        grabController.releaseGrab();
        if (!level().isClientSide) {
            bossEvent.removeAllPlayers();
            trackingPlayers.clear();
        }
        super.remove(reason);
    }

    /** 受伤音效：原版凋零受伤音效 */
    @Override
    protected SoundEvent getHurtSound(DamageSource damageSource) {
        return SoundEvents.WITHER_HURT;
    }

    /** 击败音效：原版末影龙死亡音效 */
    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ENDER_DRAGON_DEATH;
    }

    @Override
    protected float getSoundVolume() {
        return 1.35F;
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        trackingPlayers.add(player);
        if (!cutsceneLocked && !isRetreatFading() && isAlive() && !isDeadOrDying()
                && this.distanceToSqr(player) <= BOSS_BAR_ENTER_RANGE_SQ) {
            // 在发送 ADD 包前先同步真实血量与名称，避免区块重载/传送回来时先发满血 1.0 再跌落到当前血量
            syncBossBarStatus();
            bossEvent.addPlayer(player);
        }
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        trackingPlayers.remove(player);
        bossEvent.removePlayer(player);
    }

    private void syncBossBarStatus() {
        bossEvent.setName(this.getDisplayName());
        float maxHp = this.getMaxHealth();
        float ratio = maxHp > 0.0F ? Mth.clamp(this.getHealth() / maxHp, 0.0F, 1.0F) : 0.0F;
        bossEvent.setProgress(ratio);
    }

    private void syncBossBarPlayers() {
        var it = trackingPlayers.iterator();
        while (it.hasNext()) {
            ServerPlayer p = it.next();
            if (p.isRemoved() || p.level() != this.level()) {
                bossEvent.removePlayer(p);
                it.remove();
                continue;
            }
            double distSq = this.distanceToSqr(p);
            boolean shown = bossEvent.getPlayers().contains(p);
            if (!shown && distSq <= BOSS_BAR_ENTER_RANGE_SQ) {
                syncBossBarStatus();
                bossEvent.addPlayer(p);
            } else if (shown && distSq > BOSS_BAR_EXIT_RANGE_SQ) {
                bossEvent.removePlayer(p);
            }
        }
    }

    // ------------------------------------------------------------------
    //  发包辅助与防卡墙安全瞬身点搜索
    // ------------------------------------------------------------------

    public void broadcastVfx(VfxKind kind, Vec3 pos, float yaw, float pitch, float scale, int color, int durationTicks) {
        if (!(level() instanceof ServerLevel)) return;
        PacketDistributor.sendToPlayersTrackingEntity(this,
                BossVfxPayload.of(getId(), kind, pos, yaw, pitch, scale, color, durationTicks));
    }

    public void broadcastTelegraph(TelegraphZonePayload.Shape shape, Vec3 pos, float yaw,
                                   float paramA, float paramB, int durationTicks, int color) {
        if (!(level() instanceof ServerLevel)) return;
        PacketDistributor.sendToPlayersTrackingEntity(this,
                TelegraphZonePayload.of(shape, pos, yaw, paramA, paramB, durationTicks, color));
    }

    /**
     * 广播带追踪 ID 的地面预警判定区（可绑定 1 颗或多颗火球）。
     * 只有当该落点绑定的全部火球都提前命中时，才会通知客户端让该判定区提前隐退。
     */
    public int broadcastTrackedTelegraph(TelegraphZonePayload.Shape shape, Vec3 pos, float yaw,
                                         float paramA, float paramB, int durationTicks, int color) {
        if (!(level() instanceof ServerLevel)) return 0;
        long now = level().getGameTime();
        if (trackedTelegraphs.size() > 32) {
            trackedTelegraphs.values().removeIf(g -> now > g.expireGameTime);
        }
        int zoneId = nextTelegraphZoneId++;
        if (nextTelegraphZoneId > 1_000_000_000) nextTelegraphZoneId = 1;
        trackedTelegraphs.put(zoneId, new TelegraphGroup(now + Math.max(20, durationTicks) + 60L));
        PacketDistributor.sendToPlayersTrackingEntity(this,
                TelegraphZonePayload.ofTracked(zoneId, shape, pos, yaw, paramA, paramB, durationTicks, color));
        return zoneId;
    }

    /** 将一颗火球绑定到指定落点预警区（支持同一落点绑定多颗火球）。 */
    public void bindProjectileToTelegraph(int zoneId) {
        if (zoneId <= 0) return;
        TelegraphGroup g = trackedTelegraphs.get(zoneId);
        if (g != null) {
            g.totalProjectiles++;
            g.remainingProjectiles++;
        }
    }

    /**
     * 落点绑定的某颗火球结算时回调：
     * 仅当该落点的所有火球全部提前命中（无剩余且每颗均为提前命中）时，令预警区提前平滑隐退。
     */
    public void onTelegraphProjectileResolved(int zoneId, boolean earlyHit) {
        if (zoneId <= 0 || !(level() instanceof ServerLevel)) return;
        TelegraphGroup g = trackedTelegraphs.get(zoneId);
        if (g == null) return;
        g.remainingProjectiles = Math.max(0, g.remainingProjectiles - 1);
        if (earlyHit) {
            g.earlyHitProjectiles++;
        }
        if (g.remainingProjectiles <= 0) {
            trackedTelegraphs.remove(zoneId);
            if (g.totalProjectiles > 0 && g.earlyHitProjectiles >= g.totalProjectiles) {
                PacketDistributor.sendToPlayersTrackingEntity(this, TelegraphZonePayload.fadeOut(zoneId));
            }
        }
    }

    public void playBossSound(SoundEvent sound, float volume, float pitch) {
        // 统一收敛至 [1.45, 1.75] 基准（对标项目内其他 Boss 音效，同时保证战斗场地内衰减平缓且响度一致）
        float unifiedVol = Mth.clamp(volume * 1.15F, 1.45F, 1.75F);
        level().playSound(null, getX(), getEyeY(), getZ(), sound, SoundSource.HOSTILE, unifiedVol, pitch);
    }

    /** 播放需要保留较低相对响度的叠层音效（不强制抬升至 1.45F，用于多音轨叠加时控制主次层次）。 */
    public void playLayeredSound(SoundEvent sound, float volume, float pitch) {
        level().playSound(null, getX(), getEyeY(), getZ(), sound, SoundSource.HOSTILE,
                Mth.clamp(volume, 0.05F, 1.75F), pitch);
    }

    /** 查找距目标指定角度偏移与距离、且不卡墙的安全落脚坐标。 */
    public Vec3 findSafeBlinkPos(LivingEntity target, double desiredDist, double angleOffsetDeg) {
        Vec3 toBoss = position().subtract(target.position());
        double baseAngle = toBoss.horizontalDistanceSqr() > 1.0E-4D
                ? Math.atan2(toBoss.z, toBoss.x)
                : Math.toRadians(target.getYRot() + 90.0D);
        double rad = baseAngle + Math.toRadians(angleOffsetDeg);

        for (int attempt = 0; attempt < 8; attempt++) {
            double tryRad = rad + (attempt % 2 == 0 ? 1 : -1) * (attempt / 2) * 0.45D;
            double tx = target.getX() + Math.cos(tryRad) * desiredDist;
            double tz = target.getZ() + Math.sin(tryRad) * desiredDist;
            double ty = findSurfaceY(tx, target.getY(), tz);
            AABB box = getDimensions(getPose()).makeBoundingBox(tx, ty, tz);
            if (level().noCollision(this, box)) {
                return new Vec3(tx, ty, tz);
            }
        }
        return position();
    }

    /** 将坐标贴合到附近安全地表高度（防悬空或陷地）。 */
    public double findSurfaceY(double x, double refY, double z) {
        BlockPos base = BlockPos.containing(x, refY, z);
        for (int dy = 3; dy >= -4; dy--) {
            BlockPos check = base.offset(0, dy, 0);
            if (!level().getBlockState(check.below()).isAir()
                    && level().getBlockState(check).getCollisionShape(level(), check).isEmpty()
                    && level().getBlockState(check.above()).getCollisionShape(level(), check.above()).isEmpty()) {
                return check.getY();
            }
        }
        return refY;
    }

    // ------------------------------------------------------------------
    //  存档
    // ------------------------------------------------------------------

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        boolean enteredP2 = hasEnteredPhase2();
        tag.putInt("JcgPhase", enteredP2 ? 2 : getPhase());
        tag.putBoolean("JcgTransP2", enteredP2);
        if (arenaCenter != null) {
            tag.putBoolean("JcgHasArena", true);
            tag.putInt("JcgArenaX", arenaCenter.getX());
            tag.putInt("JcgArenaY", arenaCenter.getY());
            tag.putInt("JcgArenaZ", arenaCenter.getZ());
        }
        int retreatTicks = getRetreatFadeTicks();
        if (retreatTicks > 0) {
            tag.putInt("JcgRetreatFadeTicks", retreatTicks);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.getBoolean("JcgHasArena")) {
            arenaCenter = new BlockPos(tag.getInt("JcgArenaX"), tag.getInt("JcgArenaY"), tag.getInt("JcgArenaZ"));
        } else {
            arenaCenter = null;
        }
        int savedRetreat = tag.getInt("JcgRetreatFadeTicks");
        if (savedRetreat > 0) {
            entityData.set(DATA_RETREAT_FADE_TICKS, savedRetreat);
        }
        int savedPhase = tag.contains("JcgPhase") ? Mth.clamp(tag.getInt("JcgPhase"), 1, 2) : 1;
        boolean savedTrans = tag.getBoolean("JcgTransP2");
        // 只要存档中曾触发或进入过二阶段，读档后即永久锁定在二阶段，杜绝读档/回血后二次转阶段
        if (savedPhase >= 2 || savedTrans) {
            transitionedToP2 = true;
            entityData.set(DATA_PHASE, 2);
        } else {
            transitionedToP2 = false;
            entityData.set(DATA_PHASE, 1);
        }
        // 读档后立即将 bossEvent 进度同步为存档真实血量，杜绝首帧 ADD 包发出默认满血 1.0
        syncBossBarStatus();
    }

    // ------------------------------------------------------------------
    //  GeckoLib 4 统一单控制器（避免双控制器争抢骨骼与动作结束瞬间触发回零复位抖动）
    // ------------------------------------------------------------------

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main_controller", 2, this::mainAnimPredicate));
    }

    private PlayState mainAnimPredicate(AnimationState<JicangguiEntity> state) {
        // 死亡状态拥有最高优先级：确保受致命一击瞬间立刻切入自定义 death 倒地动画并锁定末帧
        if (!isAlive() || isDeadOrDying()) {
            if (!"__death__".equals(lastClientAnimKey)) {
                lastClientAnimKey = "__death__";
                state.getController().transitionLength(2);
                state.getController().forceAnimationReset();
                state.getController().setAnimation(RawAnimation.begin().thenPlayAndHold("death"));
            }
            return PlayState.CONTINUE;
        }

        String anim = getActionAnim();
        if (!anim.isEmpty()) {
            String key = anim + "#" + getActionSeq();
            if (!key.equals(lastClientAnimKey)) {
                lastClientAnimKey = key;
                // 进招使用 1 tick 极速过渡，既保证连招衔接顺滑，又不挤占招式尾帧播放时间
                state.getController().transitionLength(1);
                state.getController().forceAnimationReset();
                // thenPlayAndHold 避免动画先播完 1 tick 时停止控制器导致 GeckoLib 把骨骼向 [0,0,0] 复位拉扯
                state.getController().setAnimation(RawAnimation.begin().thenPlayAndHold(anim));
            }
            return PlayState.CONTINUE;
        }

        lastClientAnimKey = "";
        // 不调用 walk / run 动画：非出招间隙统一维持待机架势，所有位移由方向垫步、大闪与招式突进承担
        state.getController().transitionLength(2);
        return state.setAndContinue(RawAnimation.begin().thenLoop(getPhase() == 2 ? "idle_p2" : "idle_p1"));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return animCache;
    }
}

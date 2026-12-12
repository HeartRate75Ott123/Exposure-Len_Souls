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
import net.neoforged.neoforge.network.PacketDistributor;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 文镜·机誓·秘法·a面的残响 — 三阶段高机动体术/几何弹幕/重装构造体 Boss。
 * <p>
 * <ul>
 *   <li>第一阶段（100%~70%）：秘仪校律（中距离枪斗游击 + Z 字三连闪 + 钩锁越顶反制 + 速构无人机 + 轨道炮/符文预警）</li>
 *   <li>第二阶段（70%~35%）：相位猎群（幽灵流光狼群同调瞬步 + 花瓣双螺旋长弹幕 + 折线追踪光矢 + 正弦波幕墙）</li>
 *   <li>第三阶段（35%~0%）：超频构筑（磁浮半身重装构造体 + 矩阵斩舰炮 + 六翼天网 + 狼群相位齐射 + &lt;15% 坠星终结技）</li>
 * </ul>
 */
public class WenJingEntity extends Monster implements GeoEntity {

    public static final int CONSTRUCT_HIDDEN = 0;
    public static final int CONSTRUCT_ASSEMBLING = 1;
    public static final int CONSTRUCT_ACTIVE = 2;
    public static final int CONSTRUCT_WINGS_DEPLOYED = 3;

    public static final int DEATH_FADE_START_TICKS = 36;
    public static final int DEATH_TOTAL_TICKS = 56;
    public static final float PHASE_2_THRESHOLD = 0.70F;
    public static final float PHASE_3_THRESHOLD = 0.35F;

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
    private static final EntityDataAccessor<Integer> DATA_GRAPPLE_TARGET_ID =
            SynchedEntityData.defineId(WenJingEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_VAULTING =
            SynchedEntityData.defineId(WenJingEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_TRANSITIONING =
            SynchedEntityData.defineId(WenJingEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Optional<UUID>> DATA_BOSS_BAR_ID =
            SynchedEntityData.defineId(WenJingEntity.class, EntityDataSerializers.OPTIONAL_UUID);

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private final ServerBossEvent bossEvent;
    private final WenJingActionManager actionManager;

    private int actionNonceCounter = 0;
    private int lastClientAnimNonce = -1;
    private String lastClientAnimName = "";
    private int lastClientConstructNonce = -1;
    private String lastClientConstructAnim = "";

    // 残影延迟模仿补射队列（0.8s = 16 ticks 后向原方向补射低伤青蓝光弹）
    private record DelayedAfterimageShot(Vec3 origin, Vec3 dir, long fireGameTime, float damage) {}
    private final List<DelayedAfterimageShot> pendingAfterimageShots = new ArrayList<>();

    // 长弹幕反制窗口追踪（一/二阶段 3 台供能无人机全破；三阶段 6 台浮游翼破 3 台）
    @Nullable
    private UUID activeChannelBarrageUuid;
    private int activeChannelRequiredBreaks = 0;
    private int activeChannelBrokenCount = 0;
    private boolean barrageShieldReduction = false;
    private boolean p3OpenerDone = false;
    private boolean meteorUnlockedUsed = false;

    // 远程消耗/贴身时长统计（驱动情境感知 AI 选招）
    private int targetKitingTicks = 0;
    private int targetCloseTicks = 0;
    private int phaseTransitionLockTicks = 0;

    // 季沧癸同规格严格单调转阶段防护 & 抗 /kill 锁血标志（永不回退、不重置早期阶段）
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
                .add(Attributes.MOVEMENT_SPEED, 0.36D)
                .add(Attributes.ATTACK_DAMAGE, 10.0D)
                .add(Attributes.ARMOR, 12.0D)
                .add(Attributes.ARMOR_TOUGHNESS, 6.0D)
                .add(Attributes.FOLLOW_RANGE, 56.0D)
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
        builder.define(DATA_GRAPPLE_TARGET_ID, -1);
        builder.define(DATA_VAULTING, false);
        builder.define(DATA_TRANSITIONING, false);
        builder.define(DATA_BOSS_BAR_ID, Optional.empty());
    }

    // ------------------------------------------------------------------
    //  状态存取
    // ------------------------------------------------------------------

    public int getPhase() { return entityData.get(DATA_PHASE); }
    /** 严格单调阶段推进：永不回退或重置早期阶段。 */
    public void setPhase(int phase) {
        int target = Mth.clamp(phase, 1, 3);
        if (target <= getPhase()) return;
        entityData.set(DATA_PHASE, target);
        if (target >= 2) enteredPhase2 = true;
        if (target >= 3) enteredPhase3 = true;
    }

    public boolean isTransitioning() { return entityData.get(DATA_TRANSITIONING); }
    public void setTransitioning(boolean transitioning) { entityData.set(DATA_TRANSITIONING, transitioning); }

    private void setHealthInternal(float hp) {
        this.allowInternalSetHealth = true;
        try {
            super.setHealth(hp);
        } finally {
            this.allowInternalSetHealth = false;
        }
    }

    private float getPhase2FloorHp() {
        return Math.max(1.0F, getMaxHealth() * PHASE_2_THRESHOLD);
    }

    private float getPhase3FloorHp() {
        return Math.max(1.0F, getMaxHealth() * PHASE_3_THRESHOLD);
    }

    private void beginPhase2Transition() {
        if (enteredPhase2) return;
        enteredPhase2 = true;
        setPhase(2);
        setTransitioning(true);
        phaseTransitionLockTicks = 40;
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
        phaseTransitionLockTicks = 60;
        entityData.set(DATA_OVERLOAD_TICKS, 0);
        clearChannelBarrage();
        setHealthInternal(Math.max(getHealth(), getPhase3FloorHp()));
        actionManager.forceStartAction("phase_3_transition", getTarget());
    }

    public int getConstructState() { return entityData.get(DATA_CONSTRUCT_STATE); }
    public void setConstructState(int state) { entityData.set(DATA_CONSTRUCT_STATE, state); }

    public int getOverloadTicks() { return entityData.get(DATA_OVERLOAD_TICKS); }
    public boolean isOverloaded() { return getOverloadTicks() > 0; }

    public boolean isShieldActive() { return entityData.get(DATA_SHIELD_ACTIVE); }
    public int getGrappleTargetId() { return entityData.get(DATA_GRAPPLE_TARGET_ID); }
    public void setGrappleTargetId(int id) { entityData.set(DATA_GRAPPLE_TARGET_ID, id); }
    public boolean isVaulting() { return entityData.get(DATA_VAULTING); }
    public void setVaulting(boolean v) { entityData.set(DATA_VAULTING, v); }
    @Nullable
    public UUID getBossBarId() { return entityData.get(DATA_BOSS_BAR_ID).orElse(null); }

    public String getActiveActionAnim() { return entityData.get(DATA_ACTION_ANIM); }
    public int getActiveActionNonce() { return entityData.get(DATA_ACTION_NONCE); }

    public void setActiveAction(String animName) {
        actionNonceCounter++;
        entityData.set(DATA_ACTION_ANIM, animName);
        entityData.set(DATA_ACTION_NONCE, actionNonceCounter);
    }

    public void clearActiveAction() {
        entityData.set(DATA_ACTION_ANIM, "");
    }

    public int getTargetKitingTicks() { return targetKitingTicks; }
    public int getTargetCloseTicks() { return targetCloseTicks; }
    public boolean isP3OpenerDone() { return p3OpenerDone; }
    public void markP3OpenerDone() { this.p3OpenerDone = true; }
    public boolean isMeteorUnlockedUsed() { return meteorUnlockedUsed; }
    public void markMeteorUsed() { this.meteorUnlockedUsed = true; }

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

    /** 供能无人机或三阶段六翼被玩家击毁时的回调：达到门槛立即打断长弹幕并进入 4 秒过载硬直！ */
    public void onSupportUnitDestroyed(int variant) {
        if (level().isClientSide || !isAlive()) return;
        if (activeChannelRequiredBreaks <= 0) return;
        if (variant != WenJingDroneEntity.VARIANT_ENERGY_NODE && variant != WenJingDroneEntity.VARIANT_SIX_WING) return;

        activeChannelBrokenCount++;
        if (activeChannelBrokenCount >= activeChannelRequiredBreaks) {
            triggerOverloadStun(80); // 4.0 秒过载瘫痪窗口！
        }
    }

    public void triggerOverloadStun(int ticks) {
        if (!(level() instanceof ServerLevel sl) || isTransitioning()) return;
        // 打断当前长弹幕实体
        if (activeChannelBarrageUuid != null) {
            Entity e = sl.getEntity(activeChannelBarrageUuid);
            if (e instanceof WenJingBarrageEntity barrage) {
                barrage.interruptAndClear();
            }
        }
        // 清理残余的供能节点或六翼
        for (WenJingDroneEntity d : sl.getEntitiesOfClass(WenJingDroneEntity.class, getBoundingBox().inflate(48.0D))) {
            if (d.getVariant() == WenJingDroneEntity.VARIANT_ENERGY_NODE || d.getVariant() == WenJingDroneEntity.VARIANT_SIX_WING) {
                d.discard();
            }
        }
        clearChannelBarrage();
        actionManager.interruptCurrent();
        entityData.set(DATA_OVERLOAD_TICKS, ticks);
        setActiveAction("overload_stun");
        if (getPhase() >= 3) {
            setConstructState(CONSTRUCT_ACTIVE);
        }
        broadcastVfx(sl, WenJingVfxKind.OVERLOAD_SPARKS, position().add(0, 1.4, 0), Vec3.ZERO, 1.8F, 0xFFD426, 24, 0);
        broadcastVfx(sl, WenJingVfxKind.CAMERA_SHAKE, position(), Vec3.ZERO, 1.0F, 0, 10, 0);
        broadcastSound(sl, position(), WenJingSounds.OVERLOAD_BREAK.getId().getPath());
    }

    /** 触发全部存活幽灵流光狼同调瞬步至玩家侧翼重新包夹。 */
    public void syncBlinkPhantomWolves(LivingEntity target) {
        if (!(level() instanceof ServerLevel sl)) return;
        for (PhantomWolfEntity wolf : sl.getEntitiesOfClass(PhantomWolfEntity.class, getBoundingBox().inflate(42.0D))) {
            if (wolf.isAlive()) {
                wolf.syncBlinkAround(target);
            }
        }
    }

    // ------------------------------------------------------------------
    //  每 Tick 战斗循环
    // ------------------------------------------------------------------

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;
        ServerLevel sl = (ServerLevel) level();

        updateBossBar();
        if (!isAlive()) return;

        // 1. 处理残影 0.8s 延迟补射队列
        long gt = sl.getGameTime();
        Iterator<DelayedAfterimageShot> shotIt = pendingAfterimageShots.iterator();
        while (shotIt.hasNext()) {
            DelayedAfterimageShot shot = shotIt.next();
            if (gt >= shot.fireGameTime) {
                shotIt.remove();
                WenJingBoltEntity.spawn(sl, this, shot.origin, shot.dir.scale(1.55D),
                        WenJingBoltEntity.KIND_AFTERIMAGE, shot.damage, 0x00F0FF, false, 0.12F);
                broadcastVfx(sl, WenJingVfxKind.GUN_MUZZLE_TRACER, shot.origin, shot.origin.add(shot.dir.scale(10.0)),
                        0.75F, 0x00F0FF, 6, 0);
                broadcastSound(sl, shot.origin, WenJingSounds.PISTOL_SHOT.getId().getPath());
            }
        }

        // 2. 更新护盾发生器 / 弹幕减伤状态同步
        boolean hasShieldDrone = !sl.getEntitiesOfClass(WenJingDroneEntity.class, getBoundingBox().inflate(28.0D),
                d -> d.isAlive() && d.getVariant() == WenJingDroneEntity.VARIANT_SHIELD).isEmpty();
        entityData.set(DATA_SHIELD_ACTIVE, hasShieldDrone || barrageShieldReduction);

        // 3. 过载瘫痪倒计时 & LenSouls 韧性破防兼容（转阶段无敌期间不可被打断）
        if (phaseTransitionLockTicks > 0) phaseTransitionLockTicks--;
        if (isTransitioning() && !actionManager.isBusy() && phaseTransitionLockTicks <= 0) {
            setTransitioning(false);
        }
        int ov = getOverloadTicks();
        if (ov > 0 && !isTransitioning()) {
            entityData.set(DATA_OVERLOAD_TICKS, ov - 1);
            setDeltaMovement(0, getDeltaMovement().y * 0.5, 0);
            if (ov % 8 == 0) {
                broadcastVfx(sl, WenJingVfxKind.OVERLOAD_SPARKS, position().add(0, 1.5, 0), Vec3.ZERO, 0.85F, 0x00F0FF, 8, 0);
            }
            if (ov == 1) {
                clearActiveAction();
            }
            return;
        }
        if (!isTransitioning() && StunPauseHelper.isStunPaused(this)) {
            actionManager.interruptCurrent();
            return;
        }

        // 4. 阶段自动检查（70% 入二阶段，35% 入三阶段；严格单调且带无敌转场防护）
        float hpRatio = getHealth() / Math.max(1.0F, getMaxHealth());
        if (!enteredPhase2 && hpRatio <= PHASE_2_THRESHOLD + 0.001F) {
            beginPhase2Transition();
            return;
        }
        if (enteredPhase2 && !enteredPhase3 && !isTransitioning() && hpRatio <= PHASE_3_THRESHOLD + 0.001F) {
            beginPhase3Transition();
            return;
        }

        // 5. 索敌与战局态势统计
        LivingEntity target = getTarget();
        if (target == null || !target.isAlive() || distanceToSqr(target) > 56.0D * 56.0D) {
            Player nearest = sl.getNearestPlayer(this, 48.0D);
            if (nearest != null && !nearest.isCreative() && !nearest.isSpectator()) {
                setTarget(nearest);
                target = nearest;
            }
        }
        if (target != null && target.isAlive()) {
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
        }

        // 6. 招式调度引擎步进
        actionManager.tick(target);

        // 7. 空闲期战术走位（P1/P2 中距离游击；P3 构造体缓慢悬浮压迫）
        if (!actionManager.isBusy() && target != null && target.isAlive()) {
            faceEntity(target, 18.0F);
            double dist = distanceTo(target);
            if (getPhase() < 3) {
                if (dist > 12.0D) {
                    getNavigation().moveTo(target, 1.20D);
                } else if (dist < 4.5D) {
                    // 保持优雅中距离游击
                    Vec3 away = position().subtract(target.position());
                    Vec3 dir = away.horizontalDistanceSqr() > 1e-4 ? new Vec3(away.x, 0, away.z).normalize() : Vec3.ZERO;
                    getNavigation().moveTo(getX() + dir.x * 5.0D, getY(), getZ() + dir.z * 5.0D, 1.10D);
                } else {
                    // 侧向环绕滑步
                    Vec3 toT = target.position().subtract(position());
                    Vec3 strafe = new Vec3(-toT.z, 0, toT.x).normalize().scale((tickCount / 40) % 2 == 0 ? 4.0D : -4.0D);
                    getNavigation().moveTo(getX() + strafe.x, getY(), getZ() + strafe.z, 1.05D);
                }
            } else {
                // 三阶段重装构造体缓慢悬浮压迫
                if (dist > 14.0D) {
                    getNavigation().moveTo(target, 0.85D);
                } else {
                    getNavigation().stop();
                }
            }
        }
    }

    public void faceEntity(Entity target, float maxTurnDeg) {
        double dx = target.getX() - getX();
        double dz = target.getZ() - getZ();
        float desired = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
        float next = Mth.approachDegrees(getYRot(), desired, maxTurnDeg);
        setYRot(next);
        yBodyRot = next;
        yHeadRot = next;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        // 转阶段过场期间绝对无敌（对齐季沧癸规格：免疫一切伤害，含 /kill 与穿透伤害！）
        if (isTransitioning()) {
            return true;
        }
        return super.isInvulnerableTo(source);
    }

    @Override
    public void setHealth(float health) {
        if (level() != null && !level().isClientSide && !allowInternalSetHealth) {
            // 转阶段无敌期间禁止外部扣血
            if (isTransitioning() && health < getHealth()) {
                return;
            }
            float maxHp = getMaxHealth();
            if (maxHp > 0.0F) {
                if (!enteredPhase2) {
                    float floor2 = getPhase2FloorHp();
                    if (health < floor2) {
                        setHealthInternal(floor2);
                        beginPhase2Transition();
                        return;
                    }
                } else if (!enteredPhase3) {
                    float floor3 = getPhase3FloorHp();
                    if (health < floor3) {
                        setHealthInternal(floor3);
                        beginPhase3Transition();
                        return;
                    }
                }
            }
        }
        super.setHealth(health);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.getEntity() instanceof PhantomWolfEntity || source.getEntity() instanceof WenJingDroneEntity) {
            return false;
        }
        // 转阶段无敌防护（免疫一切伤害，包括 /kill！）
        if (isTransitioning()) {
            return false;
        }
        // 抗 /kill 与超高爆发秒杀防跳阶段：一阶段最多扣至 70% 并立刻触发二阶段无敌转场；二阶段最多扣至 35% 并触发三阶段无敌转场！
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
        // 过载瘫痪窗口：承受 1.35x 额外爆发伤害！
        if (isOverloaded()) {
            amount *= 1.35F;
        } else if (barrageShieldReduction) {
            amount *= 0.50F; // 六翼天网 50% 减伤护盾
        } else if (isShieldActive()) {
            amount *= 0.70F; // 护盾发生器 30% 减伤
        }
        return super.hurt(source, amount);
    }

    @Override
    public void die(DamageSource cause) {
        setTransitioning(false);
        super.die(cause);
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
        }
        bossEvent.setProgress(getHealth() / Math.max(1.0F, getMaxHealth()));
    }

    @Override
    public boolean isPushable() {
        return !isVaulting() && super.isPushable();
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        return false; // 高机动推进器免疫摔落伤害
    }

    @Override
    protected void tickDeath() {
        this.deathTime++;
        if (this.deathTime == 1 && !level().isClientSide) {
            actionManager.interruptCurrent();
            setConstructState(CONSTRUCT_HIDDEN);
            setActiveAction("death");
            if (level() instanceof ServerLevel sl) {
                for (WenJingBarrageEntity b : sl.getEntitiesOfClass(WenJingBarrageEntity.class, getBoundingBox().inflate(64.0D))) {
                    b.interruptAndClear();
                }
                for (WenJingDroneEntity d : sl.getEntitiesOfClass(WenJingDroneEntity.class, getBoundingBox().inflate(64.0D))) {
                    d.discard();
                }
                for (PhantomWolfEntity w : sl.getEntitiesOfClass(PhantomWolfEntity.class, getBoundingBox().inflate(64.0D))) {
                    w.discard();
                }
            }
        }
        if (this.deathTime >= DEATH_TOTAL_TICKS && !level().isClientSide) {
            this.remove(RemovalReason.KILLED);
        }
    }

    public float getDeathCorpseAlpha(float partialTick) {
        if (deathTime < DEATH_FADE_START_TICKS) return 1.0F;
        float t = (deathTime + partialTick - DEATH_FADE_START_TICKS) / (float) (DEATH_TOTAL_TICKS - DEATH_FADE_START_TICKS);
        return Mth.clamp(1.0F - t, 0.0F, 1.0F);
    }

    // ------------------------------------------------------------------
    //  Boss 血条
    // ------------------------------------------------------------------

    private void updateBossBar() {
        bossEvent.setProgress(getHealth() / Math.max(1.0F, getMaxHealth()));
        int p = getPhase();
        if (isOverloaded()) {
            bossEvent.setColor(BossEvent.BossBarColor.RED);
        } else {
            bossEvent.setColor(p == 3 ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.BLUE);
        }
        // 纯净生物名，不拼接青色 [] 阶段后缀（对齐季沧癸规格，由专属 GLSL 血条呈现阶段与过载态）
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
    //  GeckoLib 4 双隔离轨道控制器（人形主轨 + 构造体独立轨，零骨骼打架）
    // ------------------------------------------------------------------

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // 1. 主人形动画轨（统一处理移动/待机/体术覆写/过载/死亡，自动区分 P1/P2 与 P3 构造体驾驶态，0穿模无骨骼冲突）
        controllers.add(new AnimationController<>(this, "main_controller", 2, state -> {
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
            if (state.isMoving() || getDeltaMovement().horizontalDistanceSqr() > 0.004D) {
                return state.setAndContinue(RawAnimation.begin().thenLoop("move_hover"));
            }
            return state.setAndContinue(RawAnimation.begin().thenLoop("idle_p1"));
        }));

        // 2. 三阶段重装构造体独立轨（仅操作 construct_root 子树，与主轨动作实时联动：斩舰炮横扫/星盘施法/过载垂落/六翼部署）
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
            } else {
                // CONSTRUCT_ACTIVE: 同步响应三阶段专属招式与过载硬直！
                if (isOverloaded() || "overload_stun".equals(act)) {
                    clip = "construct_overload";
                } else if ("p3_sweeping_cannon".equals(act)) {
                    clip = "construct_sweeping_cannon";
                    looping = false;
                } else if ("summon_cast".equals(act)) {
                    clip = "construct_cast";
                    looping = false;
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
    //  通用网络特效/音效广播与防卡墙安全定位工具
    // ------------------------------------------------------------------

    public static void broadcastVfx(ServerLevel sl, WenJingVfxKind kind, Vec3 pos, Vec3 endPos,
                                    float scale, int color, int durationTicks, int extraInt) {
        WenJingVfxPayload payload = new WenJingVfxPayload(kind, pos, endPos, scale, color, durationTicks, extraInt);
        PacketDistributor.sendToPlayersNear(sl, null, pos.x, pos.y, pos.z, 96.0D, payload);
    }

    private static final String[] SOUND_INDEX = {
            "wen_jing.pistol_shot", "wen_jing.charged_execution", "wen_jing.grapple_fire", "wen_jing.grapple_hit",
            "wen_jing.thruster_sonic", "wen_jing.holo_construct", "wen_jing.railgun_charge", "wen_jing.railgun_fire",
            "wen_jing.construct_assemble", "wen_jing.matrix_cannon_sweep", "wen_jing.overload_break",
            "wen_jing.book_flip", "wen_jing.petal_barrage_cast", "wen_jing.lance_charge", "wen_jing.lance_redirect",
            "wen_jing.wolf_summon", "wen_jing.wolf_lunge", "wen_jing.rune_telegraph", "wen_jing.rune_erupt",
            "wen_jing.danger_lock_ding", "wen_jing.blink_step", "wen_jing.meteor_dive", "wen_jing.meteor_impact",
            "wen_jing.phase_shift"
    };

    public static String soundPathByIndex(int idx) {
        return (idx >= 0 && idx < SOUND_INDEX.length) ? SOUND_INDEX[idx] : SOUND_INDEX[0];
    }

    public static void broadcastSound(ServerLevel sl, Vec3 pos, String soundPath) {
        int idx = 0;
        for (int i = 0; i < SOUND_INDEX.length; i++) {
            if (SOUND_INDEX[i].equals(soundPath)) {
                idx = i;
                break;
            }
        }
        broadcastVfx(sl, WenJingVfxKind.CLIENT_SOUND, pos, Vec3.ZERO, 1.0F, 0, 1, idx);
    }

    /** 水平射线检测防卡墙 + 向下探测安全地表吸附 Y 轴（供钩锁飞跃与瞬步共用）。 */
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
        // 向下探测地表（最多 6 格），避免悬空坠崖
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

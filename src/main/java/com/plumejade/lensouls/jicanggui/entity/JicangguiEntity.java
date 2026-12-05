package com.plumejade.lensouls.jicanggui.entity;

import com.plumejade.lensouls.jicanggui.combat.BossActionManager;
import com.plumejade.lensouls.jicanggui.combat.GrabController;
import com.plumejade.lensouls.jicanggui.combat.HitboxHelper;
import com.plumejade.lensouls.jicanggui.network.BossVfxPayload;
import com.plumejade.lensouls.jicanggui.network.TelegraphZonePayload;
import com.plumejade.lensouls.jicanggui.network.VfxKind;
import net.minecraft.core.BlockPos;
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
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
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
import java.util.Map;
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
    private int neutralStrafeDir = 1;
    private int neutralStrafeTimer;
    private int lastCrimsonPattern = -1;
    private String lastClientAnimKey = "";
    private String lastLocomotionAnim = "";
    private int nextTelegraphZoneId = 1;
    private final Map<Integer, TelegraphGroup> trackedTelegraphs = new HashMap<>();

    public JicangguiEntity(EntityType<? extends JicangguiEntity> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        this.xpReward = 800;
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
    public void setPhase(int phase) { entityData.set(DATA_PHASE, Mth.clamp(phase, 1, 2)); }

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

    public GrabController getGrabController() { return grabController; }
    public BossActionManager getActionManager() { return actionManager; }
    public UUID getBossBarId() { return bossEvent.getId(); }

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
        super.tick();
        if (level().isClientSide) return;

        // 同步 Boss 血条名称与进度
        bossEvent.setName(this.getDisplayName());
        bossEvent.setProgress(this.getHealth() / this.getMaxHealth());

        if (!isAlive()) {
            grabController.releaseGrab();
            return;
        }

        // 投技逐帧同步与防卡死检查
        grabController.tick();

        // 转阶段检查（50% HP 强锁血无敌触发）
        if (!transitionedToP2 && !isTransitioning() && getHealth() <= getMaxHealth() * PHASE_2_THRESHOLD) {
            beginPhaseTransition();
        }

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

        // 统计战局态势（二阶段耗时、目标风筝/贴脸时长、近期受击衰减）
        if (getPhase() == 2 && !isTransitioning()) {
            phase2ElapsedTicks++;
        }
        if (target != null && target.isAlive()) {
            double d = distanceTo(target);
            if (d > 8.5D) {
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

        // 非出招、非转阶段期间：远距疾冲逼近，中近距喘息期带压迫感侧步对峙，避免呆板站桩
        if (!actionManager.isBusy() && !isTransitioning() && target != null) {
            double dist = distanceTo(target);
            getLookControl().setLookAt(target, 32.0F, 32.0F);
            double chaseSpeed = getPhase() == 2 ? 1.38D : 1.24D;

            if (--neutralStrafeTimer <= 0) {
                neutralStrafeTimer = 24 + getRandom().nextInt(26);
                neutralStrafeDir = getRandom().nextBoolean() ? 1 : -1;
            }

            boolean inStalkWindow = actionManager.getRecoveryTicks() > 2 && dist <= 7.2D;
            if (inStalkWindow) {
                getNavigation().stop();
                // 保持面向玩家并侧步压迫走位
                double dx = target.getX() - getX();
                double dz = target.getZ() - getZ();
                float desired = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0D);
                float delta = Mth.wrapDegrees(desired - yBodyRot);
                float nextYaw = yBodyRot + Mth.clamp(delta, -18.0F, 18.0F);
                setYRot(nextYaw);
                yBodyRot = nextYaw;
                yHeadRot = nextYaw;

                float fwd = dist < 2.5D ? -0.22F : (dist > 4.6D ? 0.36F : 0.12F);
                float strafe = neutralStrafeDir * (getPhase() == 2 ? 0.52F : 0.42F);
                getMoveControl().strafe(fwd, strafe);
            } else if (dist > 2.6D) {
                getNavigation().moveTo(target, chaseSpeed);
            } else {
                getNavigation().stop();
            }
        } else {
            getNavigation().stop();
            setZza(0.0F);
            setXxa(0.0F);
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
        transitionedToP2 = true;
        setTransitioning(true);
        setHealth(getMaxHealth() * PHASE_2_THRESHOLD);
        grabController.releaseGrab();
        actionManager.resetCooldowns();
        actionManager.forceStartAction("phase_trans_1_to_2", getTarget());
    }

    public void finishPhaseTransition() {
        setPhase(2);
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
    public boolean hurt(DamageSource source, float amount) {
        if (isTransitioning()) {
            return false; // 转阶段无敌演出
        }
        if (amount <= 0.0F) return false;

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

        // 剑脊格挡减伤
        float actual = amount * (1.0F - guardReduction);

        // 锁血防一击跳过二阶段演出
        float floorHp = getMaxHealth() * PHASE_2_THRESHOLD;
        if (!transitionedToP2 && getHealth() - actual <= floorHp) {
            actual = Math.max(0.0F, getHealth() - floorHp);
            boolean res = actual > 0.0F ? super.hurt(source, actual) : true;
            setHealth(floorHp);
            beginPhaseTransition();
            return res;
        }
        return super.hurt(source, actual);
    }

    @Override
    public void die(DamageSource damageSource) {
        grabController.releaseGrab();
        actionManager.interruptCurrent();
        setSwordTrailActive(false);
        setActiveAction("death", 0);
        super.die(damageSource);
    }

    @Override
    public void remove(RemovalReason reason) {
        grabController.releaseGrab();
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
        bossEvent.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bossEvent.removePlayer(player);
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
        tag.putInt("JcgPhase", getPhase());
        tag.putBoolean("JcgTransP2", transitionedToP2);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("JcgPhase")) setPhase(tag.getInt("JcgPhase"));
        transitionedToP2 = tag.getBoolean("JcgTransP2");
    }

    // ------------------------------------------------------------------
    //  GeckoLib 4 统一单控制器（避免双控制器争抢骨骼与动作结束瞬间触发回零复位抖动）
    // ------------------------------------------------------------------

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main_controller", 2, this::mainAnimPredicate));
    }

    private PlayState mainAnimPredicate(AnimationState<JicangguiEntity> state) {
        String anim = getActionAnim();
        if (!anim.isEmpty()) {
            lastLocomotionAnim = "";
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
        if (!isAlive()) {
            lastLocomotionAnim = "";
            state.getController().transitionLength(2);
            return state.setAndContinue(RawAnimation.begin().thenPlayAndHold("death"));
        }

        // 待机 / 走 / 跑使用 4 tick 平滑过渡 + 滞回阈值，杜绝 idle ↔ walk ↔ run 临界抖动与单帧闪烁
        state.getController().transitionLength(4);
        int phase = getPhase();
        double dx = getX() - xo;
        double dz = getZ() - zo;
        double speedSq = Math.max(dx * dx + dz * dz, getDeltaMovement().horizontalDistanceSqr());
        float limbSpeed = this.walkAnimation.speed();

        boolean wasMoving = "walk_p1".equals(lastLocomotionAnim)
                || "run_p1".equals(lastLocomotionAnim)
                || "run_p2".equals(lastLocomotionAnim);
        boolean moving = wasMoving
                ? (state.isMoving() || limbSpeed > 0.025F || speedSq > 0.0008D)
                : (state.isMoving() || limbSpeed > 0.06F || speedSq > 0.0025D);

        String targetLoco;
        if (moving) {
            if (phase == 2) {
                targetLoco = "run_p2";
            } else {
                boolean wasRunning = "run_p1".equals(lastLocomotionAnim);
                boolean running = wasRunning
                        ? (limbSpeed > 0.22F || speedSq > 0.012D)
                        : (limbSpeed > 0.36F || speedSq > 0.028D);
                targetLoco = running ? "run_p1" : "walk_p1";
            }
        } else {
            targetLoco = phase == 2 ? "idle_p2" : "idle_p1";
        }
        lastLocomotionAnim = targetLoco;
        return state.setAndContinue(RawAnimation.begin().thenLoop(targetLoco));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return animCache;
    }
}

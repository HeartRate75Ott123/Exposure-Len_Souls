package com.plumejade.lensouls.wenjing.entity;

import com.plumejade.lensouls.wenjing.network.WenJingVfxKind;
import com.plumejade.lensouls.wenjing.registry.WenJingEntities;
import com.plumejade.lensouls.wenjing.registry.WenJingSounds;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * 生物改造：3A 级幽灵流光狼（Iris 光影全兼容 + 出生/寿命/击杀全息消融动画 + 扑咬 2.5% 吸血虹吸 + 错峰协同包抄）。
 */
public class PhantomWolfEntity extends PathfinderMob {

    public static final int STATE_STALK = 0;
    public static final int STATE_CHARGE = 1;
    public static final int STATE_LUNGE = 2;
    public static final int STATE_DESPAWNING = 3;

    public static final int SPAWN_ANIM_TICKS = 24;
    public static final int DESPAWN_ANIM_TICKS = 10;
    public static final int DEATH_DISSOLVE_TICKS = 12;

    private static final EntityDataAccessor<Integer> DATA_STATE =
            SynchedEntityData.defineId(PhantomWolfEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_ENHANCED =
            SynchedEntityData.defineId(PhantomWolfEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_LIFE_TICKS =
            SynchedEntityData.defineId(PhantomWolfEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_MAX_LIFE =
            SynchedEntityData.defineId(PhantomWolfEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_AERIAL =
            SynchedEntityData.defineId(PhantomWolfEntity.class, EntityDataSerializers.BOOLEAN);

    @Nullable
    private UUID ownerUuid;
    public UUID mirageOwnerId() { return ownerUuid; }
    private int lifeTicks = 0;
    private int maxLifeTicks = 340;
    private int stateTicks = 0;
    private int attackCooldown = 14;
    private int packSlot = 0;
    private int nextNavTick = 0;
    private int aerialHysteresisTicks = 0;
    private double flankAngleOffset = 0.0D;
    private Vec3 lungeDir = Vec3.ZERO;
    private boolean hitDealtThisLunge = false;

    public PhantomWolfEntity(EntityType<? extends PhantomWolfEntity> type, Level level) {
        super(type, level);
        this.xpReward = 0;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 22.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.44D)
                .add(Attributes.ATTACK_DAMAGE, 7.0D)
                .add(Attributes.FOLLOW_RANGE, 48.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.35D);
    }

    public static PhantomWolfEntity spawn(ServerLevel level, WenJingEntity owner, @Nullable LivingEntity target,
                                          Vec3 pos, double flankAngleRad, boolean enhanced) {
        return spawn(level, owner, target, pos, flankAngleRad, enhanced, 0);
    }

    public static PhantomWolfEntity spawn(ServerLevel level, WenJingEntity owner, @Nullable LivingEntity target,
                                          Vec3 pos, double flankAngleRad, boolean enhanced, int packSlot) {
        PhantomWolfEntity wolf = new PhantomWolfEntity(WenJingEntities.PHANTOM_WOLF.get(), level);
        wolf.setPos(pos);
        wolf.ownerUuid = owner.getUUID();
        wolf.flankAngleOffset = flankAngleRad;
        wolf.packSlot = packSlot;
        wolf.entityData.set(DATA_ENHANCED, enhanced);
        wolf.entityData.set(DATA_MAX_LIFE, wolf.maxLifeTicks);
        wolf.attackCooldown = Math.max(SPAWN_ANIM_TICKS, 16 + packSlot * 8);
        if (enhanced) {
            wolf.getAttribute(Attributes.MAX_HEALTH).setBaseValue(16.0D);
            wolf.setHealth(16.0F);
            wolf.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.50D);
        }
        if (target != null) {
            wolf.setTarget(target);
            float initYaw = (float) (Mth.atan2(target.getZ() - pos.z, target.getX() - pos.x) * Mth.RAD_TO_DEG) - 90.0F;
            wolf.setYRot(initYaw);
            wolf.yBodyRot = initYaw;
            wolf.yHeadRot = initYaw;
        }
        boolean aerialSpawn = owner.isAerialChaseMode()
                || (target != null && WenJingEntity.probeAirGap(level, target.getX(), target.getY(), target.getZ()) > 2.2D);
        if (aerialSpawn) {
            wolf.setAerialState(true);
            wolf.aerialHysteresisTicks = 24;
        }
        level.addFreshEntity(wolf);
        int summonRgb = enhanced ? 0xD946EF : 0x9B4DFF;
        WenJingEntity.broadcastVfx(level, WenJingVfxKind.WOLF_SUMMON_SPIRIT, pos.add(0, 0.25, 0), Vec3.ZERO,
                enhanced ? 1.12F : 1.00F, summonRgb, SPAWN_ANIM_TICKS, enhanced ? 1 : 0);
        return wolf;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_STATE, STATE_STALK);
        builder.define(DATA_ENHANCED, false);
        builder.define(DATA_LIFE_TICKS, 0);
        builder.define(DATA_MAX_LIFE, 340);
        builder.define(DATA_AERIAL, false);
    }

    public int getWolfState() { return entityData.get(DATA_STATE); }
    public boolean isEnhanced() { return entityData.get(DATA_ENHANCED); }
    public boolean isAerialMode() { return entityData.get(DATA_AERIAL); }
    public int getPackSlot() { return packSlot; }

    private void setAerialState(boolean aerial) {
        if (entityData.get(DATA_AERIAL) != aerial) {
            entityData.set(DATA_AERIAL, aerial);
        }
        if (isNoGravity() != aerial) {
            setNoGravity(aerial);
        }
        if (aerial) {
            getNavigation().stop();
        }
    }

    private double aerialYOffset() {
        return switch (packSlot % 4) {
            case 0 -> 0.45D;
            case 1 -> 1.35D;
            case 2 -> -0.55D;
            default -> 0.95D;
        };
    }

    private boolean updateAerialMode(ServerLevel sl, @Nullable WenJingEntity owner, LivingEntity target) {
        double targetGap = WenJingEntity.probeAirGap(sl, target.getX(), target.getY(), target.getZ());
        boolean wantAerial = (owner != null && owner.isAerialChaseMode())
                || targetGap > 2.2D
                || (target.getY() - getY() > 3.2D && targetGap > 1.2D);
        if (wantAerial) {
            aerialHysteresisTicks = 24;
            setAerialState(true);
        } else {
            if (aerialHysteresisTicks > 0) {
                aerialHysteresisTicks--;
            }
            if (aerialHysteresisTicks == 0) {
                setAerialState(false);
            }
        }
        return isAerialMode();
    }

    /**
     * 计算着色器 Progress：
     * - 出生 0..24t（1.20s）：[-1 -> 0] 自下而上缓出全息扫描实体化；
     * - 正常期：0.0；
     * - 寿命消散末 10t 或击杀 12t：[0 -> 1] 自下而上全息消融溶解！
     */
    public float getHoloAnimProgress(float partialTick) {
        if (!isAlive() || deathTime > 0) {
            return Mth.clamp((deathTime + partialTick) / (float) DEATH_DISSOLVE_TICKS, 0.0F, 1.0F);
        }
        float lt = entityData.get(DATA_LIFE_TICKS) + partialTick;
        int maxL = Math.max(20, entityData.get(DATA_MAX_LIFE));
        if (lt < SPAWN_ANIM_TICKS) {
            float raw = Mth.clamp(lt / (float) SPAWN_ANIM_TICKS, 0.0F, 1.0F);
            return -(1.0F - raw);
        }
        int despawnStart = maxL - DESPAWN_ANIM_TICKS;
        if (lt >= despawnStart) {
            return Mth.clamp((lt - despawnStart) / (float) DESPAWN_ANIM_TICKS, 0.0F, 1.0F);
        }
        return 0.0F;
    }

    public void syncBlinkAround(LivingEntity target) {
        if (!(level() instanceof ServerLevel sl) || !isAlive()) return;
        int curState = getWolfState();
        // 消散态、出生凝形前半段以及正在高速扑咬中的狼不打断拽飞
        if (curState == STATE_DESPAWNING || curState == STATE_LUNGE || lifeTicks < SPAWN_ANIM_TICKS - 6) return;
        Vec3 oldPos = position();
        double ang = Math.atan2(oldPos.z - target.getZ(), oldPos.x - target.getX()) + (Math.PI * 0.65D) + flankAngleOffset * 0.35D;
        WenJingEntity owner = resolveOwner();
        boolean aerial = isAerialMode()
                || (owner != null && owner.isAerialChaseMode())
                || WenJingEntity.probeAirGap(sl, target.getX(), target.getY(), target.getZ()) > 2.2D;
        Vec3 dest;
        if (aerial) {
            double dist = 4.4D + (packSlot % 2) * 1.4D;
            Vec3 rawAir = new Vec3(
                    target.getX() + Math.cos(ang) * dist,
                    target.getY() + aerialYOffset(),
                    target.getZ() + Math.sin(ang) * dist);
            dest = WenJingEntity.findSafeAirPos(sl, target.position(), rawAir, 1.2D);
            if (dest.distanceToSqr(target.position()) < 2.25D && owner != null && owner.isAlive()) {
                dest = WenJingEntity.findSafeAirPos(sl, owner.position(),
                        owner.position().add(Math.cos(ang) * 3.0D, aerialYOffset(), Math.sin(ang) * 3.0D), 1.2D);
            }
            setAerialState(true);
            aerialHysteresisTicks = 24;
        } else {
            double dist = 4.2D + (packSlot % 2) * 1.4D;
            dest = WenJingEntity.findSafeGroundPos(sl, target.position(),
                    new Vec3(target.getX() + Math.cos(ang) * dist, target.getY(), target.getZ() + Math.sin(ang) * dist));
        }
        int wolfRgb = isEnhanced() ? 0xD946EF : 0x9B4DFF;
        WenJingEntity.broadcastVfx(sl, WenJingVfxKind.WOLF_DASH_BURST, oldPos.add(0, 0.45, 0),
                dest.add(0, 0.45, 0), 0.85F, wolfRgb, 10, isEnhanced() ? 1 : 0);
        this.teleportTo(dest.x, dest.y, dest.z);
        float faceYaw = (float) (Mth.atan2(target.getZ() - dest.z, target.getX() - dest.x) * Mth.RAD_TO_DEG) - 90.0F;
        this.setYRot(faceYaw);
        this.yBodyRot = faceYaw;
        this.yHeadRot = faceYaw;
        this.setDeltaMovement(Vec3.ZERO);
        this.hurtMarked = true;
        this.entityData.set(DATA_STATE, STATE_STALK);
        this.stateTicks = 0;
        this.attackCooldown = 6 + packSlot * 6;
    }

    @Override
    protected void tickDeath() {
        this.deathTime++;
        setDeltaMovement(0.0D, 0.035D, 0.0D);
        if (!level().isClientSide && level() instanceof ServerLevel sl) {
            if (this.deathTime == 1) {
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.BOLT_HIT_SPARK, position().add(0, 0.5, 0),
                        Vec3.ZERO, 1.15F, isEnhanced() ? 0xD946EF : 0x9B4DFF, 10, 3);
            }
            if (this.deathTime >= DEATH_DISSOLVE_TICKS) {
                this.remove(RemovalReason.KILLED);
            }
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;

        lifeTicks++;
        entityData.set(DATA_LIFE_TICKS, lifeTicks);

        // 寿命末 10t（0.50s）：停止攻击轻盈上浮并走全息消融溶解动画，绝不凭空瞬间消失！
        if (lifeTicks >= maxLifeTicks - DESPAWN_ANIM_TICKS) {
            if (getWolfState() != STATE_DESPAWNING) {
                entityData.set(DATA_STATE, STATE_DESPAWNING);
                getNavigation().stop();
                setNoGravity(true);
            }
            setDeltaMovement(0.0D, 0.045D, 0.0D);
            hurtMarked = true;
            if (lifeTicks % 3 == 0 && level() instanceof ServerLevel sl) {
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.GRAZE_SPARK, position().add(0, 0.45, 0),
                        Vec3.ZERO, 0.55F, isEnhanced() ? 0xD946EF : 0x9B4DFF, 6, 0);
            }
            if (lifeTicks >= maxLifeTicks) {
                discard();
            }
            return;
        }

        LivingEntity target = getTarget();
        if (target == null || !target.isAlive()) {
            target = level().getNearestPlayer(this, 44.0D);
            setTarget(target);
        }
        if (target == null) {
            // 脱战时若仍处踏空态，平滑减速并退出无重力回落，防止惯性飘出视野
            if (isAerialMode()) {
                if (aerialHysteresisTicks > 0) aerialHysteresisTicks--;
                setDeltaMovement(getDeltaMovement().scale(0.80D));
                hurtMarked = true;
                if (aerialHysteresisTicks == 0) {
                    setAerialState(false);
                }
            }
            return;
        }

        WenJingEntity owner = resolveOwner();
        boolean aerial = (level() instanceof ServerLevel sl) && updateAerialMode(sl, owner, target);

        int state = getWolfState();
        stateTicks++;

        double dx = target.getX() - getX();
        double dz = target.getZ() - getZ();
        float aimYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;

        if (state == STATE_STALK) {
            if (attackCooldown > 0) attackCooldown--;
            // 召唤全息淡入前半段原地凝形对敌，待身躯基本显影后再启动包抄寻路（空中态轻盈踏空悬停不坠落）
            if (lifeTicks < SPAWN_ANIM_TICKS - 6) {
                getNavigation().stop();
                if (aerial) {
                    setDeltaMovement(0.0D, Math.sin(lifeTicks * 0.25D) * 0.02D, 0.0D);
                    hurtMarked = true;
                } else {
                    setDeltaMovement(0.0D, getDeltaMovement().y, 0.0D);
                }
                setYRot(aimYaw);
                yBodyRot = aimYaw;
                return;
            }
            double distSq = distanceToSqr(target);

            if (aerial) {
                // 空战相位踏空：距离过远或高差过大时主动三维折跃补位，近中距平滑 3D 侧翼包抄追击
                if ((distSq > 121.0D || Math.abs(target.getY() - getY()) > 5.5D) && lifeTicks % 18 == 0) {
                    syncBlinkAround(target);
                    return;
                }
                double baseAng = Math.atan2(getZ() - target.getZ(), getX() - target.getX());
                double desiredAng = baseAng + Mth.clamp(Mth.wrapDegrees((float) Math.toDegrees(flankAngleOffset)) * Mth.DEG_TO_RAD, -0.45D, 0.45D);
                double desiredR = 4.4D;
                Vec3 goal = new Vec3(
                        target.getX() + Math.cos(desiredAng) * desiredR,
                        target.getY() + aerialYOffset(),
                        target.getZ() + Math.sin(desiredAng) * desiredR);
                Vec3 toGoal = goal.subtract(position());
                double goalDist = toGoal.length();
                double chaseSpd = isEnhanced() ? 0.56D : 0.46D;
                Vec3 desiredVel = goalDist > 0.35D
                        ? toGoal.normalize().scale(Math.min(chaseSpd, Math.max(0.16D, goalDist * 0.28D)))
                        : Vec3.ZERO;
                if (horizontalCollision) {
                    desiredVel = desiredVel.add(0.0D, 0.24D, 0.0D);
                }
                Vec3 nextVel = getDeltaMovement().lerp(desiredVel, 0.34D);
                setDeltaMovement(nextVel);
                hurtMarked = true;
            } else {
                if (distSq > 225.0D && lifeTicks % 20 == 0) {
                    syncBlinkAround(target);
                    return;
                }

                if (lifeTicks >= nextNavTick) {
                    nextNavTick = lifeTicks + 6;
                    double baseAng = Math.atan2(getZ() - target.getZ(), getX() - target.getX());
                    double desiredAng = baseAng + Mth.clamp(Mth.wrapDegrees((float) Math.toDegrees(flankAngleOffset)) * Mth.DEG_TO_RAD, -0.42D, 0.42D);
                    double desiredR = 4.2D;
                    double tx = target.getX() + Math.cos(desiredAng) * desiredR;
                    double tz = target.getZ() + Math.sin(desiredAng) * desiredR;
                    getNavigation().moveTo(tx, target.getY(), tz, isEnhanced() ? 1.40D : 1.22D);
                }
            }
            setYRot(aimYaw);
            yBodyRot = aimYaw;

            double chargeRangeSq = aerial ? 121.0D : 90.0D;
            if (attackCooldown <= 0 && distSq < chargeRangeSq) {
                entityData.set(DATA_STATE, STATE_CHARGE);
                stateTicks = 0;
                getNavigation().stop();
                if (distSq < 4.5D) {
                    Vec3 away = position().subtract(target.position());
                    Vec3 h = away.horizontalDistanceSqr() > 1e-4 ? new Vec3(away.x, 0, away.z).normalize() : Vec3.ZERO;
                    setDeltaMovement(h.x * 0.45D, aerial ? 0.16D : 0.22D, h.z * 0.45D);
                    hurtMarked = true;
                } else {
                    setDeltaMovement(Vec3.ZERO);
                    if (aerial) hurtMarked = true;
                }
            }
        } else if (state == STATE_CHARGE) {
            setYRot(aimYaw);
            yBodyRot = aimYaw;
            if (aerial) {
                setDeltaMovement(stateTicks > 3 ? getDeltaMovement().scale(0.45D) : getDeltaMovement().scale(0.75D));
                hurtMarked = true;
            } else if (stateTicks > 3) {
                setDeltaMovement(0, getDeltaMovement().y * 0.5, 0);
            }
            if (stateTicks >= 10) {
                Vec3 realVel = (owner != null) ? owner.getTrackedTargetVel() : target.getDeltaMovement();
                double leadScale = aerial ? (isEnhanced() ? 5.2D : 4.6D) : 4.2D;
                Vec3 pred = target.position().add(0, target.getBbHeight() * 0.55D, 0).add(realVel.scale(leadScale));
                Vec3 dir = pred.subtract(position().add(0, 0.4, 0));
                lungeDir = dir.lengthSqr() > 1e-4 ? dir.normalize() : new Vec3(-Mth.sin(aimYaw * Mth.DEG_TO_RAD), 0, Mth.cos(aimYaw * Mth.DEG_TO_RAD));
                if (lungeDir.horizontalDistanceSqr() > 1e-4) {
                    float lungeYaw = (float) (Mth.atan2(lungeDir.z, lungeDir.x) * Mth.RAD_TO_DEG) - 90.0F;
                    setYRot(lungeYaw);
                    yBodyRot = lungeYaw;
                }
                entityData.set(DATA_STATE, STATE_LUNGE);
                stateTicks = 0;
                hitDealtThisLunge = false;
                if (level() instanceof ServerLevel sl) {
                    int dashRgb = isEnhanced() ? 0xD946EF : 0x9B4DFF;
                    WenJingEntity.broadcastVfx(sl, WenJingVfxKind.WOLF_DASH_BURST, position().add(0, 0.5, 0),
                            position().add(lungeDir.scale(aerial ? 6.2D : 4.8D)), isEnhanced() ? 1.12F : 1.0F, dashRgb, 10, isEnhanced() ? 1 : 0);
                    WenJingEntity.broadcastSound(sl, position(), WenJingSounds.WOLF_LUNGE.getId().getPath(),
                            0.96F + (packSlot % 3) * 0.08F, 0.95F);
                }
            }
        } else if (state == STATE_LUNGE) {
            if (lungeDir.horizontalDistanceSqr() > 1e-4) {
                float lungeYaw = (float) (Mth.atan2(lungeDir.z, lungeDir.x) * Mth.RAD_TO_DEG) - 90.0F;
                setYRot(lungeYaw);
                yBodyRot = lungeYaw;
            }
            if (aerial) {
                double spd = isEnhanced() ? 1.48D : 1.28D;
                setDeltaMovement(lungeDir.x * spd, lungeDir.y * spd, lungeDir.z * spd);
            } else {
                double spd = isEnhanced() ? 1.32D : 1.12D;
                setDeltaMovement(lungeDir.x * spd, Math.max(-0.15D, lungeDir.y * 0.45D + 0.05D), lungeDir.z * spd);
            }
            hurtMarked = true;

            int lungeDuration = aerial ? 10 : 8;
            if (!hitDealtThisLunge) {
                AABB hitBox = getBoundingBox().inflate(aerial ? 0.75D : 0.58D);
                List<LivingEntity> victims = level().getEntitiesOfClass(LivingEntity.class, hitBox,
                        e -> e.isAlive() && !e.isSpectator() && (e instanceof Player || e == getTarget()));
                for (LivingEntity v : victims) {
                    if (v instanceof WenJingEntity || v instanceof PhantomWolfEntity || v instanceof WenJingDroneEntity) continue;
                    boolean dealt = v.hurt(level().damageSources().mobAttack(this), isEnhanced() ? 8.5F : 6.5F);
                    v.push(lungeDir.x * 0.38D, aerial ? lungeDir.y * 0.25D : 0.18D, lungeDir.z * 0.38D);
                    v.hurtMarked = true;
                    hitDealtThisLunge = true;
                    // 命中后最多再滑行 2t 即收招，既保留穿扑惯性又防止空战飞过头十几格
                    stateTicks = Math.max(stateTicks, lungeDuration - 2);
                    if (level() instanceof ServerLevel sl) {
                        Vec3 hitPos = v.position().add(0, 0.9, 0);
                        WenJingEntity.broadcastVfx(sl, WenJingVfxKind.BOLT_HIT_SPARK, hitPos, Vec3.ZERO,
                                0.95F, isEnhanced() ? 0xD946EF : 0x9B4DFF, 7, 0);
                        // 幽灵狼扑咬命中附带 2.5% 最大生命值能源虹吸回血！
                        if (dealt && owner != null && owner.isAlive()) {
                            owner.onAttackHitTarget();
                            owner.onLifestealHit(0.025F, hitPos);
                        }
                    }
                    break;
                }
            }
            boolean collidedBlock = stateTicks >= 2 && (horizontalCollision || (aerial && verticalCollision));
            if (stateTicks >= lungeDuration || collidedBlock) {
                entityData.set(DATA_STATE, STATE_STALK);
                stateTicks = 0;
                attackCooldown = (isEnhanced() ? 20 : 28) + (packSlot % 2) * 6;
                setDeltaMovement(getDeltaMovement().scale(aerial ? 0.18D : 0.22D));
                hurtMarked = true;
            }
        }
    }

    @Nullable
    private WenJingEntity resolveOwner() {
        if (ownerUuid != null && level() instanceof ServerLevel sl) {
            Entity e = sl.getEntity(ownerUuid);
            if (e instanceof WenJingEntity wj) return wj;
        }
        return null;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.getEntity() instanceof WenJingEntity || source.getEntity() instanceof PhantomWolfEntity || source.getEntity() instanceof WenJingDroneEntity) {
            return false;
        }
        return super.hurt(source, amount);
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) { return false; }

    @Override
    public boolean isAlliedTo(Entity entity) {
        return entity instanceof WenJingEntity || entity instanceof PhantomWolfEntity || entity instanceof WenJingDroneEntity;
    }
}

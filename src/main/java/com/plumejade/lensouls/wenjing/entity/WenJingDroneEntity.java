package com.plumejade.lensouls.wenjing.entity;

import com.plumejade.lensouls.wenjing.network.WenJingVfxKind;
import com.plumejade.lensouls.wenjing.registry.WenJingEntities;
import com.plumejade.lensouls.wenjing.registry.WenJingSounds;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.IEntityWithComplexSpawn;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * 独立可受击浮游构筑单位（速度平滑推进零顿挫 + 3D 俯仰追踪真枪口对齐 + 60/144fps 丝滑瞄准）：
 * <ul>
 *   <li>{@link #VARIANT_PRISM}：棱镜狙击炮台（3D 俯仰咬敌 + 枪口真实对齐 + 20t 蓄力末 5t 锁死 + 专属狙击激光）</li>
 *   <li>{@link #VARIANT_SHIELD}：护盾发生器（供能束直连护盾；击破触发 0.45s 蜂巢崩解 + 破盾音 + 15 点反噬真伤）</li>
 *   <li>{@link #VARIANT_ENERGY_NODE}：长弹幕供能节点（输电弧；每破 1 台震碎半径 8.5 格弹幕，3 台全破 4s 过载）</li>
 *   <li>{@link #VARIANT_SIX_WING}：三阶段【六翼天网】浮游刃（六边形金网 + 奇偶翼 3D 俯冲交叉刃雨；破 3 翼瓦解过载）</li>
 * </ul>
 */
public class WenJingDroneEntity extends Mob implements GeoEntity, IEntityWithComplexSpawn {

    public static final int VARIANT_PRISM = 0;
    public static final int VARIANT_SHIELD = 1;
    public static final int VARIANT_ENERGY_NODE = 2;
    public static final int VARIANT_SIX_WING = 3;

    public static final int AIM_IDLE = 0;
    public static final int AIM_CHARGING = 1;
    public static final int AIM_FIRING = 2;

    public static final int PRISM_CHARGE_TICKS = 20;
    public static final int PRISM_LOCK_WINDOW = 5;
    public static final int DECONSTRUCT_TICKS = 24;

    private static final RawAnimation ANIM_PRISM =
            RawAnimation.begin().thenPlay("morph_to_prism").thenLoop("idle_prism");
    private static final RawAnimation ANIM_SHIELD =
            RawAnimation.begin().thenPlay("morph_to_shield").thenLoop("idle_shield");
    private static final RawAnimation ANIM_NODE =
            RawAnimation.begin().thenPlay("morph_to_node").thenLoop("idle_node");
    private static final RawAnimation ANIM_WING =
            RawAnimation.begin().thenPlay("morph_to_wing").thenLoop("idle_wing");

    private static final EntityDataAccessor<Integer> DATA_VARIANT =
            SynchedEntityData.defineId(WenJingDroneEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_OWNER_ID =
            SynchedEntityData.defineId(WenJingDroneEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_AIM_STATE =
            SynchedEntityData.defineId(WenJingDroneEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_CHARGE_TICK =
            SynchedEntityData.defineId(WenJingDroneEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_AIM_TARGET_ID =
            SynchedEntityData.defineId(WenJingDroneEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_AIM_PITCH =
            SynchedEntityData.defineId(WenJingDroneEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_LOCK_X =
            SynchedEntityData.defineId(WenJingDroneEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_LOCK_Y =
            SynchedEntityData.defineId(WenJingDroneEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_LOCK_Z =
            SynchedEntityData.defineId(WenJingDroneEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_WING_INDEX =
            SynchedEntityData.defineId(WenJingDroneEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_DECONSTRUCT_TICK =
            SynchedEntityData.defineId(WenJingDroneEntity.class, EntityDataSerializers.INT);

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

    @Nullable
    private UUID ownerUuid;
    public UUID mirageOwnerId() { return ownerUuid; }
    private Vec3 anchorPos = Vec3.ZERO;
    private double orbitAngle = 0.0D;
    private double orbitRadius = 3.2D;
    private double orbitHeight = 2.6D;
    private int lifeTicks = 0;
    private int maxLifeTicks = 260;
    private int fireTimer = 24;
    private int chargeTick = 0;
    private Vec3 lockedAimPos = Vec3.ZERO;
    private boolean countedAsDestroyed = false;

    private int lastAnimVariant = Integer.MIN_VALUE;
    public float clientSmoothPitchRad = 0.0F;
    public float clientBankRollRad = 0.0F;

    public WenJingDroneEntity(EntityType<? extends WenJingDroneEntity> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
        this.noPhysics = true;
        this.xpReward = 0;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 24.0D)
                .add(Attributes.ARMOR, 2.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D);
    }

    public static WenJingDroneEntity spawn(ServerLevel level, WenJingEntity owner, int variant,
                                           Vec3 pos, double orbitAngle, int maxLifeTicks) {
        return spawn(level, owner, variant, pos, orbitAngle, maxLifeTicks, -1);
    }

    public static WenJingDroneEntity spawn(ServerLevel level, WenJingEntity owner, int variant,
                                           Vec3 pos, double orbitAngle, int maxLifeTicks, int wingIndex) {
        WenJingDroneEntity d = new WenJingDroneEntity(WenJingEntities.DRONE.get(), level);
        d.setPos(pos);
        d.anchorPos = pos;
        d.ownerUuid = owner.getUUID();
        d.orbitAngle = orbitAngle;
        d.maxLifeTicks = maxLifeTicks;
        d.fireTimer = 18 + level.random.nextInt(14);
        d.entityData.set(DATA_VARIANT, variant);
        d.entityData.set(DATA_OWNER_ID, owner.getId());
        d.entityData.set(DATA_WING_INDEX, wingIndex);

        double hp = switch (variant) {
            case VARIANT_SHIELD -> 30.0D;
            case VARIANT_ENERGY_NODE -> 20.0D;
            case VARIANT_SIX_WING -> 18.0D;
            default -> 24.0D;
        };
        d.getAttribute(Attributes.MAX_HEALTH).setBaseValue(hp);
        d.setHealth((float) hp);
        level.addFreshEntity(d);
        // 传入 owner.getId() 作为 extraInt，让全息层析打印特效能从文镜典籍/星盘拉出投影引导束！
        WenJingEntity.broadcastVfx(level, WenJingVfxKind.HOLO_WIREFRAME_BUILD, pos, owner.position().add(0, 1.35, 0),
                1.0F, 0x00DCFF, 14, owner.getId());
        return d;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_VARIANT, VARIANT_PRISM);
        builder.define(DATA_OWNER_ID, -1);
        builder.define(DATA_AIM_STATE, AIM_IDLE);
        builder.define(DATA_CHARGE_TICK, 0);
        builder.define(DATA_AIM_TARGET_ID, -1);
        builder.define(DATA_AIM_PITCH, 0.0F);
        builder.define(DATA_LOCK_X, 0.0F);
        builder.define(DATA_LOCK_Y, 0.0F);
        builder.define(DATA_LOCK_Z, 0.0F);
        builder.define(DATA_WING_INDEX, -1);
        builder.define(DATA_DECONSTRUCT_TICK, 0);
    }

    public int getVariant() { return entityData.get(DATA_VARIANT); }
    public int getOwnerEntityId() { return entityData.get(DATA_OWNER_ID); }
    public int getAimState() { return entityData.get(DATA_AIM_STATE); }
    public int getChargeTick() { return entityData.get(DATA_CHARGE_TICK); }
    public int getAimTargetId() { return entityData.get(DATA_AIM_TARGET_ID); }
    public float getAimPitchDeg() { return entityData.get(DATA_AIM_PITCH); }
    public float getChargeProgress() { return Mth.clamp(getChargeTick() / (float) PRISM_CHARGE_TICKS, 0.0F, 1.0F); }
    public int getWingIndex() { return entityData.get(DATA_WING_INDEX); }
    public boolean isPrismLocked() { return getChargeTick() > PRISM_CHARGE_TICKS - PRISM_LOCK_WINDOW; }
    public int getDeconstructTick() { return entityData.get(DATA_DECONSTRUCT_TICK); }
    public boolean isDeconstructing() { return getDeconstructTick() > 0; }

    public float getDeconstructProgress(float partialTick) {
        int dt = getDeconstructTick();
        if (dt <= 0) return 0.0F;
        return Mth.clamp((dt - 1.0F + partialTick) / (float) DECONSTRUCT_TICKS, 0.0F, 1.0F);
    }

    @Override
    public void writeSpawnData(RegistryFriendlyByteBuf buffer) {
        buffer.writeVarInt(getVariant());
        buffer.writeVarInt(getOwnerEntityId());
        buffer.writeVarInt(getWingIndex());
        buffer.writeVarInt(getDeconstructTick());
    }

    @Override
    public void readSpawnData(RegistryFriendlyByteBuf additionalData) {
        int variant = additionalData.readVarInt();
        int ownerId = additionalData.readVarInt();
        int wingIdx = additionalData.readVarInt();
        int decTick = additionalData.readVarInt();
        entityData.set(DATA_VARIANT, variant);
        entityData.set(DATA_OWNER_ID, ownerId);
        entityData.set(DATA_WING_INDEX, wingIdx);
        entityData.set(DATA_DECONSTRUCT_TICK, decTick);
    }

    /** 启动平滑全息解除构筑淡出（24t / 1.20s），幂等安全，取代突兀的瞬间 discard()。 */
    public void beginDeconstruct() {
        if (level().isClientSide || isRemoved() || !isAlive() || isDeconstructing()) return;
        entityData.set(DATA_DECONSTRUCT_TICK, 1);
        chargeTick = 0;
        syncAim(AIM_IDLE, 0, -1, Vec3.ZERO);
        if (level() instanceof ServerLevel sl) {
            int col = (getVariant() == VARIANT_SHIELD || getVariant() == VARIANT_SIX_WING) ? 0xFFD426 : 0x00DCFF;
            WenJingEntity.broadcastVfx(sl, WenJingVfxKind.HOLO_DECONSTRUCT, position(), Vec3.ZERO,
                    1.0F, col, DECONSTRUCT_TICKS, getId());
            WenJingEntity.broadcastSound(sl, position(), WenJingSounds.HOLO_CONSTRUCT.getId().getPath(), 1.32F, 0.55F);
        }
    }

    public Vec3 getLockedAimPos() {
        return new Vec3(entityData.get(DATA_LOCK_X), entityData.get(DATA_LOCK_Y), entityData.get(DATA_LOCK_Z));
    }

    /**
     * 双端共享的真实 3D 旋转枪口世界坐标（精确对齐 prism_barrel 几何前端 pivot [0, 12, -4] -> z=-15 即前伸 0.94 格、高度 0.78 格）。
     */
    public Vec3 getPrismMuzzlePos(float partialTick) {
        Vec3 base = getPosition(partialTick).add(0.0D, 0.75D, 0.0D);
        float yawDeg = Mth.rotLerp(partialTick, yBodyRotO, yBodyRot);
        float yawRad = yawDeg * Mth.DEG_TO_RAD;
        float pitchRad = Mth.clamp(getAimPitchDeg(), -55.0F, 55.0F) * Mth.DEG_TO_RAD;
        // MC 实体正前方为 (-sin(yaw), 0, cos(yaw))，俯仰向下为正 pitchRad -> y 下降
        double cosP = Math.cos(pitchRad);
        double fx = -Math.sin(yawRad) * cosP;
        double fy = -Math.sin(pitchRad);
        double fz = Math.cos(yawRad) * cosP;
        return base.add(fx * 0.94D, fy * 0.94D, fz * 0.94D);
    }

    private void syncAim(int state, int tick, int targetId, Vec3 lockPos) {
        entityData.set(DATA_AIM_STATE, state);
        entityData.set(DATA_CHARGE_TICK, tick);
        entityData.set(DATA_AIM_TARGET_ID, targetId);
        entityData.set(DATA_LOCK_X, (float) lockPos.x);
        entityData.set(DATA_LOCK_Y, (float) lockPos.y);
        entityData.set(DATA_LOCK_Z, (float) lockPos.z);
    }

    public void morphToVariant(int newVariant) {
        if (level().isClientSide || getVariant() == newVariant) return;
        float hpFrac = getHealth() / Math.max(1.0F, getMaxHealth());
        entityData.set(DATA_VARIANT, newVariant);
        chargeTick = 0;
        fireTimer = 22;
        syncAim(AIM_IDLE, 0, -1, Vec3.ZERO);
        double newMaxHp = switch (newVariant) {
            case VARIANT_SHIELD -> 30.0D;
            case VARIANT_ENERGY_NODE -> 20.0D;
            case VARIANT_SIX_WING -> 18.0D;
            default -> 24.0D;
        };
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(newMaxHp);
        setHealth(Math.max(1.0F, (float) (newMaxHp * hpFrac)));
        this.lifeTicks = Math.min(this.lifeTicks, this.maxLifeTicks / 3);
        if (level() instanceof ServerLevel sl) {
            WenJingEntity owner = resolveOwner();
            Vec3 srcPos = owner != null ? owner.position().add(0, 1.35, 0) : position();
            WenJingEntity.broadcastVfx(sl, WenJingVfxKind.HOLO_WIREFRAME_BUILD, position(), srcPos,
                    0.95F, 0x00DCFF, 14, owner != null ? owner.getId() : 0);
            WenJingEntity.broadcastSound(sl, position(), WenJingSounds.HOLO_CONSTRUCT.getId().getPath());
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            return;
        }

        if (isDeconstructing()) {
            int dt = getDeconstructTick();
            Vec3 curV = getDeltaMovement();
            Vec3 drift = new Vec3(curV.x * 0.80D, 0.022D, curV.z * 0.80D);
            setDeltaMovement(drift);
            move(MoverType.SELF, drift);
            // 预留 2 ticks 网络同步余量，确保客户端完整播完 100% 淡出再移除，杜绝尾帧硬切
            if (dt >= DECONSTRUCT_TICKS + 2) {
                discard();
            } else {
                entityData.set(DATA_DECONSTRUCT_TICK, dt + 1);
            }
            return;
        }

        lifeTicks++;
        WenJingEntity owner = resolveOwner();
        if (lifeTicks > maxLifeTicks || owner == null || !owner.isAlive()) {
            beginDeconstruct();
            return;
        }

        ServerLevel sl = (ServerLevel) level();
        int v = getVariant();
        LivingEntity aimTarget = owner.getTarget();

        // 灵活 3D 朝向（水平 32°/t + 真实俯仰角 ±55° 实时同步给模型骨骼与真枪口！）
        if (aimTarget != null && aimTarget.isAlive()) {
            Vec3 lookAt = (v == VARIANT_PRISM && getAimState() == AIM_CHARGING && isPrismLocked())
                    ? lockedAimPos
                    : aimTarget.position().add(0, aimTarget.getBbHeight() * 0.55, 0);
            Vec3 from = position().add(0, 0.75, 0);
            double dx = lookAt.x - from.x;
            double dy = lookAt.y - from.y;
            double dz = lookAt.z - from.z;
            double horiz = Math.hypot(dx, dz);
            float desiredYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
            float desiredPitch = Mth.clamp((float) (-Mth.atan2(dy, Math.max(0.05D, horiz)) * Mth.RAD_TO_DEG), -55.0F, 55.0F);
            float nextYaw = Mth.approachDegrees(getYRot(), desiredYaw, 32.0F);
            float nextPitch = Mth.approach(getAimPitchDeg(), desiredPitch, 18.0F);
            setYRot(nextYaw);
            yBodyRot = nextYaw;
            yHeadRot = nextYaw;
            entityData.set(DATA_AIM_PITCH, nextPitch);
        }

        if (v == VARIANT_SIX_WING) {
            tickSixWing(sl, owner, aimTarget);
        } else {
            // 改用速度平滑推进 + move(SELF)（彻底取代每 tick 硬 setPos 瞬移，让客户端 60/144fps 丝滑插值零顿挫！）
            orbitAngle += (v == VARIANT_ENERGY_NODE ? 0.070D : 0.044D);
            double r = (v == VARIANT_SHIELD) ? 2.6D : (v == VARIANT_PRISM ? 3.8D : orbitRadius);
            double h = (v == VARIANT_PRISM) ? 3.2D : orbitHeight;
            double tx = owner.getX() + Math.cos(orbitAngle) * r;
            double ty = owner.getY() + h + Math.sin(lifeTicks * 0.12D + orbitAngle) * 0.25D;
            double tz = owner.getZ() + Math.sin(orbitAngle) * r;
            Vec3 delta = new Vec3(tx - getX(), ty - getY(), tz - getZ()).scale(0.24D);
            setDeltaMovement(delta);
            move(MoverType.SELF, delta);

            if (v == VARIANT_PRISM) {
                tickPrismSniper(sl, owner, aimTarget);
            }
        }
    }

    private void tickPrismSniper(ServerLevel sl, WenJingEntity owner, @Nullable LivingEntity tgt) {
        if (tgt == null || !tgt.isAlive() || distanceToSqr(tgt) > 44.0D * 44.0D) {
            if (getAimState() != AIM_IDLE) {
                chargeTick = 0;
                syncAim(AIM_IDLE, 0, -1, Vec3.ZERO);
            }
            return;
        }
        int st = getAimState();
        if (st == AIM_IDLE) {
            fireTimer--;
            if (fireTimer <= 0) {
                chargeTick = 1;
                lockedAimPos = tgt.position().add(0, tgt.getBbHeight() * 0.55, 0);
                syncAim(AIM_CHARGING, chargeTick, tgt.getId(), lockedAimPos);
                WenJingEntity.broadcastSound(sl, position(), WenJingSounds.LANCE_CHARGE.getId().getPath(), 1.38F, 0.72F);
            }
        } else if (st == AIM_CHARGING) {
            chargeTick++;
            if (chargeTick <= PRISM_CHARGE_TICKS - PRISM_LOCK_WINDOW) {
                lockedAimPos = tgt.position().add(0, tgt.getBbHeight() * 0.55, 0);
                syncAim(AIM_CHARGING, chargeTick, tgt.getId(), lockedAimPos);
            } else {
                if (chargeTick == PRISM_CHARGE_TICKS - PRISM_LOCK_WINDOW + 1) {
                    // 锁死坐标融入轻微真实速度预判
                    Vec3 tv = owner.getTrackedTargetVel();
                    lockedAimPos = tgt.position().add(0, tgt.getBbHeight() * 0.55, 0).add(tv.scale(2.8D));
                    WenJingEntity.broadcastVfx(sl, WenJingVfxKind.TACTICAL_LOCK_RETICLE, lockedAimPos, Vec3.ZERO,
                            0.85F, 0xFF1E42, 6, 0);
                    WenJingEntity.broadcastSound(sl, lockedAimPos, WenJingSounds.DANGER_LOCK_DING.getId().getPath(), 1.35F, 0.78F);
                }
                syncAim(AIM_CHARGING, chargeTick, -1, lockedAimPos);
            }

            if (chargeTick >= PRISM_CHARGE_TICKS) {
                firePrismSnipeBeam(sl, owner);
                chargeTick = 0;
                fireTimer = 36 + random.nextInt(12);
                syncAim(AIM_FIRING, 0, -1, lockedAimPos);
            }
        } else if (st == AIM_FIRING) {
            chargeTick++;
            if (chargeTick >= 6) {
                chargeTick = 0;
                syncAim(AIM_IDLE, 0, -1, Vec3.ZERO);
            }
        }
    }

    private void firePrismSnipeBeam(ServerLevel sl, WenJingEntity owner) {
        // 100% 对齐 3D 旋转后的真实枪口坐标！
        Vec3 from = getPrismMuzzlePos(1.0F);
        Vec3 rawDir = lockedAimPos.subtract(from);
        if (rawDir.lengthSqr() < 1e-4) return;
        Vec3 dir = rawDir.normalize();
        double maxDist = 44.0D;
        Vec3 end = from.add(dir.scale(maxDist));

        HitResult hit = sl.clip(new ClipContext(from, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        if (hit.getType() == HitResult.Type.BLOCK) {
            end = hit.getLocation();
        }
        double beamLen = from.distanceTo(end);

        AABB box = new AABB(from, end).inflate(0.68D);
        List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class, box,
                e -> e.isAlive() && !e.isSpectator() && isHostileTarget(owner, e));
        for (LivingEntity victim : victims) {
            Vec3 rel = victim.position().add(0, victim.getBbHeight() * 0.5, 0).subtract(from);
            double proj = rel.dot(dir);
            if (proj < 0.0D || proj > beamLen) continue;
            Vec3 closest = from.add(dir.scale(proj));
            if (closest.distanceToSqr(victim.position().add(0, victim.getBbHeight() * 0.5, 0)) <= 0.75D * 0.75D) {
                boolean dealt = victim.hurt(sl.damageSources().mobAttack(owner), 7.5F);
                if (dealt) {
                    owner.onAttackHitTarget();
                }
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.BOLT_HIT_SPARK, closest, Vec3.ZERO, 0.95F, 0x00DCFF, 8, 0);
            }
        }

        WenJingEntity.broadcastVfx(sl, WenJingVfxKind.PRISM_SNIPE_BEAM, from, end, 0.20F, 0x00DCFF, 9, 0);
        WenJingEntity.broadcastVfx(sl, WenJingVfxKind.BOLT_HIT_SPARK, end, Vec3.ZERO, 0.85F, 0x00DCFF, 8, 0);
        WenJingEntity.broadcastSound(sl, from, WenJingSounds.PRISM_SNIPE_FIRE.getId().getPath(), 1.04F, 1.30F);
    }

    private void tickSixWing(ServerLevel sl, WenJingEntity owner, @Nullable LivingEntity tgt) {
        double bob = Math.sin(lifeTicks * 0.14D + orbitAngle) * 0.30D;
        Vec3 delta = new Vec3(anchorPos.x - getX(), (anchorPos.y + bob) - getY(), anchorPos.z - getZ()).scale(0.32D);
        setDeltaMovement(delta);
        move(MoverType.SELF, delta);

        int idx = Math.max(0, getWingIndex());
        boolean evenWing = (idx % 2 == 0);
        int cycle = 36;
        int phase = (lifeTicks + (evenWing ? 0 : cycle / 2)) % cycle;

        if (lifeTicks > 20 && tgt != null && tgt.isAlive()) {
            if (phase == 22) {
                syncAim(AIM_CHARGING, 10, tgt.getId(), tgt.position().add(0, 1.0, 0));
            } else if (phase == 30) {
                syncAim(AIM_IDLE, 0, -1, Vec3.ZERO);
                Vec3 from = position().add(0, 0.45, 0);
                Vec3 pred = tgt.position().add(0, tgt.getBbHeight() * 0.55, 0).add(owner.getTrackedTargetVel().scale(4.0D));
                Vec3 baseDir = pred.subtract(from);
                if (baseDir.lengthSqr() > 1e-4) {
                    Vec3 norm = baseDir.normalize();
                    for (int k = -1; k <= 1; k++) {
                        double spread = Math.toRadians(k * 14.0D);
                        double cs = Math.cos(spread), sn = Math.sin(spread);
                        Vec3 dir = new Vec3(norm.x * cs - norm.z * sn, norm.y, norm.x * sn + norm.z * cs).normalize();
                        WenJingBoltEntity.spawn(sl, owner, from, dir.scale(1.12D),
                                WenJingBoltEntity.KIND_DRONE_LASER, 5.0F, k == 0 ? 0x00DCFF : 0xFFD028, false, 0.10F)
                                .setHoming(tgt, k == 0 ? 3.5F : 5.2F, 14);
                    }
                    WenJingEntity.broadcastSound(sl, from, WenJingSounds.BARRAGE_PETAL_EMIT.getId().getPath(),
                            1.02F + (idx % 3) * 0.10F, 1.20F);
                }
            }
        }
    }

    private boolean isHostileTarget(WenJingEntity owner, LivingEntity candidate) {
        if (candidate == owner || candidate instanceof WenJingEntity || candidate instanceof PhantomWolfEntity || candidate instanceof WenJingDroneEntity) {
            return false;
        }
        return candidate instanceof Player || owner.getTarget() == candidate;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        if (isDeconstructing()) return true;
        return super.isInvulnerableTo(source);
    }

    @Override
    public boolean isPickable() {
        return !isDeconstructing() && super.isPickable();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (isDeconstructing()) return false;
        if (source.getEntity() instanceof WenJingEntity || source.getEntity() instanceof PhantomWolfEntity || source.getEntity() instanceof WenJingDroneEntity) {
            return false;
        }
        boolean ok = super.hurt(source, amount);
        if (ok && level() instanceof ServerLevel sl) {
            WenJingEntity.broadcastVfx(sl, WenJingVfxKind.BOLT_HIT_SPARK, position().add(0, 0.45, 0),
                    Vec3.ZERO, 0.75F, getVariant() == VARIANT_SHIELD ? 0xFFD426 : 0x00DCFF, 6, 0);
        }
        return ok;
    }

    @Override
    public void die(DamageSource cause) {
        super.die(cause);
        if (!level().isClientSide && !countedAsDestroyed) {
            countedAsDestroyed = true;
            ServerLevel sl = (ServerLevel) level();
            int v = getVariant();
            WenJingEntity owner = resolveOwner();

            if (owner != null && owner.isAlive()) {
                if (v == VARIANT_SHIELD) {
                    owner.onShieldDroneDestroyed(position());
                } else {
                    owner.onSupportUnitDestroyed(v, position());
                }
            }

            if (v == VARIANT_ENERGY_NODE || v == VARIANT_SIX_WING) {
                for (WenJingBarrageEntity b : sl.getEntitiesOfClass(WenJingBarrageEntity.class, getBoundingBox().inflate(48.0D))) {
                    b.clearBulletsInRadius(position(), 8.5D);
                }
            }

            WenJingEntity.broadcastVfx(sl, WenJingVfxKind.OVERLOAD_SPARKS, position().add(0, 0.4, 0),
                    Vec3.ZERO, 1.25F, v == VARIANT_SHIELD ? 0xFFD426 : 0x00DCFF, 16, 0);
            WenJingEntity.broadcastSound(sl, position(),
                    v == VARIANT_SHIELD ? WenJingSounds.SHIELD_BREAK.getId().getPath() : WenJingSounds.OVERLOAD_BREAK.getId().getPath(),
                    1.08F, 1.35F);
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

    @Override public boolean isNoGravity() { return true; }
    @Override public boolean isPushable() { return false; }

    @Override
    public boolean isAlliedTo(Entity entity) {
        return entity instanceof WenJingEntity || entity instanceof PhantomWolfEntity || entity instanceof WenJingDroneEntity;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // transitionTickTime = 0：彻底消除开场与切态时从默认 4 形态 Bind Pose 插值闪现糅杂版的问题
        controllers.add(new AnimationController<>(this, "drone_controller", 0, state -> {
            int curVar = getVariant();
            RawAnimation anim = switch (curVar) {
                case VARIANT_SHIELD -> ANIM_SHIELD;
                case VARIANT_ENERGY_NODE -> ANIM_NODE;
                case VARIANT_SIX_WING -> ANIM_WING;
                default -> ANIM_PRISM;
            };
            if (lastAnimVariant == Integer.MIN_VALUE) {
                lastAnimVariant = curVar;
            } else if (curVar != lastAnimVariant) {
                lastAnimVariant = curVar;
                state.getController().forceAnimationReset();
            }
            return state.setAndContinue(anim);
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return geoCache; }
}

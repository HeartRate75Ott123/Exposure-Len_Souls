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
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * 独立可受击浮游构筑单位：
 * <ul>
 *   <li>{@link #VARIANT_PRISM}：棱镜无人机（高空悬停周期发射细激光切割战场）</li>
 *   <li>{@link #VARIANT_SHIELD}：护盾发生器（为文镜提供减伤护盾，需优先点杀）</li>
 *   <li>{@link #VARIANT_ENERGY_NODE}：长弹幕供能无人机（一/二阶段 3 台全破触发 4s 过载硬直）</li>
 *   <li>{@link #VARIANT_SIX_WING}：三阶段【六翼天网】飞离的 6 台浮游翼（击毁任意 3 台即中断天网并触发 4s 瘫痪）</li>
 * </ul>
 */
public class WenJingDroneEntity extends Mob implements GeoEntity {

    public static final int VARIANT_PRISM = 0;
    public static final int VARIANT_SHIELD = 1;
    public static final int VARIANT_ENERGY_NODE = 2;
    public static final int VARIANT_SIX_WING = 3;

    private static final EntityDataAccessor<Integer> DATA_VARIANT =
            SynchedEntityData.defineId(WenJingDroneEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_OWNER_ID =
            SynchedEntityData.defineId(WenJingDroneEntity.class, EntityDataSerializers.INT);

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

    @Nullable
    private UUID ownerUuid;
    private Vec3 anchorPos = Vec3.ZERO;
    private double orbitAngle = 0.0D;
    private double orbitRadius = 3.2D;
    private double orbitHeight = 2.6D;
    private int lifeTicks = 0;
    private int maxLifeTicks = 260;
    private int fireTimer = 25;
    private boolean countedAsDestroyed = false;

    // 客户端形态切换丝滑过渡状态追踪（无需额外同步槽）
    private int lastClientVariant = -1;
    private int clientMorphNonce = 0;
    private int lastPlayedMorphNonce = -1;

    public WenJingDroneEntity(EntityType<? extends WenJingDroneEntity> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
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
        WenJingDroneEntity d = new WenJingDroneEntity(WenJingEntities.DRONE.get(), level);
        d.setPos(pos);
        d.anchorPos = pos;
        d.ownerUuid = owner.getUUID();
        d.orbitAngle = orbitAngle;
        d.maxLifeTicks = maxLifeTicks;
        d.entityData.set(DATA_VARIANT, variant);
        d.entityData.set(DATA_OWNER_ID, owner.getId());

        double hp = switch (variant) {
            case VARIANT_SHIELD -> 30.0D;
            case VARIANT_ENERGY_NODE -> 20.0D;
            case VARIANT_SIX_WING -> 18.0D;
            default -> 24.0D;
        };
        d.getAttribute(Attributes.MAX_HEALTH).setBaseValue(hp);
        d.setHealth((float) hp);
        level.addFreshEntity(d);
        WenJingEntity.broadcastVfx(level, WenJingVfxKind.HOLO_WIREFRAME_BUILD, pos, Vec3.ZERO, 1.0F, 0xFFD426, 16, variant);
        return d;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_VARIANT, VARIANT_PRISM);
        builder.define(DATA_OWNER_ID, -1);
    }

    public int getVariant() {
        return entityData.get(DATA_VARIANT);
    }

    public int getOwnerEntityId() {
        return entityData.get(DATA_OWNER_ID);
    }

    /** 服务端动态丝滑切换无人机形态（触发客户端 0.55s 收拢/展开机械变形过渡与 3D 线框重塑特效）。 */
    public void morphToVariant(int newVariant) {
        if (level().isClientSide || getVariant() == newVariant) return;
        float hpFrac = getHealth() / Math.max(1.0F, getMaxHealth());
        entityData.set(DATA_VARIANT, newVariant);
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
            WenJingEntity.broadcastVfx(sl, WenJingVfxKind.HOLO_WIREFRAME_BUILD, position().add(0, 0.55, 0),
                    Vec3.ZERO, 0.95F, 0xFFD426, 14, newVariant);
            WenJingEntity.broadcastSound(sl, position(), WenJingSounds.HOLO_CONSTRUCT.getId().getPath());
        }
    }

    @Override
    public void tick() {
        super.tick();
        this.setDeltaMovement(Vec3.ZERO);
        if (level().isClientSide) {
            int curVar = getVariant();
            if (curVar != lastClientVariant) {
                lastClientVariant = curVar;
                clientMorphNonce++;
            }
            return;
        }

        lifeTicks++;
        WenJingEntity owner = resolveOwner();
        if (lifeTicks > maxLifeTicks || owner == null || !owner.isAlive()) {
            discard();
            return;
        }

        int v = getVariant();
        LivingEntity aimTarget = owner.getTarget();
        if (aimTarget != null && aimTarget.isAlive()) {
            double dx = aimTarget.getX() - getX();
            double dz = aimTarget.getZ() - getZ();
            float desiredYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
            float nextYaw = Mth.approachDegrees(getYRot(), desiredYaw, 18.0F);
            setYRot(nextYaw);
            yBodyRot = nextYaw;
            yHeadRot = nextYaw;
        }
        if (v == VARIANT_SIX_WING) {
            // 悬停在场地六顶点，轻微上下律动
            double bob = Math.sin(lifeTicks * 0.14D + orbitAngle) * 0.35D;
            setPos(anchorPos.x, anchorPos.y + bob, anchorPos.z);
            // 周期向玩家发射正弦或细光弹补压
            if (lifeTicks > 20 && lifeTicks % 32 == 0) {
                LivingEntity tgt = owner.getTarget();
                if (tgt != null && tgt.isAlive()) {
                    Vec3 aim = tgt.position().add(0, 1.0, 0).subtract(position()).normalize();
                    WenJingBoltEntity.spawn((ServerLevel) level(), owner, position(), aim.scale(0.95D),
                            WenJingBoltEntity.KIND_DRONE_LASER, 5.0F, 0xFFD426, false, 0.10F);
                }
            }
        } else {
            // 环绕文镜身侧悬浮
            orbitAngle += (v == VARIANT_ENERGY_NODE ? 0.075D : 0.045D);
            double r = (v == VARIANT_SHIELD) ? 2.4D : orbitRadius;
            double h = (v == VARIANT_PRISM) ? 3.2D : orbitHeight;
            double tx = owner.getX() + Math.cos(orbitAngle) * r;
            double ty = owner.getY() + h + Math.sin(lifeTicks * 0.12D + orbitAngle) * 0.28D;
            double tz = owner.getZ() + Math.sin(orbitAngle) * r;
            setPos(Mth.lerp(0.25D, getX(), tx), Mth.lerp(0.25D, getY(), ty), Mth.lerp(0.25D, getZ(), tz));

            if (v == VARIANT_PRISM) {
                fireTimer--;
                if (fireTimer <= 0) {
                    fireTimer = 34;
                    LivingEntity tgt = owner.getTarget();
                    if (tgt != null && tgt.isAlive()) {
                        Vec3 from = position().add(0, 0.4, 0);
                        Vec3 to = tgt.position().add(0, tgt.getBbHeight() * 0.55, 0);
                        Vec3 dir = to.subtract(from).normalize();
                        WenJingBoltEntity.spawn((ServerLevel) level(), owner, from, dir.scale(1.35D),
                                WenJingBoltEntity.KIND_DRONE_LASER, 5.5F, 0x00F0FF, false, 0.08F);
                        WenJingEntity.broadcastVfx((ServerLevel) level(), WenJingVfxKind.GUN_MUZZLE_TRACER,
                                from, from.add(dir.scale(Math.min(18.0, from.distanceTo(to)))), 0.7F, 0x00F0FF, 6, 0);
                    }
                }
            }
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.getEntity() instanceof WenJingEntity || source.getEntity() instanceof PhantomWolfEntity || source.getEntity() instanceof WenJingDroneEntity) {
            return false;
        }
        return super.hurt(source, amount);
    }

    @Override
    public void die(DamageSource cause) {
        super.die(cause);
        if (!level().isClientSide && !countedAsDestroyed) {
            countedAsDestroyed = true;
            WenJingEntity owner = resolveOwner();
            if (owner != null && owner.isAlive()) {
                owner.onSupportUnitDestroyed(getVariant());
            }
            if (level() instanceof ServerLevel sl) {
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.OVERLOAD_SPARKS, position().add(0, 0.4, 0),
                        Vec3.ZERO, 1.15F, 0x00F0FF, 16, 0);
                WenJingEntity.broadcastSound(sl, position(), WenJingSounds.OVERLOAD_BREAK.getId().getPath());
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
    public boolean isNoGravity() {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isAlliedTo(Entity entity) {
        return entity instanceof WenJingEntity || entity instanceof PhantomWolfEntity || entity instanceof WenJingDroneEntity;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // 8 tick (0.40s) 平滑骨骼插值 + 专属 morph_to_* 展开变形前导，保证出场与跨形态切换全程丝滑流畅！
        controllers.add(new AnimationController<>(this, "drone_controller", 8, state -> {
            String suffix = switch (getVariant()) {
                case VARIANT_SHIELD -> "shield";
                case VARIANT_ENERGY_NODE -> "node";
                case VARIANT_SIX_WING -> "wing";
                default -> "prism";
            };
            if (clientMorphNonce != lastPlayedMorphNonce) {
                lastPlayedMorphNonce = clientMorphNonce;
                state.getController().forceAnimationReset();
            }
            return state.setAndContinue(RawAnimation.begin()
                    .thenPlay("morph_to_" + suffix)
                    .thenLoop("idle_" + suffix));
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }
}

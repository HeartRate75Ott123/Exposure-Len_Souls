package com.plumejade.lensouls.wenjing.entity;

import com.plumejade.lensouls.wenjing.network.WenJingVfxKind;
import com.plumejade.lensouls.wenjing.registry.WenJingEntities;
import com.plumejade.lensouls.wenjing.registry.WenJingSounds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 延时预警场地判定区实体（贴地季沧癸级高光预警框 + 斩舰炮双轨轰鸣与本地 144fps 无顿挫横扫 + 百分比吸血）。
 */
public class WenJingHazardEntity extends Entity {

    public static final int KIND_RUNE_PILLAR = 0;
    public static final int KIND_RAILGUN_LINE = 1;
    public static final int KIND_SWEEPING_CANNON = 2;
    public static final int KIND_METEOR_SHOCKWAVE = 3;

    @Nullable
    private UUID ownerUuid;
    public UUID mirageOwnerId() { return ownerUuid; }
    private int kind;
    private int delayTicks;
    private int activeTicks;
    private float radius;
    private float length;
    private float yawDeg;
    private float damage;
    private float sweepSpanDeg = 120.0F;
    private double sweepTargetY = 0.0D;
    private double sweepPitchY = 0.0D;
    private boolean erupted = false;
    private boolean aerial = false;
    @Nullable
    private UUID excludedTargetUuid = null;
    private final Set<UUID> meteorHitTargets = new HashSet<>();
    private int lastSweepLifestealTick = -30;

    public WenJingHazardEntity(EntityType<? extends WenJingHazardEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public static WenJingHazardEntity spawnRunePillar(ServerLevel level, WenJingEntity owner, Vec3 pos,
                                                      int delayTicks, float radius, float damage) {
        double gy = WenJingEntity.probeGroundY(level, pos.x, pos.y + 0.5D, pos.z);
        Vec3 gPos = new Vec3(pos.x, gy, pos.z);
        WenJingHazardEntity h = new WenJingHazardEntity(WenJingEntities.HAZARD.get(), level);
        h.setPos(gPos);
        h.ownerUuid = owner.getUUID();
        h.kind = KIND_RUNE_PILLAR;
        h.delayTicks = delayTicks;
        h.activeTicks = 6;
        h.radius = radius;
        h.damage = damage;
        level.addFreshEntity(h);
        // 文镜专属圆形高光预警法阵（extraInt = 0, scale = radius）
        WenJingEntity.broadcastVfx(level, WenJingVfxKind.WENJING_TELEGRAPH, gPos.add(0, 0.08, 0),
                Vec3.ZERO, radius, 0x00DCFF, delayTicks, 0);
        WenJingEntity.broadcastSound(level, gPos, WenJingSounds.RUNE_TELEGRAPH.getId().getPath(), 1.05F, 1.15F);
        return h;
    }

    public static WenJingHazardEntity spawnRailgunLine(ServerLevel level, WenJingEntity owner, Vec3 startPos,
                                                       float yawDeg, float halfWidth, float length,
                                                       int delayTicks, float damage) {
        return spawnRailgunLine(level, owner, startPos, yawDeg, halfWidth, length, delayTicks, damage, false);
    }

    public static WenJingHazardEntity spawnRailgunLine(ServerLevel level, WenJingEntity owner, Vec3 startPos,
                                                       float yawDeg, float halfWidth, float length,
                                                       int delayTicks, float damage, boolean aerial) {
        double gy = WenJingEntity.probeGroundY(level, startPos.x, startPos.y + 0.5D, startPos.z);
        double maxY = level.getMaxBuildHeight() - 4.0D;
        double minY = Math.min(gy, maxY);
        double spawnY = aerial
                ? Mth.clamp(startPos.y, minY, maxY)
                : gy;
        Vec3 gStart = new Vec3(startPos.x, spawnY, startPos.z);
        WenJingHazardEntity h = new WenJingHazardEntity(WenJingEntities.HAZARD.get(), level);
        h.setPos(gStart);
        h.ownerUuid = owner.getUUID();
        h.kind = KIND_RAILGUN_LINE;
        h.yawDeg = yawDeg;
        h.radius = halfWidth;
        h.length = length;
        h.delayTicks = delayTicks;
        h.activeTicks = 10;
        h.damage = damage;
        h.aerial = aerial;
        level.addFreshEntity(h);
        // 文镜专属长条高光预警红毯（空中态抬升与激光同轴并在 endPos.z 传 1.0 渲染 3D 十字红毯）
        WenJingEntity.broadcastVfx(level, WenJingVfxKind.WENJING_TELEGRAPH,
                gStart.add(0, aerial ? 1.05D : 0.08D, 0),
                new Vec3(halfWidth * 2.0D, yawDeg, aerial ? 1.0D : 0.0D), length, 0xFF1E38, delayTicks, 1);
        return h;
    }

    public static WenJingHazardEntity spawnSweepingCannon(ServerLevel level, WenJingEntity owner, Vec3 origin,
                                                          float startYawDeg, float sweepSpanDeg, float length,
                                                          int chargeTicks, int sweepTicks, float damage) {
        double gy = WenJingEntity.probeGroundY(level, origin.x, origin.y + 0.5D, origin.z);
        double airGap = WenJingEntity.probeAirGap(level, origin.x, origin.y, origin.z);
        Vec3 gOrigin = new Vec3(origin.x, gy, origin.z);
        boolean aerialSector = owner.isAerialChaseMode() || airGap > 3.5D;
        Vec3 telegraphOrigin = aerialSector ? origin.add(0.0D, 0.55D, 0.0D) : gOrigin.add(0.0D, 0.08D, 0.0D);
        WenJingHazardEntity h = new WenJingHazardEntity(WenJingEntities.HAZARD.get(), level);
        h.setPos(gOrigin);
        h.ownerUuid = owner.getUUID();
        h.kind = KIND_SWEEPING_CANNON;
        h.yawDeg = startYawDeg;
        h.sweepSpanDeg = sweepSpanDeg;
        h.radius = 2.0F;
        h.length = length;
        h.delayTicks = chargeTicks;
        h.activeTicks = sweepTicks;
        h.damage = damage;
        h.aerial = aerialSector;
        LivingEntity tgt = owner.getTarget();
        Vec3 muzzleRef = owner.position().add(0.0D, 1.65D, 0.0D);
        h.sweepTargetY = (tgt != null && tgt.isAlive()) ? tgt.getY() + 0.90D : gOrigin.y + 0.90D;
        double initHd = (tgt != null && tgt.isAlive())
                ? Math.max(6.0D, Math.hypot(tgt.getX() - muzzleRef.x, tgt.getZ() - muzzleRef.z))
                : 10.0D;
        h.sweepPitchY = Mth.clamp((h.sweepTargetY - muzzleRef.y) / initHd, -0.65D, 0.65D);
        owner.setSweepCannonPitch((float) h.sweepPitchY);
        level.addFreshEntity(h);
        // extraInt = 2：110° 扇形扫射预警红毯（高空战自动抬升至 Boss 同空层，地面战贴地）
        WenJingEntity.broadcastVfx(level, WenJingVfxKind.WENJING_TELEGRAPH, telegraphOrigin,
                new Vec3(startYawDeg, sweepSpanDeg, 0.0D), length, 0xFF1E38, chargeTicks, 2);
        return h;
    }

    public static WenJingHazardEntity spawnMeteorShockwave(ServerLevel level, WenJingEntity owner, Vec3 center,
                                                           float maxRadius, float damage) {
        return spawnMeteorShockwave(level, owner, center, maxRadius, damage, false, null);
    }

    public static WenJingHazardEntity spawnMeteorShockwave(ServerLevel level, WenJingEntity owner, Vec3 center,
                                                           float maxRadius, float damage,
                                                           boolean aerial, @Nullable UUID excludedTargetUuid) {
        WenJingHazardEntity h = new WenJingHazardEntity(WenJingEntities.HAZARD.get(), level);
        h.setPos(center);
        h.ownerUuid = owner.getUUID();
        h.kind = KIND_METEOR_SHOCKWAVE;
        h.delayTicks = 1;
        h.activeTicks = 24;
        h.radius = maxRadius;
        h.damage = damage;
        h.aerial = aerial;
        h.excludedTargetUuid = excludedTargetUuid;
        level.addFreshEntity(h);
        // extraInt = 1：地面坠星砸地炸开双层无损地表假方块；extraInt = 3：无底虚空降级 3D 球形空爆
        WenJingEntity.broadcastVfx(level, WenJingVfxKind.METEOR_SHOCKWAVE, center.add(0, aerial ? 0.5D : 0.15D, 0), Vec3.ZERO,
                maxRadius, 0x00DCFF, 24, aerial ? 3 : 1);
        WenJingEntity.broadcastVfx(level, WenJingVfxKind.CAMERA_SHAKE, center, Vec3.ZERO, 1.5F, 0, 14, 0);
        return h;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;
        ServerLevel sl = (ServerLevel) level();
        LivingEntity owner = resolveOwner();

        if (kind == KIND_SWEEPING_CANNON) {
            if (!(owner instanceof WenJingEntity wj) || !wj.isAlive() || wj.isOverloaded()) {
                if (owner instanceof WenJingEntity wjDead) {
                    wjDead.setSweepCannonPitch(0.0F);
                }
                discard();
                return;
            }
            updateSweepCannonPitch(wj);
        }

        if (tickCount < delayTicks) {
            if (tickCount == delayTicks - 5 && (kind == KIND_RUNE_PILLAR || kind == KIND_RAILGUN_LINE)) {
                Vec3 cuePos = kind == KIND_RUNE_PILLAR
                        ? position().add(0, 0.65, 0)
                        : position().add(-Mth.sin(yawDeg * Mth.DEG_TO_RAD) * (length * 0.5F), 0.95, Mth.cos(yawDeg * Mth.DEG_TO_RAD) * (length * 0.5F));
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.TACTICAL_LOCK_RETICLE, cuePos, Vec3.ZERO,
                        kind == KIND_RUNE_PILLAR ? radius * 0.65F : 1.1F,
                        kind == KIND_RUNE_PILLAR ? 0x00DCFF : 0xFF1E42, 5, 0);
            }
            return;
        }
        int elapsed = tickCount - delayTicks;
        if (elapsed > activeTicks) {
            if (kind == KIND_SWEEPING_CANNON && owner instanceof WenJingEntity wj) {
                wj.setSweepCannonPitch(0.0F);
            }
            discard();
            return;
        }

        switch (kind) {
            case KIND_RUNE_PILLAR -> {
                if (!erupted) {
                    erupted = true;
                    WenJingEntity.broadcastVfx(sl, WenJingVfxKind.RUNE_PILLAR_ERUPT, position(),
                            position().add(0, 9.0, 0), radius, 0x00DCFF, 12, 0);
                    WenJingEntity.broadcastSound(sl, position(), WenJingSounds.RUNE_ERUPT.getId().getPath(), 1.0F, 1.45F);
                    damageCylinder(sl, owner, position(), radius, 8.0D, damage);
                }
            }
            case KIND_RAILGUN_LINE -> {
                float rad = yawDeg * Mth.DEG_TO_RAD;
                Vec3 dir = new Vec3(-Mth.sin(rad), 0, Mth.cos(rad));
                Vec3 start = position().add(0, 1.15, 0);
                Vec3 end = start.add(dir.scale(length));
                if (!erupted) {
                    erupted = true;
                    WenJingEntity.broadcastVfx(sl, WenJingVfxKind.RAILGUN_BEAM, start, end, radius * 1.1F, 0x00DCFF, 14, 0);
                    WenJingEntity.broadcastSound(sl, position(), WenJingSounds.RAILGUN_FIRE.getId().getPath(),
                            0.94F + sl.random.nextFloat() * 0.12F, 1.65F);
                    WenJingEntity.broadcastVfx(sl, WenJingVfxKind.CAMERA_SHAKE, position(), Vec3.ZERO, 0.75F, 0, 8, 0);
                }
                if (elapsed % 3 == 0 && elapsed <= 8) {
                    damageBeamLine(sl, owner, start, dir, length, radius, 2.2D, damage, false);
                }
            }
            case KIND_SWEEPING_CANNON -> {
                int sweepDur = Math.max(1, activeTicks);
                float u = Mth.clamp((float) elapsed / sweepDur, 0.0F, 1.0F);
                float curYaw = yawDeg + sweepSpanDeg * u;
                float rad = curYaw * Mth.DEG_TO_RAD;
                Vec3 beamOrigin = owner != null ? owner.position().add(0, 1.65, 0) : position().add(0, 1.65, 0);
                Vec3 dir = new Vec3(-Mth.sin(rad), sweepPitchY, Mth.cos(rad)).normalize();
                Vec3 beamStart = beamOrigin.add(dir.scale(0.60D));

                if (elapsed == 0) {
                    // 融合母带单轨：重炮爆燃点火 + 平滑压缩持续激光扫射 + 0.85s 熄火泄压余震，避免双轨硬叠过载与掐断
                    WenJingEntity.broadcastSound(sl, beamOrigin, WenJingSounds.MATRIX_CANNON_SWEEP.getId().getPath(), 1.0F, 2.15F);
                    WenJingEntity.broadcastVfx(sl, WenJingVfxKind.CAMERA_SHAKE, beamOrigin, Vec3.ZERO, 1.25F, 0, 18, 0);
                    // 一次性下发客户端本地 144fps 连续横扫参数（extraInt = bossId > 0，endPos = (startYaw, sweepSpanDeg, length)）
                    int bossId = owner != null ? owner.getId() : 1;
                    WenJingEntity.broadcastVfx(sl, WenJingVfxKind.RAILGUN_BEAM,
                            beamOrigin,
                            new Vec3(yawDeg, sweepSpanDeg, length), 1.65F, 0x00DCFF, sweepDur, bossId);
                }
                if (elapsed % 2 == 0) {
                    double hitLen = length;
                    BlockHitResult blockHit = sl.clip(new ClipContext(
                            beamStart, beamStart.add(dir.scale(length)),
                            ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
                    if (blockHit.getType() == HitResult.Type.BLOCK) {
                        hitLen = Math.min(length, blockHit.getLocation().distanceTo(beamStart) + 0.55D);
                    }
                    damageBeamLine3D(sl, owner, beamStart, dir, hitLen, 1.60D, damage, true);
                }
            }
            case KIND_METEOR_SHOCKWAVE -> {
                float u = (float) elapsed / Math.max(1, activeTicks);
                double ringR = Math.max(1.5D, u * radius);
                double band = aerial ? 2.1D : 1.6D;
                AABB box = aerial
                        ? new AABB(getX() - ringR - band, getY() - ringR - band, getZ() - ringR - band,
                                getX() + ringR + band, getY() + ringR + band, getZ() + ringR + band)
                        : new AABB(getX() - ringR - band, getY() - 0.5D, getZ() - ringR - band,
                                getX() + ringR + band, getY() + 1.1D, getZ() + ringR + band);
                List<LivingEntity> list = sl.getEntitiesOfClass(LivingEntity.class, box,
                        e -> e.isAlive() && !e.isSpectator() && isHostileTarget(owner, e));
                for (LivingEntity t : list) {
                    if (excludedTargetUuid != null && excludedTargetUuid.equals(t.getUUID())) continue;
                    if (meteorHitTargets.contains(t.getUUID())) continue;
                    if (aerial) {
                        double dist3D = t.position().add(0, t.getBbHeight() * 0.5D, 0).distanceTo(position());
                        if (Math.abs(dist3D - ringR) > band) continue;
                    } else {
                        double dy = t.getY() - getY();
                        if (dy > 0.72D && !t.onGround()) continue;
                        double dist = Math.hypot(t.getX() - getX(), t.getZ() - getZ());
                        if (Math.abs(dist - ringR) > band) continue;
                    }
                    meteorHitTargets.add(t.getUUID());
                    boolean dealt = owner != null
                            ? t.hurt(sl.damageSources().mobAttack(owner), damage)
                            : t.hurt(sl.damageSources().magic(), damage);
                    if (dealt && owner instanceof WenJingEntity wj) {
                        wj.onAttackHitTarget();
                        // 坠星冲击波命中附带 8% 最大生命值吸血！
                        wj.onLifestealHit(0.08F, t.position().add(0, 0.9, 0));
                    }
                    Vec3 push = t.position().subtract(position());
                    if (aerial) {
                        Vec3 dir3D = push.lengthSqr() > 1e-4 ? push.normalize() : new Vec3(0, -1, 0);
                        t.push(dir3D.x * 0.65D, Math.min(-0.28D, dir3D.y * 0.45D), dir3D.z * 0.65D);
                    } else {
                        Vec3 hPush = push.horizontalDistanceSqr() > 1e-4 ? new Vec3(push.x, 0, push.z).normalize() : Vec3.ZERO;
                        t.push(hPush.x * 0.55D, 0.35D, hPush.z * 0.55D);
                    }
                    t.hurtMarked = true;
                }
            }
        }
    }

    /** 服务端权威限速俯仰跟踪并同步至 Boss，彻底消除客户端无阻尼单帧猛甩与双端高度错位。 */
    private void updateSweepCannonPitch(WenJingEntity owner) {
        Vec3 beamOrigin = owner.position().add(0.0D, 1.65D, 0.0D);
        double desiredPitch;
        LivingEntity tgt = owner.getTarget();
        if (tgt != null && tgt.isAlive()) {
            sweepTargetY = Mth.lerp(0.18D, sweepTargetY, tgt.getY() + 0.90D);
            double hd = Math.max(6.0D, Math.hypot(tgt.getX() - beamOrigin.x, tgt.getZ() - beamOrigin.z));
            desiredPitch = Mth.clamp((sweepTargetY - beamOrigin.y) / hd, -0.65D, 0.65D);
        } else {
            desiredPitch = Mth.clamp((sweepTargetY - beamOrigin.y) / 10.0D, -0.60D, 0.60D);
        }
        double maxStep = 0.024D;
        sweepPitchY += Mth.clamp(desiredPitch - sweepPitchY, -maxStep, maxStep);
        owner.setSweepCannonPitch((float) sweepPitchY);
    }

    private void damageCylinder(ServerLevel sl, @Nullable LivingEntity owner, Vec3 center, double r, double height, float dmg) {
        AABB box = new AABB(center.x - r, center.y - 0.5D, center.z - r, center.x + r, center.y + height, center.z + r);
        for (LivingEntity t : sl.getEntitiesOfClass(LivingEntity.class, box, e -> e.isAlive() && !e.isSpectator() && isHostileTarget(owner, e))) {
            if (Math.hypot(t.getX() - center.x, t.getZ() - center.z) <= r + 0.25D) {
                boolean dealt = t.hurt(owner != null ? sl.damageSources().mobAttack(owner) : sl.damageSources().magic(), dmg);
                if (dealt && owner instanceof WenJingEntity wj) {
                    wj.onAttackHitTarget();
                }
                t.push(0, 0.42D, 0);
                t.hurtMarked = true;
            }
        }
    }

    /** 真实 3D 俯仰激光圆柱碰撞判定（支持斜向下/斜向上横扫高低差目标）。 */
    private void damageBeamLine3D(ServerLevel sl, @Nullable LivingEntity owner, Vec3 start, Vec3 dir,
                                  double len, double hitRadius, float dmg, boolean withLifesteal) {
        Vec3 end = start.add(dir.scale(len));
        AABB box = new AABB(start, end).inflate(hitRadius + 1.0D);
        for (LivingEntity t : sl.getEntitiesOfClass(LivingEntity.class, box, e -> e.isAlive() && !e.isSpectator() && isHostileTarget(owner, e))) {
            Vec3 rel = t.position().add(0, t.getBbHeight() * 0.5, 0).subtract(start);
            double proj = rel.dot(dir);
            if (proj < 0.0D || proj > len) continue;
            Vec3 closest = dir.scale(proj);
            if (rel.distanceToSqr(closest) <= hitRadius * hitRadius) {
                boolean dealt = t.hurt(owner != null ? sl.damageSources().mobAttack(owner) : sl.damageSources().magic(), dmg);
                if (dealt && owner instanceof WenJingEntity wj) {
                    wj.onAttackHitTarget();
                    if (aerial && !t.onGround()) {
                        Vec3 tv = t.getDeltaMovement();
                        t.setDeltaMovement(tv.x, Math.min(tv.y, -0.35D), tv.z);
                        t.hurtMarked = true;
                    }
                    if (withLifesteal && tickCount - lastSweepLifestealTick >= 15) {
                        lastSweepLifestealTick = tickCount;
                        wj.onLifestealHit(0.04F, t.position().add(0, 0.9, 0));
                    }
                }
            }
        }
    }

    private void damageBeamLine(ServerLevel sl, @Nullable LivingEntity owner, Vec3 start, Vec3 dir,
                                double len, double halfWidth, double halfHeight, float dmg, boolean withLifesteal) {
        Vec3 end = start.add(dir.scale(len));
        AABB box = new AABB(start, end).inflate(halfWidth + 0.5D, halfHeight + 0.5D, halfWidth + 0.5D);
        for (LivingEntity t : sl.getEntitiesOfClass(LivingEntity.class, box, e -> e.isAlive() && !e.isSpectator() && isHostileTarget(owner, e))) {
            Vec3 rel = t.position().add(0, t.getBbHeight() * 0.5, 0).subtract(start);
            double proj = rel.x * dir.x + rel.z * dir.z;
            if (proj < 0.0D || proj > len) continue;
            double perpX = rel.x - dir.x * proj;
            double perpZ = rel.z - dir.z * proj;
            if (Math.hypot(perpX, perpZ) <= halfWidth && Math.abs(rel.y) <= halfHeight) {
                boolean dealt = t.hurt(owner != null ? sl.damageSources().mobAttack(owner) : sl.damageSources().magic(), dmg);
                if (dealt && owner instanceof WenJingEntity wj) {
                    wj.onAttackHitTarget();
                    if (aerial && !t.onGround()) {
                        Vec3 tv = t.getDeltaMovement();
                        t.setDeltaMovement(tv.x, Math.min(tv.y, -0.35D), tv.z);
                        t.hurtMarked = true;
                    }
                    if (withLifesteal && tickCount - lastSweepLifestealTick >= 15) {
                        lastSweepLifestealTick = tickCount;
                        wj.onLifestealHit(0.04F, t.position().add(0, 0.9, 0));
                    }
                }
            }
        }
    }

    private boolean isHostileTarget(@Nullable LivingEntity owner, LivingEntity candidate) {
        if (candidate == owner) return false;
        if (candidate instanceof WenJingEntity || candidate instanceof PhantomWolfEntity || candidate instanceof WenJingDroneEntity) {
            return false;
        }
        return candidate instanceof Player || (owner instanceof WenJingEntity wj && wj.getTarget() == candidate);
    }

    @Nullable
    private LivingEntity resolveOwner() {
        if (ownerUuid != null && level() instanceof ServerLevel sl) {
            Entity e = sl.getEntity(ownerUuid);
            if (e instanceof LivingEntity le) return le;
        }
        return null;
    }

    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
}

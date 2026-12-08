package com.plumejade.lensouls.wenjing.entity;

import com.plumejade.lensouls.jicanggui.network.TelegraphZonePayload;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * 延时预警场地判定区实体（零地形破坏）：
 * <ul>
 *   <li>{@link #KIND_RUNE_PILLAR}：圆形秘仪法阵（延迟 1.0s → 青蓝能量柱自下而上爆发）</li>
 *   <li>{@link #KIND_RAILGUN_LINE}：轨道炮网格长条扫描预警框（延迟 1.2s → 粗大青蓝高能光束切割）</li>
 *   <li>{@link #KIND_SWEEPING_CANNON}：三阶段【矩阵斩舰炮】（1.5s 宽 4 格红色扫描带 → 恒定角速度横扫半场 + 3s 地面灼烧符文线）</li>
 *   <li>{@link #KIND_METEOR_SHOCKWAVE}：三阶段【坠星】纯地面扩散冲击波（跳跃/闪避无敌帧可规避）</li>
 * </ul>
 */
public class WenJingHazardEntity extends Entity {

    public static final int KIND_RUNE_PILLAR = 0;
    public static final int KIND_RAILGUN_LINE = 1;
    public static final int KIND_SWEEPING_CANNON = 2;
    public static final int KIND_METEOR_SHOCKWAVE = 3;

    @Nullable
    private UUID ownerUuid;
    private int kind;
    private int delayTicks;
    private int activeTicks;
    private float radius;
    private float length;
    private float yawDeg;
    private float damage;
    private float sweepSpanDeg = 120.0F;
    private int telegraphZoneId = -1;
    private boolean erupted = false;

    public WenJingHazardEntity(EntityType<? extends WenJingHazardEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public static WenJingHazardEntity spawnRunePillar(ServerLevel level, WenJingEntity owner, Vec3 pos,
                                                      int delayTicks, float radius, float damage) {
        WenJingHazardEntity h = new WenJingHazardEntity(WenJingEntities.HAZARD.get(), level);
        h.setPos(pos);
        h.ownerUuid = owner.getUUID();
        h.kind = KIND_RUNE_PILLAR;
        h.delayTicks = delayTicks;
        h.activeTicks = 6;
        h.radius = radius;
        h.damage = damage;
        h.telegraphZoneId = level.random.nextInt(1_000_000);
        level.addFreshEntity(h);
        sendTelegraph(level, TelegraphZonePayload.ofTracked(h.telegraphZoneId, TelegraphZonePayload.Shape.CIRCLE,
                pos.add(0, 0.05, 0), 0.0F, radius, 1.0F, delayTicks, 0x00F0FF));
        WenJingEntity.broadcastSound(level, pos, WenJingSounds.RUNE_TELEGRAPH.getId().getPath());
        return h;
    }

    public static WenJingHazardEntity spawnRailgunLine(ServerLevel level, WenJingEntity owner, Vec3 startPos,
                                                       float yawDeg, float halfWidth, float length,
                                                       int delayTicks, float damage) {
        WenJingHazardEntity h = new WenJingHazardEntity(WenJingEntities.HAZARD.get(), level);
        h.setPos(startPos);
        h.ownerUuid = owner.getUUID();
        h.kind = KIND_RAILGUN_LINE;
        h.yawDeg = yawDeg;
        h.radius = halfWidth;
        h.length = length;
        h.delayTicks = delayTicks;
        h.activeTicks = 10;
        h.damage = damage;
        h.telegraphZoneId = level.random.nextInt(1_000_000);
        level.addFreshEntity(h);
        sendTelegraph(level, TelegraphZonePayload.ofTracked(h.telegraphZoneId, TelegraphZonePayload.Shape.RECT_LANE,
                startPos.add(0, 0.06, 0), yawDeg, length, halfWidth * 2.0F, delayTicks, 0xFF1E42));
        return h;
    }

    public static WenJingHazardEntity spawnSweepingCannon(ServerLevel level, WenJingEntity owner, Vec3 origin,
                                                          float startYawDeg, float sweepSpanDeg, float length,
                                                          int chargeTicks, int sweepTicks, float damage) {
        WenJingHazardEntity h = new WenJingHazardEntity(WenJingEntities.HAZARD.get(), level);
        h.setPos(origin);
        h.ownerUuid = owner.getUUID();
        h.kind = KIND_SWEEPING_CANNON;
        h.yawDeg = startYawDeg;
        h.sweepSpanDeg = sweepSpanDeg;
        h.radius = 2.0F; // 宽 4 格扫描带
        h.length = length;
        h.delayTicks = chargeTicks;
        h.activeTicks = sweepTicks + 60; // 横扫结束后地面灼烧符文线残留 3 秒
        h.damage = damage;
        h.telegraphZoneId = level.random.nextInt(1_000_000);
        level.addFreshEntity(h);
        sendTelegraph(level, TelegraphZonePayload.ofTracked(h.telegraphZoneId, TelegraphZonePayload.Shape.RECT_LANE,
                origin.add(0, 0.08, 0), startYawDeg, length, 4.0F, chargeTicks, 0xFF1E42));
        return h;
    }

    public static WenJingHazardEntity spawnMeteorShockwave(ServerLevel level, WenJingEntity owner, Vec3 center,
                                                           float maxRadius, float damage) {
        WenJingHazardEntity h = new WenJingHazardEntity(WenJingEntities.HAZARD.get(), level);
        h.setPos(center);
        h.ownerUuid = owner.getUUID();
        h.kind = KIND_METEOR_SHOCKWAVE;
        h.delayTicks = 1;
        h.activeTicks = 24;
        h.radius = maxRadius;
        h.damage = damage;
        level.addFreshEntity(h);
        WenJingEntity.broadcastVfx(level, WenJingVfxKind.METEOR_SHOCKWAVE, center.add(0, 0.15, 0), Vec3.ZERO,
                maxRadius, 0x00F0FF, 24, 0);
        WenJingEntity.broadcastVfx(level, WenJingVfxKind.CAMERA_SHAKE, center, Vec3.ZERO, 1.5F, 0, 14, 0);
        return h;
    }

    private static void sendTelegraph(ServerLevel sl, TelegraphZonePayload payload) {
        PacketDistributor.sendToPlayersNear(sl, null, payload.pos().x, payload.pos().y, payload.pos().z, 96.0D, payload);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;
        ServerLevel sl = (ServerLevel) level();
        LivingEntity owner = resolveOwner();

        if (tickCount < delayTicks) {
            return;
        }
        int elapsed = tickCount - delayTicks;
        if (elapsed > activeTicks) {
            discard();
            return;
        }

        switch (kind) {
            case KIND_RUNE_PILLAR -> {
                if (!erupted) {
                    erupted = true;
                    WenJingEntity.broadcastVfx(sl, WenJingVfxKind.RUNE_PILLAR_ERUPT, position(),
                            position().add(0, 9.0, 0), radius, 0x00F0FF, 16, 0);
                    WenJingEntity.broadcastSound(sl, position(), WenJingSounds.RUNE_ERUPT.getId().getPath());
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
                    WenJingEntity.broadcastVfx(sl, WenJingVfxKind.RAILGUN_BEAM, start, end, radius * 1.1F, 0x00F0FF, 14, 0);
                    WenJingEntity.broadcastSound(sl, position(), WenJingSounds.RAILGUN_FIRE.getId().getPath());
                    WenJingEntity.broadcastVfx(sl, WenJingVfxKind.CAMERA_SHAKE, position(), Vec3.ZERO, 0.75F, 0, 8, 0);
                }
                if (elapsed % 3 == 0 && elapsed <= 8) {
                    damageBeamLine(sl, owner, start, dir, length, radius, 2.2D, damage);
                }
            }
            case KIND_SWEEPING_CANNON -> {
                int sweepDur = activeTicks - 60;
                if (elapsed <= sweepDur) {
                    float u = Mth.clamp((float) elapsed / Math.max(1, sweepDur), 0.0F, 1.0F);
                    float curYaw = yawDeg + sweepSpanDeg * u;
                    float rad = curYaw * Mth.DEG_TO_RAD;
                    Vec3 dir = new Vec3(-Mth.sin(rad), 0, Mth.cos(rad));
                    Vec3 beamStart = (owner != null ? owner.position().add(0, 1.9, 0) : position().add(0, 1.9, 0))
                            .add(dir.scale(2.2D)); // 贴近 Boss 脚下绕背留出安全输出期！
                    Vec3 beamEnd = beamStart.add(dir.scale(length));
                    if (elapsed == 0) {
                        WenJingEntity.broadcastSound(sl, position(), WenJingSounds.MATRIX_CANNON_SWEEP.getId().getPath());
                        WenJingEntity.broadcastVfx(sl, WenJingVfxKind.CAMERA_SHAKE, position(), Vec3.ZERO, 1.1F, 0, 14, 0);
                    }
                    if (elapsed % 2 == 0) {
                        WenJingEntity.broadcastVfx(sl, WenJingVfxKind.RAILGUN_BEAM, beamStart, beamEnd, 1.65F, 0x00F0FF, 5, 1);
                        damageBeamLine(sl, owner, beamStart, dir, length, 1.55F, 2.8D, damage);
                    }
                    // 每隔 5 ticks 在地面留下 3 秒灼烧符文预警圈
                    if (elapsed % 5 == 0) {
                        for (double d = 5.0D; d <= length; d += 5.5D) {
                            Vec3 gPos = beamStart.add(dir.scale(d));
                            Vec3 floorPos = new Vec3(gPos.x, position().y + 0.06, gPos.z);
                            sendTelegraph(sl, TelegraphZonePayload.of(TelegraphZonePayload.Shape.CIRCLE,
                                    floorPos, 0.0F, 1.6F, 1.0F, 60, 0x00F0FF));
                        }
                    }
                } else if (elapsed % 10 == 0) {
                    // 残留 3 秒地面灼烧符文线持续判定（仅地面 y 贴近处）
                    float midRad = (yawDeg + sweepSpanDeg * 0.5F) * Mth.DEG_TO_RAD;
                    Vec3 midDir = new Vec3(-Mth.sin(midRad), 0, Mth.cos(midRad));
                    damageBeamLine(sl, owner, position().add(midDir.scale(4.0)), midDir, length, 2.2F, 0.9D, 3.5F);
                }
            }
            case KIND_METEOR_SHOCKWAVE -> {
                // 纯地面扩散环（玩家起跳离地 > 0.7 格即可完整规避！）
                float u = (float) elapsed / Math.max(1, activeTicks);
                double ringR = Math.max(1.5D, u * radius);
                double band = 1.6D;
                AABB box = new AABB(getX() - ringR - band, getY() - 0.5D, getZ() - ringR - band,
                        getX() + ringR + band, getY() + 1.1D, getZ() + ringR + band);
                List<LivingEntity> list = sl.getEntitiesOfClass(LivingEntity.class, box,
                        e -> e.isAlive() && !e.isSpectator() && isHostileTarget(owner, e));
                for (LivingEntity t : list) {
                    double dy = t.getY() - getY();
                    if (dy > 0.72D && !t.onGround()) continue; // 起跳可完美躲避！
                    double dist = Math.hypot(t.getX() - getX(), t.getZ() - getZ());
                    if (Math.abs(dist - ringR) <= band) {
                        if (owner != null) {
                            t.hurt(sl.damageSources().mobAttack(owner), damage);
                        } else {
                            t.hurt(sl.damageSources().magic(), damage);
                        }
                        Vec3 push = t.position().subtract(position());
                        Vec3 hPush = push.horizontalDistanceSqr() > 1e-4 ? new Vec3(push.x, 0, push.z).normalize() : Vec3.ZERO;
                        t.push(hPush.x * 0.55D, 0.35D, hPush.z * 0.55D);
                        t.hurtMarked = true;
                    }
                }
            }
        }
    }

    private void damageCylinder(ServerLevel sl, @Nullable LivingEntity owner, Vec3 center, double r, double height, float dmg) {
        AABB box = new AABB(center.x - r, center.y - 0.5D, center.z - r, center.x + r, center.y + height, center.z + r);
        for (LivingEntity t : sl.getEntitiesOfClass(LivingEntity.class, box, e -> e.isAlive() && !e.isSpectator() && isHostileTarget(owner, e))) {
            if (Math.hypot(t.getX() - center.x, t.getZ() - center.z) <= r + 0.25D) {
                t.hurt(owner != null ? sl.damageSources().mobAttack(owner) : sl.damageSources().magic(), dmg);
                t.push(0, 0.42D, 0);
                t.hurtMarked = true;
            }
        }
    }

    private void damageBeamLine(ServerLevel sl, @Nullable LivingEntity owner, Vec3 start, Vec3 dir,
                                double len, double halfWidth, double halfHeight, float dmg) {
        Vec3 end = start.add(dir.scale(len));
        AABB box = new AABB(start, end).inflate(halfWidth + 0.5D, halfHeight + 0.5D, halfWidth + 0.5D);
        for (LivingEntity t : sl.getEntitiesOfClass(LivingEntity.class, box, e -> e.isAlive() && !e.isSpectator() && isHostileTarget(owner, e))) {
            Vec3 rel = t.position().add(0, t.getBbHeight() * 0.5, 0).subtract(start);
            double proj = rel.x * dir.x + rel.z * dir.z;
            if (proj < 0.0D || proj > len) continue;
            double perpX = rel.x - dir.x * proj;
            double perpZ = rel.z - dir.z * proj;
            if (Math.hypot(perpX, perpZ) <= halfWidth && Math.abs(rel.y) <= halfHeight) {
                t.hurt(owner != null ? sl.damageSources().mobAttack(owner) : sl.damageSources().magic(), dmg);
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

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}

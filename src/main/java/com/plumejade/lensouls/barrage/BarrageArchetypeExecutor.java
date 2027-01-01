package com.plumejade.lensouls.barrage;

import com.plumejade.lensouls.attribute.ModAttributes;
import com.plumejade.lensouls.config.ItemElementActivityLoader;
import com.plumejade.lensouls.config.PhotoDefLoader;
import com.plumejade.lensouls.damage.ElementDamage;
import com.plumejade.lensouls.effect.ModEffects;
import com.plumejade.lensouls.integration.ParagliderStamina;
import com.plumejade.lensouls.util.AllyFilter;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 10 类参数化弹幕原型执行器 + 12 种弹幕变体（Mutator）调度引擎。
 * <p>
 * 全程服务端权威结算：不破坏地形、不伤友军、所有伤害标记 {@link PhotoProjMarker} 防止弹幕回环递归，
 * 并统一联动滑翔伞精力返还（{@link BarrageMutator#SIPHON_STAMINA}）与霜焰聚变（{@link BarrageMutator#FROSTFIRE_FUSION}）。
 */
public final class BarrageArchetypeExecutor {

    private record BoltTask(
            ServerLevel level,
            UUID ownerId,
            Vec3 pos,
            Vec3 vel,
            int ttl,
            float damage,
            float radius,
            ParticleOptions particle,
            String element,
            @Nullable String statusEffect,
            int statusDuration,
            int statusAmp,
            Set<BarrageMutator> mutators,
            float castStaminaCost,
            boolean ricochetLeft,
            boolean[] siphonedFlag,
            @Nullable UUID targetId
    ) {}

    private record ScheduledStrike(
            ServerLevel level,
            UUID ownerId,
            Vec3 center,
            int delayTicks,
            float damage,
            float radius,
            ParticleOptions particle,
            String element,
            @Nullable String statusEffect,
            int statusDuration,
            int statusAmp,
            Set<BarrageMutator> mutators,
            float castStaminaCost,
            boolean isEcho,
            boolean knockUp,
            int repeatCount,
            int repeatInterval
    ) {}

    private record OrbitalBolt(
            ServerLevel level,
            UUID ownerId,
            double angleOffset,
            int ttl,
            float damage,
            ParticleOptions particle,
            String element,
            @Nullable String statusEffect,
            int statusDuration,
            int statusAmp,
            Set<BarrageMutator> mutators,
            float castStaminaCost,
            int fireAtTick
    ) {}

    private static final List<BoltTask> BOLTS = new ArrayList<>();
    private static final List<ScheduledStrike> STRIKES = new ArrayList<>();
    private static final List<OrbitalBolt> ORBITALS = new ArrayList<>();
    private static final Map<UUID, Long> FROSTFIRE_ICD = new ConcurrentHashMap<>();
    private static final int MAX_ACTIVE_OBJECTS = 240;
    private static final ThreadLocal<Boolean> IN_BARRAGE_DAMAGE = ThreadLocal.withInitial(() -> false);

    public static boolean isInBarrageDamage() {
        return Boolean.TRUE.equals(IN_BARRAGE_DAMAGE.get());
    }

    private BarrageArchetypeExecutor() {}

    public static void execute(ServerPlayer player, PhotoDefLoader.BarrageDef def,
                               @Nullable LivingEntity target, Set<BarrageMutator> mutators,
                               float paidStamina, boolean overcharged) {
        execute(player, def, target, mutators, paidStamina, overcharged, -1.0);
    }

    public static void execute(ServerPlayer player, PhotoDefLoader.BarrageDef def,
                               @Nullable LivingEntity target, Set<BarrageMutator> mutators,
                               float paidStamina, boolean overcharged, double baseAtkOverride) {
        if (!(player.level() instanceof ServerLevel level)) return;
        if (BOLTS.size() + STRIKES.size() + ORBITALS.size() > MAX_ACTIVE_OBJECTS) return;

        double atk = (Double.isFinite(baseAtkOverride) && baseAtkOverride > 0.0)
                ? baseAtkOverride
                : player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        double barrageMult = player.getAttributeValue(ModAttributes.BARRAGE_DAMAGE);
        float baseDmg = (float) Math.max(1.0, atk * def.damageMult() * barrageMult);
        if (overcharged) baseDmg *= 1.5f;

        String elem = def.element();
        if (mutators.contains(BarrageMutator.ELEMENTAL_IMBUE)) {
            net.minecraft.world.item.ItemStack mainHand = player.getMainHandItem();
            if (!mainHand.isEmpty()) {
                for (ElementDamage ed : ElementDamage.ALL) {
                    if (ed != ElementDamage.PROJECTILE && ItemElementActivityLoader.getLevel(mainHand, ed) > 0) {
                        elem = ed.getSerializedName();
                        break;
                    }
                }
            }
        }

        float radScale = overcharged ? 1.35f : 1.0f;
        ParticleOptions pt = dustColor(def.color(), overcharged ? 1.35f : 1.0f);
        LivingEntity resolved = resolveTarget(player, target, def.range());
        Vec3 eye = player.getEyePosition();
        Vec3 aimDir = resolved != null
                ? resolved.getBoundingBox().getCenter().subtract(eye).normalize()
                : player.getViewVector(1.0f).normalize();
        if (!Double.isFinite(aimDir.x) || aimDir.lengthSqr() < 1e-4) aimDir = new Vec3(0, 0, 1);

        boolean[] siphoned = new boolean[]{false};
        boolean hasSplit = mutators.contains(BarrageMutator.SPLIT_FAN);
        boolean hasOrbit = mutators.contains(BarrageMutator.ORBITAL_GUARD);
        boolean hasHoming = mutators.contains(BarrageMutator.HOMING_LOCK);
        boolean hasRicochet = mutators.contains(BarrageMutator.RICOCHET);

        String arch = def.archetype().toUpperCase(Locale.ROOT);
        switch (arch) {
            case "PROJECTILE_FAN", "HOMING_VOLLEY" -> {
                int count = def.count() + (hasSplit ? 2 : 0);
                float dmgEach = baseDmg * (hasSplit ? 0.52f : 1.0f) * (hasHoming ? 0.95f : 1.0f);
                if (hasOrbit) {
                    spawnOrbitals(level, player, Math.min(3, count), dmgEach, pt, elem, def, mutators, paidStamina);
                } else {
                    float spread = def.spreadDeg() + (hasSplit ? 6f : 0f);
                    boolean homing = arch.equals("HOMING_VOLLEY") || hasHoming;
                    for (int i = 0; i < count; i++) {
                        float yawOffset = count == 1 ? 0f : (i - (count - 1) * 0.5f) * spread;
                        Vec3 dir = rotateYaw(aimDir, yawOffset);
                        Set<BarrageMutator> effMut = homing ? addHoming(mutators) : mutators;
                        BOLTS.add(new BoltTask(level, player.getUUID(), eye.add(dir.scale(0.6)), dir.scale(1.15),
                                36, dmgEach, 1.35f * radScale, pt, elem, def.statusEffect(), def.statusDuration(),
                                def.statusAmp(), effMut, paidStamina, hasRicochet, siphoned,
                                resolved != null ? resolved.getUUID() : null));
                    }
                    level.playSound(null, player.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 0.55f, 1.25f);
                }
            }
            case "BEAM_RAY" -> {
                float range = Math.max(8f, def.range()) * radScale;
                Vec3 end = eye.add(aimDir.scale(range));
                drawLine(level, pt, eye.add(aimDir.scale(0.8)), end, 22);
                AABB box = new AABB(eye, end).inflate(1.6 * radScale);
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, en -> isValidEnemy(player, en))) {
                    Vec3 c = e.getBoundingBox().getCenter();
                    if (distanceToSegment(c, eye, end) <= 1.75 * radScale) {
                        dealBarrageDamage(player, e, baseDmg, elem, def.statusEffect(), def.statusDuration(),
                                def.statusAmp(), mutators, paidStamina, siphoned);
                    }
                }
                level.playSound(null, player.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 0.35f, 1.6f);
            }
            case "GROUND_TELEGRAPH" -> {
                Vec3 center = resolved != null ? resolved.position() : player.position().add(aimDir.scale(6.0));
                int count = Math.min(5, def.count() + (hasSplit ? 2 : 0));
                for (int i = 0; i < count; i++) {
                    double angle = count == 1 ? 0 : (Math.PI * 2 * i / count);
                    double dist = count == 1 ? 0 : 1.6;
                    Vec3 pos = center.add(Math.cos(angle) * dist, 0.1, Math.sin(angle) * dist);
                    STRIKES.add(new ScheduledStrike(level, player.getUUID(), pos, 18, baseDmg * (hasSplit ? 0.58f : 1.0f),
                            2.6f * radScale, pt, elem, def.statusEffect(), def.statusDuration(), def.statusAmp(),
                            mutators, paidStamina, false, false, 1, 0));
                }
                level.sendParticles(pt, center.x, center.y + 0.2, center.z, 18, 1.2, 0.1, 1.2, 0.02);
            }
            case "SKY_DROP" -> {
                Vec3 center = resolved != null ? resolved.position() : player.position().add(aimDir.scale(8.0));
                int count = Math.min(6, def.count() + (hasSplit ? 2 : 0));
                for (int i = 0; i < count; i++) {
                    double rx = (player.getRandom().nextDouble() - 0.5) * 3.2;
                    double rz = (player.getRandom().nextDouble() - 0.5) * 3.2;
                    Vec3 pos = center.add(rx, 0.1, rz);
                    level.sendParticles(pt, pos.x, pos.y + 8.0, pos.z, 10, 0.2, 1.5, 0.2, 0.01);
                    STRIKES.add(new ScheduledStrike(level, player.getUUID(), pos, 10 + i * 3,
                            baseDmg * (hasSplit ? 0.55f : 0.72f), 2.2f * radScale, pt, elem,
                            def.statusEffect(), def.statusDuration(), def.statusAmp(), mutators, paidStamina,
                            false, false, 1, 0));
                }
                level.playSound(null, player.blockPosition(), SoundEvents.TRIDENT_THUNDER.value(), SoundSource.PLAYERS, 0.3f, 1.4f);
            }
            case "ORBITAL_RING" -> {
                spawnOrbitals(level, player, Math.min(4, Math.max(2, def.count())), baseDmg * 0.75f, pt, elem, def, mutators, paidStamina);
            }
            case "SHOCKWAVE" -> {
                Vec3 center = resolved != null && resolved.distanceToSqr(player) <= 64.0 ? resolved.position() : player.position();
                STRIKES.add(new ScheduledStrike(level, player.getUUID(), center, 1, baseDmg,
                        4.2f * radScale, pt, elem, def.statusEffect(), def.statusDuration(), def.statusAmp(),
                        mutators, paidStamina, false, true, 1, 0));
                level.playSound(null, player.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.4f, 1.1f);
            }
            case "SUMMON_STRIKE" -> {
                Vec3 targetPos = resolved != null ? resolved.getBoundingBox().getCenter() : eye.add(aimDir.scale(8.0));
                int count = Math.min(4, Math.max(1, def.count()));
                for (int i = 0; i < count; i++) {
                    double a = Math.PI * 2 * i / count;
                    Vec3 start = targetPos.add(Math.cos(a) * 5.0, 1.8, Math.sin(a) * 5.0);
                    Vec3 vel = targetPos.subtract(start).normalize().scale(1.1);
                    BOLTS.add(new BoltTask(level, player.getUUID(), start, vel, 18, baseDmg * 0.75f,
                            1.6f * radScale, pt, elem, def.statusEffect(), def.statusDuration(), def.statusAmp(),
                            addHoming(mutators), paidStamina, hasRicochet, siphoned,
                            resolved != null ? resolved.getUUID() : null));
                }
            }
            case "WALL_FIELD" -> {
                Vec3 center = resolved != null ? resolved.position() : player.position().add(aimDir.scale(6.0));
                STRIKES.add(new ScheduledStrike(level, player.getUUID(), center, 4, baseDmg * 0.55f,
                        3.4f * radScale, pt, elem, def.statusEffect(), def.statusDuration(), def.statusAmp(),
                        mutators, paidStamina, false, false, 3, 12));
            }
            case "WEATHER_CLOUD" -> {
                Vec3 center = resolved != null ? resolved.position() : player.position().add(aimDir.scale(6.0));
                level.sendParticles(ParticleTypes.CLOUD, center.x, center.y + 4.5, center.z, 18, 1.2, 0.3, 1.2, 0.01);
                STRIKES.add(new ScheduledStrike(level, player.getUUID(), center, 10, baseDmg * 0.5f,
                        2.8f * radScale, pt, elem, def.statusEffect(), def.statusDuration(), def.statusAmp(),
                        mutators, paidStamina, false, false, 4, 15));
            }
            default -> {
                BOLTS.add(new BoltTask(level, player.getUUID(), eye.add(aimDir.scale(0.6)), aimDir.scale(1.15),
                        32, baseDmg, 1.3f * radScale, pt, elem, def.statusEffect(), def.statusDuration(),
                        def.statusAmp(), mutators, paidStamina, hasRicochet, siphoned,
                        resolved != null ? resolved.getUUID() : null));
            }
        }
    }

    private static void spawnOrbitals(ServerLevel level, ServerPlayer player, int count, float dmg,
                                      ParticleOptions pt, String elem, PhotoDefLoader.BarrageDef def,
                                      Set<BarrageMutator> mutators, float paidStamina) {
        for (int i = 0; i < count; i++) {
            double ang = (Math.PI * 2.0 * i) / count;
            ORBITALS.add(new OrbitalBolt(level, player.getUUID(), ang, 60, dmg, pt, elem,
                    def.statusEffect(), def.statusDuration(), def.statusAmp(), mutators, paidStamina, 12 + i * 8));
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (BOLTS.isEmpty() && STRIKES.isEmpty() && ORBITALS.isEmpty()) return;

        // 1) 飞行弹幕
        for (int i = BOLTS.size() - 1; i >= 0; i--) {
            BoltTask b = BOLTS.get(i);
            ServerPlayer owner = b.level().getServer().getPlayerList().getPlayer(b.ownerId());
            if (owner == null || b.ttl() <= 0) {
                BOLTS.remove(i);
                continue;
            }
            Vec3 vel = b.vel();
            if (b.mutators().contains(BarrageMutator.HOMING_LOCK)) {
                LivingEntity homingTarget = resolveTargetByIdOrNearest(b.level(), owner, b.pos(), b.targetId(), 12.0);
                if (homingTarget != null) {
                    Vec3 desired = homingTarget.getBoundingBox().getCenter().subtract(b.pos()).normalize();
                    double speed = vel.length();
                    Vec3 curDir = vel.normalize();
                    // 限速转向 ≈ 每 tick 最多 6°（lerp 0.14）
                    vel = curDir.lerp(desired, 0.14).normalize().scale(speed);
                }
            }
            Vec3 nextPos = b.pos().add(vel);
            b.level().sendParticles(b.particle(), nextPos.x, nextPos.y, nextPos.z, 2, 0.08, 0.08, 0.08, 0.0);

            AABB hitBox = new AABB(nextPos, nextPos).inflate(b.radius());
            List<LivingEntity> hits = b.level().getEntitiesOfClass(LivingEntity.class, hitBox, en -> isValidEnemy(owner, en));
            if (!hits.isEmpty()) {
                LivingEntity hit = hits.get(0);
                dealBarrageDamage(owner, hit, b.damage(), b.element(), b.statusEffect(), b.statusDuration(),
                        b.statusAmp(), b.mutators(), b.castStaminaCost(), b.siphonedFlag());
                BOLTS.remove(i);
                if (b.ricochetLeft()) {
                    LivingEntity bounce = b.level().getEntitiesOfClass(LivingEntity.class,
                                    hit.getBoundingBox().inflate(8.0), en -> en != hit && isValidEnemy(owner, en))
                            .stream().min(Comparator.comparingDouble(en -> en.distanceToSqr(hit))).orElse(null);
                    if (bounce != null && BOLTS.size() < MAX_ACTIVE_OBJECTS) {
                        Vec3 bdir = bounce.getBoundingBox().getCenter().subtract(nextPos).normalize().scale(1.1);
                        BOLTS.add(new BoltTask(b.level(), b.ownerId(), nextPos, bdir, 20, b.damage() * 0.65f,
                                b.radius(), b.particle(), b.element(), b.statusEffect(), b.statusDuration(),
                                b.statusAmp(), b.mutators(), b.castStaminaCost(), false, b.siphonedFlag(), bounce.getUUID()));
                    }
                }
            } else {
                BOLTS.set(i, new BoltTask(b.level(), b.ownerId(), nextPos, vel, b.ttl() - 1, b.damage(),
                        b.radius(), b.particle(), b.element(), b.statusEffect(), b.statusDuration(),
                        b.statusAmp(), b.mutators(), b.castStaminaCost(), b.ricochetLeft(), b.siphonedFlag(), b.targetId()));
            }
        }

        // 2) 延迟落点 / 震地 / 持续域 / 雷雨云
        for (int i = STRIKES.size() - 1; i >= 0; i--) {
            ScheduledStrike s = STRIKES.get(i);
            ServerPlayer owner = s.level().getServer().getPlayerList().getPlayer(s.ownerId());
            if (owner == null) {
                STRIKES.remove(i);
                continue;
            }
            if (s.delayTicks() > 1) {
                STRIKES.set(i, new ScheduledStrike(s.level(), s.ownerId(), s.center(), s.delayTicks() - 1,
                        s.damage(), s.radius(), s.particle(), s.element(), s.statusEffect(), s.statusDuration(),
                        s.statusAmp(), s.mutators(), s.castStaminaCost(), s.isEcho(), s.knockUp(), s.repeatCount(), s.repeatInterval()));
                continue;
            }
            // 引爆
            s.level().sendParticles(s.particle(), s.center().x, s.center().y + 0.5, s.center().z, 18,
                    s.radius() * 0.45, 0.35, s.radius() * 0.45, 0.05);
            boolean[] siphoned = new boolean[]{false};
            AABB box = new AABB(s.center(), s.center()).inflate(s.radius(), 2.5, s.radius());
            for (LivingEntity e : s.level().getEntitiesOfClass(LivingEntity.class, box, en -> isValidEnemy(owner, en))) {
                dealBarrageDamage(owner, e, s.damage(), s.element(), s.statusEffect(), s.statusDuration(),
                        s.statusAmp(), s.mutators(), s.castStaminaCost(), siphoned);
                if (s.knockUp()) {
                    Vec3 m = e.getDeltaMovement();
                    e.setDeltaMovement(m.x, Math.max(m.y, 0.42), m.z);
                }
            }
            STRIKES.remove(i);
            if (!s.isEcho() && s.mutators().contains(BarrageMutator.ECHO_AFTERSHOCK) && STRIKES.size() < MAX_ACTIVE_OBJECTS) {
                STRIKES.add(new ScheduledStrike(s.level(), s.ownerId(), s.center(), 20, s.damage() * 0.45f,
                        s.radius() * 0.9f, s.particle(), s.element(), s.statusEffect(), 40, s.statusAmp(),
                        s.mutators(), s.castStaminaCost(), true, false, 1, 0));
            }
            if (s.repeatCount() > 1 && STRIKES.size() < MAX_ACTIVE_OBJECTS) {
                STRIKES.add(new ScheduledStrike(s.level(), s.ownerId(), s.center(), Math.max(4, s.repeatInterval()),
                        s.damage(), s.radius(), s.particle(), s.element(), s.statusEffect(), s.statusDuration(),
                        s.statusAmp(), s.mutators(), s.castStaminaCost(), s.isEcho(), s.knockUp(),
                        s.repeatCount() - 1, s.repeatInterval()));
            }
        }

        // 3) 环绕浮游炮
        for (int i = ORBITALS.size() - 1; i >= 0; i--) {
            OrbitalBolt o = ORBITALS.get(i);
            ServerPlayer owner = o.level().getServer().getPlayerList().getPlayer(o.ownerId());
            if (owner == null || o.ttl() <= 0) {
                ORBITALS.remove(i);
                continue;
            }
            double ang = o.angleOffset() + o.level().getGameTime() * 0.14;
            Vec3 pos = owner.position().add(Math.cos(ang) * 1.9, 1.35, Math.sin(ang) * 1.9);
            o.level().sendParticles(o.particle(), pos.x, pos.y, pos.z, 1, 0.02, 0.02, 0.02, 0.0);

            if (o.fireAtTick() <= 1) {
                LivingEntity t = resolveTarget(owner, null, 12.0f);
                if (t != null && BOLTS.size() < MAX_ACTIVE_OBJECTS) {
                    Vec3 dir = t.getBoundingBox().getCenter().subtract(pos).normalize().scale(1.2);
                    BOLTS.add(new BoltTask(o.level(), o.ownerId(), pos, dir, 26, o.damage(), 1.3f,
                            o.particle(), o.element(), o.statusEffect(), o.statusDuration(), o.statusAmp(),
                            addHoming(o.mutators()), o.castStaminaCost(),
                            o.mutators().contains(BarrageMutator.RICOCHET), new boolean[]{false}, t.getUUID()));
                    ORBITALS.remove(i);
                    continue;
                }
            }
            ORBITALS.set(i, new OrbitalBolt(o.level(), o.ownerId(), o.angleOffset(), o.ttl() - 1, o.damage(),
                    o.particle(), o.element(), o.statusEffect(), o.statusDuration(), o.statusAmp(),
                    o.mutators(), o.castStaminaCost(), Math.max(0, o.fireAtTick() - 1)));
        }
    }

    private static void dealBarrageDamage(ServerPlayer owner, LivingEntity target, float dmg, String elem,
                                          @Nullable String statusEffect, int statusDur, int statusAmp,
                                          Set<BarrageMutator> mutators, float castStaminaCost, boolean[] siphoned) {
        if (target == null || !target.isAlive() || owner == null) return;

        // 破招反击变体：蓝槽弹反 / 黄金反制窗 / 破刹期间 ×1.45 独立超载与 25% 穿抗
        boolean riposteActive = mutators.contains(BarrageMutator.COUNTER_RIPOSTE)
                && com.plumejade.lensouls.combat.CounterRiposteTracker.isActive(owner, target);
        final float finalDmg = riposteActive ? dmg * 1.45f : dmg;

        DamageSource src = owner.damageSources().indirectMagic(owner, owner);
        IN_BARRAGE_DAMAGE.set(true);
        try {
            if (riposteActive) {
                com.plumejade.lensouls.damage.DualDefenseHandler.withExtraPen(0.25, () -> target.hurt(src, finalDmg));
            } else {
                target.hurt(src, finalDmg);
            }
        } finally {
            IN_BARRAGE_DAMAGE.set(false);
        }

        // 施加照片弹幕状态
        if (statusEffect != null && !statusEffect.isEmpty()) {
            BuiltInRegistries.MOB_EFFECT.getHolder(ResourceLocation.tryParse(statusEffect)).ifPresent(h ->
                    target.addEffect(new MobEffectInstance(h, statusDur, statusAmp, false, true, true)));
        }

        // 元素淬弹变体：顺带挂元素抑制
        if (mutators.contains(BarrageMutator.ELEMENTAL_IMBUE) && elem != null) {
            Holder<MobEffect> sup = switch (elem) {
                case "fire" -> ModEffects.SUPPRESS_FIRE;
                case "water" -> ModEffects.SUPPRESS_WATER;
                case "earth" -> ModEffects.SUPPRESS_EARTH;
                case "ender" -> ModEffects.SUPPRESS_ENDER;
                default -> null;
            };
            if (sup != null) {
                target.addEffect(new MobEffectInstance(sup, 80, 0, false, true, true));
            }
        }

        // 虹吸回流变体：命中带 DoT/抑制的目标返还 40% 本次精力消耗（每轮最多 1 次）
        if (!siphoned[0] && mutators.contains(BarrageMutator.SIPHON_STAMINA) && castStaminaCost > 0f && hasDebuffForSiphon(target)) {
            siphoned[0] = true;
            double extraMax = owner.getAttributeValue(ModAttributes.MAX_STAMINA_BONUS);
            ParagliderStamina.restore(owner, castStaminaCost * 0.4, extraMax);
        }

        // 霜焰聚变变体：火弹打水/冰目标，或水/冰弹打火目标 → 40 tick ICD 爆发 0.8× 面板非物理伤
        if (mutators.contains(BarrageMutator.FROSTFIRE_FUSION) && elem != null) {
            boolean fireHitWater = "fire".equals(elem) && (target.hasEffect(ModEffects.SUPPRESS_WATER) || target.isFreezing());
            boolean waterHitFire = "water".equals(elem) && (target.hasEffect(ModEffects.SUPPRESS_FIRE) || target.isOnFire());
            if (fireHitWater || waterHitFire) {
                long now = target.level().getGameTime();
                Long last = FROSTFIRE_ICD.get(target.getUUID());
                if (last == null || now - last >= 40L || now < last) {
                    FROSTFIRE_ICD.put(target.getUUID(), now);
                    float fusionDmg = (float) Math.max(owner.getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.8, dmg * 0.8);
                    IN_BARRAGE_DAMAGE.set(true);
                    try {
                        target.hurt(owner.damageSources().indirectMagic(owner, owner), fusionDmg);
                    } finally {
                        IN_BARRAGE_DAMAGE.set(false);
                    }
                    if (target.level() instanceof ServerLevel sl) {
                        sl.sendParticles(ParticleTypes.CLOUD, target.getX(), target.getY() + 1.0, target.getZ(), 12, 0.5, 0.4, 0.5, 0.08);
                    }
                }
            }
        }
    }

    private static boolean hasDebuffForSiphon(LivingEntity target) {
        return target.hasEffect(ModEffects.SUPPRESS_FIRE)
                || target.hasEffect(ModEffects.SUPPRESS_WATER)
                || target.hasEffect(ModEffects.SUPPRESS_EARTH)
                || target.hasEffect(ModEffects.SUPPRESS_ENDER)
                || target.hasEffect(MobEffects.POISON)
                || target.hasEffect(MobEffects.WITHER)
                || target.isOnFire();
    }

    private static boolean isValidEnemy(ServerPlayer owner, LivingEntity candidate) {
        return candidate != null && candidate.isAlive() && candidate != owner && AllyFilter.isEnemyOf(owner, candidate);
    }

    @Nullable
    private static LivingEntity resolveTarget(ServerPlayer owner, @Nullable LivingEntity preferred, float range) {
        if (preferred != null && isValidEnemy(owner, preferred)) return preferred;
        if (!(owner.level() instanceof ServerLevel sl)) return null;
        return sl.getEntitiesOfClass(LivingEntity.class, owner.getBoundingBox().inflate(range),
                        en -> isValidEnemy(owner, en))
                .stream().min(Comparator.comparingDouble(en -> en.distanceToSqr(owner))).orElse(null);
    }

    @Nullable
    private static LivingEntity resolveTargetByIdOrNearest(ServerLevel sl, ServerPlayer owner, Vec3 pos,
                                                           @Nullable UUID preferredId, double range) {
        if (preferredId != null && sl.getEntity(preferredId) instanceof LivingEntity le && isValidEnemy(owner, le)) {
            return le;
        }
        AABB box = new AABB(pos, pos).inflate(range);
        return sl.getEntitiesOfClass(LivingEntity.class, box, en -> isValidEnemy(owner, en))
                .stream().min(Comparator.comparingDouble(en -> en.distanceToSqr(pos))).orElse(null);
    }

    private static Set<BarrageMutator> addHoming(Set<BarrageMutator> base) {
        EnumSet<BarrageMutator> out = base.isEmpty() ? EnumSet.noneOf(BarrageMutator.class) : EnumSet.copyOf(base);
        out.add(BarrageMutator.HOMING_LOCK);
        return out;
    }

    private static Vec3 rotateYaw(Vec3 dir, float deg) {
        double rad = Math.toRadians(deg);
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);
        return new Vec3(dir.x * cos - dir.z * sin, dir.y, dir.x * sin + dir.z * cos).normalize();
    }

    private static double distanceToSegment(Vec3 p, Vec3 a, Vec3 b) {
        Vec3 ab = b.subtract(a);
        double len2 = ab.lengthSqr();
        if (len2 < 1e-6) return p.distanceTo(a);
        double t = Math.max(0.0, Math.min(1.0, p.subtract(a).dot(ab) / len2));
        return p.distanceTo(a.add(ab.scale(t)));
    }

    private static void drawLine(ServerLevel level, ParticleOptions pt, Vec3 a, Vec3 b, int steps) {
        for (int i = 0; i <= steps; i++) {
            double t = i / (double) Math.max(1, steps);
            Vec3 p = a.lerp(b, t);
            level.sendParticles(pt, p.x, p.y, p.z, 1, 0, 0, 0, 0);
        }
    }

    private static ParticleOptions dustColor(int rgb, float scale) {
        float r = ((rgb >> 16) & 0xFF) / 255f;
        float g = ((rgb >> 8) & 0xFF) / 255f;
        float b = (rgb & 0xFF) / 255f;
        return new DustParticleOptions(new Vector3f(r, g, b), Math.max(0.5f, Math.min(2.0f, scale)));
    }

    public static void clearAll() {
        BOLTS.clear();
        STRIKES.clear();
        ORBITALS.clear();
        FROSTFIRE_ICD.clear();
    }
}

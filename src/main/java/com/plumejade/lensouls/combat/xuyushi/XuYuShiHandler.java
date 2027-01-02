package com.plumejade.lensouls.combat.xuyushi;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.attribute.ModAttributes;
import com.plumejade.lensouls.combat.CombatArtDamage;
import com.plumejade.lensouls.combat.CounterRiposteTracker;
import com.plumejade.lensouls.combat.ElementFusionHelper;
import com.plumejade.lensouls.combat.vfx.CombatArtsFxPacket;
import com.plumejade.lensouls.config.ItemElementActivityLoader;
import com.plumejade.lensouls.integration.BossPhotoProjHelper;
import com.plumejade.lensouls.util.AllyFilter;
import net.minecraft.ChatFormatting;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.tags.DamageTypeTags;
import com.plumejade.lensouls.combat.ronin.RoninSwordArtsHandler;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerDestroyItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

/**
 * 「虚与实」切换技（真推进多段帧伤剑气 / 穿透龙矢 / 飞行爆裂飞弹）、共享冷却、自动弹反、
 * 防误丢兜底、防碎裂吞物、铁砧保数据，使用 {@link CombatArtsFxPacket} 同步特效与音效。
 */
public final class XuYuShiHandler {

    private static final ResourceKey<DamageType> COUNTER = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath("lensouls", "guard_counter"));

    private static final float RANGED_GUARD_DR_MULT = 0.80f;  // 蓝槽远程切入：20% 独立减伤
    private static final float PARRY_STANCE_DR_MULT = 0.70f;  // 蓝槽近战弹反架势期间：30% 独立减伤
    private static final float PARRY_SUCCESS_DR_MULT = 0.50f; // 蓝槽近战弹反成功：50% 高额独立减伤
    private static final int RANGED_GUARD_TICKS = 50;         // 2.5s
    private static final int PARRY_GUARD_TICKS = 80;          // 4.0s
    private static final int WINDUP_TICKS_MELEE = 3;          // 0.15s
    private static final int WINDUP_TICKS_BOW = 4;            // 0.20s
    private static final int WINDUP_TICKS_GUN = 2;            // 0.10s
    private static final ResourceLocation XYS_ACTION_SPEED_MOD =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "xys_red_action_speed");

    private record ParriedHit(long tick, DamageSource source) {}
    private record PendingRedCast(ServerLevel level, ElementFusionHelper.WeaponKind kind, int selectedSlot, long fireTick) {}
    private record RecoverySpeed(long delayUntilTick, long endTick, double amount) {}

    private static final Map<UUID, GuardTimerPacket[]> TIMERS = new ConcurrentHashMap<>();

    private static void startTimer(ServerPlayer actor, int kind, int ticks) {
        GuardTimerPacket[] timers = TIMERS.computeIfAbsent(actor.getUUID(), id -> new GuardTimerPacket[4]);
        GuardTimerPacket packet = new GuardTimerPacket(actor.getId(), kind, actor.level().getGameTime() + ticks, ticks);
        timers[kind] = packet;
        if (kind == GuardTimerPacket.COOLDOWN) PacketDistributor.sendToPlayer(actor, packet);
        else PacketDistributor.sendToPlayersTrackingEntityAndSelf(actor, packet);
    }

    private static long until(UUID id, int kind) {
        GuardTimerPacket[] timers = TIMERS.get(id);
        return timers == null || timers[kind] == null ? 0 : timers[kind].endTick();
    }

    @SubscribeEvent
    public static void onTrack(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer watcher && event.getTarget() instanceof ServerPlayer actor)
            replayTimers(actor, watcher);
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            cancelPendingRedCast(player, false);
            clearActionSpeed(player);
            RECOVERY_SPEEDS.remove(player.getUUID());
            replayTimers(player, player);
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            clearActionSpeed(player);
            RECOVERY_SPEEDS.remove(player.getUUID());
        }
    }

    private static void replayTimers(ServerPlayer actor, ServerPlayer watcher) {
        GuardTimerPacket[] timers = TIMERS.get(actor.getUUID());
        if (timers == null) return;
        for (GuardTimerPacket timer : timers) {
            if (timer == null || timer.endTick() <= actor.level().getGameTime()) continue;
            if (actor == watcher || timer.kind() != GuardTimerPacket.COOLDOWN)
                PacketDistributor.sendToPlayer(watcher, timer);
        }
    }

    private static final class ActiveWave {
        final ServerLevel level;
        final UUID ownerId;
        final Vec3 origin;
        final Vec3 dir;
        final float perHitDmg;
        final int maxTicks;
        int tick;
        boolean buffGranted;
        int fxTotal;
        final Map<Integer, Integer> hitCounts = new HashMap<>();
        final Map<Integer, Integer> lastHitTick = new HashMap<>();

        ActiveWave(ServerLevel level, ServerPlayer owner, Vec3 origin, Vec3 dir, float perHitDmg, int maxTicks) {
            this.level = level;
            this.ownerId = owner.getUUID();
            this.origin = origin;
            this.dir = dir.normalize();
            this.perHitDmg = perHitDmg;
            this.maxTicks = maxTicks;
        }
    }

    private static final class ActiveMissile {
        final ServerLevel level;
        final UUID ownerId;
        Vec3 pos;
        final Vec3 dir;
        final double speedPerTick;
        final float blastDmg;
        final int maxTicks;
        int tick;

        ActiveMissile(ServerLevel level, ServerPlayer owner, Vec3 pos, Vec3 dir, double speedPerTick, float blastDmg, int maxTicks) {
            this.level = level;
            this.ownerId = owner.getUUID();
            this.pos = pos;
            this.dir = dir.normalize();
            this.speedPerTick = speedPerTick;
            this.blastDmg = blastDmg;
            this.maxTicks = maxTicks;
        }
    }

    private static final Map<UUID, Float> BLUE_DR_MULT = new ConcurrentHashMap<>();
    private static final Map<UUID, ParriedHit> PARRIED_HITS = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> RECENT_SWITCH_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_RED_FX_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_BLUE_FX_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, PendingRedCast> PENDING_RED_CASTS = new ConcurrentHashMap<>();
    private static final Map<UUID, RecoverySpeed> RECOVERY_SPEEDS = new ConcurrentHashMap<>();

    private static final List<ActiveWave> ACTIVE_WAVES = new ArrayList<>();
    private static final List<ActiveMissile> ACTIVE_MISSILES = new ArrayList<>();

    /** 教学关监听钩子：(player, isParrySuccess) */
    public static BiConsumer<ServerPlayer, Boolean> trainingHook = null;

    private XuYuShiHandler() {}

    public static void toggleSwitch(ServerPlayer player) {
        ItemStack held = player.getMainHandItem();
        if (!XuYuShiData.hasBundle(held)) return;
        RECENT_SWITCH_TICK.put(player.getUUID(), player.level().getGameTime());

        CompoundTag root = XuYuShiData.readOrInitRoot(held);
        String active = XuYuShiData.getActiveSlot(held);
        boolean hasRed = !XuYuShiData.loadSlot(root, XuYuShiData.KEY_RED, player.registryAccess()).isEmpty();
        boolean hasBlue = !XuYuShiData.loadSlot(root, XuYuShiData.KEY_BLUE, player.registryAccess()).isEmpty();

        String target;
        if (XuYuShiData.SLOT_BODY.equals(active)) {
            target = hasBlue ? XuYuShiData.SLOT_BLUE : (hasRed ? XuYuShiData.SLOT_RED : XuYuShiData.SLOT_BODY);
        } else if (XuYuShiData.SLOT_RED.equals(active)) {
            target = hasBlue ? XuYuShiData.SLOT_BLUE : XuYuShiData.SLOT_BODY;
        } else {
            target = hasRed ? XuYuShiData.SLOT_RED : XuYuShiData.SLOT_BODY;
        }
        if (target.equals(active)) {
            player.displayClientMessage(Component.translatable("message.lensouls.xuyushi.no_weapon")
                    .withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        switchTo(player, target, true);
    }

    public static void switchTo(ServerPlayer player, String targetSlot, boolean triggerSkill) {
        ItemStack held = player.getMainHandItem();
        if (!XuYuShiData.hasBundle(held)) return;
        if (!XuYuShiData.SLOT_BODY.equals(targetSlot)
                && !XuYuShiData.SLOT_RED.equals(targetSlot)
                && !XuYuShiData.SLOT_BLUE.equals(targetSlot)) {
            return;
        }

        String fromSlot = XuYuShiData.getActiveSlot(held);
        if (targetSlot.equals(fromSlot)) return;

        var access = player.registryAccess();
        CompoundTag root = XuYuShiData.readOrInitRoot(held);

        ItemStack targetStack = XuYuShiData.loadSlot(root, XuYuShiData.keyFor(targetSlot), access);
        if (targetStack.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.lensouls.xuyushi.slot_empty")
                    .withStyle(ChatFormatting.YELLOW), true);
            return;
        }

        XuYuShiData.saveSlot(root, XuYuShiData.keyFor(fromSlot), held, access);
        root.remove(XuYuShiData.keyFor(targetSlot));
        root.putString(XuYuShiData.KEY_ACTIVE, targetSlot);
        boolean returningToBody = XuYuShiData.SLOT_BODY.equals(targetSlot);
        boolean defensiveReturn = returningToBody && XuYuShiData.SLOT_RED.equals(fromSlot);
        if (returningToBody) {
            root.putBoolean(XuYuShiData.KEY_BLUE_BODY, defensiveReturn);
        }

        XuYuShiData.stripRoot(targetStack);
        XuYuShiData.writeRoot(targetStack, root);
        player.setItemInHand(InteractionHand.MAIN_HAND, targetStack);

        // 切槽瞬间清掉任何未发出的红槽蓄势，避免前摇与新武器冲突
        cancelPendingRedCast(player, false);
        clearActionSpeed(player);
        RECOVERY_SPEEDS.remove(player.getUUID());

        float side = returningToBody ? (defensiveReturn ? -0.5f : 0f)
                : XuYuShiData.SLOT_RED.equals(targetSlot) ? 1f : -1f;
        boolean isDefensiveTrigger = XuYuShiData.SLOT_BLUE.equals(targetSlot) || defensiveReturn;
        boolean isOffensiveTrigger = XuYuShiData.SLOT_RED.equals(targetSlot);
        long now = player.level().getGameTime();
        long cdUntil = until(player.getUUID(), GuardTimerPacket.COOLDOWN);
        boolean onCooldown = now < cdUntil;
        int switchCue = triggerSkill && !onCooldown
                ? switchCue(isDefensiveTrigger ? XuYuShiData.SLOT_BLUE : targetSlot,
                        ElementFusionHelper.weaponKindOf(targetStack))
                : CombatArtsFxPacket.SWITCH_GENERIC;
        broadcastFx(player, CombatArtsFxPacket.KIND_SWITCH, player.getEyePosition(),
                player.getViewVector(1), switchCue, side);
        if (!triggerSkill) return;

        if (onCooldown) {
            float sec = (cdUntil - now) / 20.0f;
            player.displayClientMessage(Component.translatable("message.lensouls.xuyushi.cooldown",
                    String.format("%.1f", sec)).withStyle(ChatFormatting.GRAY), true);
            return;
        }

        int cdTicks = Math.max(20, (int) Math.round(
                com.plumejade.lensouls.combat.CombatFormulasLoader.xysBaseCooldownTicks()
                        * player.getAttributeValue(ModAttributes.SWITCH_COOLDOWN)));
        if (isOffensiveTrigger) {
            if (RoninSwordArtsHandler.isInStance(player.getUUID())) {
                RoninSwordArtsHandler.exitStance(player, false);
            }
            startTimer(player, GuardTimerPacket.COOLDOWN, cdTicks);
            startRedWindup(player, targetStack);
        } else if (isDefensiveTrigger) {
            startTimer(player, GuardTimerPacket.COOLDOWN, cdTicks);
            fireBlueSkill(player, targetStack);
        }
    }

    private static int switchCue(String slot, ElementFusionHelper.WeaponKind weapon) {
        return switch (slot) {
            case XuYuShiData.SLOT_RED -> switch (weapon) {
                case MELEE -> CombatArtsFxPacket.SWITCH_RED_MELEE;
                case BOW -> CombatArtsFxPacket.SWITCH_RED_BOW;
                case GUN -> CombatArtsFxPacket.SWITCH_RED_GUN;
                case NONE -> CombatArtsFxPacket.SWITCH_GENERIC;
            };
            case XuYuShiData.SLOT_BLUE -> switch (weapon) {
                case MELEE -> CombatArtsFxPacket.SWITCH_BLUE_MELEE;
                case BOW, GUN -> CombatArtsFxPacket.SWITCH_BLUE_RANGED;
                case NONE -> CombatArtsFxPacket.SWITCH_GENERIC;
            };
            default -> CombatArtsFxPacket.SWITCH_GENERIC;
        };
    }

    private static int maxElementLevel(ItemStack weapon) {
        int max = 0;
        for (int lvl : ItemElementActivityLoader.getLevels(weapon).values()) {
            if (lvl > max) max = lvl;
        }
        return max;
    }

    private static ElementFusionHelper.WeaponKind normalizeRedKind(ElementFusionHelper.WeaponKind kind) {
        if (kind == ElementFusionHelper.WeaponKind.GUN) return ElementFusionHelper.WeaponKind.GUN;
        if (kind == ElementFusionHelper.WeaponKind.BOW) return ElementFusionHelper.WeaponKind.BOW;
        return ElementFusionHelper.WeaponKind.MELEE;
    }

    private static int windupSubtype(ElementFusionHelper.WeaponKind kind) {
        return switch (normalizeRedKind(kind)) {
            case BOW -> CombatArtsFxPacket.XYS_WINDUP_BOW;
            case GUN -> CombatArtsFxPacket.XYS_WINDUP_GUN;
            default -> CombatArtsFxPacket.XYS_WINDUP_MELEE;
        };
    }

    private static int windupTicks(ElementFusionHelper.WeaponKind kind) {
        return switch (normalizeRedKind(kind)) {
            case BOW -> WINDUP_TICKS_BOW;
            case GUN -> WINDUP_TICKS_GUN;
            default -> WINDUP_TICKS_MELEE;
        };
    }

    private static double windupSpeedPenalty(ElementFusionHelper.WeaponKind kind) {
        return switch (normalizeRedKind(kind)) {
            case BOW -> -0.35;
            case GUN -> -0.20;
            default -> -0.30;
        };
    }

    private static void startRedWindup(ServerPlayer player, ItemStack weapon) {
        if (!(player.level() instanceof ServerLevel sl)) return;
        ElementFusionHelper.WeaponKind kind = normalizeRedKind(ElementFusionHelper.weaponKindOf(weapon));
        int ticks = windupTicks(kind);
        long fireTick = sl.getGameTime() + ticks;
        PENDING_RED_CASTS.put(player.getUUID(), new PendingRedCast(sl, kind, player.getInventory().selected, fireTick));
        RECOVERY_SPEEDS.remove(player.getUUID());
        applyActionSpeed(player, windupSpeedPenalty(kind));
        broadcastFx(player, CombatArtsFxPacket.KIND_XYS_RED_WINDUP,
                player.getEyePosition(), player.getViewVector(1.0f), ticks / 20.0f, windupSubtype(kind));
    }

    private static void cancelPendingRedCast(ServerPlayer player, boolean broadcastCancel) {
        PendingRedCast removed = PENDING_RED_CASTS.remove(player.getUUID());
        if (removed != null) {
            clearActionSpeed(player);
            if (broadcastCancel) {
                broadcastFx(player, CombatArtsFxPacket.KIND_XYS_RED_WINDUP,
                        player.getEyePosition(), player.getViewVector(1.0f), 0f, windupSubtype(removed.kind()));
            }
        }
    }

    private static void applyRedImpulse(ServerPlayer player, ElementFusionHelper.WeaponKind kind) {
        if (player.isPassenger() || player.getAbilities().flying || player.isFallFlying()
                || player.onClimbable() || player.isSpectator()) {
            return;
        }
        Vec3 look = player.getViewVector(1.0f);
        Vec3 fwd = new Vec3(look.x, 0.0, look.z);
        if (fwd.lengthSqr() < 1e-4) return;
        fwd = fwd.normalize();

        double mag;
        double microHop = 0.0;
        switch (normalizeRedKind(kind)) {
            case BOW -> mag = -0.13;
            case GUN -> mag = -0.26;
            default -> {
                mag = 0.38;
                if (player.onGround() && !player.isInWater()) microHop = 0.04;
            }
        }
        if (!player.onGround() || player.isInWater()) {
            mag *= 0.5;
        }

        Vec3 pushDir = mag >= 0.0 ? fwd : fwd.scale(-1.0);
        double pushAmt = Math.abs(mag);
        Vec3 cur = player.getDeltaMovement();
        double along = cur.x * pushDir.x + cur.z * pushDir.z;
        double maxAlong = pushAmt + 0.24;
        double add = Math.min(pushAmt, Math.max(0.0, maxAlong - Math.max(0.0, along)));
        if (add > 1e-4 || microHop > 0.0) {
            double newY = microHop > 0.0 ? Math.max(cur.y, microHop) : cur.y;
            player.setDeltaMovement(cur.x + pushDir.x * add, newY, cur.z + pushDir.z * add);
            player.hurtMarked = true;
        }
    }

    private static void startRedRecoverySpeed(ServerPlayer player, ElementFusionHelper.WeaponKind kind) {
        long now = player.level().getGameTime();
        switch (normalizeRedKind(kind)) {
            case BOW -> {
                applyActionSpeed(player, -0.15);
                RECOVERY_SPEEDS.put(player.getUUID(), new RecoverySpeed(now, now + 3, -0.15));
            }
            case GUN -> {
                applyActionSpeed(player, -0.22);
                RECOVERY_SPEEDS.put(player.getUUID(), new RecoverySpeed(now, now + 4, -0.22));
            }
            default -> {
                // 近战出刀瞬清减速释放前冲垫步，2 tick 后收刀末段轻压 3 tick 定步
                clearActionSpeed(player);
                RECOVERY_SPEEDS.put(player.getUUID(), new RecoverySpeed(now + 2, now + 5, -0.15));
            }
        }
    }

    private static void applyActionSpeed(ServerPlayer player, double amount) {
        AttributeInstance inst = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (inst == null) return;
        AttributeModifier old = inst.getModifier(XYS_ACTION_SPEED_MOD);
        if (old != null && Math.abs(old.amount() - amount) < 0.005) return;
        if (old != null) inst.removeModifier(XYS_ACTION_SPEED_MOD);
        inst.addTransientModifier(new AttributeModifier(XYS_ACTION_SPEED_MOD, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    private static void clearActionSpeed(ServerPlayer player) {
        AttributeInstance inst = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (inst != null && inst.getModifier(XYS_ACTION_SPEED_MOD) != null) {
            inst.removeModifier(XYS_ACTION_SPEED_MOD);
        }
    }

    private static void fireRedSkill(ServerPlayer player, ItemStack weapon) {
        if (!(player.level() instanceof ServerLevel sl)) return;
        ElementFusionHelper.WeaponKind kind = ElementFusionHelper.weaponKindOf(weapon);
        double atk = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        int maxElem = maxElementLevel(weapon);
        Vec3 eye = player.getEyePosition();
        Vec3 dir = player.getViewVector(1.0f).normalize();

        double skillDmgMult = player.getAttributeValue(ModAttributes.SWITCH_SKILL_DAMAGE);
        if (kind == ElementFusionHelper.WeaponKind.GUN) {
            double reinfPts = com.plumejade.lensouls.reinforce.ReinforceHelper.totalReinforceAttackPoints(weapon);
            int usedCnt = com.plumejade.lensouls.reinforce.ReinforceHelper.usedCount(weapon);
            double stageFloor = com.plumejade.lensouls.combat.CombatFormulasLoader.xysRedGunStageFloor(
                    com.plumejade.lensouls.combat.TierSuppressionHandler.unlockedStage(player));
            double msMult = 1.0 + Math.min(
                    com.plumejade.lensouls.combat.CombatFormulasLoader.meleeMilestoneCap(),
                    usedCnt * com.plumejade.lensouls.combat.CombatFormulasLoader.meleeMilestonePerCount());
            double gunPower = (stageFloor
                    + maxElem * com.plumejade.lensouls.combat.CombatFormulasLoader.xysRedGunElemPerLevel()
                    + reinfPts * com.plumejade.lensouls.combat.CombatFormulasLoader.xysRedGunReinfWeight()) * msMult;
            double basePower = Math.max(atk, gunPower);
            float blastDmg = (float) (basePower * com.plumejade.lensouls.combat.CombatFormulasLoader.xysRedGunSkillMult() * skillDmgMult);
            Vec3 spawn = eye.add(dir.scale(0.8)).subtract(0, 0.12, 0);
            double speedPerTick = 1.65;
            ACTIVE_MISSILES.add(new ActiveMissile(sl, player, spawn, dir, speedPerTick, blastDmg, 11));
            broadcastFx(player, CombatArtsFxPacket.KIND_XYS_RED_GUN_LAUNCH, spawn, dir, (float) (speedPerTick * 20.0), 0f);
        } else if (kind == ElementFusionHelper.WeaponKind.BOW) {
            int powerLvl = player.registryAccess().lookup(Registries.ENCHANTMENT)
                    .flatMap(reg -> reg.get(Enchantments.POWER))
                    .map(weapon::getEnchantmentLevel)
                    .orElse(0);
            double basePower = Math.max(atk, 9.0 + maxElem * 3.5 + powerLvl * 2.5);
            float dmg = (float) (basePower * com.plumejade.lensouls.combat.CombatFormulasLoader.xysRedBowSkillMult() * skillDmgMult);
            float beamLen = 16.0f;
            Vec3 end = eye.add(dir.scale(beamLen));
            boolean hitAny = false;
            List<LivingEntity> candidates = new ArrayList<>();
            for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class,
                    new AABB(eye, end).inflate(1.7), en -> en != player && en.isAlive() && AllyFilter.isEnemyOf(player, en))) {
                if (distToSeg(e.getBoundingBox().getCenter(), eye, end) <= 1.85) {
                    candidates.add(e);
                }
            }
            candidates.sort(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(eye)));
            int pierceIdx = 0;
            for (LivingEntity e : candidates) {
                if (!CombatArtDamage.hit(e, player.damageSources().playerAttack(player), dmg)) continue;
                hitAny = true;
                if (pierceIdx < 6) {
                    pierceIdx++;
                    broadcastFx(player, CombatArtsFxPacket.KIND_XYS_HIT,
                            e.getBoundingBox().getCenter(), dir, pierceIdx, CombatArtsFxPacket.XYS_HIT_BOW);
                }
            }
            broadcastFx(player, CombatArtsFxPacket.KIND_XYS_RED_BOW_BEAM, eye.subtract(0, 0.12, 0), dir, beamLen, 0f);
            if (hitAny) {
                grantRedBuff(player);
            }
        } else {
            double basePower = Math.max(6.0, atk);
            float perHitDmg = (float) (basePower * com.plumejade.lensouls.combat.CombatFormulasLoader.xysRedMeleePerHitMult() * skillDmgMult); // 最多 3 段帧伤
            Vec3 start = eye.add(dir.scale(0.9)).subtract(0, 0.25, 0);
            ACTIVE_WAVES.add(new ActiveWave(sl, player, start, dir, perHitDmg, 9));
            broadcastFx(player, CombatArtsFxPacket.KIND_XYS_RED_MELEE_WAVE, start, dir, 10.8f, 0f);
        }

        player.displayClientMessage(Component.translatable("message.lensouls.xuyushi.red_triggered")
                .withStyle(ChatFormatting.RED), true);
    }

    private static void fireBlueSkill(ServerPlayer player, ItemStack weapon) {
        ElementFusionHelper.WeaponKind kind = ElementFusionHelper.weaponKindOf(weapon);
        Vec3 center = player.position().add(0, 1.0, 0);
        Vec3 look = player.getViewVector(1.0f).normalize();
        if (kind == ElementFusionHelper.WeaponKind.MELEE) {
            int parryTicks = Math.max(6, (int) Math.round(
                    com.plumejade.lensouls.combat.CombatFormulasLoader.xysParryWindowTicks()
                            * player.getAttributeValue(ModAttributes.SWITCH_PARRY_BONUS)));
            startTimer(player, GuardTimerPacket.PARRY, parryTicks);
            broadcastFx(player, CombatArtsFxPacket.KIND_XYS_BLUE_PARRY_STANCE, center, look, parryTicks / 20.0f, 0f);
            player.displayClientMessage(Component.translatable("message.lensouls.xuyushi.blue_parry_ready")
                    .withStyle(ChatFormatting.AQUA), true);
        } else {
            UUID id = player.getUUID();
            long now = player.level().getGameTime();
            boolean keepStronger = now < until(id, GuardTimerPacket.GUARD)
                    && BLUE_DR_MULT.getOrDefault(id, 1.0f) < RANGED_GUARD_DR_MULT;
            if (!keepStronger) {
                BLUE_DR_MULT.put(id, RANGED_GUARD_DR_MULT);
                startTimer(player, GuardTimerPacket.GUARD, RANGED_GUARD_TICKS);
            }
            broadcastFx(player, CombatArtsFxPacket.KIND_XYS_BLUE_RANGED_GUARD, center, look, 1.0f, 0f);
            player.displayClientMessage(Component.translatable("message.lensouls.xuyushi.blue_ranged_guard")
                    .withStyle(ChatFormatting.AQUA), true);
        }
    }

    private static void grantRedBuff(ServerPlayer player) {
        long buffTicks = Math.max(20L, Math.round(80.0 * player.getAttributeValue(ModAttributes.SWITCH_RED_DURATION)));
        startTimer(player, GuardTimerPacket.RED, (int) buffTicks);
        Vec3 center = player.position().add(0, 1.0, 0);
        broadcastFx(player, CombatArtsFxPacket.KIND_XYS_RED_BUFF_ACTIVATE, center, player.getViewVector(1.0f), 1.0f, 0f);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (ACTIVE_WAVES.isEmpty() && ACTIVE_MISSILES.isEmpty()
                && PENDING_RED_CASTS.isEmpty() && RECOVERY_SPEEDS.isEmpty()) return;
        var playerList = event.getServer().getPlayerList();

        // 0a) 红槽前摇卡点释放（实时准星方向）与切走自动取消
        if (!PENDING_RED_CASTS.isEmpty()) {
            Iterator<Map.Entry<UUID, PendingRedCast>> pit = PENDING_RED_CASTS.entrySet().iterator();
            while (pit.hasNext()) {
                Map.Entry<UUID, PendingRedCast> entry = pit.next();
                ServerPlayer owner = playerList.getPlayer(entry.getKey());
                PendingRedCast pending = entry.getValue();
                if (owner == null) {
                    pit.remove();
                    continue;
                }
                ItemStack held = owner.getMainHandItem();
                boolean valid = owner.isAlive()
                        && !owner.isSpectator()
                        && owner.level() == pending.level()
                        && owner.getInventory().selected == pending.selectedSlot()
                        && XuYuShiData.hasBundle(held)
                        && XuYuShiData.SLOT_RED.equals(XuYuShiData.getActiveSlot(held))
                        && normalizeRedKind(ElementFusionHelper.weaponKindOf(held)) == pending.kind();
                if (!valid) {
                    pit.remove();
                    clearActionSpeed(owner);
                    broadcastFx(owner, CombatArtsFxPacket.KIND_XYS_RED_WINDUP,
                            owner.getEyePosition(), owner.getViewVector(1.0f), 0f, windupSubtype(pending.kind()));
                    continue;
                }
                if (owner.level().getGameTime() >= pending.fireTick()) {
                    pit.remove();
                    fireRedSkill(owner, held);
                    applyRedImpulse(owner, pending.kind());
                    startRedRecoverySpeed(owner, pending.kind());
                    BossPhotoProjHelper.triggerSwitchSalvo(owner, null);
                    if (trainingHook != null) trainingHook.accept(owner, false);
                }
            }
        }

        // 0b) 红槽收势移速压制逐步释放与清理
        if (!RECOVERY_SPEEDS.isEmpty()) {
            Iterator<Map.Entry<UUID, RecoverySpeed>> rit = RECOVERY_SPEEDS.entrySet().iterator();
            while (rit.hasNext()) {
                Map.Entry<UUID, RecoverySpeed> entry = rit.next();
                ServerPlayer owner = playerList.getPlayer(entry.getKey());
                RecoverySpeed rec = entry.getValue();
                if (owner == null) {
                    rit.remove();
                    continue;
                }
                long now = owner.level().getGameTime();
                if (!owner.isAlive() || now >= rec.endTick()) {
                    clearActionSpeed(owner);
                    rit.remove();
                } else if (now >= rec.delayUntilTick()) {
                    applyActionSpeed(owner, rec.amount());
                }
            }
        }

        // 1) 推进中的红槽近战剑气（最多 3 段快速帧伤）
        Iterator<ActiveWave> wit = ACTIVE_WAVES.iterator();
        while (wit.hasNext()) {
            ActiveWave w = wit.next();
            ServerPlayer owner = playerList.getPlayer(w.ownerId);
            if (owner == null || !owner.isAlive() || owner.level() != w.level) {
                wit.remove();
                continue;
            }
            w.tick++;
            double travel = w.tick * 1.2;
            Vec3 center = w.origin.add(w.dir.scale(travel));
            AABB hitBox = new AABB(center, center).inflate(1.9, 1.4, 1.9);
            int fxInTick = 0;

            for (LivingEntity target : w.level.getEntitiesOfClass(LivingEntity.class, hitBox,
                    e -> e != owner && e.isAlive() && AllyFilter.isEnemyOf(owner, e))) {
                int tid = target.getId();
                int count = w.hitCounts.getOrDefault(tid, 0);
                int last = w.lastHitTick.getOrDefault(tid, -10);
                if (count >= 3 || w.tick - last < 3) continue;

                int immunity = target.invulnerableTime;
                target.invulnerableTime = 0;
                if (!CombatArtDamage.hit(target, owner.damageSources().playerAttack(owner), w.perHitDmg)) {
                    target.invulnerableTime = immunity;
                    continue;
                }
                if (fxInTick < 3 && w.fxTotal < 12) {
                    fxInTick++;
                    w.fxTotal++;
                    broadcastFx(owner, CombatArtsFxPacket.KIND_XYS_HIT,
                            target.getBoundingBox().getCenter(), w.dir, count + 1, CombatArtsFxPacket.XYS_HIT_MELEE);
                }
                w.hitCounts.put(tid, count + 1);
                w.lastHitTick.put(tid, w.tick);
                if (!w.buffGranted) {
                    w.buffGranted = true;
                    grantRedBuff(owner);
                }
            }
            if (w.tick >= w.maxTicks) {
                wit.remove();
            }
        }

        // 2) 飞行中的红槽枪械爆裂飞弹
        Iterator<ActiveMissile> mit = ACTIVE_MISSILES.iterator();
        while (mit.hasNext()) {
            ActiveMissile m = mit.next();
            ServerPlayer owner = playerList.getPlayer(m.ownerId);
            if (owner == null || !owner.isAlive() || owner.level() != m.level) {
                mit.remove();
                continue;
            }
            m.tick++;
            Vec3 next = m.pos.add(m.dir.scale(m.speedPerTick));
            HitResult blockHit = m.level.clip(new ClipContext(m.pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
            boolean explode = false;
            Vec3 impact = next;
            if (blockHit.getType() != HitResult.Type.MISS) {
                impact = blockHit.getLocation();
                explode = true;
            } else {
                List<LivingEntity> hits = m.level.getEntitiesOfClass(LivingEntity.class,
                        new AABB(m.pos, next).inflate(1.1),
                        e -> e != owner && e.isAlive() && AllyFilter.isEnemyOf(owner, e));
                if (!hits.isEmpty()) {
                    impact = hits.get(0).getBoundingBox().getCenter();
                    explode = true;
                }
            }
            if (m.tick >= m.maxTicks) {
                explode = true;
            }
            m.pos = next;
            if (explode) {
                boolean hitAny = false;
                for (LivingEntity e : m.level.getEntitiesOfClass(LivingEntity.class,
                        new AABB(impact, impact).inflate(3.8),
                        en -> en != owner && en.isAlive() && AllyFilter.isEnemyOf(owner, en))) {
                    hitAny |= CombatArtDamage.hit(e, owner.damageSources().playerAttack(owner), m.blastDmg);
                }
                broadcastFx(owner, CombatArtsFxPacket.KIND_XYS_RED_GUN_EXPLODE, impact, blockHit instanceof net.minecraft.world.phys.BlockHitResult block && block.getType() == HitResult.Type.BLOCK
                        ? Vec3.atLowerCornerOf(block.getDirection().getNormal()) : m.dir.reverse(), 3.8f, hitAny ? 1 : 0);
                if (hitAny) {
                    grantRedBuff(owner);
                }
                mit.remove();
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getAmount() <= 0) return;
        UUID id = player.getUUID();
        long now = player.level().getGameTime();
        DamageSource source = event.getSource();
        if (now >= until(id, GuardTimerPacket.PARRY) || source.is(COUNTER) || source.is(DamageTypes.THORNS)
                || !(source.getEntity() instanceof LivingEntity enemy)
                || !AllyFilter.isEnemyOf(player, enemy)) {
            RoninSwordArtsHandler.interruptOnDamage(event);
            return;
        }

        // Consume before nested damage events. Counter damage has its own cooldown-bypass tag.
        startTimer(player, GuardTimerPacket.PARRY, 0);
        PARRIED_HITS.put(id, new ParriedHit(now, source));
        float incoming = event.getAmount();
        event.setAmount(0f);
        event.setCanceled(true);
        player.heal((float) (player.getMaxHealth() * 0.12 * player.getAttributeValue(ModAttributes.SWITCH_PARRY_BONUS)));
        BLUE_DR_MULT.put(id, PARRY_SUCCESS_DR_MULT);
        startTimer(player, GuardTimerPacket.GUARD, PARRY_GUARD_TICKS);
        CounterRiposteTracker.grant(player, 100);
        LAST_BLUE_FX_TICK.put(id, now);
        boolean enemyInLevel = enemy.isAlive() && enemy.level() == player.level();
        Vec3 chest = player.getEyePosition().subtract(0, 0.32, 0);
        Vec3 look = player.getViewVector(1.0f);
        Vec3 target = enemyInLevel ? enemy.getBoundingBox().getCenter() : chest.add(look);
        Vec3 toTarget = target.subtract(chest);
        Vec3 dir = toTarget.lengthSqr() > 1e-6 ? toTarget.normalize() : look;
        Vec3 contact = chest.add(dir.scale(0.88));
        broadcastFx(player, CombatArtsFxPacket.KIND_XYS_BLUE_PARRY_SUCCESS, contact, dir, 1, 0);
        boolean ranged = source.is(DamageTypeTags.IS_PROJECTILE) || !source.isDirect();
        double reach = 5.0 + enemy.getBbWidth() * 0.5;
        if (enemyInLevel && (ranged || player.distanceToSqr(enemy) <= reach * reach)) {
            double attack = Math.max(2, player.getAttributeValue(Attributes.ATTACK_DAMAGE));
            float damage = (float) (attack * 0.8 + Math.min(incoming * 0.35, attack));
            DamageSource counter = new DamageSource(player.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                    .getHolderOrThrow(COUNTER), player);
            if (CombatArtDamage.hit(enemy, counter, damage)) {
                broadcastFx(player, CombatArtsFxPacket.KIND_COUNTER, contact, dir,
                        (float) contact.distanceTo(target), ranged ? 1 : 0);
                if (!ranged) enemy.knockback(0.32, -dir.x, -dir.z);
            }
        }
        player.displayClientMessage(Component.translatable("message.lensouls.xuyushi.parry_success")
                .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), true);
        if (trainingHook != null) trainingHook.accept(player, true);
    }

    @SubscribeEvent
    public static void onDamagePre(LivingDamageEvent.Pre event) {
        if (!(event.getEntity().level() instanceof ServerLevel sl) || event.getNewDamage() <= 0) return;
        long now = sl.getGameTime();
        if (event.getSource().getEntity() instanceof ServerPlayer attacker
                && now < until(attacker.getUUID(), GuardTimerPacket.RED))
            event.setNewDamage(event.getNewDamage() * 1.20f);
        if (event.getEntity() instanceof ServerPlayer defender) {
            UUID defenderId = defender.getUUID();
            ParriedHit parried = PARRIED_HITS.get(defenderId);
            boolean skipParriedHit = false;
            if (parried != null) {
                if (parried.tick() == now && parried.source() == event.getSource()) {
                    PARRIED_HITS.remove(defenderId, parried);
                    event.setNewDamage(0f);
                    skipParriedHit = true;
                } else if (parried.tick() < now) {
                    PARRIED_HITS.remove(defenderId, parried);
                }
            }
            if (!skipParriedHit) {
                float drMult = 1.0f;
                if (now < until(defenderId, GuardTimerPacket.GUARD)) {
                    drMult = Math.min(drMult, BLUE_DR_MULT.getOrDefault(defenderId, 1.0f));
                }
                if (now < until(defenderId, GuardTimerPacket.PARRY)) {
                    drMult = Math.min(drMult, PARRY_STANCE_DR_MULT);
                }
                if (drMult < 1.0f) {
                    event.setNewDamage(event.getNewDamage() * drMult);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onDamagePost(LivingDamageEvent.Post event) {
        if (!(event.getEntity().level() instanceof ServerLevel sl) || event.getNewDamage() <= 0) return;
        long now = sl.getGameTime();
        if (event.getSource().getEntity() instanceof ServerPlayer attacker) {
            UUID id = attacker.getUUID();
            if (now < until(id, GuardTimerPacket.RED)) {
                if (now - LAST_RED_FX_TICK.getOrDefault(id, -100L) >= 4) {
                    LAST_RED_FX_TICK.put(id, now);
                    broadcastFx(attacker, CombatArtsFxPacket.KIND_XYS_RED_BUFF_HIT,
                            event.getEntity().getBoundingBox().getCenter(), attacker.getViewVector(1), 1, 0);
                }
            }
        }
        if (event.getEntity() instanceof ServerPlayer defender) {
            UUID id = defender.getUUID();
            if (now >= until(id, GuardTimerPacket.GUARD) && now >= until(id, GuardTimerPacket.PARRY)) return;
            if (now - LAST_BLUE_FX_TICK.getOrDefault(id, -100L) >= 5) {
                LAST_BLUE_FX_TICK.put(id, now);
                Vec3 center = defender.position().add(0, 1.1, 0);
                Vec3 from = event.getSource().getSourcePosition();
                Vec3 normal = from == null ? defender.getViewVector(1) : from.subtract(center).normalize();
                broadcastFx(defender, CombatArtsFxPacket.KIND_XYS_BLUE_DR_HIT,
                        center.add(normal.scale(0.72)), normal, 1, 0);
            }
        }
    }

    @SubscribeEvent
    public static void onItemToss(ItemTossEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player)) return;
        ItemStack tossed = event.getEntity().getItem();
        if (!XuYuShiData.isQProtected(tossed, player.registryAccess())) return;
        long now = player.level().getGameTime();
        long lastSwitch = RECENT_SWITCH_TICK.getOrDefault(player.getUUID(), -100L);
        if (now - lastSwitch <= 4L) {
            event.setCanceled(true);
            if (player.getMainHandItem().isEmpty()) {
                player.setItemInHand(InteractionHand.MAIN_HAND, tossed);
            } else if (!player.getInventory().add(tossed)) {
                player.getInventory().placeItemBackInInventory(tossed);
            }
            player.getInventory().setChanged();
        }
    }

    /** 防碎裂吞物：携带「虚与实」数据的原生武器碎裂时，安全弹出其余槽位物品。 */
    @SubscribeEvent
    public static void onItemDestroy(PlayerDestroyItemEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ItemStack original = event.getOriginal();
        if (!XuYuShiData.hasBundle(original) || original.getItem() instanceof XuYuShiItem) return;
        List<ItemStack> rescued = XuYuShiData.extractOthersOnBreak(original, player.registryAccess());
        for (ItemStack s : rescued) {
            if (!player.getInventory().add(s)) {
                player.drop(s, false);
            }
        }
        if (!rescued.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.lensouls.xuyushi.rescued_on_break")
                    .withStyle(ChatFormatting.GOLD), true);
        }
    }

    /** 铁砧保数据：强化/修复携带「虚与实」数据的原生武器时保留数据包。 */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onAnvilUpdate(AnvilUpdateEvent event) {
        ItemStack left = event.getLeft();
        ItemStack out = event.getOutput();
        if (XuYuShiData.hasBundle(left) && !out.isEmpty()) {
            XuYuShiData.preserveBundle(left, out);
        }
    }

    @SubscribeEvent
    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        if (event.getEntity() instanceof ServerPlayer player) {
            clearActionSpeed(player);
        }
        clearPlayer(id);
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            UUID id = player.getUUID();
            cancelPendingRedCast(player, true);
            clearActionSpeed(player);
            if (TIMERS.containsKey(id)) {
                for (int kind = 0; kind <= GuardTimerPacket.PARRY; kind++) startTimer(player, kind, 0);
            }
            clearPlayer(id);
        }
    }

    private static void clearPlayer(UUID id) {
        TIMERS.remove(id);
        BLUE_DR_MULT.remove(id);
        PARRIED_HITS.remove(id);
        RECENT_SWITCH_TICK.remove(id);
        LAST_RED_FX_TICK.remove(id);
        LAST_BLUE_FX_TICK.remove(id);
        PENDING_RED_CASTS.remove(id);
        RECOVERY_SPEEDS.remove(id);
    }

    private static void broadcastFx(ServerPlayer player, int kind, Vec3 pos, Vec3 dir, float scale, float extra) {
        Vec3 n = dir.lengthSqr() > 1e-6 ? dir.normalize() : new Vec3(0, 0, 1);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                new CombatArtsFxPacket(kind, player.getId(), player.level().getGameTime(),
                        pos.x, pos.y, pos.z,
                        (float) n.x, (float) n.y, (float) n.z,
                        scale, extra));
    }

    private static double distToSeg(Vec3 p, Vec3 a, Vec3 b) {
        Vec3 ab = b.subtract(a);
        double len2 = ab.lengthSqr();
        if (len2 < 1e-6) return p.distanceTo(a);
        double t = Math.max(0.0, Math.min(1.0, p.subtract(a).dot(ab) / len2));
        return p.distanceTo(a.add(ab.scale(t)));
    }

    public static void clearAll() {
        TIMERS.clear();
        BLUE_DR_MULT.clear();
        PARRIED_HITS.clear();
        RECENT_SWITCH_TICK.clear();
        LAST_RED_FX_TICK.clear();
        LAST_BLUE_FX_TICK.clear();
        PENDING_RED_CASTS.clear();
        RECOVERY_SPEEDS.clear();
        ACTIVE_WAVES.clear();
        ACTIVE_MISSILES.clear();
    }
}

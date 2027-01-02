package com.plumejade.lensouls.combat.ronin;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.ability.CameraStacks;
import com.plumejade.lensouls.attribute.ModAttributes;
import com.plumejade.lensouls.combat.CombatArtDamage;
import com.plumejade.lensouls.combat.ElementFusionHelper;
import com.plumejade.lensouls.combat.origin.OriginAttachments;
import com.plumejade.lensouls.combat.origin.PlayerOrigin;
import com.plumejade.lensouls.combat.vfx.CombatArtsFxPacket;
import com.plumejade.lensouls.config.ItemElementActivityLoader;
import com.plumejade.lensouls.integration.ParagliderStamina;
import com.plumejade.lensouls.item.DimensionalGunItem;
import com.plumejade.lensouls.item.GravityGunItem;
import com.plumejade.lensouls.util.AllyFilter;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

/**
 * 浪人剑技服务端状态机（力击三段完美窗 / 迅击自由转向突进斩 / 弱霸体 / 滑翔伞精力闭环）。
 * 全部视觉与音效统一走 {@link CombatArtsFxPacket} 3D 体积特效与定制 .ogg 单音，零原版粒子/音效。
 */
public final class RoninSwordArtsHandler {

    private static final double BASE_STAMINA_PER_TICK = 12.0;
    private static final double VIRTUAL_MAX_STAMINA = 1000.0;
    private static final double VIRTUAL_REGEN_PER_TICK = 16.0;
    private static final int RELEASE_COOLDOWN_TICKS = 7; // 0.35s 防白嫖短冷却
    private static final int STAMINA_RECOVERY_DELAY_TICKS = 10;
    private static final double MIN_ENTER_STAMINA_RATIO = 0.10;
    private static final ResourceLocation STANCE_SPEED_MOD =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "ronin_swift_speed");

    private static final class PlayerState {
        RoninArtMode mode = RoninArtMode.POWER_STRIKE;
        boolean inStance = false;
        int stanceTicks = 0;
        boolean wasInPerfect = false;
        double virtualStamina = VIRTUAL_MAX_STAMINA;
        double currentSpeedBonus = 0.0;
        long cooldownUntilTick = -1L;
    }

    private static final Map<UUID, PlayerState> STATES = new ConcurrentHashMap<>();
    private static final Set<UUID> TEMP_TRAINING_GRANT = ConcurrentHashMap.newKeySet();

    /** 教学关监听钩子（完美力击 / 迅击突进斩） */
    public static BiConsumer<ServerPlayer, Boolean> trainingHook = null;

    private RoninSwordArtsHandler() {}

    public static void setTempTrainingGrant(UUID playerId, boolean granted) {
        if (granted) TEMP_TRAINING_GRANT.add(playerId);
        else TEMP_TRAINING_GRANT.remove(playerId);
    }

    public static boolean hasRoninPermission(Player player) {
        if (player == null) return false;
        if (TEMP_TRAINING_GRANT.contains(player.getUUID())) return true;
        // 联机客户端也能直接根据当前所在教学维度判断权限，不依赖服务端静态集合
        if (com.plumejade.lensouls.training.TrainingDimension.in(player.level())) {
            return true;
        }
        return OriginAttachments.get(player) == PlayerOrigin.RONIN;
    }

    /** 严格近战资格：非相机、非弓弩、非次元/引力枪、非 Iron 枪械、且不含 TaCZ GunId（排除机兵近战）。 */
    public static boolean isEligibleMelee(Player player, ItemStack stack) {
        if (player == null || stack == null || stack.isEmpty()) return false;
        if (!hasRoninPermission(player)) return false;
        if (CameraStacks.isCamera(stack)) return false;
        Item item = stack.getItem();
        if (item instanceof ProjectileWeaponItem) return false;
        if (item instanceof DimensionalGunItem || item instanceof GravityGunItem) return false;
        if (ElementFusionHelper.isIronGun(stack)) return false;
        if (ItemElementActivityLoader.resolveGunId(stack) != null) return false;
        if (item instanceof SwordItem || item instanceof AxeItem || item instanceof TridentItem
                || item instanceof MaceItem || item instanceof TieredItem
                || item instanceof com.plumejade.lensouls.combat.xuyushi.XuYuShiItem) {
            return true;
        }
        final boolean[] hasAtk = {false};
        stack.forEachModifier(EquipmentSlotGroup.MAINHAND, (attr, mod) -> {
            if (attr.equals(Attributes.ATTACK_DAMAGE) && mod.amount() > 0) hasAtk[0] = true;
        });
        return hasAtk[0];
    }

    public static boolean isInStance(UUID uuid) {
        PlayerState st = STATES.get(uuid);
        return st != null && st.inStance;
    }

    public static RoninArtMode getMode(UUID uuid) {
        PlayerState st = STATES.get(uuid);
        return st == null ? RoninArtMode.POWER_STRIKE : st.mode;
    }

    public static void toggleMode(ServerPlayer player) {
        PlayerState st = state(player);
        st.mode = st.mode.toggle();
        if (st.inStance) exitStance(player, false);
        player.displayClientMessage(Component.translatable(
                st.mode == RoninArtMode.POWER_STRIKE
                        ? "message.lensouls.ronin.mode_power"
                        : "message.lensouls.ronin.mode_swift"), true);
        sync(player, st, 0f, false, false);
    }

    public static void setMode(ServerPlayer player, RoninArtMode mode) {
        PlayerState st = state(player);
        st.mode = mode == null ? RoninArtMode.POWER_STRIKE : mode;
        if (st.inStance) exitStance(player, false);
        player.displayClientMessage(Component.translatable(
                st.mode == RoninArtMode.POWER_STRIKE
                        ? "message.lensouls.ronin.mode_power"
                        : "message.lensouls.ronin.mode_swift"), true);
        sync(player, st, 0f, false, false);
    }

    public static void toggleStance(ServerPlayer player) {
        if (state(player).inStance) exitStance(player, false);
        else enterStance(player);
    }

    public static void enterStance(ServerPlayer player) {
        if (!hasRoninPermission(player)) {
            player.displayClientMessage(Component.translatable("message.lensouls.ronin.origin_required")
                    .withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        if (!isEligibleMelee(player, player.getMainHandItem())) {
            player.displayClientMessage(Component.translatable("message.lensouls.ronin.melee_required")
                    .withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        PlayerState st = state(player);
        if (st.inStance) return;
        long nowTick = player.level().getGameTime();
        if (nowTick < st.cooldownUntilTick) return;

        // 精力入门检查：防止 0 精力瞬间进架势白嫖斩击或反复闪现
        boolean lowStamina;
        if (ParagliderStamina.available()) {
            double r = ParagliderStamina.ratio(player);
            lowStamina = ParagliderStamina.isDepleted(player)
                    || (Double.isFinite(r) && r < MIN_ENTER_STAMINA_RATIO);
        } else {
            lowStamina = st.virtualStamina < VIRTUAL_MAX_STAMINA * MIN_ENTER_STAMINA_RATIO;
        }
        if (lowStamina) {
            player.displayClientMessage(Component.translatable("message.lensouls.ronin.low_stamina")
                    .withStyle(ChatFormatting.GRAY), true);
            return;
        }

        st.inStance = true;
        st.stanceTicks = 0;
        st.wasInPerfect = false;
        st.currentSpeedBonus = 0.0;
        applyStanceSpeed(player, st.mode == RoninArtMode.POWER_STRIKE ? -0.15 : 0.15);
        broadcastFx(player, CombatArtsFxPacket.KIND_RONIN_STANCE_ENTER,
                player.position().add(0, 0.9, 0), player.getViewVector(1.0f), (float) player.getAttributeValue(ModAttributes.RONIN_CHARGE_SPEED), st.mode.index());
        sync(player, st, 0f, false, false);
    }

    public static void exitStance(ServerPlayer player, boolean interrupted) {
        PlayerState st = state(player);
        if (!st.inStance) return;
        st.inStance = false;
        st.stanceTicks = 0;
        st.wasInPerfect = false;
        st.currentSpeedBonus = 0.0;
        clearStanceSpeed(player);
        broadcastFx(player, CombatArtsFxPacket.KIND_RONIN_EXIT, player.position(),
                player.getViewVector(1), 1, 0);
        if (interrupted) {
            player.displayClientMessage(Component.translatable(st.mode == RoninArtMode.POWER_STRIKE
                    ? "message.lensouls.ronin.power_interrupted" : "message.lensouls.ronin.swift_interrupted")
                    .withStyle(ChatFormatting.RED), true);
            broadcastFx(player, CombatArtsFxPacket.KIND_RONIN_STANCE_BREAK,
                    player.position().add(0, 1.0, 0), player.getViewVector(1.0f), 1.0f, 0f);
        }
        sync(player, st, 0f, false, false);
    }

    public static void releaseAttack(ServerPlayer player) {
        PlayerState st = state(player);
        if (!st.inStance) return;
        if (!isEligibleMelee(player, player.getMainHandItem())) {
            exitStance(player, false);
            return;
        }
        double chargeSpeed = player.getAttributeValue(ModAttributes.RONIN_CHARGE_SPEED);
        double effSec = (st.stanceTicks / 20.0) * chargeSpeed;
        if (st.mode == RoninArtMode.POWER_STRIKE) {
            executePowerStrike(player, effSec);
        } else {
            executeSwiftStrike(player, st.currentSpeedBonus);
        }
        st.cooldownUntilTick = player.level().getGameTime() + RELEASE_COOLDOWN_TICKS;
        exitStance(player, false);
    }

    private static void executePowerStrike(ServerPlayer player, double effSec) {
        if (!(player.level() instanceof ServerLevel sl)) return;
        boolean perfect = effSec >= 0.55 && effSec <= 0.90;
        double mult;
        if (effSec < 0.55) {
            mult = 1.0 + (effSec / 0.55) * 0.9;
        } else if (perfect) {
            mult = com.plumejade.lensouls.combat.CombatFormulasLoader.roninPowerStrikeMult()
                    * player.getAttributeValue(ModAttributes.RONIN_PERFECT_MULT);
        } else {
            mult = 1.85;
        }

        double atk = Math.max(2.0, player.getAttributeValue(Attributes.ATTACK_DAMAGE));
        float dmg = (float) (atk * mult);
        double range = perfect ? 6.0 : 4.8;

        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getViewVector(1.0f).normalize();
        Vec3 forwardXZ = new Vec3(look.x, 0, look.z);
        if (forwardXZ.lengthSqr() < 1e-4) forwardXZ = new Vec3(0, 0, 1);
        else forwardXZ = forwardXZ.normalize();

        Vec3 fxCenter = eye.add(forwardXZ.scale(0.8)).subtract(0, 0.25, 0);
        broadcastFx(player, CombatArtsFxPacket.KIND_RONIN_POWER_SLASH, fxCenter, forwardXZ, (float) range, perfect ? 1.0f : 0.0f);

        AABB box = player.getBoundingBox().inflate(range, 2.2, range);
        int hitCount = 0;
        for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, box, e -> e != player && e.isAlive() && AllyFilter.isEnemyOf(player, e))) {
            Vec3 to = target.position().subtract(player.position());
            Vec3 toXZ = new Vec3(to.x, 0, to.z);
            if (toXZ.length() > range) continue;
            if (toXZ.lengthSqr() > 1e-4 && toXZ.normalize().dot(forwardXZ) < 0.25) continue;
            if (!CombatArtDamage.hit(target, player.damageSources().playerAttack(player), dmg)) continue;
            if (hitCount == 0) broadcastFx(player, CombatArtsFxPacket.KIND_RONIN_HIT,
                    target.getBoundingBox().getCenter(), forwardXZ, 1, perfect ? 1 : 0);
            Vec3 kb = forwardXZ.scale(perfect ? 0.65 : 0.35);
            target.push(kb.x, perfect ? 0.22 : 0.12, kb.z);
            hitCount++;
        }
        if (hitCount == 0) {
            broadcastFx(player, CombatArtsFxPacket.KIND_RONIN_MISS, fxCenter, forwardXZ, 1, RoninArtMode.POWER_STRIKE.index());
        }

        if (perfect) {
            player.displayClientMessage(Component.translatable("message.lensouls.ronin.perfect_strike")
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), true);
            if (trainingHook != null) trainingHook.accept(player, true);
        }
        if (hitCount > 0 && perfect) {
            com.plumejade.lensouls.combat.CounterRiposteTracker.grant(player, 60);
        }
    }

    private static void executeSwiftStrike(ServerPlayer player, double speedBonus) {
        if (!(player.level() instanceof ServerLevel sl)) return;
        Vec3 start = player.position();
        Vec3 look = player.getViewVector(1.0f);
        Vec3 dir = new Vec3(look.x, 0, look.z);
        if (dir.lengthSqr() < 1e-4) dir = new Vec3(0, 0, 1);
        else dir = dir.normalize();

        double dashDist = 1.0 + Mth.clamp(speedBonus, 0.0, 0.8) * 1.75;
        player.setDeltaMovement(dir.x * Math.min(1.8, dashDist * 0.72), Math.max(0.08, player.getDeltaMovement().y), dir.z * Math.min(1.8, dashDist * 0.72));
        player.hurtMarked = true;

        Vec3 end = start.add(dir.scale(dashDist + 1.8));
        AABB path = new AABB(start, end).inflate(1.6, 1.5, 1.6);
        double atk = Math.max(2.0, player.getAttributeValue(Attributes.ATTACK_DAMAGE));
        double dmgScale = player.getAttributeValue(ModAttributes.RONIN_SPEED_DAMAGE);
        float dmg = (float) (atk * (1.2 + speedBonus * 1.8 * dmgScale));

        Vec3 fxCenter = start.add(0, 0.85, 0);
        broadcastFx(player, CombatArtsFxPacket.KIND_RONIN_SWIFT_SLASH, fxCenter, dir, (float) (dashDist + 1.8), 0f);

        boolean confirmed = false;
        for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, path, e -> e != player && e.isAlive() && AllyFilter.isEnemyOf(player, e))) {
            if (CombatArtDamage.hit(target, player.damageSources().playerAttack(player), dmg) && !confirmed) {
                confirmed = true;
                broadcastFx(player, CombatArtsFxPacket.KIND_RONIN_HIT, target.getBoundingBox().getCenter(), dir, 1, 2);
            }
        }
        if (!confirmed) {
            broadcastFx(player, CombatArtsFxPacket.KIND_RONIN_MISS, fxCenter, dir, 1, RoninArtMode.SWIFT_STRIKE.index());
        }
        player.displayClientMessage(Component.translatable("message.lensouls.ronin.swift_strike")
                .withStyle(ChatFormatting.AQUA), true);
        if (trainingHook != null) trainingHook.accept(player, false);
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        PlayerState st = STATES.get(player.getUUID());
        if (st == null) return;

        if (!st.inStance) {
            if (!ParagliderStamina.available() && st.virtualStamina < VIRTUAL_MAX_STAMINA) {
                st.virtualStamina = Math.min(VIRTUAL_MAX_STAMINA, st.virtualStamina + VIRTUAL_REGEN_PER_TICK);
            }
            return;
        }

        if (!isEligibleMelee(player, player.getMainHandItem())) {
            exitStance(player, false);
            return;
        }

        double cost = com.plumejade.lensouls.combat.CombatFormulasLoader.roninBaseStaminaPerTick()
                * player.getAttributeValue(ModAttributes.RONIN_STANCE_COST);
        boolean exhausted;
        float ratio;
        if (ParagliderStamina.available()) {
            double cur = ParagliderStamina.current(player);
            double max = ParagliderStamina.max(player);
            if (!Double.isFinite(cur) || !Double.isFinite(max) || max <= 0) {
                exhausted = false;
                ratio = 1.0f;
            } else {
                ParagliderStamina.consumeWithDelay(player, cost, STAMINA_RECOVERY_DELAY_TICKS);
                double after = Math.max(0.0, cur - cost);
                exhausted = after <= 0.5 || ParagliderStamina.isDepleted(player);
                ratio = (float) (after / max);
            }
        } else {
            st.virtualStamina = Math.max(0.0, st.virtualStamina - cost);
            exhausted = st.virtualStamina <= 0.5;
            ratio = (float) (st.virtualStamina / VIRTUAL_MAX_STAMINA);
        }

        st.stanceTicks++;
        double chargeSpeed = player.getAttributeValue(ModAttributes.RONIN_CHARGE_SPEED);
        double effSec = (st.stanceTicks / 20.0) * chargeSpeed;

        if (exhausted) {
            if (st.mode == RoninArtMode.POWER_STRIKE) {
                executePowerStrike(player, effSec);
                player.displayClientMessage(Component.translatable("message.lensouls.ronin.power_exhausted")
                        .withStyle(ChatFormatting.GRAY), true);
                st.cooldownUntilTick = player.level().getGameTime() + RELEASE_COOLDOWN_TICKS;
            } else {
                st.cooldownUntilTick = player.level().getGameTime() + RELEASE_COOLDOWN_TICKS;
                player.displayClientMessage(Component.translatable("message.lensouls.ronin.swift_exhausted")
                        .withStyle(ChatFormatting.GRAY), true);
            }
            exitStance(player, false);
            return;
        }

        boolean inPerfect = false;
        boolean justEntered = false;
        float progress;
        if (st.mode == RoninArtMode.POWER_STRIKE) {
            double slow = 0.15 + 0.20 * ramp(effSec / 0.22)
                    + 0.10 * ramp((effSec - 0.30) / 0.25) - 0.05 * ramp((effSec - 0.90) / 0.18);
            applyStanceSpeed(player, -slow);
            inPerfect = effSec >= 0.55 && effSec <= 0.90;
            justEntered = inPerfect && !st.wasInPerfect;
            st.wasInPerfect = inPerfect;
            progress = Mth.clamp((float) (effSec / 1.15), 0f, 1f);
            if (justEntered) {
                Vec3 p = player.getEyePosition().add(player.getViewVector(1.0f).scale(1.25)).subtract(0, 0.15, 0);
                broadcastFx(player, CombatArtsFxPacket.KIND_RONIN_POWER_PERFECT_PING, p, player.getViewVector(1.0f), 1.0f, 0f);
            }
        } else {
            double bonus = 0.15 + 0.60 * ramp(effSec / 0.35) - 0.30 * ramp((effSec - 1.25) / 0.25);
            st.currentSpeedBonus = bonus;
            applyStanceSpeed(player, bonus);
            progress = Mth.clamp((float) (effSec / 1.5), 0f, 1f);
        }

        sync(player, st, progress, inPerfect, justEntered, ratio);
    }

    @SubscribeEvent
    public static void onKnockBack(LivingKnockBackEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (isInStance(player.getUUID())) {
            event.setStrength(event.getStrength() * 0.2f);
        }
    }

    private static double ramp(double value) {
        double t = Mth.clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }

    // Called after the blue guard has had first refusal on this exact hit.
    public static void interruptOnDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!isInStance(player.getUUID())) return;
        boolean heavy = event.getAmount() >= player.getMaxHealth() * 0.25f;
        boolean blast = event.getSource().is(DamageTypeTags.IS_EXPLOSION);
        if (heavy || blast) {
            exitStance(player, true);
        }
    }

    @SubscribeEvent
    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        if (event.getEntity() instanceof ServerPlayer player) clearStanceSpeed(player);
        STATES.remove(id);
        TEMP_TRAINING_GRANT.remove(id);
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            exitStance(player, false);
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            exitStance(player, false);
        }
    }

    @SubscribeEvent
    public static void onPlayerDeath(net.neoforged.neoforge.event.entity.living.LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            exitStance(player, false);
        }
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (!(event.getEntity() instanceof ServerPlayer observer)
                || !(event.getTarget() instanceof ServerPlayer actor)) return;
        PlayerState st = STATES.get(actor.getUUID());
        if (st == null || !st.inStance) return;
        PacketDistributor.sendToPlayer(observer, new CombatArtsFxPacket(CombatArtsFxPacket.KIND_RONIN_RESUME,
                actor.getId(), actor.level().getGameTime() - st.stanceTicks, actor.getX(), actor.getY(), actor.getZ(), 0, 0, 1,
                (float) actor.getAttributeValue(ModAttributes.RONIN_CHARGE_SPEED), st.mode.index()));
    }

    private static void broadcastFx(ServerPlayer player, int kind, Vec3 pos, Vec3 dir, float scale, float extra) {
        Vec3 n = dir.lengthSqr() > 1e-6 ? dir.normalize() : new Vec3(0, 0, 1);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                new CombatArtsFxPacket(kind, player.getId(), player.level().getGameTime(),
                        pos.x, pos.y, pos.z,
                        (float) n.x, (float) n.y, (float) n.z,
                        scale, extra));
    }

    private static void applyStanceSpeed(ServerPlayer player, double bonus) {
        AttributeInstance inst = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (inst == null) return;
        AttributeModifier old = inst.getModifier(STANCE_SPEED_MOD);
        if (old != null && Math.abs(old.amount() - bonus) < 0.01) return;
        if (old != null) inst.removeModifier(STANCE_SPEED_MOD);
        inst.addTransientModifier(new AttributeModifier(STANCE_SPEED_MOD, bonus, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    private static void clearStanceSpeed(ServerPlayer player) {
        AttributeInstance inst = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (inst != null && inst.getModifier(STANCE_SPEED_MOD) != null) {
            inst.removeModifier(STANCE_SPEED_MOD);
        }
    }

    private static PlayerState state(Player player) {
        return STATES.computeIfAbsent(player.getUUID(), k -> new PlayerState());
    }

    private static void sync(ServerPlayer player, PlayerState st, float progress, boolean inPerfect, boolean justEntered) {
        float ratio = ParagliderStamina.available()
                ? (Double.isFinite(ParagliderStamina.ratio(player)) ? (float) ParagliderStamina.ratio(player) : 1f)
                : (float) (st.virtualStamina / VIRTUAL_MAX_STAMINA);
        sync(player, st, progress, inPerfect, justEntered, ratio);
    }

    private static void sync(ServerPlayer player, PlayerState st, float progress, boolean inPerfect, boolean justEntered, float ratio) {
        PacketDistributor.sendToPlayer(player,
                new RoninStateSyncPacket(st.inStance, st.mode.index(), progress, inPerfect, justEntered, ratio));
    }

    public static void clearAll() {
        STATES.clear();
        TEMP_TRAINING_GRANT.clear();
    }
}

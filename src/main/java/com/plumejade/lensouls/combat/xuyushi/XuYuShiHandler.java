package com.plumejade.lensouls.combat.xuyushi;

import com.plumejade.lensouls.attribute.ModAttributes;
import com.plumejade.lensouls.combat.CounterRiposteTracker;
import com.plumejade.lensouls.combat.ElementFusionHelper;
import com.plumejade.lensouls.combat.vfx.CombatArtsFxPacket;
import com.plumejade.lensouls.config.ItemElementActivityLoader;
import com.plumejade.lensouls.integration.BossPhotoProjHelper;
import com.plumejade.lensouls.util.AllyFilter;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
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
 * 防误丢兜底、防碎裂吞物、铁砧保数据，全量走 {@link CombatArtsFxPacket} 3D 特效与定制 .ogg 单音。
 */
public final class XuYuShiHandler {

    private static final int BASE_COOLDOWN_TICKS = 100; // 5 秒
    private static final int PARRY_WINDOW_TICKS = 14;   // 0.7 秒

    private static final class ActiveWave {
        final ServerLevel level;
        final UUID ownerId;
        final Vec3 origin;
        final Vec3 dir;
        final float perHitDmg;
        final int maxTicks;
        int tick;
        boolean buffGranted;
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

    private static final Map<UUID, Long> SHARED_CD_UNTIL = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> PARRY_WINDOW_UNTIL = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> RED_BUFF_UNTIL = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> BLUE_DR_UNTIL = new ConcurrentHashMap<>();
    private static final Map<UUID, Float> BLUE_DR_MULT = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> RECENT_SWITCH_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_RED_FX_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_BLUE_FX_TICK = new ConcurrentHashMap<>();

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

        if (!triggerSkill) return;

        boolean isDefensiveTrigger = XuYuShiData.SLOT_BLUE.equals(targetSlot) || defensiveReturn;
        boolean isOffensiveTrigger = XuYuShiData.SLOT_RED.equals(targetSlot);

        long now = player.level().getGameTime();
        long cdUntil = SHARED_CD_UNTIL.getOrDefault(player.getUUID(), 0L);
        if (now < cdUntil) {
            float sec = (cdUntil - now) / 20.0f;
            player.displayClientMessage(Component.translatable("message.lensouls.xuyushi.cooldown",
                    String.format("%.1f", sec)).withStyle(ChatFormatting.GRAY), true);
            return;
        }

        int cdTicks = Math.max(20, (int) Math.round(
                com.plumejade.lensouls.combat.CombatFormulasLoader.xysBaseCooldownTicks()
                        * player.getAttributeValue(ModAttributes.SWITCH_COOLDOWN)));
        if (isOffensiveTrigger) {
            SHARED_CD_UNTIL.put(player.getUUID(), now + cdTicks);
            fireRedSkill(player, targetStack);
            BossPhotoProjHelper.triggerSwitchSalvo(player, null);
            if (trainingHook != null) trainingHook.accept(player, false);
        } else if (isDefensiveTrigger) {
            SHARED_CD_UNTIL.put(player.getUUID(), now + cdTicks);
            fireBlueSkill(player, targetStack);
        }
    }

    private static int maxElementLevel(ItemStack weapon) {
        int max = 0;
        for (int lvl : ItemElementActivityLoader.getLevels(weapon).values()) {
            if (lvl > max) max = lvl;
        }
        return max;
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
            for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class,
                    new AABB(eye, end).inflate(1.7), en -> en != player && en.isAlive() && AllyFilter.isEnemyOf(player, en))) {
                if (distToSeg(e.getBoundingBox().getCenter(), eye, end) <= 1.85) {
                    e.hurt(player.damageSources().playerAttack(player), dmg);
                    hitAny = true;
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
        long now = player.level().getGameTime();
        ElementFusionHelper.WeaponKind kind = ElementFusionHelper.weaponKindOf(weapon);
        Vec3 center = player.position().add(0, 1.0, 0);
        Vec3 look = player.getViewVector(1.0f).normalize();
        if (kind == ElementFusionHelper.WeaponKind.MELEE) {
            int parryTicks = Math.max(6, (int) Math.round(
                    com.plumejade.lensouls.combat.CombatFormulasLoader.xysParryWindowTicks()
                            * player.getAttributeValue(ModAttributes.SWITCH_PARRY_BONUS)));
            PARRY_WINDOW_UNTIL.put(player.getUUID(), now + parryTicks);
            broadcastFx(player, CombatArtsFxPacket.KIND_XYS_BLUE_PARRY_STANCE, center, look, parryTicks / 20.0f, 0f);
            player.displayClientMessage(Component.translatable("message.lensouls.xuyushi.blue_parry_ready")
                    .withStyle(ChatFormatting.AQUA), true);
        } else {
            BLUE_DR_UNTIL.put(player.getUUID(), now + 50L);
            BLUE_DR_MULT.put(player.getUUID(), 0.80f);
            broadcastFx(player, CombatArtsFxPacket.KIND_XYS_BLUE_RANGED_GUARD, center, look, 1.0f, 0f);
            player.displayClientMessage(Component.translatable("message.lensouls.xuyushi.blue_ranged_guard")
                    .withStyle(ChatFormatting.AQUA), true);
        }
    }

    private static void grantRedBuff(ServerPlayer player) {
        long buffTicks = Math.max(20L, Math.round(80.0 * player.getAttributeValue(ModAttributes.SWITCH_RED_DURATION)));
        RED_BUFF_UNTIL.put(player.getUUID(), player.level().getGameTime() + buffTicks);
        Vec3 center = player.position().add(0, 1.0, 0);
        broadcastFx(player, CombatArtsFxPacket.KIND_XYS_RED_BUFF_ACTIVATE, center, player.getViewVector(1.0f), 1.0f, 0f);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (ACTIVE_WAVES.isEmpty() && ACTIVE_MISSILES.isEmpty()) return;
        var playerList = event.getServer().getPlayerList();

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

            for (LivingEntity target : w.level.getEntitiesOfClass(LivingEntity.class, hitBox,
                    e -> e != owner && e.isAlive() && AllyFilter.isEnemyOf(owner, e))) {
                int tid = target.getId();
                int count = w.hitCounts.getOrDefault(tid, 0);
                int last = w.lastHitTick.getOrDefault(tid, -10);
                if (count >= 3 || w.tick - last < 3) continue;

                target.invulnerableTime = 0;
                target.hurt(owner.damageSources().playerAttack(owner), w.perHitDmg);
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
                    e.hurt(owner.damageSources().playerAttack(owner), m.blastDmg);
                    hitAny = true;
                }
                broadcastFx(owner, CombatArtsFxPacket.KIND_XYS_RED_GUN_EXPLODE, impact, m.dir, 3.8f, 0f);
                if (hitAny) {
                    grantRedBuff(owner);
                }
                mit.remove();
            }
        }
    }

    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        UUID id = player.getUUID();
        long now = player.level().getGameTime();

        Long parryUntil = PARRY_WINDOW_UNTIL.get(id);
        if (parryUntil != null && now <= parryUntil) {
            PARRY_WINDOW_UNTIL.remove(id);
            event.setAmount(event.getAmount() * 0.15f);
            double parryBonus = player.getAttributeValue(ModAttributes.SWITCH_PARRY_BONUS);
            player.heal((float) (player.getMaxHealth() * 0.12 * parryBonus));
            BLUE_DR_UNTIL.put(id, now + 80L);
            BLUE_DR_MULT.put(id, 0.70f);
            CounterRiposteTracker.grant(player, 100);
            Vec3 center = player.position().add(0, 1.05, 0);
            broadcastFx(player, CombatArtsFxPacket.KIND_XYS_BLUE_PARRY_SUCCESS, center, player.getViewVector(1.0f), 1.4f, 0f);
            player.displayClientMessage(Component.translatable("message.lensouls.xuyushi.parry_success")
                    .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), true);
            if (trainingHook != null) trainingHook.accept(player, true);
        }
    }

    @SubscribeEvent
    public static void onDamagePre(LivingDamageEvent.Pre event) {
        if (!(event.getEntity().level() instanceof ServerLevel sl)) return;
        long now = sl.getGameTime();

        if (event.getSource().getEntity() instanceof ServerPlayer attacker) {
            UUID aid = attacker.getUUID();
            Long buffUntil = RED_BUFF_UNTIL.get(aid);
            if (buffUntil != null) {
                if (now <= buffUntil) {
                    event.setNewDamage(event.getNewDamage() * 1.20f);
                    long lastFx = LAST_RED_FX_TICK.getOrDefault(aid, -100L);
                    if (now - lastFx >= 4L) {
                        LAST_RED_FX_TICK.put(aid, now);
                        Vec3 hitPos = event.getEntity().getBoundingBox().getCenter();
                        broadcastFx(attacker, CombatArtsFxPacket.KIND_XYS_RED_BUFF_HIT, hitPos, attacker.getViewVector(1.0f), 1.0f, 0f);
                    }
                } else {
                    RED_BUFF_UNTIL.remove(aid);
                }
            }
        }

        if (event.getEntity() instanceof ServerPlayer defender) {
            UUID did = defender.getUUID();
            Long drUntil = BLUE_DR_UNTIL.get(did);
            if (drUntil != null) {
                if (now <= drUntil) {
                    event.setNewDamage(event.getNewDamage() * BLUE_DR_MULT.getOrDefault(did, 1.0f));
                    long lastFx = LAST_BLUE_FX_TICK.getOrDefault(did, -100L);
                    if (now - lastFx >= 5L) {
                        LAST_BLUE_FX_TICK.put(did, now);
                        Vec3 pos = defender.position().add(0, 1.0, 0).add(defender.getViewVector(1.0f).scale(0.65));
                        broadcastFx(defender, CombatArtsFxPacket.KIND_XYS_BLUE_DR_HIT, pos, defender.getViewVector(1.0f), 1.0f, 0f);
                    }
                } else {
                    BLUE_DR_UNTIL.remove(did);
                    BLUE_DR_MULT.remove(did);
                }
            }
        }
    }

    /** 服务端防误丢双保险：刚执行过 Q 键切换的 4 tick 内，或手持保护中物品在非打开容器时漏出丢弃包，拦截并放回背包。 */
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
        SHARED_CD_UNTIL.remove(id);
        PARRY_WINDOW_UNTIL.remove(id);
        RED_BUFF_UNTIL.remove(id);
        BLUE_DR_UNTIL.remove(id);
        BLUE_DR_MULT.remove(id);
        RECENT_SWITCH_TICK.remove(id);
        LAST_RED_FX_TICK.remove(id);
        LAST_BLUE_FX_TICK.remove(id);
    }

    private static void broadcastFx(ServerPlayer player, int kind, Vec3 pos, Vec3 dir, float scale, float extra) {
        Vec3 n = dir.lengthSqr() > 1e-6 ? dir.normalize() : new Vec3(0, 0, 1);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                new CombatArtsFxPacket(kind, player.getId(),
                        (float) pos.x, (float) pos.y, (float) pos.z,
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
        SHARED_CD_UNTIL.clear();
        PARRY_WINDOW_UNTIL.clear();
        RED_BUFF_UNTIL.clear();
        BLUE_DR_UNTIL.clear();
        BLUE_DR_MULT.clear();
        RECENT_SWITCH_TICK.clear();
        LAST_RED_FX_TICK.clear();
        LAST_BLUE_FX_TICK.clear();
        ACTIVE_WAVES.clear();
        ACTIVE_MISSILES.clear();
    }
}

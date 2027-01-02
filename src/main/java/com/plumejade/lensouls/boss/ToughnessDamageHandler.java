package com.plumejade.lensouls.boss;

import com.plumejade.lensouls.Config;
import com.plumejade.lensouls.LenSouls;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

/**
 * BOSS 韧性伤害处理器。
 * <p>
 * 在受到伤害时自动注册 BOSS 韧性系统，并应用减伤。
 * BOSS 判定基于两类检测：
 * <ol>
 *   <li>配置白名单</li>
 *   <li>通用高血量阈值（maxHealth ≥ 200）</li>
 * </ol>
 */
public class ToughnessDamageHandler {

    /** BOSS 通用判定阈值：超过此血量的实体自动注册韧性 */
    private static final double GENERIC_BOSS_HP_THRESHOLD = 200.0;

    /**
     * 「韧性减伤**之前**」的伤害值（HIGHEST 写入、LOWEST 读取）。
     * <p>
     * ① 羽·荒厄遗咒 e3 的附加伤害是**真伤**（不吃韧性减伤），它需要以「还没被韧性减伤」的伤害作基数；
     * 而它挂在 {@code EventPriority.LOWEST}、此时 {@code event.getNewDamage()} 已经是减伤后的值。
     * 同一次伤害派发在**同一个调用栈 / 同一个线程**里从 HIGHEST 跑到 LOWEST，所以 ThreadLocal 足够，
     * 不必引入额外的实体附件。
     * <p>
     * ⚠ 每次 {@code LivingDamageEvent.Pre} 在 HIGHEST 阶段都会**无条件重写**，所以不会读到上一次的残留。
     */
    private static final ThreadLocal<Float> PRE_TOUGHNESS = new ThreadLocal<>();

    /** 韧性减伤前的伤害（HIGHEST 阶段记录；LOWEST 阶段读） */
    public static Float preToughnessDamage() {
        return PRE_TOUGHNESS.get();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingDamagePre(LivingDamageEvent.Pre event) {
        try {
            if (event.getEntity().level().isClientSide) return;
            // 记录减伤前基数（放在最前面：任何早退都不能漏掉这次写入）
            PRE_TOUGHNESS.set(event.getNewDamage());
            if (!(event.getEntity() instanceof LivingEntity rawTarget)) return;
            if (event.getOriginalDamage() <= 0f) return;
            LivingEntity target = BossPartGroupResolver.resolveRootLiving(rawTarget);

            BossToughnessManager manager = BossToughnessManager.getInstance();

            // ── 1. BOSS 自动注册 ──
            if (!manager.has(target) && isBoss(target)) {
                manager.register(target);
            }

            // ── 2. 韧性减伤（荒厄遗咒：每次伤害里 30% 视为真伤，不吃这套减伤）──
            if (manager.has(target)) {
                float currentDamage = event.getNewDamage();
                float share = com.plumejade.lensouls.handler.FeatherHardmanHandler
                        .trueDamageShare(target, event.getSource());
                float truePart = currentDamage * share;                 // 真伤：原样保留
                float reduced = truePart + manager.applyDamageReduction(target, currentDamage - truePart);
                if (reduced != currentDamage) {
                    event.setNewDamage(reduced);
                }
            }
        } catch (Exception e) {
            // 韧性检查绝不能把异常抛回伤害结算链（高频触发下一旦抛错，整段伤害流程/实体刻都会被带崩）。
            // 同一时刻只报一次，避免刷屏。
            long now = event.getEntity().level().getGameTime();
            if (now - lastErrorTick > 100L) {
                lastErrorTick = now;
                LenSouls.LOGGER.error("[Toughness] 韧性减伤结算异常（已吞掉，不影响本次伤害）", e);
            }
        }
    }

    /** 韧性异常日志节流用的 gameTime */
    private static volatile long lastErrorTick = Long.MIN_VALUE;

    /**
     * 定身期间统计玩家造成的实际伤害（{@link LivingDamageEvent.Post}：伤害已生效）。
     * 累计达到目标最大血量的配置比例时提前解除定身（见 {@link BossToughnessManager#addStunDamage}）。
     */
    @SubscribeEvent
    public static void onLivingDamagePost(LivingDamageEvent.Post event) {
        try {
            if (event.getEntity().level().isClientSide) return;
            if (!(event.getEntity() instanceof LivingEntity rawTarget)) return;
            if (event.getNewDamage() <= 0f) return;
            LivingEntity target = BossPartGroupResolver.resolveRootLiving(rawTarget);
            // 只统计玩家造成的伤害（getEntity 为最终来源，投射物归属射手）
            if (!(event.getSource().getEntity() instanceof net.minecraft.server.level.ServerPlayer player)) return;

            BossToughnessManager.getInstance().addStunDamage(target, event.getNewDamage(), player);
            // 时间定格定身：同口径统计伤害，达标提前解冻该实体（共用 toughStunBreakDamagePercent 阈值）
            com.plumejade.lensouls.ability.util.TimeFreezeManager.getInstance()
                    .addFreezeDamage(target, event.getNewDamage(), player);
        } catch (Exception e) {
            long now = event.getEntity().level().getGameTime();
            if (now - lastErrorTick > 100L) {
                lastErrorTick = now;
                LenSouls.LOGGER.error("[Toughness] 定身伤害累计异常（已吞掉）", e);
            }
        }
    }

    /**
     * 判断实体是否触发韧性。
     * <p>
     * 白名单 / 黑名单均支持通配 {@code "all"}，语义对称：
     * <ul>
     *   <li>两表都不含 {@code all} → 默认按通用血量阈值（maxHealth ≥ {@link #GENERIC_BOSS_HP_THRESHOLD}）判定；</li>
     *   <li>白名单含 {@code all} → 默认全包含；黑名单含 {@code all} → 默认全排除；
     *       两者皆含 {@code all} 时黑名单优先（全排除）；</li>
     *   <li>具体条目（非 {@code all}）作为例外覆盖默认方向，且黑名单优先于白名单。</li>
     * </ul>
     * 例：白名单=all + 黑名单=[x] → 除 x 外全部触发；黑名单=all + 白名单=[x] → 仅 x 触发。
     */
    private record ListCache(
            java.util.List<? extends String> wlRef,
            java.util.List<? extends String> blRef,
            java.util.Set<String> wlSet,
            java.util.Set<String> blSet,
            boolean hasAllWL,
            boolean hasAllBL) {}

    private static volatile ListCache listCache;

    private static ListCache lists() {
        var wl = Config.TOUGHNESS_WHITELIST.get();
        var bl = Config.TOUGHNESS_BLACKLIST.get();
        ListCache c = listCache;
        if (c != null && c.wlRef == wl && c.blRef == bl) return c;
        java.util.Set<String> wlSet = new java.util.HashSet<>(wl);
        java.util.Set<String> blSet = new java.util.HashSet<>(bl);
        c = new ListCache(wl, bl, wlSet, blSet, wlSet.contains("all"), blSet.contains("all"));
        listCache = c;
        return c;
    }

    public static boolean isBoss(LivingEntity entity) {
        if (entity == null || entity.getType() == null) return false;
        // 幻灵（借体 BOSS 及其召唤物）一律不注册韧性：玩家对幻灵不造成削韧伤害
        if (com.plumejade.lensouls.entity.PhantomDamageHandler.isPhantomEntity(entity)) return false;
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        if (id == null) return false; // 未注册类型：不注册韧性（原实现在此处空指针）
        ListCache c = lists();

        // 默认基准：白名单 all → 全包含；黑名单 all → 全排除；
        // 否则优先认 Boss 名单/韧性阶位；兜底 200 血阈值仅排除已被明确归类为普通/精英/生态怪的实体
        boolean result;
        if (c.hasAllWL && c.hasAllBL) result = false;       // 冲突：黑名单 all 优先（全排除）
        else if (c.hasAllWL) result = true;                 // 默认全包含
        else if (c.hasAllBL) result = false;                // 默认全排除
        else if (com.plumejade.lensouls.config.BossEntityLoader.isBoss(entity) || BossTierLoader.getTier(entity) > 0) {
            result = true;
        } else {
            String role = com.plumejade.lensouls.combat.CombatTierLoader.resolve(entity).role();
            if ("boss".equals(role)) {
                result = true;
            } else if ("normal".equals(role) || "elite".equals(role) || "critter".equals(role)) {
                result = false;
            } else {
                result = entity.getMaxHealth() >= GENERIC_BOSS_HP_THRESHOLD;
            }
        }

        // 具体条目覆盖（黑名单优先于白名单）
        if (!c.wlSet.isEmpty() || !c.blSet.isEmpty()) {
            String idStr = id.toString();
            if (c.wlSet.contains(idStr)) result = true;
            if (c.blSet.contains(idStr)) result = false;
        }
        return result;
    }
}

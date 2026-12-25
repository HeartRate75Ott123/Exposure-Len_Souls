package com.plumejade.lensouls.handler;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.config.BossEntityLoader;
import com.plumejade.lensouls.effect.ModEffects;
import com.plumejade.lensouls.feather.CurseDef;
import com.plumejade.lensouls.feather.CurseDefs;
import com.plumejade.lensouls.feather.CurseManager;
import com.plumejade.lensouls.feather.FeatherEquip;
import com.plumejade.lensouls.handler.curse.CurseTakenDamage;
import com.plumejade.lensouls.item.ModItems;
import com.plumejade.lensouls.util.AllyFilter;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import top.theillusivec4.curios.api.CuriosApi;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * ① 羽·荒厄遗咒（新改案 · 3 条 · 整款共用反转条件）。
 *
 * <pre>
 * e1 蚀灵(0)：诅咒 = 失去所有元素亲和力、药水活性对你无效
 *             反转 = 元素亲和恢复；活性效果 -2；每有 1 级正数活性额外提供 1 点附加伤害
 * e2 封器(1)：诅咒 = 无法使用相机（只禁能力照片）
 *             反转 = 相机解禁；韧性伤害 -2（点数加算）；被拍摄的敌对生物受到「韧性伤害 × 当前近战伤害」的伤害
 * e3 蚀峰(2)：诅咒 = 造成伤害 -35%、受到伤害 +35%；额外造成「当前伤害 × 空余照片饰品栏位 × 5%」的附加伤害（真伤）
 *             反转 = 〔保留〕-35% / +35% 照旧；护甲 +5；系数改为 6%（真伤）
 * 反转条件（整款共用）：击杀 4 只不同 BOSS（bosslist）
 * </pre>
 *
 * <b>叠加口径</b>（设计文档 §2）：受伤侧的 +35% 进统一乘区 {@link CurseTakenDamage}（易伤加算）；
 * e3 的附加伤害与「每级活性 +1 点」属点数类、直接加算，且因为是「真伤」所以在
 * {@link EventPriority#LOWEST} 才并入（此时韧性减伤与武器匹配惩罚都已结算完）。
 * <p>
 * 佩戴判定统一走 {@link FeatherEquip#has}；条目门控走 {@link CurseManager#on} / {@link CurseManager#rev}，
 * 进度走 {@link CurseManager#tick}（逐条累加，达标即该条反转）。
 */
public class FeatherHardmanHandler {

    private static final CurseDef D = CurseDefs.HARDMAN;

    // ==================== 反转条件（整款共用） ====================

    /** 空余照片饰品栏位要求（≥5） */
    public static final int REQUIRED_FREE_PHOTO_SLOTS = 5;
    /** 不同 BOSS 击杀数要求（4） */
    public static final int DISTINCT_BOSS_GOAL = 4;
    /** 「已击杀过的不同 BOSS」持久化键（逗号分隔的实体 id 列表） */
    private static final String KEY_BOSS_KILLS = "lensouls:hardman_boss_kills";
    /** 「认不出击杀者」日志节流（60 秒一条） */
    private static long lastUnattributedLog;

    // ==================== e1 蚀灵 ====================

    /** 反转后「活性效果 -2」（级） */
    public static final int ACTIVITY_PENALTY = 2;
    /** 反转后「每有 1 级正数活性 → 额外 1 点附加伤害」（点数加算，§2③） */
    public static final float ACTIVITY_FLAT_BONUS_PER_LEVEL = 1.0f;

    // ==================== e2 封器 ====================

    /** 反转后「韧性伤害 -2」（点数加算，§2③；由 BossToughnessManager 读取） */
    public static final float REVERSED_TOUGHNESS_DAMAGE_DELTA = -2.0f;

    // ==================== e3 蚀峰 ====================

    /** 造成伤害 -35%（诅咒态与反转态都保留） */
    public static final float E3_DEALT_MULTIPLIER = 0.65f;
    /** 受到伤害 +35%（诅咒态与反转态都保留；进统一乘区的加算池） */
    public static final float E3_TAKEN_BONUS = 0.35f;
    /** 反转后护甲 +5（点数加算） */
    public static final int E3_REVERSED_ARMOR = 5;
    /** 附加伤害公式系数（诅咒态 5%） */
    public static final float E3_BONUS_COEF_CURSE = 0.05f;
    /** 附加伤害公式系数（反转态 6%） */
    public static final float E3_BONUS_COEF_REVERSED = 0.06f;

    /** 护甲修饰符 ID（transient，幂等替换） */
    private static final ResourceLocation ARMOR_MODIFIER_ID = ResourceLocation.parse("lensouls:hardman_armor");

    /** 元素活性效果（e1 的「元素亲和 / 药水活性」轴） */
    private static final Holder<MobEffect>[] INFUSIONS = new Holder[]{
            ModEffects.FIRE_INFUSION,
            ModEffects.WATER_INFUSION,
            ModEffects.EARTH_INFUSION,
            ModEffects.ENDER_INFUSION
    };

    // 注：e1 反转的活性账本（base / applied / saved）已改为**持久化**（见下方 KEY_ACT_* 与 loadAct/saveAct），
    // 不再使用内存静态 Map —— 静态 Map 是进程级的，单机换存档 UUID 不变会串档，且重登即丢。

    /** e3 附加伤害的空余照片栏位数缓存：UUID → {gameTime, freeSlots} */
    private static final Map<UUID, long[]> SLOT_CACHE = new HashMap<>();

    /**
     * 佩戴检测：{@link FeatherEquip#has}（只认本模组羽毛栏的 7 个槽位）。
     */
    public static boolean hasHardman(Player player) {
        return FeatherEquip.has(player, ModItems.FEATHER_HARDMAN.get());
    }

    /**
     * 旧版「每次伤害的 30% 视为真伤」机制已按新改案<b>移除</b>
     * （新版真伤只存在于 e3 的附加伤害里，按公式在 {@link EventPriority#LOWEST} 并入）。
     * <p>
     * 方法保留是因为 {@code ToughnessDamageHandler} 仍会调用它；恒返回 0 即等于关闭该机制。
     */
    public static float trueDamageShare(LivingEntity target, net.minecraft.world.damagesource.DamageSource source) {
        return 0f;
    }

    // ==================== 事件：元素亲和 / 药水活性（e1） ====================

    /**
     * e1 诅咒态「药水活性对你无效」：在效果<b>施加前</b>拦截四种元素活性，
     * 避免「事后移除 → 同 tick 重加」的闪烁（与 {@code SuppressHandler} 同款做法）。
     */
    @SubscribeEvent
    public static void onEffectApplicable(MobEffectEvent.Applicable event) {
        try {
            if (!(event.getEntity() instanceof ServerPlayer player)) return;
            if (!CurseManager.on(player, D, 0)) return;
            MobEffectInstance inst = event.getEffectInstance();
            if (inst == null) return;
            // 用 ElementActivityMath.indexOf：命令/第三方的 Holder 是 Holder.Reference，
            // 与我们的 DeferredHolder 引用不同，`==` 会漏判（诅咒态就拦不住命令给的活性）。
            if (ElementActivityMath.indexOf(inst.getEffect()) >= 0) {
                event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
            }
        } catch (Throwable t) {
            LenSouls.LOGGER.error("[Curse] ① e1 活性拦截异常", t);
        }
    }

    // ==================== 每 tick ====================

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        try {
            tick(player);
        } catch (Throwable t) {
            LenSouls.LOGGER.error("[Curse] ① 每 tick 结算异常", t);
        }
    }

    private static void tick(ServerPlayer player) {
        // 活性等级统一由 ElementActivityMath 每 tick 结算（来源 + boost − penalty，①
        // 诅咒态直接清零）；这里不再自己 remove/add，避免两处抢写。
        boolean worn = hasHardman(player);

        // ── e1 蚀灵：活性等级见 ElementActivityMath ──

        // ── e3 蚀峰：反转后护甲 +5 ──
        if (CurseManager.rev(player, D, 2)) {
            AttributeInstance armor = player.getAttribute(Attributes.ARMOR);
            if (armor != null && armor.getModifier(ARMOR_MODIFIER_ID) == null) {
                armor.addTransientModifier(new AttributeModifier(
                        ARMOR_MODIFIER_ID, E3_REVERSED_ARMOR, AttributeModifier.Operation.ADD_VALUE));
            }
        } else {
            removeArmor(player);
        }

        // 未选中本款 → 共用条件的「不同 BOSS」名单也不累计
        if (!worn) {
            clearBossKills(player);
            SLOT_CACHE.remove(player.getUUID());
        }
    }

    private static void removeArmor(ServerPlayer player) {
        AttributeInstance armor = player.getAttribute(Attributes.ARMOR);
        if (armor != null) armor.removeModifier(ARMOR_MODIFIER_ID);
    }

    /** e1 反转：每有 1 级正数活性 → 1 点附加伤害（点数加算，§2③） */
    public static float activityFlatBonus(ServerPlayer player) {
        if (player == null || !CurseManager.rev(player, D, 0)) return 0f;
        int levels = 0;
        for (Holder<MobEffect> infusion : INFUSIONS) {
            MobEffectInstance inst = player.getEffect(infusion);
            if (inst != null) levels += Math.max(0, inst.getAmplifier() + 1);
        }
        return levels * ACTIVITY_FLAT_BONUS_PER_LEVEL;
    }

    // ==================== 受到伤害（e3 保留项） ====================

    /**
     * 受伤侧统一乘区（{@link CurseTakenDamage}）：
     * e3 的 +35% 诅咒态与反转态都保留，所以只判「选中」不判反转。
     */
    public static void collectTaken(ServerPlayer player, CurseTakenDamage.Pool pool) {
        if (CurseManager.isActive(player, D)) {
            pool.add(E3_TAKEN_BONUS);
        }
    }

    // ==================== 造成伤害（e3 + e1 反转） ====================

    /**
     * LOWEST：韧性减伤 / 武器匹配惩罚都已结算完，此时并入「真伤」符合设计口径
     * （附加伤害不吃韧性减伤，也不被武器匹配 ×0.1 吃掉）。
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDealDamage(LivingDamageEvent.Pre event) {
        try {
            if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
            if (event.getEntity() == player) return;
            float d = event.getNewDamage();
            if (d <= 0f) return;

            // e3 蚀峰：造成伤害 -35%（诅咒态与反转态都保留）
            if (CurseManager.isActive(player, D)) {
                d *= E3_DEALT_MULTIPLIER;
                // 附加伤害（真伤）：当前伤害 × 空余照片饰品栏位 × 系数（5% / 反转 6%）
                int free = freePhotoSlots(player);
                if (free > 0) {
                    float coef = CurseManager.rev(player, D, 2)
                            ? E3_BONUS_COEF_REVERSED : E3_BONUS_COEF_CURSE;
                    // 「不吃韧性减伤」的实现：基数取**韧性减伤之前**的伤害（HIGHEST 阶段记录）。
                    // 本处理器是 LOWEST，此时 d 已是减伤后的值；用减伤前基数算出的附加量直接相加，
                    // 而相加发生在减伤之后 ⇒ 这 5%/6% 就是真伤。
                    // （非 BOSS 目标没有韧性减伤，ThreadLocal 读到的是同一值，行为不变。）
                    Float pre = com.plumejade.lensouls.boss.ToughnessDamageHandler.preToughnessDamage();
                    float trueBase = (pre != null && pre > 0f) ? pre : d;
                    d += trueBase * E3_DEALT_MULTIPLIER * free * coef;
                }
            }

            // e1 蚀灵 反转：每有 1 级正数活性 → 1 点附加伤害
            d += activityFlatBonus(player);

            event.setNewDamage(d);
        } catch (Throwable t) {
            LenSouls.LOGGER.error("[Curse] ① 造成伤害结算异常", t);
        }
    }

    // ==================== 反转条件：击杀 4 只不同 BOSS ====================

    @SubscribeEvent
    public static void onKill(LivingDeathEvent event) {
        try {
            LivingEntity dead = event.getEntity();
            ServerPlayer killer = resolveKiller(event.getSource(), dead);
            if (killer != null) {
                creditBossKill(killer, dead);
            } else if (BossEntityLoader.isBoss(dead)) {
                logUnattributed(dead, event.getSource());
            }
        } catch (Throwable t) {
            LenSouls.LOGGER.error("[Curse] ① 反转条件（BOSS 击杀）结算异常", t);
        }
    }

    /**
     * 解析「这一刀算谁的击杀」。
     * <p>
     * 致命一击<b>不一定</b>是玩家本体：玩家射出的弹幕/船炮/召唤物、第三方 mod 只传 directEntity 的伤害源、
     * 以及「濒死演出结束后的环境伤害」都会让 {@code source.getEntity()} 不是玩家——直接用它会漏记
     * （实测案：block_factorys_bosses 的 Kraken 本体被打死、掉落齐全，但致命一击没记在玩家头上）。
     * 逐级回退：
     * <ol>
     *   <li>{@code source.getEntity()} 本身就是玩家 → 用它；</li>
     *   <li>直接实体 / 间接实体归属某个玩家（{@link AllyFilter#playerOwner}）→ 用那个玩家；</li>
     *   <li>{@link LivingEntity#getKillCredit()}——<b>原版发「击杀统计」和
     *       {@code player_killed_entity} 成就用的就是它</b>（最近 100 tick 内伤害过它的玩家），
     *       前两条都空时以它为准，保证我们与游戏自己的击杀口径一致。</li>
     * </ol>
     */
    private static ServerPlayer resolveKiller(DamageSource source, LivingEntity dead) {
        if (source != null) {
            if (source.getEntity() instanceof ServerPlayer sp) return sp;
            if (AllyFilter.playerOwner(source.getDirectEntity()) instanceof ServerPlayer sp) return sp;
            if (AllyFilter.playerOwner(source.getEntity()) instanceof ServerPlayer sp) return sp;
        }
        if (dead != null && dead.getKillCredit() instanceof ServerPlayer sp) return sp;
        return null;
    }

    /** 首领死了却认不出玩家击杀：60 秒一条，实机取证用（正常游玩不该出现）。 */
    private static void logUnattributed(LivingEntity dead, DamageSource source) {
        long now = System.currentTimeMillis();
        if (now - lastUnattributedLog < 60_000L) return;
        lastUnattributedLog = now;
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(dead.getType());
        LenSouls.LOGGER.info("[Curse] boss-kill 未归属：{}（source={}）—— 这一刀不是玩家造成的，进度未记",
                id, source == null ? "null" : source.getMsgId());
    }

    /**
     * 记一次「击杀 BOSS」进度（目标 {@link #DISTINCT_BOSS_GOAL}）。
     * <p>
     * 两个入口共用这一份实现，保证口径一致：
     * <ol>
     *   <li>常规死亡 —— {@link #onKill}（{@code LivingDeathEvent}）；</li>
     *   <li><b>挑战胜利但没有死亡事件</b> —— 永恒星光守门人
     *       {@code TheGatekeeper.die()} 走 {@code permitPlayer → trySpawnLoot() → abortFight()}，
     *       从不调 {@code super.die()}，{@code LivingDeathEvent} 根本不派发，
     *       由 {@code GatekeeperSoulDropMixin} 在同一个注入点补记。</li>
     * </ol>
     * 去重集合共用 {@link #loadBossKills} ⇒ 两条路径同时走到也不会重复计数。
     */
    public static void creditBossKill(ServerPlayer player, LivingEntity dead) {
        if (player == null || dead == null || dead == player) return;
        if (!CurseManager.isActive(player, D)) return;
        // 注：旧版的「空余照片饰品栏位 ≥5」前置条件已按要求取消——只保留「4 只不同 BOSS」。

        // BOSS 判定：首领清单（bosslist）
        if (!BossEntityLoader.isBoss(dead)) return;
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(dead.getType());
        if (id == null) return;

        Set<String> seen = loadBossKills(player);
        if (!seen.add(id.toString())) return;         // 必须是「不同」BOSS
        saveBossKills(player, seen);

        for (int i = 0; i < D.entries(); i++) {
            CurseManager.tick(player, D, i, 1L, DISTINCT_BOSS_GOAL);
        }
    }

    private static Set<String> loadBossKills(Player player) {
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        String raw = persisted.getString(KEY_BOSS_KILLS);
        Set<String> set = new HashSet<>();
        if (!raw.isEmpty()) {
            for (String part : raw.split(",")) {
                if (!part.isEmpty()) set.add(part);
            }
        }
        return set;
    }

    private static void saveBossKills(Player player, Set<String> set) {
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        persisted.putString(KEY_BOSS_KILLS, String.join(",", set));
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
    }

    private static void clearBossKills(Player player) {
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (!persisted.contains(KEY_BOSS_KILLS)) return;
        persisted.remove(KEY_BOSS_KILLS);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
    }

    // ==================== 空余照片饰品栏位 ====================

    /**
     * 「空余照片饰品栏位」= Curios 的 {@code photograph} 槽位总数 − 已占用数（10 tick 缓存）。
     */
    public static int freePhotoSlots(ServerPlayer player) {
        if (player == null) return 0;
        long now = player.level().getGameTime();
        long[] cached = SLOT_CACHE.get(player.getUUID());
        if (cached != null && now >= cached[0] && now - cached[0] < 10L) return (int) cached[1];
        int free = computeFreePhotoSlots(player);
        SLOT_CACHE.put(player.getUUID(), new long[]{now, free});
        return free;
    }

    @SubscribeEvent
    public static void onLogout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() != null) SLOT_CACHE.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        SLOT_CACHE.clear();
    }

    private static int computeFreePhotoSlots(ServerPlayer player) {
        try {
            var handlerOpt = CuriosApi.getCuriosInventory(player);
            if (handlerOpt.isEmpty()) return 0;
            var stacksHandler = handlerOpt.get().getCurios().get("photograph");
            if (stacksHandler == null) return 0;
            var stacks = stacksHandler.getStacks();
            int total = stacks.getSlots();
            int used = 0;
            for (int i = 0; i < total; i++) {
                if (!stacks.getStackInSlot(i).isEmpty()) used++;
            }
            return Math.max(0, total - used);
        } catch (Throwable t) {
            LenSouls.LOGGER.error("[Curse] ① 空余照片栏位统计异常", t);
            return 0;
        }
    }

    /** 供 e2 判定：是否处于「相机已解禁」的反转态 */
    public static boolean isCameraUnlocked(ServerPlayer player) {
        return CurseManager.rev(player, D, 1);
    }

    /** 供 e2 判定：是否处于「无法使用相机」的诅咒态（只禁能力照片） */
    public static boolean isCameraLocked(ServerPlayer player) {
        return CurseManager.on(player, D, 1);
    }

    /** e2 反转的韧性伤害点数（点数加算，§2③） */
    public static float toughnessDamageDelta(ServerPlayer player) {
        return CurseManager.rev(player, D, 1) ? REVERSED_TOUGHNESS_DAMAGE_DELTA : 0f;
    }

}

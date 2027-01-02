package com.plumejade.lensouls.entity;

import com.plumejade.lensouls.Config;
import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.attribute.ModAttributes;
import com.plumejade.lensouls.effect.SoulDotEffect;
import com.plumejade.lensouls.integration.BossPhotoProjHelper;
import com.plumejade.lensouls.network.PhantomStartPacket;
import com.plumejade.lensouls.network.PhantomStopPacket;
import com.plumejade.lensouls.network.PhantomSkillPacket;
import com.plumejade.lensouls.network.PhantomTickPacket;
import net.neoforged.fml.ModList;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * BOSS 虚影幻灵序列管理器（服务端单例）。
 * <p>
 * 虚拟期间玩家被锁定在观察位（每 tick 强制传送），幻灵固定在召唤位置。
 */
public class BossPhantomManager {

    private static final BossPhantomManager INSTANCE = new BossPhantomManager();
    /** 召唤（虚影表演）总时长：30s */
    public static final int PHANTOM_TOTAL_TICKS = 600;
    /** 旁观者锁定时长：2s（之后玩家恢复游戏模式、可自由行动，虚影继续表演） */
    private static final int SPECTATOR_TICKS = 40;
    /** 借体 boss 周边新生成实体被打标为召唤物的半径 */
    private static final double MINION_TAG_RADIUS = 32.0;

    private final Map<Integer, BossPhantomData> activePhantoms = new ConcurrentHashMap<>();
    /** 幻灵期间玩家原始游戏模式（用于旁观者模式恢复） */
    private final Map<UUID, net.minecraft.world.level.GameType> originalGameTypes = new ConcurrentHashMap<>();
    /** 玩家最近攻击的目标（玩家UUID → 受害者；WeakReference 防实体泄漏），供幻灵优先锁定 */
    private static final Map<UUID, java.lang.ref.WeakReference<LivingEntity>> PLAYER_LAST_ATTACK_TARGET = new ConcurrentHashMap<>();

    public static BossPhantomManager getInstance() { return INSTANCE; }

    /** 通过幻灵实体 ID 反查玩家 */
    public ServerPlayer findPlayerByPhantomEntityId(int phantomEntityId) {
        BossPhantomData d = activePhantoms.get(phantomEntityId);
        return d != null ? findPlayer(d.playerId()) : null;
    }

    /** 当前是否还有活跃幻灵（幻灵「不破坏方块」的判定用它做常态短路，无幻灵时零开销）。 */
    public boolean hasActive() {
        return !activePhantoms.isEmpty();
    }

    /** 统计指定玩家当前场上活跃的幻灵数量。 */
    public int countActiveForPlayer(UUID playerId) {
        if (playerId == null || activePhantoms.isEmpty()) return 0;
        int n = 0;
        for (BossPhantomData d : activePhantoms.values()) {
            if (playerId.equals(d.playerId())) n++;
        }
        return n;
    }

    /** 玩家是否还能继续召唤一只幻灵（读取 {@link ModAttributes#PHANTOM_MAX_ACTIVE}）。 */
    public boolean canSummonAnother(ServerPlayer player) {
        if (player == null) return false;
        int max = (int) Math.max(1, Math.floor(player.getAttributeValue(ModAttributes.PHANTOM_MAX_ACTIVE)));
        return countActiveForPlayer(player.getUUID()) < max;
    }

    /** 玩家名下是否有任意活跃幻灵正锁定指定目标（供 {@code phantom_hit_cdr} 集火减 CD 使用）。 */
    public boolean isAnyPhantomTargeting(UUID playerId, LivingEntity target) {
        if (playerId == null || target == null || activePhantoms.isEmpty()) return false;
        for (BossPhantomData d : activePhantoms.values()) {
            if (!playerId.equals(d.playerId())) continue;
            Entity ie = target.level().getEntity(d.phantomEntityId());
            if (ie instanceof Mob mob && mob.getTarget() == target) {
                return true;
            }
        }
        return false;
    }

    // ========== 启动 ==========

    public void startPhantom(ServerPlayer player, BossPhantomType type, String descId, int amplifier) {
        UUID pid = player.getUUID();

        double ox = player.getX(), oy = player.getY(), oz = player.getZ();
        float oyaw = player.getYRot(), opitch = player.getXRot();

        // 唯一路径：借真身。**没有真身就不开幕**（旧的「模组未加载 ⇒ BossPhantomEntity 纯表演」
        // 降级路径已于 2026-11-13 按用户要求删除：假表演会让人以为机制生效，比不开更糟）。
        if (type.getClassName().isEmpty() || !type.isModLoaded()) {
            LenSouls.LOGGER.warn("[幻灵] {} 无法启动：模组未加载或类型未登记（降级路径已移除）", type.name());
            player.displayClientMessage(Component.translatable("message.lensouls.phantom_unavailable"), true);
            return;
        }
        if (!canSummonAnother(player)) {
            int max = (int) Math.max(1, Math.floor(player.getAttributeValue(ModAttributes.PHANTOM_MAX_ACTIVE)));
            player.displayClientMessage(Component.translatable("message.lensouls.phantom_limit_reached", max), true);
            return;
        }

        // 立即刷新元素效果（使用物品实际等级，而非 type 硬编码）
        player.removeEffect(type.getEffectHolder());
        player.addEffect(new MobEffectInstance(type.getEffectHolder(),
                Config.DEFAULT_DURATION.get() * 20, amplifier, false, false, true));
        SoulDotEffect.setPlayerData(player, type.getElement(), type.shouldApplySlowness(), descId);
        player.sendSystemMessage(Component.translatable("message.lensouls.soul_activated",
                Component.translatable(descId)));

        // 旁观者模式（仅当玩家当前非旁观时进入，并发释放不覆盖原记录）
        if (player.gameMode.getGameModeForPlayer() != net.minecraft.world.level.GameType.SPECTATOR) {
            originalGameTypes.put(player.getUUID(), player.gameMode.getGameModeForPlayer());
            player.getPersistentData().putInt("lensouls:originalGameType",
                    player.gameMode.getGameModeForPlayer().getId());
            player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
        }

        // 借真身驱动（这一条是唯一路径，见方法开头的门禁）
        startBorrowedEntity(player, type, descId, amplifier, ox, oy, oz, oyaw, opitch);
        return;
    }

    public void cancelPhantom(ServerPlayer player) {
        UUID pid = player.getUUID();
        java.util.List<Integer> ids = activePhantoms.entrySet().stream()
                .filter(e -> e.getValue().playerId().equals(pid))
                .map(java.util.Map.Entry::getKey).toList();
        for (Integer id : ids) {
            BossPhantomData d = activePhantoms.remove(id);
            if (d != null) endPhantom(player, d, false);
        }
        if (!activePhantoms.values().stream().anyMatch(x -> x.playerId().equals(pid))
                && originalGameTypes.containsKey(pid)) {
            restoreSpectatorGameMode(player);
        }
    }

    public void clearPlayer(UUID pid) {
        java.util.List<Integer> ids = activePhantoms.entrySet().stream()
                .filter(e -> e.getValue().playerId().equals(pid))
                .map(java.util.Map.Entry::getKey).toList();
        ids.forEach(activePhantoms::remove);
    }

    // ========== 借真身驱动（泛化版本） ==========

    /**
     * 泛化借体方法：通过 BossPhantomType 元数据反射构造任意 BOSS 实体，
     * 设 target = 附近敌对生物，让 AI 自动出招。
     * 渲染层由 EntityRenderDispatcherMixin.redirectRender 走主缓冲源正常渲染（已取消半透明）。
     */
    private void startBorrowedEntity(ServerPlayer player, BossPhantomType type, String descId, int amplifier,
                                      double ox, double oy, double oz, float oyaw, float opitch) {
        ServerLevel level = player.serverLevel();
        double py = oy + 1.5;
        Entity entity = null;
        boolean addedToWorld = false;

        try {
            // 1. 统一通过原版注册表 BuiltInRegistries.ENTITY_TYPE 直造
            net.minecraft.world.entity.EntityType<?> entityType =
                    net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(type.getEntityTypeId()).orElse(null);
            if (entityType == null) {
                LenSouls.LOGGER.warn("[幻灵] 注册表未找到实体 {}，取消召唤", type.getEntityTypeId());
                restoreSpectatorGameMode(player);
                return;
            }
            entity = entityType.create(level);
            if (entity == null) {
                LenSouls.LOGGER.warn("[幻灵] entityType.create(level) 返回 null：{}", type.getEntityTypeId());
                restoreSpectatorGameMode(player);
                return;
            }
            entity.setPos(ox, py, oz);
            entity.setYRot(oyaw);
            entity.setOldPosAndRot();
            if (entity instanceof LivingEntity le) {
                le.yBodyRot = oyaw;
                le.yBodyRotO = oyaw;
                le.yHeadRot = oyaw;
                le.yHeadRotO = oyaw;
            }

            // 3. 幻灵标记（双重标记：persistentData + customName，对抗实体类 save/load 丢失）
            entity.getPersistentData().putBoolean(PhantomDamageHandler.PHANTOM_TAG, true);
            entity.getPersistentData().putInt(PhantomDamageHandler.PHANTOM_LEVEL_TAG, amplifier + 1);
            entity.getPersistentData().putUUID(PhantomDamageHandler.PHANTOM_OWNER_TAG, player.getUUID());
            entity.getPersistentData().putString(PhantomDamageHandler.PHANTOM_TYPE_TAG, type.name());
            entity.setCustomName(Component.translatable("entity.lensouls.boss_phantom." + type.name().toLowerCase()));
            entity.setCustomNameVisible(false);
            player.getPersistentData().putInt("lensouls:originalGameType",
                    player.gameMode.getGameModeForPlayer().getId());

            // 4. 类型特定初始化（B/C/D 风险钩子统一收口在 PhantomCompatHooks）
            PhantomCompatHooks.onInit(type, entity, level, ox, py, oz);

            // 同源二阶段觉醒（phantom_phase2_sync + 佩戴同源 Boss 照片）
            boolean resonanceFallback = false;
            if (com.plumejade.lensouls.integration.PhotoSetEffects.hasPhantomPhase2Sync(player)
                    && com.plumejade.lensouls.integration.PhotoSetEffects.getGear(player)
                    .contains(type.getEntityTypeId().toString())) {
                Component soulName = Component.translatable(descId);
                if (PhantomCompatHooks.tryActivatePhase2(type, entity, level)) {
                    player.sendSystemMessage(Component.translatable("message.lensouls.phantom_phase2_sync", soulName));
                } else {
                    resonanceFallback = true;
                    player.sendSystemMessage(Component.translatable("message.lensouls.phantom_resonance_fallback", soulName));
                }
            }

            // 5. 优先以主人最近攻击的目标为目标，否则找最近敌对生物作为 target
            LivingEntity target = findPlayerLastAttackTarget(player, level);
            if (target == null) {
                target = findNearestEnemy(player, level, ox, py, oz);
            }
            if (target != null && entity instanceof Mob mob) {
                mob.setTarget(target);
            } else {
                LenSouls.LOGGER.warn("[幻灵] {} 未找到敌对 target", type.name());
            }

            // 6. 加入世界（addFreshEntity 会触发 startSeenByPlayer → boss bar 出现）
            level.addFreshEntity(entity);
            addedToWorld = true;
            if (entity instanceof LivingEntity le) {
                le.setInvulnerable(true);
            }
            com.plumejade.lensouls.boss.BossBarCache.clearBossBar(entity);

            // 7. 召唤瞬间 AOE 伤害（按定位原型 × 主线阶层 × PHANTOM_AOE_MULT，走元素继承不覆写）
            dealSpawnAOE(level, player, type, ox, py, oz, entity, player.getUUID(), resonanceFallback);

            // 嘲讽词条（phantom_taunt）：入场立即触发一次
            int tauntTicks = com.plumejade.lensouls.integration.PhotoSetEffects.getPhantomTauntTicks(player);
            if (tauntTicks > 0 && entity instanceof LivingEntity phantomLiving) {
                applyPhantomTaunt(level, phantomLiving, ox, py, oz);
            }

            // 8. 发送开始包 + 入场粒子（时长按定位原型 × PHANTOM_DURATION × 同源共鸣保底）
            double durationMult = player.getAttributeValue(ModAttributes.PHANTOM_DURATION);
            int totalTicks = Math.max(60, (int) Math.round(
                    type.getBaseDurationSeconds() * 20.0 * durationMult * (resonanceFallback ? 1.20 : 1.0)));
            PacketDistributor.sendToPlayer(player, new PhantomStartPacket(player.getUUID(), type,
                    totalTicks, entity.getId(), ox, py, oz, oyaw));
            spawnEntryPortal(level, type, ox, py, oz);

            activePhantoms.put(entity.getId(), new BossPhantomData(
                    type, player.getUUID(), totalTicks, totalTicks, descId,
                    entity.getId(), amplifier, ox, oy, oz, oyaw, opitch, ox, oy, oz, false));

            if (type == BossPhantomType.KNIGHT_PHANTOM) {
                spawnKnightSquad(player, level, target, ox, py, oz, entity.getId());
            }

        } catch (Throwable t) {
            LenSouls.LOGGER.error("[幻灵] {} 启动失败", type.name(), t);
            // 实体已加入世界但未进入 activePhantoms → 立即清理
            if (addedToWorld && entity != null && entity.isAlive()) {
                entity.discard();
            }
            // 恢复玩家游戏模式
            net.minecraft.world.level.GameType original = originalGameTypes.remove(player.getUUID());
            if (original != null) player.setGameMode(original);
            player.getPersistentData().remove("lensouls:originalGameType");
        }
    }

    /**
     * 幻灵 AOE 伤害源：causer 设为召唤者玩家。
     * <p>
     * 之前用 {@code level.damageSources().magic()} 无参重载，causer 与 directEntity 全为 null，
     * 导致按 {@code DamageSource#getEntity()} 判定归属的逻辑（FTB 任务击杀统计、掉落归属等）
     * 拿不到任何信息，AOE 击杀既不计入玩家也不计经验/掉落。
     * <p>
     * 这里保留 {@code magic} 伤害类型不变（无视护甲的既有手感不动），
     * 只把 causer 换成召唤者；directEntity 仍是幻灵本身，
     * 以便 {@link PhantomDamageHandler#isPhantomDamageSource} 继续把它认作幻灵来源
     * （防误伤玩家 / 幻灵之间不互殴都依赖 direct 那一侧）。
     */
    private static DamageSource buildPhantomAOESource(Level level, Entity direct, UUID ownerId) {
        if (level instanceof ServerLevel serverLevel && ownerId != null) {
            ServerPlayer owner = serverLevel.getServer().getPlayerList().getPlayer(ownerId);
            if (owner != null) {
                return new DamageSource(level.damageSources().magic().typeHolder(), direct, owner);
            }
        }
        // 主人离线等异常情况：退回无主来源，至少保证伤害照常结算
        return level.damageSources().magic();
    }

    /** 召唤瞬间径向 AOE（按定位原型 × 主线阶层 × PHANTOM_AOE_MULT × 同源共鸣；走元素继承不覆写） */
    private static void dealSpawnAOE(ServerLevel level, ServerPlayer player, BossPhantomType type,
                                      double cx, double cy, double cz, Entity self, UUID ownerId,
                                      boolean resonanceFallback) {
        double aoeMult = player != null ? player.getAttributeValue(ModAttributes.PHANTOM_AOE_MULT) : 1.0;
        double panelRatio = player != null ? Math.max(0.0, player.getAttributeValue(ModAttributes.PHANTOM_PANEL_RATIO)) : 0.0;
        double ownerAtk = player != null
                ? Math.max(0.0, player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE))
                : 0.0;
        double range = type.getRole().aoeRadius() * Math.min(1.5, Math.sqrt(Math.max(0.25, aoeMult)));
        double rawAoe = type.getRole().aoeBase() + ownerAtk * panelRatio * 1.25;
        float aoeDamage = (float) (rawAoe * type.getTier().aoeMult()
                * aoeMult * (resonanceFallback ? 1.25 : 1.0));
        DamageSource piercing = buildPhantomAOESource(level, self, ownerId);
        AABB aabb = new AABB(cx - range, cy - range, cz - range,
                cx + range, cy + range, cz + range);
        boolean isController = type.getRole() == BossPhantomType.PhantomRole.CONTROLLER;
        PhantomDamageHandler.runInSpawnAoe(() -> {
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, aabb)) {
                if (e instanceof Player || !e.isAlive()) continue;
                if (e == self) continue;
                if (PhantomDamageHandler.isPhantomEntity(e)) continue;
                if (e.distanceToSqr(cx, cy, cz) > range * range) continue;
                e.hurt(piercing, aoeDamage);
                if (isController && e.isAlive()) {
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1, false, false, true));
                    e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0, false, false, true));
                }
            }
        });
    }

    /** {@code phantom_taunt} 词条：强制 16 格内非首领敌怪转火幻灵。 */
    private static void applyPhantomTaunt(ServerLevel level, LivingEntity phantom,
                                          double cx, double cy, double cz) {
        double r = 16.0;
        AABB box = new AABB(cx - r, cy - r, cz - r, cx + r, cy + r, cz + r);
        for (Mob mob : level.getEntitiesOfClass(Mob.class, box)) {
            if (!mob.isAlive() || mob == phantom) continue;
            if (mob.getMaxHealth() > 200.0f) continue;
            if (PhantomDamageHandler.isPhantomEntity(mob)) continue;
            if (com.plumejade.lensouls.util.AllyFilter.isFriendly(phantom, mob)) continue;
            mob.setTarget(phantom);
            mob.getNavigation().moveTo(phantom, 1.15);
        }
    }

    /**
     * 20 格内优先找 BOSS 级目标（血量 > 200 或有 BossBar），没有才找最近普通敌对。
     * <p>
     * <b>「谁不是敌人」全交给 {@link com.plumejade.lensouls.util.AllyFilter}</b>（项目里「友方阵营」的唯一事实源）：
     * 玩家、任意驯服宠物、自家召唤物（幻灵/幻翼）、第三方辅助作战单位、同乘关系一律跳过。
     * 以前这里手写了「玩家 + 驯宠 + 幻灵」三条，等于只排除了玩家的老口径 —— 会去咬别人的无人机/队友宠物。
     *
     * @param viewer 以谁为视角判友方（幻灵本体/兄弟骑士/召唤物自己）
     */
    private static LivingEntity findNearestEnemy(Entity viewer, ServerLevel level, double x, double y, double z) {
        AABB box = new AABB(x - 20, y - 10, z - 20, x + 20, y + 10, z + 20);
        List<LivingEntity> candidates = level.getEntitiesOfClass(LivingEntity.class, box);
        // 第一轮：找 BOSS 级目标（血量 > 200）
        LivingEntity boss = null;
        double bossDist = Double.MAX_VALUE;
        LivingEntity nearest = null;
        double nearestDist = Double.MAX_VALUE;
        for (LivingEntity e : candidates) {
            if (isNotEnemyOf(viewer, e)) continue;
            if (e.getMaxHealth() > 200) {
                double d = e.distanceToSqr(x, y, z);
                if (d < bossDist) { bossDist = d; boss = e; }
            } else if (boss == null) {
                double d = e.distanceToSqr(x, y, z);
                if (d < nearestDist) { nearestDist = d; nearest = e; }
            }
        }
        return boss != null ? boss : nearest;
    }

    /** 该目标对幻灵阵营而言「不是敌人」（死掉 / 自己 / 友方 / 其他幻灵） */
    private static boolean isNotEnemyOf(Entity viewer, LivingEntity candidate) {
        if (candidate == null || !candidate.isAlive()) return true;
        if (candidate == viewer) return true;
        // 幻灵之间（含幻翼/召唤物）不互殴
        if (PhantomDamageHandler.isPhantomEntity(candidate)) return true;
        // 统一友方口径（玩家 ‖ 驯宠 ‖ 自家召唤物 ‖ 第三方辅助单位 ‖ 同乘）
        return viewer != null && com.plumejade.lensouls.util.AllyFilter.isFriendly(viewer, candidate);
    }

    @SubscribeEvent
    public static void onServerStopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        PLAYER_LAST_ATTACK_TARGET.clear();
        KNIGHT_SQUAD.clear();
        INSTANCE.activePhantoms.clear();
        INSTANCE.originalGameTypes.clear();
    }
    /** 玩家对生物造成实际伤害时，记录其最近攻击目标（供幻灵优先锁定；覆盖近战/弹射物/枪/照片） */
    @SubscribeEvent
    public static void onLivingDamageTrackTarget(LivingDamageEvent.Post event) {
        if (event.getEntity().level().isClientSide) return;
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        LivingEntity victim = event.getEntity();
        // 打自己人（玩家/驯宠/自家召唤物/幻灵/辅助单位/同乘）不记录 —— 否则幻灵会跟着去咬它。
        // 统一口径见 AllyFilter（此前这里手写了三条，漏掉第三方辅助单位等类别）。
        if (com.plumejade.lensouls.util.AllyFilter.isFriendly(player, victim)) return;
        var previous = PLAYER_LAST_ATTACK_TARGET.get(player.getUUID());
        if (previous == null || previous.get() != victim) {
            PLAYER_LAST_ATTACK_TARGET.put(player.getUUID(), new java.lang.ref.WeakReference<>(victim));
        }
    }

    /** 取玩家最近攻击且仍合法存活（同维度、非友方）的目标，无则 null */
    @javax.annotation.Nullable
    private static LivingEntity findPlayerLastAttackTarget(ServerPlayer player, Level level) {
        var ref = PLAYER_LAST_ATTACK_TARGET.get(player.getUUID());
        if (ref == null) return null;
        LivingEntity t = ref.get();
        if (t == null || !t.isAlive()) return null;
        if (com.plumejade.lensouls.util.AllyFilter.isFriendly(player, t)) return null;
        if (t.level() != level) return null;
        return t;
    }

    /**
     * Goety 式盟友瞄准（复刻 IOwned.ownedTick）：幻灵（借体 boss 本体 + 召唤物）每 tick
     * 锁定附近敌对生物、绝不瞄准玩家。无敌人时静默待机（target=null），绝不回退到锁玩家。
     */
    private static void applyPhantomAlly(Entity boss, ServerPlayer caster) {
        // 借体 boss 本体（当前 target 是玩家时清空，避免“虚灵打我”）
        if (boss instanceof Mob bossMob) {
            LivingEntity target = bossMob.getTarget();
            // 锁到「自己人」就清掉：玩家 ‖ 驯宠 ‖ 自家召唤物/幻灵 ‖ 第三方辅助单位 ‖ 同乘（口径见 AllyFilter）
            if (target != null && target != boss && com.plumejade.lensouls.util.AllyFilter.isFriendly(boss, target)) {
                bossMob.setTarget(null);
            }
            if (bossMob.getTarget() == null || !bossMob.getTarget().isAlive()) {
                bossMob.setTarget(findNearestEnemy(boss, (ServerLevel) boss.level(), boss.getX(), boss.getY(), boss.getZ()));
            }
        }
        // 召唤物
        double r = 48.0;
        AABB box = new AABB(boss.getX() - r, boss.getY() - r, boss.getZ() - r,
                boss.getX() + r, boss.getY() + r, boss.getZ() + r);
        for (Entity e : boss.level().getEntities(boss, box)) {
            if (!(e instanceof Mob mob)) continue;
            if (!mob.getPersistentData().getBoolean(PhantomDamageHandler.PHANTOM_MINION_TAG)) continue;
            LivingEntity mt = mob.getTarget();
            if (mt != null && mt != mob && com.plumejade.lensouls.util.AllyFilter.isFriendly(mob, mt)) {
                mob.setTarget(null);
            }
            if (mob.getTarget() == null || !mob.getTarget().isAlive()) {
                mob.setTarget(findNearestEnemy(mob, (ServerLevel) boss.level(), mob.getX(), mob.getY(), mob.getZ()));
            }
        }
    }

    /**
     * 把本场幻灵的兄弟骑士也纳入「盟友瞄准」。
     * <p>
     * 只设初始目标是不够的：幻灵期间玩家只有开头 {@code SPECTATOR_TICKS}=40（2 秒）是旁观，
     * 之后会恢复游戏模式、**与幻灵并肩作战**到演出结束——这段时间里骑士若锁了玩家就会一直追砍
     * （伤害已被 {@code PhantomDamageHandler} 拦掉，但表现出来就是"打自己人"）。
     * 这里每 tick 复刻本体的口径：清掉锁玩家的目标、无目标时改打最近敌人。
     */
    private static void applySquadAlly(int leaderId, ServerPlayer caster) {
        java.util.List<Integer> ids = KNIGHT_SQUAD.get(leaderId);
        if (ids == null || ids.isEmpty()) return;
        for (int id : ids) {
            Entity e = caster.level().getEntity(id);
            if (e != null) applyPhantomAlly(e, caster);
        }
    }

    /** 跨所有已加载维度按 network ID 查找实体（主线程安全） */
    @javax.annotation.Nullable
    private static Entity findEntityAcrossDimensions(int entityId) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return null;
        for (ServerLevel sl : server.getAllLevels()) {
            Entity e = sl.getEntity(entityId);
            if (e != null) return e;
        }
        return null;
    }

    /** 利维坦：强制水域导航（不再设无重力，按正常重力） */
    private static void forceLeviathanWaterMode(Entity entity) {
        try {
            Class<?> clazz = Class.forName("com.github.L_Ender.cataclysm.entity.AnimationMonster.BossMonsters.The_Leviathan.The_Leviathan_Entity");
            java.lang.reflect.Field landNav = clazz.getDeclaredField("isLandNavigator");
            landNav.setAccessible(true);
            landNav.set(entity, false);
        } catch (Exception e) {
            LenSouls.LOGGER.error("[幻灵] 利维坦水域模式切换失败", e);
        }
    }

    /** 利维坦：清零内部攻击冷却 */
    private static void resetLeviathanCooldowns(Entity entity) {
        try {
            Class<?> clazz = entity.getClass();
            for (String fn : new String[]{"hunting_cooldown", "bite_cooldown", "melee_cooldown", "makePortalCooldown"}) {
                try {
                    java.lang.reflect.Field f = clazz.getDeclaredField(fn);
                    f.setAccessible(true); f.setInt(entity, 0);
                } catch (NoSuchFieldException ignored) {}
            }
        } catch (Exception e) {
            LenSouls.LOGGER.error("[幻灵] 利维坦冷却清零失败", e);
        }
    }

    /** 幻影骑士队伍：leaderId → 兄弟骑士实体 id 列表（演出结束/丢失时一并清理） */
    private static final java.util.Map<Integer, java.util.List<Integer>> KNIGHT_SQUAD =
            new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * 给幻影骑士补建 4 名兄弟（合计 5 人一队，编号 0=领袖 + 1..4）。
     * <p>
     * 走和本体同一条反射构造；都在出生点周围 2.5 格环形站好，编号 / 幻灵标记 / 无敌 / 清血条
     * 全都照本体来。TF 的编队 AI 靠 `getNearbyKnights()`（64 格内所有 KnightPhantom，含自己）
     * 互相同步，队伍齐了它才会正常摆阵、指定某人冲锋。
     */
    private void spawnKnightSquad(ServerPlayer player, ServerLevel level, LivingEntity target,
                                  double ox, double py, double oz, int leaderId) {
        java.util.List<Integer> ids = new java.util.ArrayList<>();
        for (int number = 1; number <= 4; number++) {
            double ang = Math.PI * 0.5 * number;
            Entity knight = spawnOneKnightPhantom(player, level, target,
                    ox + Math.cos(ang) * 2.5, py, oz + Math.sin(ang) * 2.5, number);
            if (knight != null) ids.add(knight.getId());
        }
        if (!ids.isEmpty()) KNIGHT_SQUAD.put(leaderId, ids);
        LenSouls.LOGGER.info("[幻灵] 幻影骑士队伍：本体 {} + 兄弟 {} 只", leaderId, ids.size());
    }

    /** 统一通过注册表造一只幻影骑士兄弟并加入世界（标记与本体一致） */
    private Entity spawnOneKnightPhantom(ServerPlayer player, ServerLevel level, LivingEntity target,
                                         double x, double y, double z, int number) {
        try {
            BossPhantomType type = BossPhantomType.KNIGHT_PHANTOM;
            net.minecraft.world.entity.EntityType<?> entityType =
                    net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(type.getEntityTypeId()).orElse(null);
            if (entityType == null) return null;
            Entity e = entityType.create(level);
            if (e == null) return null;
            e.setPos(x, y, z);
            e.setYRot(player.getYRot());
            e.setOldPosAndRot();
            e.getPersistentData().putBoolean(PhantomDamageHandler.PHANTOM_TAG, true);
            e.getPersistentData().putInt(PhantomDamageHandler.PHANTOM_LEVEL_TAG, 1);
            e.getPersistentData().putUUID(PhantomDamageHandler.PHANTOM_OWNER_TAG, player.getUUID());
            e.getPersistentData().putString(PhantomDamageHandler.PHANTOM_TYPE_TAG, type.name());
            e.setCustomName(Component.translatable("entity.lensouls.boss_phantom.knight_phantom"));
            e.setCustomNameVisible(false);
            e.getClass().getMethod("setNumber", int.class).invoke(e, number);
            level.addFreshEntity(e);
            if (e instanceof LivingEntity le) {
                le.setInvulnerable(true);
                if (target != null && e instanceof net.minecraft.world.entity.Mob mob) {
                    mob.setTarget(target);
                }
            }
            com.plumejade.lensouls.boss.BossBarCache.clearBossBar(e);
            return e;
        } catch (Throwable t) {
            LenSouls.LOGGER.warn("[幻灵] 幻影骑士兄弟 number={} 生成失败", number, t);
            return null;
        }
    }

    /** 演出结束/本体丢失：把兄弟骑士一起清掉（避免队伍留在世界里没人管） */
    private void discardKnightSquad(ServerPlayer player, int leaderId) {
        java.util.List<Integer> ids = KNIGHT_SQUAD.remove(leaderId);
        if (ids == null || ids.isEmpty()) return;
        for (int id : ids) {
            Entity e = player.level().getEntity(id);
            if (e != null) {
                com.plumejade.lensouls.boss.BossBarCache.unmarkBossBar(e);
                e.discard();
            }
        }
        LenSouls.LOGGER.info("[幻灵] 清理幻影骑士兄弟 {} 只（本体 {}）", ids.size(), leaderId);
    }

    /** 幻影骑士：维持可见+攻击力加成，阻止 HOVER 回退，自动选敌 */
    private static void forceKnightPhantomAttackMode(Entity entity) {
        try {
            Class<?> clazz = Class.forName("twilightforest.entity.boss.KnightPhantom");
            // FLAG_CHARGING = true → visibleSize + 攻击力+7（安全兜底）
            var dataAccessorField = clazz.getDeclaredField("FLAG_CHARGING");
            dataAccessorField.setAccessible(true);
            var dataAccessor = (net.minecraft.network.syncher.EntityDataAccessor<Boolean>) dataAccessorField.get(null);
            if (!entity.getEntityData().get(dataAccessor)) {
                entity.getEntityData().set(dataAccessor, true);
            }
            // formation 被 AI 切回 HOVER 时调用 switchToFormation 重新进入攻击态（正确处理 updateMyNumber + setChargingAtPlayer）
            java.lang.reflect.Field formationField = clazz.getDeclaredField("currentFormation");
            formationField.setAccessible(true);
            Class<?> formationEnum = Class.forName("twilightforest.entity.boss.KnightPhantom$Formation");
            Object current = formationField.get(entity);
            Object hover = Enum.valueOf((Class<Enum>) formationEnum, "HOVER");
            if (current == hover) {
                Object attackStart = Enum.valueOf((Class<Enum>) formationEnum, "ATTACK_PLAYER_START");
                clazz.getMethod("switchToFormation", formationEnum).invoke(entity, attackStart);
            }
            // 无目标时自动选敌（仅非玩家实体）
            if (entity instanceof net.minecraft.world.entity.Mob mob && mob.getTarget() == null) {
                net.minecraft.world.entity.LivingEntity t = findNearestEnemy(entity,
                        (net.minecraft.server.level.ServerLevel) entity.level(),
                        entity.getX(), entity.getY(), entity.getZ());
                if (t != null) mob.setTarget(t);
            }
        } catch (Exception e) {
            // 静默：TF 未加载时不会到这里
        }
    }

    /** 幻影骑士：清零内部冷却 + 解除盾牌 */
    private static void resetKnightPhantomCooldowns(Entity entity) {
        try {
            Class<?> clazz = entity.getClass();
            for (String fn : new String[]{"attackCooldown", "attackTimer", "shieldCooldown", "nextAbility"}) {
                try {
                    java.lang.reflect.Field f = clazz.getDeclaredField(fn);
                    f.setAccessible(true); f.setInt(entity, 0);
                } catch (NoSuchFieldException ignored) {}
            }
            try {
                java.lang.reflect.Field f = clazz.getDeclaredField("shieldBlocks");
                f.setAccessible(true); f.setBoolean(entity, false);
            } catch (NoSuchFieldException ignored) {}
        } catch (Exception e) {
            LenSouls.LOGGER.error("[幻灵] 幻影骑士冷却清零失败", e);
        }
    }

    // ========== 下界合金巨兽冷却清零 ==========

    /** 反射缓存：Netherite_Monstrosity_Entity 的 4 个冷却字段 */
    private static java.lang.reflect.Field nmShootCooldown;
    private static java.lang.reflect.Field nmFlareCooldown;
    private static java.lang.reflect.Field nmOverpowerCooldown;
    private static java.lang.reflect.Field nmCheckCooldown;
    private static boolean nmFieldsResolved = false;

    private static void resolveNMFields() {
        if (nmFieldsResolved) return;
        try {
            Class<?> clazz = Class.forName("com.github.L_Ender.cataclysm.entity.InternalAnimationMonster" +
                    ".IABossMonsters.NewNetherite_Monstrosity.Netherite_Monstrosity_Entity");
            nmShootCooldown = findField(clazz, "shoot_cooldown");
            nmFlareCooldown = findField(clazz, "flare_shoot_cooldown");
            nmOverpowerCooldown = findField(clazz, "overpower_cooldown");
            nmCheckCooldown = findField(clazz, "check_cooldown");
            nmFieldsResolved = true;
        } catch (Exception e) {
            LenSouls.LOGGER.error("[幻灵] 无法加载 Netherite_Monstrosity 冷却字段", e);
        }
    }

    /** 查找类及其父类的字段 */
    private static java.lang.reflect.Field findField(Class<?> clazz, String name) {
        for (var c = clazz; c != null; c = c.getSuperclass()) {
            try {
                java.lang.reflect.Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {}
        }
        return null;
    }

    /** 每 tick 将下界合金巨兽的 4 个冷却字段清零 */
    private static void resetNetheriteCooldowns(Entity entity) {
        resolveNMFields();
        if (!nmFieldsResolved) return;
        try {
            if (nmShootCooldown != null) nmShootCooldown.setInt(entity, 0);
            if (nmFlareCooldown != null) nmFlareCooldown.setInt(entity, 0);
            if (nmOverpowerCooldown != null) nmOverpowerCooldown.setInt(entity, 0);
            if (nmCheckCooldown != null) nmCheckCooldown.setInt(entity, 0);
        } catch (Exception e) {
            LenSouls.LOGGER.error("[幻灵] 重置 Netherite 冷却失败", e);
        }
    }

    // ========== Tick ==========

    public void tick() {
        PhantomWorldGuard.clear();
        if (activePhantoms.isEmpty()) return;

        Iterator<Map.Entry<Integer, BossPhantomData>> it = activePhantoms.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, BossPhantomData> entry = it.next();
            BossPhantomData d = entry.getValue();
            ServerPlayer p = findPlayer(d.playerId());
            if (p == null) {
                it.remove();
                continue;
            }

            boolean isBorrowed = d.type().isModLoaded();
            int remaining = d.remainingTicks();
            int elapsed = d.totalTicks() - remaining;

            // 旁观者锁定仅持续 SPECTATOR_TICKS；到期恢复玩家原游戏模式（虚影继续表演）
            if (elapsed >= SPECTATOR_TICKS && !d.spectatorRestored()) {
                restoreSpectatorGameMode(p);
                d = d.withSpectatorRestored(true);
            }

            if (isBorrowed) {
                // ===== 借体模式：幻灵自由移动，玩家在旁观者模式自由视角 =====
                Entity ie = p.level().getEntity(d.phantomEntityId());
                if (ie instanceof Mob mob) {
                    // 优先锁定主人最近攻击的目标（跟随玩家集火，攻击新目标即切换）
                    LivingEntity lastAttack = findPlayerLastAttackTarget(p, mob.level());
                    if (lastAttack != null) {
                        if (lastAttack != mob.getTarget()) {
                            mob.setTarget(lastAttack);
                        }
                    } else if (mob.getTarget() == null || !mob.getTarget().isAlive()) {
                        // 丢失 target 时重新指派（解决下界合金巨兽等实体 AI 清除目标的问题）
                        LivingEntity t = findNearestEnemy(mob, p.serverLevel(), mob.getX(), mob.getY(), mob.getZ());
                        if (t != null) mob.setTarget(t);
                    }
                    if (mob.getTarget() != null) {
                        // 强制面向目标
                        double dx = mob.getTarget().getX() - mob.getX();
                        double dz = mob.getTarget().getZ() - mob.getZ();
                        float ty = (float)(Math.atan2(dz, dx) * 180.0 / Math.PI) - 90.0f;
                        mob.yBodyRot = ty;
                        mob.yHeadRot = ty;
                        mob.setYRot(ty);
                    }
                    // 下界合金巨兽：每 tick 清零内部冷却，防止冷却期占用演出时间
                    if (d.type() == BossPhantomType.NETHERITE_MONSTROSITY) {
                        resetNetheriteCooldowns(ie);
                    }
                    // 利维坦：强制水域导航 + 冷却清零
                    if (d.type() == BossPhantomType.THE_LEVIATHAN) {
                        forceLeviathanWaterMode(ie);
                        resetLeviathanCooldowns(ie);
                    }
                    // 幻影骑士：维持攻击态 + 冷却清零
                    if (d.type() == BossPhantomType.KNIGHT_PHANTOM) {
                        forceKnightPhantomAttackMode(ie);
                        resetKnightPhantomCooldowns(ie);
                    }
                    // 专项 C/D 风险每 tick 干预（冷却钳位 / 防撤场 / 多体部件打标）
                    PhantomCompatHooks.onTick(d.type(), ie, p, mob.getTarget(), elapsed);
                    // 嘲讽词条：入场 tauntTicks 内每 5 tick 强迫 16 格内非首领敌怪转火
                    if (elapsed % 5 == 0) {
                        int tauntTicks = com.plumejade.lensouls.integration.PhotoSetEffects.getPhantomTauntTicks(p);
                        if (tauntTicks > 0 && elapsed < tauntTicks) {
                            applyPhantomTaunt(p.serverLevel(), mob, mob.getX(), mob.getY(), mob.getZ());
                        }
                    }
                } else if (ie != null) {
                    // 非 Mob 借体实体同样执行专项每 tick 干预
                    PhantomCompatHooks.onTick(d.type(), ie, p, null, elapsed);
                } else {
                    LenSouls.LOGGER.warn("[幻灵] 实体丢失 id={}，主动结束幻灵", d.phantomEntityId());
                    // 跨所有维度查找（可能在另一个维度或区块已卸载时找不到）
                    Entity phantom = findEntityAcrossDimensions(d.phantomEntityId());
                    if (phantom != null) {
                        com.plumejade.lensouls.boss.BossBarCache.unmarkBossBar(phantom);
                        phantom.discard();
                    }
                    it.remove();
                    endPhantom(p, d, true);
                    continue;
                }
                // 召唤物 + 本体重定向：锁定主人敌人、绝不瞄准玩家（Goety 式）
                applyPhantomAlly(ie, p);
                // 兄弟骑士同样逐 tick 重定向：玩家只在幻灵开头 2 秒（SPECTATOR_TICKS=40）是旁观，
                // 之后会**和幻灵并肩作战**到演出结束，所以"不瞄准玩家"必须每 tick 兜，不能只设一次。
                applySquadAlly(ie.getId(), p);
                // 兜底：第三方自研血条若绕过了 addPlayer 拦截（理论上不会），每 10 tick 清一次
                if (elapsed % 10 == 0 && ie != null) {
                    com.plumejade.lensouls.boss.BossBarCache.clearIfPlayers(ie);
                }
            } else {
                // ===== 旧版 BossPhantomEntity 模式：仅在旁观期间锁定观察位，之后玩家自由行动 =====
                if (elapsed < SPECTATOR_TICKS) {
                    p.teleportTo(d.watchX(), d.watchY(), d.watchZ());
                }
                int skillTick = d.type().getSkillTick();

                if (remaining == skillTick + 10) {
                    setPhantomPhase(p.level(), d.phantomEntityId(), BossPhantomEntity.PHASE_CHARGE);
                    PacketDistributor.sendToPlayer(p, new PhantomTickPacket(d.type(), 0));
                }
                if (d.isSkillTick()) {
                    setPhantomPhase(p.level(), d.phantomEntityId(), BossPhantomEntity.PHASE_EXECUTE);
                    PacketDistributor.sendToPlayer(p, new PhantomSkillPacket(d.type()));
                    dealSkillDamage(d, p.level());
                }
                if (remaining == skillTick - 8) {
                    setPhantomPhase(p.level(), d.phantomEntityId(), BossPhantomEntity.PHASE_DECAY);
                    PacketDistributor.sendToPlayer(p, new PhantomTickPacket(d.type(), 2));
                }
                if (d.type() == BossPhantomType.ENDER_GUARDIAN) {
                    applyEnderGuardianTickPull(d, p.level());
                }
            }

            if (d.isExpired()) {
                it.remove();
                endPhantom(p, d, true);
            } else {
                entry.setValue(d.tick());
            }
        }

    }

    // ========== 幻灵技能伤害 ==========

    /**
     * 技能触发时对幻灵周围非玩家实体造成伤害。
     * 所有 BOSS：径向 AOE（固定 50 + 技能伤害）。
     * 云筑魔像额外：定向光束远程伤害（10° 窄锥，20 格射程）。
     */
    private static void dealSkillDamage(BossPhantomData d, Level level) {
        BossPhantomType type = d.type();
        Entity phantom = level.getEntity(d.phantomEntityId());
        if (phantom == null) {
            LenSouls.LOGGER.warn("[幻灵] 技能伤害：幻灵实体不存在，使用召唤位");
        }
        double cx = phantom != null ? phantom.getX() : d.originX();
        double cy = phantom != null ? phantom.getY() : d.originY() + 1.5;
        double cz = phantom != null ? phantom.getZ() : d.originZ();
        double range = type == BossPhantomType.OBLITERATOR ? 30.0 : 10.0;

        // 穿甲伤害源（magic 类型无视护甲）；causer 为召唤者玩家，保证 AOE 击杀归属玩家
        DamageSource piercing = buildPhantomAOESource(level, phantom, d.playerId());

        AABB aabb = new AABB(cx - range, cy - range, cz - range,
                cx + range, cy + range, cz + range);

        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, aabb)) {
            if (target instanceof Player) continue;
            if (!target.isAlive()) continue;
            if (PhantomDamageHandler.isPhantomEntity(target)) continue; // 幻灵之间不互殴
            double dist = target.distanceToSqr(cx, cy, cz);
            if (dist > range * range) continue;

            float total = 50.0f + type.getSkillDamage();
            target.hurt(piercing, total);
        }

        // 云筑魔像额外：定向光束远程伤害（启动朝向，10° 窄锥，20 格射程）
        if (type == BossPhantomType.CLOUD_GOLEM) {
            applyCloudGolemBeam(d, cx, cy, cz, level, piercing);
        }
        // 末影守卫的单次范围伤害不再附带拉取——每 tick 持续吸引由 applyEnderGuardianTickPull 处理
    }

    /** 云筑魔像：定向光束（启动朝向，10° 窄锥，20 格射程） */
    private static void applyCloudGolemBeam(BossPhantomData d, double cx, double cy, double cz,
                                             Level level, DamageSource piercing) {
        double yawRad = Math.toRadians(d.originYRot());
        double beamRange = 20.0;
        double beamHalfAngle = Math.toRadians(10.0);

        Vec3 dir = new Vec3(-Math.sin(yawRad), 0, Math.cos(yawRad)).normalize();
        AABB beamBox = new AABB(cx - beamRange, cy - 3, cz - beamRange,
                cx + beamRange, cy + 3, cz + beamRange);

        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, beamBox)) {
            if (target instanceof Player || !target.isAlive()) continue;
            if (PhantomDamageHandler.isPhantomEntity(target)) continue; // 幻灵之间不互殴
            double distSq = target.distanceToSqr(cx, cy, cz);
            if (distSq > beamRange * beamRange) continue;

            Vec3 toTarget = new Vec3(target.getX() - cx, 0, target.getZ() - cz).normalize();
            if (dir.dot(toTarget) < Math.cos(beamHalfAngle)) continue;

            target.hurt(piercing, 30.0f);
        }
    }

    /**
     * 末影守卫虚影：每 tick 将 32 格内非玩家实体持续拉向虚影中心。
     * 使用引力枪同款的 tick 式 setDeltaMovement 替换机制而非一次性脉冲。
     */
    private static void applyEnderGuardianTickPull(BossPhantomData d, Level level) {
        Entity phantom = level.getEntity(d.phantomEntityId());
        double cx = phantom != null ? phantom.getX() : d.originX();
        double cy = phantom != null ? phantom.getY() : d.originY() + 1.5;
        double cz = phantom != null ? phantom.getZ() : d.originZ();
        double pullRange = 32.0;
        double pullForce = 0.8;
        double stopRadius = 2.0; // 到达中心 2 格内自动停止吸引

        AABB pullBox = new AABB(cx - pullRange, cy - pullRange, cz - pullRange,
                cx + pullRange, cy + pullRange, cz + pullRange);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, pullBox)) {
            if (target instanceof Player || !target.isAlive()) continue;
            if (PhantomDamageHandler.isPhantomEntity(target)) continue; // 幻灵之间不互殴（不互相牵引）
            double distSq = target.distanceToSqr(cx, cy, cz);
            if (distSq > pullRange * pullRange) continue;
            // 已到达中心附近 → 停止吸引
            if (distSq <= stopRadius * stopRadius) continue;
            // 替换式 velocity（vs 累加式），引力枪同款，产生持续稳定的吸引
            Vec3 pull = new Vec3(cx - target.getX(), cy - target.getY(), cz - target.getZ()).normalize().scale(pullForce);
            target.setDeltaMovement(pull);
            target.hurtMarked = true;
        }
    }

    // ========== 结束 ==========

    /** 中途恢复玩家原游戏模式（旁观到期后调用，幂等：对应记录已移除则无操作） */
    private void restoreSpectatorGameMode(ServerPlayer p) {
        net.minecraft.world.level.GameType original = originalGameTypes.remove(p.getUUID());
        if (original != null) p.setGameMode(original);
        p.getPersistentData().remove("lensouls:originalGameType");
    }

    void endPhantom(ServerPlayer p, BossPhantomData d, boolean apply) {
        // 游戏模式恢复交由 tick 的旁观恢复逻辑统一处理（避免并发虚影下提前踢出另一条的旁观）
        p.getPersistentData().remove("lensouls:originalGameType");

        p.setNoGravity(false);
        removeStunEffects(p);

        Entity phantom = p.level().getEntity(d.phantomEntityId());
        if (phantom == null) {
            phantom = findEntityAcrossDimensions(d.phantomEntityId());
        }
        if (phantom != null) {
            // 解除血条登记 + 清理多体部件/牢笼/残留随从后再丢弃
            com.plumejade.lensouls.boss.BossBarCache.unmarkBossBar(phantom);
            if (phantom.level() instanceof ServerLevel sl) {
                PhantomCompatHooks.onDiscard(d.type(), phantom, sl);
            }
            phantom.discard();
        } else {
            LenSouls.LOGGER.warn("[幻灵] endPhantom 找不到实体 id={}，留待区块加载时拦截",
                    d.phantomEntityId());
        }
        // 幻影骑士的兄弟骑士随本体一起清（否则队伍会留在世界里）
        discardKnightSquad(p, d.phantomEntityId());

        // 仅当玩家场上已无其他活跃幻灵时才发停止包，防止多召模式下提前清空客户端幻灵列表
        if (countActiveForPlayer(d.playerId()) == 0) {
            PacketDistributor.sendToPlayer(p, new PhantomStopPacket(d.playerId()));
        }

        if (apply) {
            BossPhantomType t = d.type();
            // startPhantom 已立即应用效果，此处仅确保生效（使用物品实际等级）
            if (!p.hasEffect(t.getEffectHolder())) {
                p.addEffect(new MobEffectInstance(t.getEffectHolder(),
                        Config.DEFAULT_DURATION.get() * 20, d.amplifier(), false, false, true));
                SoulDotEffect.setPlayerData(p, t.getElement(), t.shouldApplySlowness(), d.descId());
            }
        }

        // 退场：崩解消散粒子
        BossPhantomType t = d.type();
        spawnExitParticles(p.serverLevel(), t, d.originX(), d.originY() + 1.5, d.originZ());

    }

    // ========== 效果工具 ==========

    private static void applyStunEffects(ServerPlayer p, int ticks) {
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 255, false, false, false));
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, ticks, 255, false, false, false));
    }

    private static void removeStunEffects(ServerPlayer p) {
        p.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        p.removeEffect(MobEffects.DAMAGE_RESISTANCE);
    }

    private static ServerPlayer findPlayer(UUID pid) {
        var s = ServerLifecycleHooks.getCurrentServer();
        if (s == null) return null;
        for (ServerPlayer p : s.getPlayerList().getPlayers()) {
            if (p.getUUID().equals(pid)) return p;
        }
        return null;
    }

    // ========== 入场/退场粒子 ==========

    /** 幻灵生成时：传送门浮现粒子 */
    private static void spawnEntryPortal(ServerLevel level, BossPhantomType type,
                                          double x, double y, double z) {
        boolean cataclysm = ModList.get().isLoaded("cataclysm");
        boolean isCataclysmBoss = type == BossPhantomType.IGNIS
                || type == BossPhantomType.ENDER_GUARDIAN
                || type == BossPhantomType.NETHERITE_MONSTROSITY;

        if (isCataclysmBoss && cataclysm) {
            // 灾变系：SOUL_LAVA 粒子构成椭圆传送门 + SPARK 环
            try {
                var soulLava = com.github.L_Ender.cataclysm.init.ModParticle.SOUL_LAVA.get();
                var spark = com.github.L_Ender.cataclysm.init.ModParticle.SPARK.get();
                for (int ring = 0; ring < 3; ring++) {
                    float radius = 1.2f + ring * 0.3f;
                    for (int i = 0; i < 16; i++) {
                        float a = 2f * (float) Math.PI * i / 16;
                        double px = x + Math.cos(a) * radius;
                        double pz = z + Math.sin(a) * radius;
                        double py = y + Math.sin(a * 2) * radius * 1.5f;
                        level.sendParticles(soulLava, px, py, pz, 1, 0, 0.05, 0, 0);
                        if (i % 4 == 0) {
                            level.sendParticles(spark, px, py, pz, 1, 0, 0.02, 0, 0);
                        }
                    }
                }
            } catch (Throwable ignored) {
                fallbackEntryPortal(level, x, y, z);
            }
        } else {
            fallbackEntryPortal(level, x, y, z);
        }
    }

    /** 入场降级：原版 PORTAL 粒子 */
    private static void fallbackEntryPortal(ServerLevel level, double x, double y, double z) {
        for (int i = 0; i < 30; i++) {
            double dx = (level.random.nextDouble() - 0.5) * 3;
            double dz = (level.random.nextDouble() - 0.5) * 3;
            level.sendParticles(ParticleTypes.PORTAL,
                    x + dx, y + level.random.nextDouble() * 2, z + dz,
                    1, -dx * 0.1, 0, -dz * 0.1, 0.1);
        }
    }

    /** 幻灵结束时：崩解消散粒子 */
    private static void spawnExitParticles(ServerLevel level, BossPhantomType type,
                                            double x, double y, double z) {
        boolean cataclysm = ModList.get().isLoaded("cataclysm");
        boolean isCataclysmBoss = type == BossPhantomType.IGNIS
                || type == BossPhantomType.ENDER_GUARDIAN
                || type == BossPhantomType.NETHERITE_MONSTROSITY;

        if (isCataclysmBoss && cataclysm) {
            // 灾变系：SOUL_LAVA 爆发 + SPARK 环 + 烟
            try {
                var soulLava = com.github.L_Ender.cataclysm.init.ModParticle.SOUL_LAVA.get();
                var spark = com.github.L_Ender.cataclysm.init.ModParticle.SPARK.get();
                for (int i = 0; i < 15; i++) {
                    double dx = (level.random.nextDouble() - 0.5) * 3;
                    double dz = (level.random.nextDouble() - 0.5) * 3;
                    level.sendParticles(soulLava,
                            x + dx, y + level.random.nextDouble() * 2, z + dz,
                            2, dx * 0.15, 0.1, dz * 0.15, 0.03);
                }
                for (int ring = 0; ring < 2; ring++) {
                    float radius = 1.0f + ring * 0.5f;
                    for (int i = 0; i < 12; i++) {
                        float a = 2f * (float) Math.PI * i / 12;
                        level.sendParticles(spark,
                                x + Math.cos(a) * radius, y + 0.3, z + Math.sin(a) * radius,
                                1, Math.cos(a) * 0.2, 0.05, Math.sin(a) * 0.2, 0.02);
                    }
                }
            } catch (Exception ignored) {
                fallbackExitParticles(level, x, y, z);
            }
        } else {
            fallbackExitParticles(level, x, y, z);
        }
    }

    /** 退场降级：原版 POOF + FLAME */
    private static void fallbackExitParticles(ServerLevel level, double x, double y, double z) {
        for (int i = 0; i < 12; i++) {
            double dx = (level.random.nextDouble() - 0.5) * 2;
            double dz = (level.random.nextDouble() - 0.5) * 2;
            level.sendParticles(ParticleTypes.POOF,
                    x + dx, y + level.random.nextDouble() * 1.5, z + dz,
                    2, dx * 0.2, 0.1, dz * 0.2, 0.05);
        }
        for (int i = 0; i < 10; i++) {
            double dx = (level.random.nextDouble() - 0.5) * 2.5;
            double dz = (level.random.nextDouble() - 0.5) * 2.5;
            level.sendParticles(ParticleTypes.FLAME,
                    x + dx, y + level.random.nextDouble(), z + dz,
                    1, dx * 0.1, 0.05, dz * 0.1, 0.02);
        }
    }

    /** 设置幻灵实体阶段（通过实体 ID 查找） */
    private static void setPhantomPhase(Level level, int phantomEntityId, int phase) {
        Entity e = level.getEntity(phantomEntityId);
        if (e instanceof BossPhantomEntity phantom) {
            phantom.setPhantomPhase(phase);
        }
    }

    /** 通过反射获取 Ignis / Ender Guardian 的技能 Animation 对象（Object 承载，避免编译期依赖 lionfishapi） */
    @javax.annotation.Nullable
    private static Object getLionfishAnimation(BossPhantomType type) {
        if (type == BossPhantomType.IGNIS) {
            return getAnimField("com.github.L_Ender.cataclysm.entity.AnimationMonster.BossMonsters.Ignis_Entity", "SPIN_ATTACK");
        }
        if (type == BossPhantomType.ENDER_GUARDIAN) {
            return getAnimField("com.github.L_Ender.cataclysm.entity.AnimationMonster.BossMonsters.Ender_Guardian_Entity", "GUARDIAN_BLACKHOLE");
        }
        return null;
    }

    @javax.annotation.Nullable
    private static Object getAnimField(String className, String fieldName) {
        try {
            Class<?> clazz = Class.forName(className);
            java.lang.reflect.Field f = clazz.getDeclaredField(fieldName);
            return f.get(null);
        } catch (Exception e) {
            return null;
        }
    }

    // ========== 断线重连修复 ==========

    /**
     * 玩家在幻灵表演期间死亡时，立即结束幻灵并恢复游戏模式，
     * 防止玩家卡在旁观者模式。
     */
    @SubscribeEvent
    public static void onPlayerDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            // 死亡重生后是新实体（tickCount 归零），清掉挥击去重避免 boss 弹幕被卡死
            BossPhotoProjHelper.clearSwing(player.getUUID());
            BossPhantomManager mgr = getInstance();
            UUID pid = player.getUUID();
            java.util.List<Integer> ids = mgr.activePhantoms.entrySet().stream()
                    .filter(e -> e.getValue().playerId().equals(pid))
                    .map(java.util.Map.Entry::getKey).toList();
            for (Integer id : ids) {
                BossPhantomData d = mgr.activePhantoms.remove(id);
                if (d != null) mgr.endPhantom(player, d, false);
            }
            mgr.restoreSpectatorGameMode(player);
        }
    }

    /**
     * 玩家断线时清理活跃幻灵，防止残留实体。
     * <p>
     * 在玩家退出前将原始游戏模式持久化到 NBT，
     * 供 {@link #onPlayerLogin(PlayerEvent.PlayerLoggedInEvent)} 重连后恢复。
     */
    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            BossPhantomManager mgr = getInstance();
            UUID pid = player.getUUID();
            java.util.List<Integer> ids = mgr.activePhantoms.entrySet().stream()
                    .filter(e -> e.getValue().playerId().equals(pid))
                    .map(java.util.Map.Entry::getKey).toList();
            for (Integer id : ids) {
                BossPhantomData d = mgr.activePhantoms.remove(id);
                if (d != null) {
                    // 将原始游戏模式持久化到 NBT（对抗断线丢失）
                    net.minecraft.world.level.GameType original = mgr.originalGameTypes.get(pid);
                    if (original != null) {
                        player.getPersistentData().putInt("lensouls:originalGameType", original.getId());
                    }
                    Entity e = player.level().getEntity(d.phantomEntityId());
                    if (e == null) {
                        e = findEntityAcrossDimensions(d.phantomEntityId());
                    }
                    if (e != null) {
                        e.discard();
                    } else {
                        LenSouls.LOGGER.warn("[幻灵] 断线清理找不到实体 id={}，留待区块加载时拦截",
                                d.phantomEntityId());
                    }
                }
            }
            mgr.originalGameTypes.remove(pid);
            PLAYER_LAST_ATTACK_TARGET.remove(pid);
            com.plumejade.lensouls.effect.SoulDotEffect.cleanupPlayer(player);
        }
    }

    /**
     * 玩家登录时清理残留的无重力状态。
     * 防止玩家在幻灵序列中断线后重进时仍然处于无重力状态。
     */
    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            // 清除残留的幻灵数据
            getInstance().clearPlayer(player.getUUID());
            // 清除上一会话残留的挥击去重记录（跨档 tick 残留会导致 boss 弹幕被卡死）
            BossPhotoProjHelper.clearSwing(player.getUUID());
            // 清除上一会话残留的镜魂 DoT 数据（镜魂 descId、减速标记；仍有 DoT 的元素会在下次读取时从 NBT 恢复）
            SoulDotEffect.cleanupPlayer(player);
            // 清除残留的定身效果（幻灵期间 Slowness 255 + Resistance 255）
            removeStunEffects(player);
            // 如果玩家还残留无重力（断线时未触发 endPhantom），强制关闭
            if (player.isNoGravity()) {
                player.setNoGravity(false);
            }
            // 从 NBT 恢复原始游戏模式（断线时未触发 endPhantom）
            if (player.getPersistentData().contains("lensouls:originalGameType")) {
                int gmId = player.getPersistentData().getInt("lensouls:originalGameType");
                net.minecraft.world.level.GameType original = net.minecraft.world.level.GameType.byId(gmId);
                if (original != null && player.gameMode.getGameModeForPlayer() != original) {
                    player.setGameMode(original);
                }
                player.getPersistentData().remove("lensouls:originalGameType");
            }
        }
    }

    // ========== 区块加载时拦截残留虚影 ==========

    /**
     * 从区块文件加载实体时，检查是否带有 lensouls:phantom 标记。
     * 不属于活跃幻灵的残留实体直接阻止加入世界（setCanceled）。
     * 覆盖场景：崩溃重进、跑远后区块重载、大退残留等。
     */
    @SubscribeEvent
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (!event.loadedFromDisk()) return;  // 只拦截区块文件加载（忽略 addFreshEntity）

        Entity entity = event.getEntity();
        // 双重检测：persistentData 标记 + customName translation key（对抗实体类不保存 persistentData）
        boolean isPhantom = entity.getPersistentData().getBoolean(PhantomDamageHandler.PHANTOM_TAG);
        if (!isPhantom) {
            Component name = entity.getCustomName();
            if (name != null && name.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc) {
                isPhantom = tc.getKey().startsWith("entity.lensouls.boss_phantom");
            }
        }
        if (!isPhantom) return;

        boolean belongsToActive = getInstance().activePhantoms.values().stream()
                .anyMatch(d -> d.phantomEntityId() == entity.getId());
        if (!belongsToActive) {
            event.setCanceled(true);
        }
    }

    /**
     * 借体 boss 演出期间，将其周边新生成的生物/弹射物标记为召唤物
     * （lensouls:phantom_minion + 继承等级 + 施法玩家 owner）。
     * <p>
     * 标记后玩家受伤会被 PhantomDamageHandler 兜底取消（真·不误伤），
     * 且每 tick 由 retargetMinions 把目标为玩家的召唤物重定向到敌对生物。
     * 仅处理新加入世界的实体（!loadedFromDisk），真实 boss（高血量）不标记以防误标世界里的真 boss。
     */
    @SubscribeEvent
    public static void onEntityJoinLevelTagging(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (event.loadedFromDisk()) return;
        Entity ent = event.getEntity();
        if (ent instanceof Player) return;
        if (ent.getPersistentData().getBoolean(PhantomDamageHandler.PHANTOM_TAG)) return;
        if (!(ent instanceof Mob || ent instanceof Projectile)) return;

        for (BossPhantomData d : getInstance().activePhantoms.values()) {
            Entity boss = event.getLevel().getEntity(d.phantomEntityId());
            if (boss == null) continue;
            if (boss.position().distanceToSqr(ent.position()) > MINION_TAG_RADIUS * MINION_TAG_RADIUS) continue;
            // 真实 boss（高血量）不标为召唤物
            if (ent instanceof Mob mob && mob.getMaxHealth() > 200) continue;

            ent.getPersistentData().putBoolean(PhantomDamageHandler.PHANTOM_MINION_TAG, true);
            ent.getPersistentData().putInt(PhantomDamageHandler.PHANTOM_LEVEL_TAG,
                    boss.getPersistentData().getInt(PhantomDamageHandler.PHANTOM_LEVEL_TAG));
            ent.getPersistentData().putUUID(PhantomDamageHandler.PHANTOM_OWNER_TAG, d.playerId());
            ent.getPersistentData().putString(PhantomDamageHandler.PHANTOM_TYPE_TAG, d.type().name());
            break;
        }
    }

}

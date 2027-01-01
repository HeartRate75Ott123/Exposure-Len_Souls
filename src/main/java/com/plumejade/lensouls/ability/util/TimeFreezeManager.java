package com.plumejade.lensouls.ability.util;

import com.plumejade.lensouls.Config;
import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.ability.network.FreezeSyncPacket;
import com.plumejade.lensouls.boss.BossToughnessData;
import com.plumejade.lensouls.boss.BossToughnessManager;
import com.plumejade.lensouls.boss.FreezeRejectParticlePacket;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Collection;
import java.util.UUID;

/**
 * 时间定格管理器（服务端单例）。
 * <p>
 * 时间定格 = 实体定身（学习破刹）：只定身拍摄瞬间画面内的生物
 * （Exposure {@code FrameAddedEvent.getEntitiesInFrame()}），玩家完全正常
 * tick——攻速/伤害不受影响。韧性目标（BOSS 韧性）有 30% 概率成功定身
 * （首次掷骰锁定），普通生物必定身。
 * <p>
 * 定身实体由 {@link com.plumejade.lensouls.mixin.BossStunTickMixin} 跳过
 * {@code LivingEntity.tick}（复用破刹定身管线），客户端由
 * {@link com.plumejade.lensouls.ability.client.ClientFreezeCache} 同步定身集
 * 驱动渲染冻结（partialTicks / 蓝描边 / 蓝 glint）。
 */
public class TimeFreezeManager {

    private static final TimeFreezeManager INSTANCE = new TimeFreezeManager();

    public static TimeFreezeManager getInstance() {
        return INSTANCE;
    }

    private MinecraftServer server;
    private UUID sourcePlayerId;
    private int remainingTicks;
    /** 触发本次时停的服务器 tick：同一 tick 允许当次快门照常削韧（支持与破定同时触发），之后期间禁削韧 */
    private long freezeStartTick = Long.MIN_VALUE;
    private final IntOpenHashSet frozenEntities = new IntOpenHashSet();
    /** 定身期间每个实体实际受到的伤害累计（键 = 实体 id，供「伤害达标提前解冻」用） */
    private final it.unimi.dsi.fastutil.ints.Int2FloatOpenHashMap accumulatedDamage =
            new it.unimi.dsi.fastutil.ints.Int2FloatOpenHashMap();
    /** 定身前的原始 noGravity / noPhysics 快照（bit0 = noGravity, bit1 = noPhysics） */
    private final it.unimi.dsi.fastutil.ints.Int2ByteOpenHashMap savedPhysicsFlags =
            new it.unimi.dsi.fastutil.ints.Int2ByteOpenHashMap();
    private final java.util.Random random = new java.util.Random();

    private TimeFreezeManager() {
    }

    /** 触发时间定格：定身给定实体集（拍摄瞬间画面内生物）。 */
    public void freeze(MinecraftServer srv, ServerPlayer source, Collection<LivingEntity> entitiesInFrame) {
        if (isFrozen()) return;
        this.server = srv;
        this.sourcePlayerId = source.getUUID();
        this.remainingTicks = 100;
        this.freezeStartTick = srv.getTickCount();
        frozenEntities.clear();
        accumulatedDamage.clear();
        savedPhysicsFlags.clear();
        boolean anyRejected = false;
        // 目标选取口径统一在 PhotoTargets.freezable（不要玩家 / 不要拍摄者本人 /
        // 不要玩家驯服的宠物 / 不要本模组自己的召唤物——幻灵与幻影幻翼）
        for (LivingEntity e : com.plumejade.lensouls.util.PhotoTargets.freezable(source, entitiesInFrame)) {
            if (e.isRemoved()) continue;
            // 转阶段 / 演出 / 撤场绝对无敌期间拒绝定格（弹 miss 粒子，防止蓝描边污染演出）
            if (com.plumejade.lensouls.boss.StunPauseHelper.isExemptFromStun(e)) {
                PacketDistributor.sendToAllPlayers(new FreezeRejectParticlePacket(e.getId()));
                anyRejected = true;
                continue;
            }
            // 韧性目标：
            // 1) 破刹期间无法定格——100% miss（弹 miss 粒子）
            // 2) 未破刹时 30% 概率成功定身（首次掷骰锁定，失败弹 miss 粒子）
            // 破刹与定格定身互不冲突，各自独立到期（同时作用时定身持续到两者更晚者结束）
            BossToughnessData data = BossToughnessManager.getInstance().get(e);
            if (data != null) {
                if (data.isBroken()) {
                    PacketDistributor.sendToAllPlayers(new FreezeRejectParticlePacket(e.getId()));
                    anyRejected = true;
                    continue;
                }
                if (random.nextFloat() >= 0.3f) {
                    PacketDistributor.sendToAllPlayers(new FreezeRejectParticlePacket(e.getId()));
                    anyRejected = true;
                    continue;
                }
            }
            frozenEntities.add(e.getId());
            byte flags = (byte) ((e.isNoGravity() ? 1 : 0) | (e.noPhysics ? 2 : 0));
            savedPhysicsFlags.put(e.getId(), flags);
            e.setNoGravity(true);
        }
        // 画面内只要有韧性目标判定失败（破刹中 或 30% 掷骰失败），就给触发者弹一次提示
        if (anyRejected) {
            com.plumejade.lensouls.network.HudHintPacket.send(source,
                    net.minecraft.network.chat.Component.translatable("message.lensouls.time_stop.rejected")
                            .withStyle(net.minecraft.ChatFormatting.RED));
        }
        LenSouls.LOGGER.debug("[TimeFreeze] 时间定格开始，定身 {} 个实体", frozenEntities.size());
        broadcast(true);
    }

    /** 服务端每 tick 递减，到期解除定身。 */
    public void tick() {
        if (server == null) return;
        remainingTicks--;
        if (remainingTicks <= 0) {
            LenSouls.LOGGER.debug("[TimeFreeze] 时间定格到期，解除定身");
            unfreeze();
        }
    }

    /**
     * 定身期间统计实体实际受到的伤害；累计达到「最大生命 × {@code toughStunBreakDamagePercent}（默认 16%）」
     * 时<b>提前解冻这一个实体</b>——完全模仿韧性定身的同款阈值
     * （见 {@link BossToughnessManager#addStunDamage}，共用同一配置项）。
     * <p>
     * 由 {@link com.plumejade.lensouls.boss.ToughnessDamageHandler#onLivingDamagePost} 在
     * {@code LivingDamageEvent.Post}（伤害已生效）调用，且只统计玩家造成的伤害。
     * <b>注意口径：时间定格定身期间韧性减伤照常生效</b>（用户明确要求：定格 ≠ 破定，
     * 对面还剩韧性就照常免伤），所以这里累计的是减伤后实际打出来的伤害。
     */
    public void addFreezeDamage(LivingEntity entity, float amount) {
        addFreezeDamage(entity, amount, null);
    }

    /**
     * 同上；{@code source} 是造成这一下伤害的玩家 —— 真挣脱时给他弹一条提示。
     * <p>
     * 只在<b>真挣脱</b>时弹：这一下如果已经把目标打死（或打到 1 血以下的濒死口径），
     * 就没有"挣脱"可言，不弹。
     */
    public void addFreezeDamage(LivingEntity entity, float amount,
                                @javax.annotation.Nullable net.minecraft.server.level.ServerPlayer source) {
        if (server == null || amount <= 0f) return;
        int id = entity.getId();
        if (!frozenEntities.contains(id)) return;
        double percent = Config.TOUGH_STUN_BREAK_DAMAGE_PERCENT.get();
        if (percent <= 0) return;
        float total = accumulatedDamage.addTo(id, amount) + amount;
        float threshold = (float) (entity.getMaxHealth() * percent);
        if (total < threshold) return;

        boolean survived = entity.isAlive() && entity.getHealth() >= 1.0f;
        if (survived && source != null) {
            com.plumejade.lensouls.network.HudHintPacket.send(source,
                    net.minecraft.network.chat.Component
                            .translatable("message.lensouls.time_stop.target_escaped")
                            .withStyle(net.minecraft.ChatFormatting.YELLOW));
        }
        unfreezeEntity(id);
    }

    /** 主动将单个实体移出时间定格（如 Boss 转阶段彻底退出定身），幂等并同步客户端清除蓝特效。 */
    public void releaseEntity(Entity entity) {
        if (server == null || entity == null) return;
        unfreezeEntity(entity.getId());
    }

    /** 提前解冻单个实体（其余照旧），并广播剩余定身集给客户端。 */
    private void unfreezeEntity(int id) {
        if (!frozenEntities.remove(id)) return;
        accumulatedDamage.remove(id);
        restorePhysicsForEntity(id);
        LenSouls.LOGGER.debug("[TimeFreeze] 实体 {} 定身期间伤害达标，提前解冻", id);
        broadcast(true);
    }

    private void restorePhysicsForEntity(int id) {
        if (!savedPhysicsFlags.containsKey(id)) return;
        byte flags = savedPhysicsFlags.remove(id);
        if (server == null) return;
        for (var level : server.getAllLevels()) {
            Entity e = level.getEntity(id);
            if (e != null) {
                e.setNoGravity((flags & 1) != 0);
                e.noPhysics = (flags & 2) != 0;
                return;
            }
        }
    }

    private void restoreAllPhysics() {
        for (int id : frozenEntities) {
            restorePhysicsForEntity(id);
        }
        savedPhysicsFlags.clear();
    }

    /** 当前是否处于时间定格。 */
    public boolean isFrozen() {
        return server != null;
    }

    /** 实体是否被时停定身（服务端判定）。 */
    public boolean isEntityFrozen(Entity entity) {
        return isFrozen() && frozenEntities.contains(entity.getId());
    }

    /** 时停期间禁止造成韧性伤害（同一触发 tick 放行，使当次拍照可同时触发韧性清空与时停）。 */
    public boolean isBlockingToughness(Entity entity) {
        return isEntityFrozen(entity) && server != null && server.getTickCount() > freezeStartTick;
    }

    /** 玩家退出时清理（仅当其为冻结来源时解除定身）。 */
    public void unfreezePlayerSource(ServerPlayer player) {
        if (isFrozen() && sourcePlayerId != null && sourcePlayerId.equals(player.getUUID())) {
            unfreeze();
        }
    }

    private void unfreeze() {
        if (server == null) return;
        restoreAllPhysics();
        frozenEntities.clear();
        accumulatedDamage.clear();
        server = null;
        sourcePlayerId = null;
        remainingTicks = 0;
        freezeStartTick = Long.MIN_VALUE;
        broadcast(false);
    }

    public void resetOnServerStopped() {
        savedPhysicsFlags.clear();
        frozenEntities.clear();
        accumulatedDamage.clear();
        server = null;
        sourcePlayerId = null;
        remainingTicks = 0;
        freezeStartTick = Long.MIN_VALUE;
    }

    private void broadcast(boolean frozen) {
        PacketDistributor.sendToAllPlayers(new FreezeSyncPacket(frozen,
                frozen ? frozenEntities.toIntArray() : new int[0],
                frozen ? sourcePlayerId : null,
                frozen ? remainingTicks : 0,
                100));
    }
}

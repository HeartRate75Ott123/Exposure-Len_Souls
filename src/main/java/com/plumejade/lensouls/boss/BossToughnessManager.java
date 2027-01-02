package com.plumejade.lensouls.boss;

import com.plumejade.lensouls.Config;
import com.plumejade.lensouls.LenSouls;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * BOSS 韧性管理器（服务端单例）。
 * <p>
 * 管理所有 BOSS 实体的韧性状态：记录、削韧、破防、恢复。
 * 通过 {@link LivingDamageEvent.Pre} 注入减伤，
 * 通过 {@link ServerTickEvent.Post} 驱动 tick。
 */
public class BossToughnessManager {

    private static final BossToughnessManager INSTANCE = new BossToughnessManager();
    /** entity UUID → toughness */
    private final Map<UUID, BossToughnessData> dataMap = new ConcurrentHashMap<>();

    /**
     * 高频触发保护：同一实体在同一 gameTick 内只结算一次削韧。
     * <p>
     * 削韧入口有三条（拍照 {@link ToughnessPhotoHandler}、要害打击、指令/内部调用），
     * 高频触发（弹幕连击 + 拍照）时同刻重复进入会重复发粒子/音效包并重复累加；
     * 这里按 (实体, tick) 去重。条目每 200 tick 清理一次，不会无限增长。
     */
    private final Map<UUID, Long> lastHitTick = new ConcurrentHashMap<>();

    /** 上次广播的签名 + tick：内容未变时跳过广播（每 20 tick 仍强制一次，保证新玩家能收到） */
    private long lastBroadcastSignature = Long.MIN_VALUE;
    private long lastBroadcastTick = Long.MIN_VALUE;
    private List<ToughnessEntry> previousEntries = List.of();

    @SubscribeEvent
    public void onServerStopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        dataMap.clear();
        lastHitTick.clear();
        previousEntries = List.of();
        lastBroadcastSignature = lastBroadcastTick = Long.MIN_VALUE;
    }

    public static BossToughnessManager getInstance() { return INSTANCE; }

    // ========== 韧性数据 API ==========

    /** 注册实体为 BOSS（由外部识别 BOSS 后调用；多体节/部件自动解析至根 Boss） */
    public BossToughnessData register(LivingEntity entity) {
        entity = BossPartGroupResolver.resolveRootLiving(entity);
        BossToughnessData data = new BossToughnessData(computeRequiredHits(entity));
        data.setRecoveryFromSeconds(Config.TOUGH_RECOVERY_SECONDS.get());
        dataMap.put(entity.getUUID(), data);
        return data;
    }

    /** 教学靶桩专用：以较低的指定削韧次数注册并立即同步韧性条。 */
    public BossToughnessData registerTrainingDummy(LivingEntity entity, int requiredHits) {
        entity = BossPartGroupResolver.resolveRootLiving(entity);
        BossToughnessData data = new BossToughnessData(Math.max(1, requiredHits));
        data.setRecoveryFromSeconds(Config.TOUGH_RECOVERY_SECONDS.get());
        dataMap.put(entity.getUUID(), data);
        broadcastToughness(entity);
        return data;
    }

    /** 获取实体的韧性数据，没有则返回 null */
    public BossToughnessData get(LivingEntity entity) {
        if (dataMap.isEmpty() || entity == null) return null;
        return dataMap.get(BossPartGroupResolver.resolveRootLiving(entity).getUUID());
    }

    /** 实体是否有韧性数据 */
    public boolean has(LivingEntity entity) {
        if (dataMap.isEmpty() || entity == null) return false;
        return dataMap.containsKey(BossPartGroupResolver.resolveRootLiving(entity).getUUID());
    }

    /** 移除实体的韧性数据（实体死亡/卸载时） */
    public void remove(LivingEntity entity) {
        BossToughnessData removed = dataMap.remove(entity.getUUID());
        if (removed != null) {
        }
    }

    /** 查询实体是否处于无敌期 */
    public boolean isInvincible(LivingEntity entity) {
        BossToughnessData data = dataMap.get(entity.getUUID());
        return data != null && data.isInvincible();
    }

    /** 设置实体的无敌剩余 tick */
    public void setInvincibleTicks(LivingEntity entity, int ticks) {
        BossToughnessData data = dataMap.get(entity.getUUID());
        if (data != null) data.setInvincibleTicks(ticks);
    }

    // ========== 削韧 ==========

    /**
     * 一次削韧结算的结果：{@code data} 是实体当前的韧性数据，{@code dealt} 才是
     * 「这一次<b>真的</b>削到韧性了」——被白霸体、定身中、同 tick 去重拦下时都是 {@code false}。
     * <p>
     * 为什么不能只判 {@code data != null}：上面这几种被拦下的情况 {@code data} 同样非 null，
     * 用它会误判成"命中了"（要害打击的红色特效就吃过这个亏——白霸体里按快门也炸一片红）。
     */
    public record HitResult(BossToughnessData data, boolean dealt) {
    }

    /** 拍照/要害打击时调用，削 1 次韧性，返回削韧后的数据 */
    public BossToughnessData hit(LivingEntity entity) {
        return hit(entity, null);
    }

    public BossToughnessData hit(LivingEntity entity, @javax.annotation.Nullable net.minecraft.server.level.ServerPlayer player) {
        return hitEx(entity, player).data();
    }

    public HitResult hitEx(LivingEntity entity, @javax.annotation.Nullable net.minecraft.server.level.ServerPlayer player) {
        return hitEx(entity, player, false);
    }

    /** 同 {@link #hitEx(LivingEntity, net.minecraft.server.level.ServerPlayer)}，并区分普通拍摄与要害打击。 */
    public HitResult hitEx(LivingEntity entity, @javax.annotation.Nullable net.minecraft.server.level.ServerPlayer player,
                           boolean vitalStrike) {
        if (entity == null || entity.level() == null) return new HitResult(null, false);
        entity = BossPartGroupResolver.resolveRootLiving(entity);
        BossToughnessData data = dataMap.get(entity.getUUID());
        if (data == null) return new HitResult(null, false);

        // 高频触发保护：同一实体同一 tick 只结算一次（防弹幕连击期间重复广播/重复累加）
        long now = entity.level().getGameTime();
        Long lastTick = lastHitTick.put(entity.getUUID(), now);
        if (lastTick != null && lastTick == now) return new HitResult(data, false);

        int shooterId = player != null ? player.getId() : -1;
        if (data.isBroken()) {
            if (!entity.level().isClientSide) {
                PacketDistributor.sendToPlayersTrackingEntity(entity,
                        new ToughnessFeedbackPacket(entity.getId(), shooterId,
                                ToughnessFeedbackPacket.KIND_STUNNED_HIT, 0.35f));
                PacketDistributor.sendToPlayersTrackingEntity(entity, new ToughnessHitSoundPacket(entity.getId(), true));
            }
            return new HitResult(data, false);
        }
        // 时停定身期间不可造成韧性伤害（触发同一拍放行，之后期间静默拦截仅播受阻提示音）
        if (com.plumejade.lensouls.ability.util.TimeFreezeManager.getInstance().isBlockingToughness(entity)) {
            if (!entity.level().isClientSide) {
                PacketDistributor.sendToPlayersTrackingEntity(entity, new ToughnessHitSoundPacket(entity.getId(), true));
            }
            return new HitResult(data, false);
        }
        if (StunPauseHelper.isExemptFromStun(entity)) {
            return new HitResult(data, false);
        }

        boolean wasInvincible = data.isInvincible();
        int invTicks = BossToughnessAttributes.getInvincibleTicks(entity);
        if (player != null) {
            invTicks = com.plumejade.lensouls.integration.TrophyModifierHandler.applyInvincibleModifier(player, invTicks);
        }
        float goldFactor = BossCounterWindowDetector.getWindowFactor(entity);
        float windowMult = goldFactor > 0.05f ? (1.5f + 1.0f * goldFactor) : 1.0f;
        float hitMultiplier = windowMult;
        if (player != null) {
            hitMultiplier = com.plumejade.lensouls.integration.TrophyModifierHandler.applyHitsModifier(player, windowMult)
                    + com.plumejade.lensouls.handler.FeatherHardmanHandler.toughnessDamageDelta(player);
            // ① e2 反转的「韧性伤害 -2」是点数加算（§2③）：夹到 ≥0，避免削韧进度倒退
            hitMultiplier = Math.max(0f, hitMultiplier);
        }
        float hitsBefore = data.getCurrentHits();
        boolean wasBroken = data.isBroken();
        boolean actuallyHit = data.hit(invTicks, hitMultiplier);
        boolean isBroken = data.isBroken();
        boolean dealt = actuallyHit
                && (data.getCurrentHits() > hitsBefore + 1e-4f || (!wasBroken && isBroken));

        if (!entity.level().isClientSide) {
            if (actuallyHit) {
                byte kind;
                float power;
                if (isBroken) {
                    kind = ToughnessFeedbackPacket.KIND_BREAK;
                    power = 1.45f;
                } else if (vitalStrike) {
                    kind = ToughnessFeedbackPacket.KIND_VITAL;
                    power = 1.0f + 0.45f * goldFactor;
                } else if (goldFactor > 0.05f) {
                    kind = ToughnessFeedbackPacket.KIND_GOLD;
                    power = 0.9f + 0.6f * goldFactor;
                } else {
                    kind = ToughnessFeedbackPacket.KIND_GRAY;
                    power = 0.8f;
                }
                // 黄削韧和破定随反馈包播放专属音效，避免再叠一层通用削韧声。
                if (kind != ToughnessFeedbackPacket.KIND_GOLD && kind != ToughnessFeedbackPacket.KIND_BREAK) {
                    PacketDistributor.sendToPlayersTrackingEntity(entity, new ToughnessHitSoundPacket(entity.getId(), false));
                }
                float visualGold = (kind == ToughnessFeedbackPacket.KIND_GOLD && goldFactor > 0.05F) ? goldFactor : 0F;
                PacketDistributor.sendToPlayersTrackingEntity(entity,
                        new ToughnessFeedbackPacket(entity.getId(), shooterId, kind, power, visualGold));
            } else if (wasInvincible) {
                PacketDistributor.sendToPlayersTrackingEntity(entity, new ToughnessHitSoundPacket(entity.getId(), true));
                PacketDistributor.sendToPlayersTrackingEntity(entity,
                        new ToughnessFeedbackPacket(entity.getId(), shooterId,
                                ToughnessFeedbackPacket.KIND_IMMUNE, 0.35f));
            }
        }

        if (isBroken) {
            onToughnessBroken(entity, data, player);
        }
        if (player != null && actuallyHit && (goldFactor > 0.05f || isBroken)) {
            com.plumejade.lensouls.combat.CounterRiposteTracker.grant(player, 100);
        }
        broadcastToughness(entity);
        return new HitResult(data, dealt);
    }

    // ========== 破防处理 ==========

    private void onToughnessBroken(LivingEntity entity, BossToughnessData data) {
        onToughnessBroken(entity, data, null);
    }

    private void onToughnessBroken(LivingEntity entity, BossToughnessData data, @javax.annotation.Nullable net.minecraft.server.level.ServerPlayer player) {
        int stunTicks = BossToughnessAttributes.getStunDurationTicks(entity);
        if (player != null) {
            stunTicks = com.plumejade.lensouls.integration.TrophyModifierHandler.applyStunModifier(player, stunTicks);
        }
        // 时停中破韧并存：全局冻结不解除，视觉由 resolveState 优先级（STUNNED > FROZEN）自动接管
        data.setStunTicks(stunTicks);
        // 破刹奖赏窗：清空浓雾滑窗与激增热量，停止采样/回血
        MistHealSoftCapHandler.resetOnToughnessBreak(entity);

        // 定身由「暂停实体刻」接管（BossStunTickMixin：AI/重力/移动全停）；
        // 先快照原始 noGravity / noPhysics，防止汇流飞行 Boss 与神明吞噬者解除定身后坠地。
        data.captureOriginalPhysics(entity);
        entity.setNoGravity(true);

    }

    /** 由外部（或 tick 逻辑）在定身结束时调用；幂等：非破防状态直接返回 */
    public void onStunEnd(LivingEntity entity) {
        BossToughnessData data = dataMap.get(entity.getUUID());
        if (data == null || !data.isBroken()) return;

        // 解除定身：按进入定身前的原值恢复重力与穿墙标志
        data.restoreOriginalPhysics(entity);

        data.onStunEnd();
        // 醒后重新起算浓雾滑窗，不把破韧期爆发追溯成回血
        MistHealSoftCapHandler.resetOnToughnessBreak(entity);

        // 播放韧性重置音效
        PacketDistributor.sendToPlayersTrackingEntity(entity,
                new ToughnessHitSoundPacket(entity.getId(), false));


        // 广播恢复后的状态
        broadcastToughness(entity);
    }

    // ========== 定身期间伤害累计（提前解除分支） ==========

    /**
     * 定身期间玩家累计伤害达标则提前解除定身。
     * 由 {@link LivingDamageEvent.Post} 在实际伤害生效后调用。
     */
    public void addStunDamage(LivingEntity entity, float amount) {
        addStunDamage(entity, amount, null);
    }

    /**
     * 定身期间玩家累计伤害达标则提前解除定身，并给该玩家弹一条提示。
     * <p>
     * 弹窗只在<b>真拦到</b>的时候发：这一下如果已经把目标打死（死亡，或血量已掉到 1 以下的
     * 濒死口径 —— 有些 BOSS 会压到 0.1 并取消死亡），提前退出就没有意义，不发。
     */
    public void addStunDamage(LivingEntity entity, float amount, @javax.annotation.Nullable ServerPlayer source) {
        if (amount <= 0) return;
        BossToughnessData data = dataMap.get(entity.getUUID());
        if (data == null || !data.isBroken()) return;

        double percent = Config.TOUGH_STUN_BREAK_DAMAGE_PERCENT.get();
        if (percent <= 0) return;

        float total = data.addStunDamage(amount);
        float threshold = (float) (entity.getMaxHealth() * percent);
        if (total < threshold) return;

        boolean survived = entity.isAlive() && entity.getHealth() >= 1.0f;
        if (survived && source != null) {
            com.plumejade.lensouls.network.HudHintPacket.send(source,
                    net.minecraft.network.chat.Component
                            .translatable("message.lensouls.toughness.stun_broken_early")
                            .withStyle(net.minecraft.ChatFormatting.YELLOW));
        }
        onStunEnd(entity);
    }

    // ========== 减伤计算 ==========

    /** 计算当前减伤倍率 [0..1]，返回实际减免比例 */
    public float getDamageReduction(LivingEntity entity) {
        BossToughnessData data = dataMap.get(entity.getUUID());
        if (data == null) return 0;
        float maxReduction = (float) (double) Config.TOUGH_DAMAGE_REDUCTION.get();
        return data.getDamageReduction(maxReduction);
    }

    /** 应用减伤到伤害值 */
    public float applyDamageReduction(LivingEntity entity, float damage) {
        // 注意：时间定格定身期间【仍然】照常吃韧性减伤（用户明确要求的口径：
        // 定格不是破定，未破定就该按剩余韧性比例免伤）；提前解冻阈值统计的也是减伤后的实际伤害
        float reduction = getDamageReduction(entity);
        if (reduction <= 0) return damage;
        float result = damage * (1.0f - reduction);
        return result;
    }

    // ========== Tick 驱动 ==========

    public void tick() {
        if (dataMap.isEmpty()) {
            // 数据清空后仍要把「空表」广播一次，清掉客户端残留的韧性条
            broadcastAll();
            return;
        }

        // 高频触发保护用的 (实体, tick) 去重表清理（每 200 tick 一次，避免长期累积）
        if (lastHitTick.size() > 64) {
            MinecraftServer cleanupServer = ServerLifecycleHooks.getCurrentServer();
            if (cleanupServer != null) {
                long nowTick = cleanupServer.getTickCount();
                lastHitTick.entrySet().removeIf(e -> nowTick - e.getValue() > 200L);
            }
        }

        List<UUID> pendingStunEnd = null;
        List<UUID> pendingResetSound = null;

        for (Map.Entry<UUID, BossToughnessData> entry : dataMap.entrySet()) {
            BossToughnessData data = entry.getValue();

            // 记录恢复倒计时状态，用于检测恢复完成
            int prevRecoveryTicks = data.getRecoveryTicks();
            boolean prevBroken = data.isBroken();

            data.tick();

            // 韧性恢复完成（非破防状态下 recoveryTicks 归零 → reset 被调用）
            if (!prevBroken && prevRecoveryTicks > 0 && data.getRecoveryTicks() <= 0) {
                if (pendingResetSound == null) pendingResetSound = new ArrayList<>();
                pendingResetSound.add(entry.getKey());
            }

            // 定身解除候选：倒计时到期、或生命已降到 1 以下（后者的实体上下文在下面统一取）
            if (data.isBroken()) {
                if (pendingStunEnd == null) pendingStunEnd = new ArrayList<>();
                pendingStunEnd.add(entry.getKey());
            }
        }

        // 韧性恢复完成音效（不在破防状态下恢复韧性）
        if (pendingResetSound != null) {
            MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
            if (server != null) {
                for (UUID uuid : pendingResetSound) {
                    for (ServerLevel sl : server.getAllLevels()) {
                        Entity entity = sl.getEntity(uuid);
                        if (entity instanceof LivingEntity le && le.isAlive()) {
                            PacketDistributor.sendToPlayersTrackingEntity(le,
                                    new ToughnessHitSoundPacket(le.getId(), false));
                            break;
                        }
                    }
                }
            }
        }

        // 定身解除（需实体上下文，在 tick 中查找），两个条件任一成立即解除：
        //   ① 定身倒计时结束；
        //   ② 生命降到 1 以下 —— 适配「死了之后定身还在持续，迟迟不结算死亡」的 BOSS：
        //      例如 block_factorys_bosses 的 AbstractStateBossEntity#maybeCancelDeath 会把血量压到 0.1
        //      并取消死亡（阶段/剧情流程），若此时仍被定身压制，那个流程会一直卡着不结算。
        if (pendingStunEnd != null) {
            MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
            if (server != null) {
                for (UUID uuid : pendingStunEnd) {
                    for (ServerLevel sl : server.getAllLevels()) {
                        Entity entity = sl.getEntity(uuid);
                        if (!(entity instanceof LivingEntity le)) continue;

                        BossToughnessData data = dataMap.get(uuid);
                        boolean expired = data == null || data.getStunRemainingTicks() <= 0;
                        boolean dying = le.getHealth() < 1.0f;
                        if (expired || dying) {
                            if (dying && !expired && le.getHealth() > 0.0f
                                    && com.plumejade.lensouls.LenSouls.LOGGER.isDebugEnabled()) {
                                com.plumejade.lensouls.LenSouls.LOGGER.debug(
                                        "[Toughness] 生命 {} < 1，提前解除定身：{}",
                                        le.getHealth(), le.getName().getString());
                            }
                            onStunEnd(le);
                        }
                        break;
                    }
                }
            }
        }

        // 每 tick 广播客户端（含恢复进度、定身状态）
        broadcastAll();
    }

    // ========== S2C 广播 ==========

    @SubscribeEvent
    public void onStartTracking(net.neoforged.neoforge.event.entity.player.PlayerEvent.StartTracking event) {
        if (!(event.getEntity() instanceof ServerPlayer viewer)
                || !(event.getTarget() instanceof LivingEntity le)
                || le instanceof net.minecraft.world.entity.player.Player || !le.isAlive()) return;
        BossToughnessData data = get(le);
        if (data == null && ToughnessDamageHandler.isBoss(le)) data = register(le);
        if (data == null) return;
        PacketDistributor.sendToPlayer(viewer, new ToughnessSyncPacket(List.of(
                new ToughnessEntry(le.getId(), data.getProgress(), data.isBroken(), data.isInvincible(),
                        data.getRequiredHits(), BossCounterWindowDetector.getWindowFactor(le))), true));
    }

    /** 广播单实体韧性数据到追踪者 */
    public void broadcastToughness(LivingEntity entity) {
        BossToughnessData data = dataMap.get(entity.getUUID());
        if (data == null) return;
        if (entity.level().isClientSide) return;

        List<ToughnessEntry> single = List.of(
                new ToughnessEntry(entity.getId(), data.getProgress(), data.isBroken(), data.isInvincible(),
                        data.getRequiredHits(), BossCounterWindowDetector.getWindowFactor(entity)));
        PacketDistributor.sendToPlayersTrackingEntity(entity, new ToughnessSyncPacket(single, true));
    }

    /** 广播所有韧性数据到所有玩家 */
    public void broadcastAll() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        var playerList = server.getPlayerList();
        if (playerList == null) return;

        // 收集所有在线实体的韧性数据
        // 始终重新确认实体存活与维度。遇到第一个变化才复制前缀，旧包持有的列表不可改写。
        List<ToughnessEntry> previous = previousEntries;
        List<ToughnessEntry> changed = null;
        int count = 0;
        for (Map.Entry<UUID, BossToughnessData> entry : dataMap.entrySet()) {
            BossToughnessData data = entry.getValue();
            for (ServerLevel sl : server.getAllLevels()) {
                Entity entity = sl.getEntity(entry.getKey());
                if (!(entity instanceof LivingEntity le) || !le.isAlive()) continue;
                BossCounterWindowDetector.tickEntity(le, data);
                ToughnessEntry old = count < previous.size() ? previous.get(count) : null;
                float progress = data.getProgress();
                float goldWindow = BossCounterWindowDetector.getWindowFactor(le);
                if (old == null || old.entityId() != le.getId() || Float.compare(old.progress(), progress) != 0
                        || old.broken() != data.isBroken() || old.invincible() != data.isInvincible()
                        || old.requiredHits() != data.getRequiredHits()
                        || Math.abs(old.goldWindow() - goldWindow) > 0.02f) {
                    if (changed == null) changed = new ArrayList<>(previous.subList(0, count));
                    changed.add(new ToughnessEntry(le.getId(), progress, data.isBroken(), data.isInvincible(),
                            data.getRequiredHits(), goldWindow));
                } else if (changed != null) {
                    changed.add(old);
                }
                count++;
                break;
            }
        }
        if (changed != null) previousEntries = List.copyOf(changed);
        else if (count < previous.size()) previousEntries = List.copyOf(previous.subList(0, count));
        List<ToughnessEntry> allEntries = previousEntries;

        // 内容未变 + 距上次广播不到 20 tick → 跳过：Boss 发呆时省掉每 tick 一次的全量包，
        // 而 20 tick（1 秒）的兜底重发保证中途加入的玩家一定能收到。
        long now = server.getTickCount();
        // 未重建列表时，上一份不可变列表的签名仍有效。首次空表仍须正常广播。
        long signature = allEntries == previous && lastBroadcastTick != Long.MIN_VALUE
                ? lastBroadcastSignature : allEntries.hashCode() * 31L + allEntries.size();
        if (signature == lastBroadcastSignature && now - lastBroadcastTick < 20L) return;
        lastBroadcastSignature = signature;
        lastBroadcastTick = now;

        // 空表也要发：客户端据此清掉已消失 Boss 的残留韧性条
        ToughnessSyncPacket packet = new ToughnessSyncPacket(allEntries);
        for (ServerPlayer player : playerList.getPlayers()) {
            PacketDistributor.sendToPlayer(player, packet);
        }
    }

    // ========== 计算所需削韧次数 ==========

    /** 计算击破韧性需要的削韧次数，优先查 per-entity 覆盖配置，否则返回默认值。 */
    public static int computeRequiredHits(LivingEntity entity) {
        // 注册表里查不到的类型（未注册/被移除的自定义实体）getKey 会返回 null，直接走默认值
        ResourceLocation id = entity == null || entity.getType() == null
                ? null : BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        if (id == null) return Config.TOUGHNESS_DEFAULT_HITS.get();
        String idStr = id.toString();

        // 1. 配置文件覆盖：格式 "modid:entityid:count"
        for (String entry : Config.TOUGHNESS_HITS_OVERRIDES.get()) {
            String[] parts = entry.split(":");
            if (parts.length >= 3) {
                String entryId = parts[0] + ":" + parts[1];
                if (entryId.equals(idStr)) {
                    try {
                        return Integer.parseInt(parts[2]);
                    } catch (NumberFormatException ignored) {}
                }
            }
        }

        // 2. BossToughnessAttributes 硬编码覆盖
        int attrHits = BossToughnessAttributes.getRequiredHits(entity);
        if (attrHits != Config.TOUGHNESS_DEFAULT_HITS.get()) {
            return attrHits;
        }

        // 3. 默认值
        return Config.TOUGHNESS_DEFAULT_HITS.get();
    }

    // ========== 事件 ==========

    /** 实体死亡时清理韧性数据 */
    /** 实体加入世界即注入韧性（BOSS 判定通过才注册）——韧性条立即显示。
     *  若实体携带持久化数据（存档前卸载时写入），优先恢复，定身倒计时继续。 */
    @SubscribeEvent
    public void onEntityJoinLevel(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (!(event.getEntity() instanceof LivingEntity le)) return;
        if (le instanceof net.minecraft.world.entity.player.Player) return;

        // 恢复持久化的韧性数据（含定身状态：NoGravity 已在实体 NBT 中，恢复数据后 tick 继续倒计时并正常解除）
        if (le.hasData(ModAttachments.BOSS_TOUGHNESS)) {
            BossToughnessData persisted = le.getData(ModAttachments.BOSS_TOUGHNESS);
            dataMap.put(le.getUUID(), persisted);
            broadcastToughness(le);
            return;
        }

        if (has(le)) return;
        if (!ToughnessDamageHandler.isBoss(le)) return;
        register(le);
        broadcastToughness(le);
    }

    /** 实体卸载（区块卸载/换维度/关服）时，把韧性数据写入实体附件随 NBT 持久化 */
    @SubscribeEvent
    public void onEntityLeaveLevel(net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (!(event.getEntity() instanceof LivingEntity le)) return;
        BossToughnessData data = dataMap.remove(le.getUUID());
        if (data != null) {
            le.setData(ModAttachments.BOSS_TOUGHNESS, data);
        }
    }

    @SubscribeEvent
    public void onLivingDeath(net.neoforged.neoforge.event.entity.living.LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide) return;
        remove(event.getEntity());
        // 清除持久化数据，防止复活类模组读到脏数据
        event.getEntity().removeData(ModAttachments.BOSS_TOUGHNESS);
    }
}

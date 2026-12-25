package com.plumejade.lensouls.jicanggui.arena;

import com.plumejade.lensouls.jicanggui.entity.DawnCoreEntity;
import com.plumejade.lensouls.jicanggui.entity.JicangguiEntity;
import com.plumejade.lensouls.jicanggui.network.ArenaEncounterSyncPayload;
import com.plumejade.lensouls.jicanggui.network.BossVfxPayload;
import com.plumejade.lensouls.jicanggui.network.VfxKind;
import com.plumejade.lensouls.jicanggui.registry.JicangguiEntities;
import com.plumejade.lensouls.jicanggui.registry.JicangguiSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 五指悬庭服务端战斗遭遇、电影演出状态机、单向极高结界与暮色黎明昼夜总控。
 */
public final class ArenaEncounterManager {

    public static final int CUTSCENE_NONE = 0;
    public static final int CUTSCENE_INTRO = 1;
    public static final int CUTSCENE_OUTRO = 2;

    public static final int INTRO_DURATION_TICKS = 180;
    public static final int OUTRO_DURATION_TICKS = 160;
    public static final int WIPE_DISSOLVE_TICKS = JicangguiEntity.RETREAT_FADE_DURATION_TICKS;

    public static final double BARRIER_RADIUS = 38.2D;
    private static final double ENTER_TRAP_RADIUS = 37.6D;
    private static final double INITIAL_TRAP_RADIUS = 37.8D;
    private static final double BARRIER_KEEP_RADIUS = 37.4D;
    private static final double BARRIER_CLAMP_RADIUS = 37.0D;
    public static final double INTRO_PLAYER_LAND_Z = 21.0D;
    private static final double BARRIER_MIN_Y_OFFSET = -20.0D;
    private static final double BARRIER_MAX_Y_OFFSET = 180.0D;
    private static final double BARRIER_CLAMP_Y_TRIGGER = 165.0D;
    private static final double BARRIER_CLAMP_Y_TARGET = 162.0D;
    private static final double BARRIER_SYNC_RANGE_SQ = 260.0D * 260.0D;

    public enum Phase {
        INTRO_CUTSCENE,
        FIGHTING,
        WIPE_DISSOLVING,
        POST_DEATH_SEALED,
        OUTRO_CUTSCENE
    }

    public static final class EncounterState {
        Phase phase;
        BlockPos arenaCenter;
        int cutsceneTick;
        int wipeDissolveTicks;
        @Nullable UUID actorPlayerUuid;
        int actorPlayerId = -1;
        @Nullable UUID bossUuid;
        int bossEntityId = -1;
        @Nullable UUID coreUuid;
        boolean barrierActive;
        boolean barrierDissolving;
        float barrierProgress;
        boolean hadSurvivalChallenger;
        final Set<UUID> trappedPlayers = new HashSet<>();
        int emptyArenaTicks;
        int bossMissingTicks;
        boolean pendingReloadCleanup;
        boolean pendingIntroBossReset;
        @Nullable UUID pendingIntroActorReposition;
        boolean sunriseCompleted;
        Vec3 outroCoreOrigin = Vec3.ZERO;
        Vec3 outroActorPos = Vec3.ZERO;
        long cutsceneTwilightTime = TwilightDawnSavedData.DEFAULT_TWILIGHT_TIME;
        boolean cutsceneSunriseActive;

        EncounterState(Phase phase, BlockPos arenaCenter) {
            this.phase = phase;
            this.arenaCenter = arenaCenter.immutable();
        }
    }

    /** 同维度内按广场中心坐标独立维护的多结构战斗/演出状态机（自然生成与指令生成互不干扰）。 */
    private static final Map<ResourceKey<Level>, Map<BlockPos, EncounterState>> ACTIVE_ENCOUNTERS = new HashMap<>();
    /** 记录已完成读档还原的维度，避免重复读取 SavedData。 */
    private static final Set<ResourceKey<Level>> RESTORED_DIMS = new HashSet<>();
    /** 战后演出中途大退且该结构尚未净化时，待区块加载后恢复战后朝之核的延迟中心集合。 */
    private static final Map<ResourceKey<Level>, Set<BlockPos>> PENDING_OUTRO_RECOVERY = new HashMap<>();
    /** 开战演出前 1.35s 中断重进时，待区块加载后将待机朝之核位置/脉动/魔化彻底复位。 */
    private static final Map<ResourceKey<Level>, Set<BlockPos>> PENDING_INTRO_CORE_RESET = new HashMap<>();
    /** 挑战者陨落撤场收尾时若场地已卸载，待区块重新加载后补清 Boss 并归位待机朝之核。 */
    private static final Map<ResourceKey<Level>, Set<BlockPos>> PENDING_WIPE_CORE_RESTORE = new HashMap<>();

    private ArenaEncounterManager() {
    }

    private static Map<BlockPos, EncounterState> getDimEncounters(ResourceKey<Level> dim) {
        return ACTIVE_ENCOUNTERS.computeIfAbsent(dim, k -> new HashMap<>());
    }

    private static boolean isSameArenaCenter(BlockPos a, BlockPos b) {
        return Math.abs(a.getX() - b.getX()) <= 4
                && Math.abs(a.getY() - b.getY()) <= 4
                && Math.abs(a.getZ() - b.getZ()) <= 4;
    }

    @Nullable
    private static EncounterState findEncounterForCenter(ServerLevel level, BlockPos center) {
        Map<BlockPos, EncounterState> map = ACTIVE_ENCOUNTERS.get(level.dimension());
        if (map == null || map.isEmpty()) return null;
        EncounterState exact = map.get(center);
        if (exact != null) return exact;
        for (EncounterState state : map.values()) {
            if (isSameArenaCenter(state.arenaCenter, center)) {
                return state;
            }
        }
        return null;
    }

    private static boolean isPlayerWatchingAnyCutscene(ServerLevel level, ServerPlayer player) {
        Map<BlockPos, EncounterState> map = ACTIVE_ENCOUNTERS.get(level.dimension());
        if (map == null || map.isEmpty()) return false;
        for (EncounterState state : map.values()) {
            if (state.phase == Phase.INTRO_CUTSCENE || state.phase == Phase.OUTRO_CUTSCENE) {
                if (player.getUUID().equals(state.actorPlayerUuid)
                        || isInsideArenaHoriz(player, state.arenaCenter, 64.0D)) {
                    return true;
                }
            }
        }
        return false;
    }

    // ------------------------------------------------------------------
    //  朝之核右键交互入口
    // ------------------------------------------------------------------

    public static void onDawnCoreInteract(DawnCoreEntity core, ServerPlayer player) {
        if (!(core.level() instanceof ServerLevel level)) return;
        ensureRestored(level);
        if (isPlayerWatchingAnyCutscene(level, player)) {
            return;
        }
        BlockPos center = resolveArenaCenter(core);
        EncounterState existing = findEncounterForCenter(level, center);
        int mode = core.getMode();
        if (existing != null) {
            // 季沧癸死后处于 POST_DEATH_SEALED（结界维持封印态），允许再次交互本座结构的战后朝之核开启第二段演出
            if (existing.phase == Phase.POST_DEATH_SEALED && mode == DawnCoreEntity.MODE_POST_DEATH) {
                startOutroCutscene(level, core, player, existing.arenaCenter, existing.trappedPlayers);
            }
            return;
        }

        if (mode == DawnCoreEntity.MODE_IDLE_CENTER) {
            // 防护：若本座广场已有存活季沧癸（例如老存档残留），直接重绑战斗与结界并移除多余待机核，绝不叠刷第二个 Boss
            JicangguiEntity aliveBoss = findArenaBoss(level, center);
            if (aliveBoss != null) {
                rebindFightingEncounter(level, center, aliveBoss);
                return;
            }
            startIntroCutscene(level, core, player, center);
        } else if (mode == DawnCoreEntity.MODE_POST_DEATH) {
            startOutroCutscene(level, core, player, center, null);
        }
    }

    private static BlockPos resolveArenaCenter(DawnCoreEntity core) {
        BlockPos stored = core.getArenaCenter();
        if (!stored.equals(BlockPos.ZERO)) {
            double expectedCoreY = stored.getY() + FiveFingerArenaLayout.DAWN_CORE_Y_OFFSET;
            if (Math.abs(core.getY() - expectedCoreY) > 3.0D && core.getMode() == DawnCoreEntity.MODE_IDLE_CENTER) {
                int recalibratedY = (int) Math.floor(core.getY() - FiveFingerArenaLayout.DAWN_CORE_Y_OFFSET);
                BlockPos fixed = new BlockPos(stored.getX(), recalibratedY, stored.getZ());
                core.setArenaCenter(fixed);
                return fixed;
            }
            return stored.immutable();
        }
        return BlockPos.containing(core.getX(),
                Math.floor(core.getY() - FiveFingerArenaLayout.DAWN_CORE_Y_OFFSET), core.getZ());
    }

    private static void startIntroCutscene(ServerLevel level, DawnCoreEntity core, ServerPlayer actor, BlockPos center) {
        EncounterState state = new EncounterState(Phase.INTRO_CUTSCENE, center);
        state.cutsceneTick = 0;
        state.actorPlayerUuid = actor.getUUID();
        state.actorPlayerId = actor.getId();
        state.coreUuid = core.getUUID();
        state.barrierActive = false;
        state.barrierDissolving = false;
        state.barrierProgress = 0.0F;

        // 锁定触发玩家至广场中心正南 z + 2.8 面向正北（朝向朝之核）
        double startX = center.getX() + 0.5D;
        double startY = center.getY() + 1.0D;
        double startZ = center.getZ() + 2.8D;
        teleportSmooth(actor, level, startX, startY, startZ, 180.0F, -8.0F);
        actor.setDeltaMovement(Vec3.ZERO);
        actor.hurtMarked = true;
        actor.fallDistance = 0.0F;

        // 记录所有在 r <= INITIAL_TRAP_RADIUS 内的非创造/非旁观玩家
        for (ServerPlayer sp : level.players()) {
            if (sp.isAlive() && isTrappable(sp)
                    && isInsideArenaHoriz(sp, center, INITIAL_TRAP_RADIUS)
                    && isInsideBarrierHeight(sp, center)) {
                state.trappedPlayers.add(sp.getUUID());
            }
        }
        if (actor.isAlive() && isTrappable(actor)) {
            state.trappedPlayers.add(actor.getUUID());
        }
        state.hadSurvivalChallenger = !state.trappedPlayers.isEmpty();

        core.setArenaCenter(center);
        core.setPos(center.getX() + 0.5D, center.getY() + FiveFingerArenaLayout.DAWN_CORE_Y_OFFSET, center.getZ() + 0.5D);
        core.setPulse(1.4F);
        core.setCorruption(0.0F);

        getDimEncounters(level.dimension()).put(state.arenaCenter, state);
        persistState(level, state);
        syncDimensionPlayers(level);
    }

    private static void startOutroCutscene(ServerLevel level, DawnCoreEntity core, ServerPlayer actor,
                                           BlockPos center, @Nullable Set<UUID> previousTrapped) {
        EncounterState state = new EncounterState(Phase.OUTRO_CUTSCENE, center);
        state.cutsceneTick = 0;
        state.actorPlayerUuid = actor.getUUID();
        state.actorPlayerId = actor.getId();
        state.coreUuid = core.getUUID();
        // 交互战后朝之核后，结界在第二段演出中随朝之核破空飞升同步消融解除（0..40t 维持满态，40..92t 烟雾消散）
        state.barrierActive = false;
        state.barrierDissolving = false;
        state.barrierProgress = 1.0F;
        if (previousTrapped != null) {
            state.trappedPlayers.addAll(previousTrapped);
        }
        for (ServerPlayer sp : level.players()) {
            if (sp.isAlive() && isTrappable(sp)
                    && isInsideArenaHoriz(sp, center, BARRIER_RADIUS)
                    && isInsideBarrierHeight(sp, center)) {
                state.trappedPlayers.add(sp.getUUID());
            }
        }

        // 战后朝之核与主角统一对齐广场正中心标准机位，彻底避免边缘偏差与穿模
        double coreX = center.getX() + 0.5D;
        double coreY = center.getY() + FiveFingerArenaLayout.DAWN_CORE_Y_OFFSET;
        double coreZ = center.getZ() + 0.5D;
        core.setPos(coreX, coreY, coreZ);
        state.outroCoreOrigin = new Vec3(coreX, coreY, coreZ);

        double standY = center.getY() + 1.0D;
        state.outroActorPos = new Vec3(coreX, standY, coreZ + 2.6D);

        teleportSmooth(actor, level, state.outroActorPos.x, state.outroActorPos.y, state.outroActorPos.z, 180.0F, -8.0F);
        actor.setDeltaMovement(Vec3.ZERO);
        actor.hurtMarked = true;
        actor.fallDistance = 0.0F;

        core.setPulse(1.3F);

        getDimEncounters(level.dimension()).put(state.arenaCenter, state);
        persistState(level, state);
        syncDimensionPlayers(level);
    }

    // ------------------------------------------------------------------
    //  服务端主 Tick 驱动
    // ------------------------------------------------------------------

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        int tickCount = server.getTickCount();

        // 0. 延迟处理中断演出/撤场恢复 + 孤立/老存档季沧癸自动重绑结界
        for (ServerLevel level : server.getAllLevels()) {
            ensureRestored(level);
            ResourceKey<Level> dim = level.dimension();

            Set<BlockPos> outroRecovers = PENDING_OUTRO_RECOVERY.get(dim);
            if (outroRecovers != null && !outroRecovers.isEmpty()) {
                var it = outroRecovers.iterator();
                while (it.hasNext()) {
                    BlockPos pos = it.next();
                    if (level.isLoaded(pos)) {
                        it.remove();
                        recoverInterruptedOutro(level, pos);
                    }
                }
            }

            Set<BlockPos> introResets = PENDING_INTRO_CORE_RESET.get(dim);
            if (introResets != null && !introResets.isEmpty()) {
                var it = introResets.iterator();
                while (it.hasNext()) {
                    BlockPos pos = it.next();
                    if (level.isLoaded(pos)) {
                        it.remove();
                        resetInterruptedIntroCore(level, pos);
                    }
                }
            }

            Set<BlockPos> wipeRestores = PENDING_WIPE_CORE_RESTORE.get(dim);
            if (wipeRestores != null && !wipeRestores.isEmpty()) {
                var it = wipeRestores.iterator();
                while (it.hasNext()) {
                    BlockPos pos = it.next();
                    if (level.isLoaded(pos)) {
                        it.remove();
                        finalizeLoadedArenaReset(level, pos);
                    }
                }
            }

            if (tickCount % 20 == 0 && !level.players().isEmpty()) {
                tryAutoRebindOrphanArenaBoss(level);
            }
        }

        // 1. 驱动所有维度内全部活跃的五指悬庭遭遇/演出（各结构独立并发）
        if (!ACTIVE_ENCOUNTERS.isEmpty()) {
            List<ResourceKey<Level>> dims = new ArrayList<>(ACTIVE_ENCOUNTERS.keySet());
            for (ResourceKey<Level> dim : dims) {
                ServerLevel level = server.getLevel(dim);
                Map<BlockPos, EncounterState> dimMap = ACTIVE_ENCOUNTERS.get(dim);
                if (level == null || dimMap == null || dimMap.isEmpty()) {
                    ACTIVE_ENCOUNTERS.remove(dim);
                    continue;
                }
                List<BlockPos> centers = new ArrayList<>(dimMap.keySet());
                boolean anyPerTickSync = false;
                for (BlockPos center : centers) {
                    EncounterState state = dimMap.get(center);
                    if (state == null) continue;
                    switch (state.phase) {
                        case INTRO_CUTSCENE -> {
                            tickIntroCutscene(level, state);
                            anyPerTickSync = true;
                        }
                        case FIGHTING -> tickFighting(level, state);
                        case WIPE_DISSOLVING -> {
                            tickWipeDissolving(level, state);
                            anyPerTickSync = true;
                        }
                        case POST_DEATH_SEALED -> tickPostDeathSealed(level, state);
                        case OUTRO_CUTSCENE -> {
                            tickOutroCutscene(level, state);
                            anyPerTickSync = true;
                        }
                    }
                }
                if (dimMap.isEmpty()) {
                    ACTIVE_ENCOUNTERS.remove(dim);
                }
                if (anyPerTickSync || tickCount % 10 == 0) {
                    syncDimensionPlayers(level);
                }
            }
        }

        // 2. 低频同步存档级黎明解锁标记（暮色森林时间已直接与主世界共享，无需独立自增）
        if (tickCount % 40 == 0) {
            TwilightDawnSavedData.syncCacheFrom(server.overworld());
            for (ServerLevel level : server.getAllLevels()) {
                if (!level.players().isEmpty() && !ACTIVE_ENCOUNTERS.containsKey(level.dimension())) {
                    syncDimensionPlayers(level);
                }
            }
        }
    }

    /**
     * 开战演出玩家闪身躲开的统一连续轨迹（服务端 20 TPS 与客户端 120+ FPS 严格共用同一条数学曲线）：
     * <ul>
     *   <li>0..48t：站在广场中心正南 {@code z + 2.8} 伸手触核；</li>
     *   <li>48..51.5t：察觉刀势后的微幅撤步蓄势；</li>
     *   <li>51.5..65.5t：爆发缓出弧线侧身闪步（微向东侧避开竖劈刃面，贴地轻盈弧跃）；</li>
     *   <li>65.5..69.5t：落地滑步缓冲并稳稳停于 {@code z + 21.0} 迎战位。</li>
     * </ul>
     */
    public static Vec3 computeIntroActorPos(BlockPos c, double t) {
        double cx = c.getX() + 0.5D;
        double cy = c.getY() + 1.0D;
        double startZ = c.getZ() + 2.8D;
        double landZ = c.getZ() + INTRO_PLAYER_LAND_Z;

        if (t < 48.0D) {
            return new Vec3(cx, cy, startZ);
        }
        if (t < 51.5D) {
            double u = smoothstep01((t - 48.0D) / 3.5D);
            return new Vec3(cx + u * 0.14D, cy, Mth.lerp(u, startZ, startZ + 0.45D));
        }
        if (t <= 65.5D) {
            double p = (t - 51.5D) / 14.0D;
            // 爆发初速 + 丝滑缓出减速，告别匀速僵硬平移
            double uZ = 1.0D - Math.pow(1.0D - p, 2.55D);
            double z = Mth.lerp(uZ, startZ + 0.45D, landZ - 0.35D);
            // 轻盈向东侧绕离竖劈刃面，落点前平滑归中
            double x = cx + Math.sin(p * Math.PI) * 0.82D + (1.0D - p) * 0.14D;
            // 贴地干脆低跃弧线（峰值 1.48 格）
            double y = cy + Math.sin(Math.pow(p, 0.80D) * Math.PI) * 1.48D;
            return new Vec3(x, y, z);
        }
        if (t <= 69.5D) {
            double u = smoothstep01((t - 65.5D) / 4.0D);
            return new Vec3(cx, cy, Mth.lerp(u, landZ - 0.35D, landZ));
        }
        return new Vec3(cx, cy, landZ);
    }

    /** 68..104t 朝之核被举起并逐步魔化的连续进度曲线（服务端与客户端严格共用）。 */
    public static float computeIntroCoreCorruption(double t) {
        if (t <= 68.0D) return 0.0F;
        if (t < 77.0D) {
            // 68..77t：随抬手缓慢升空，圣金仍占主导，仅边缘初现魔息侵染 (0.00 -> 0.14)
            double u = smoothstep01((t - 68.0D) / 9.0D);
            return (float) (u * 0.14D);
        }
        if (t < 96.0D) {
            // 77..96t：高举掌心灌注魔能，由金转橙红再化深渊魔蚀 (0.14 -> 0.88)
            double u = smoothstep01((t - 77.0D) / 19.0D);
            return (float) (0.14D + u * 0.74D);
        }
        // 96..104t：终末高压坍缩至完全魔化 (0.88 -> 1.00)
        double u = smoothstep01((t - 96.0D) / 8.0D);
        return (float) Mth.clamp(0.88D + u * 0.12D, 0.0D, 1.0D);
    }

    /** 68..104t 朝之核自广场中心悬浮高度平缓升至季沧癸高举掌心的连续 Y 坐标。 */
    public static double computeIntroCoreY(BlockPos c, double t) {
        double baseY = c.getY() + FiveFingerArenaLayout.DAWN_CORE_Y_OFFSET;
        double peakY = c.getY() + 4.02D;
        if (t <= 68.0D) return baseY;
        if (t < 77.0D) {
            double u = smoothstep01((t - 68.0D) / 9.0D);
            return Mth.lerp(u, baseY, peakY);
        }
        if (t < 96.0D) {
            return peakY + Math.sin((t - 77.0D) * 0.22D) * 0.06D;
        }
        // 96..104t：随季沧癸压手动作略微下沉蓄压准备爆裂
        double u = smoothstep01((t - 96.0D) / 8.0D);
        return Mth.lerp(u, peakY, c.getY() + 3.76D);
    }

    private static double smoothstep01(double x) {
        double c = Mth.clamp(x, 0.0D, 1.0D);
        return c * c * (3.0D - 2.0D * c);
    }

    private static void tickIntroCutscene(ServerLevel level, EncounterState state) {
        int tick = state.cutsceneTick;
        BlockPos c = state.arenaCenter;
        double cx = c.getX() + 0.5D;
        double cy = c.getY() + 1.0D;
        double cz = c.getZ() + 0.5D;

        ServerPlayer actor = findPlayer(level, state.actorPlayerUuid);
        DawnCoreEntity core = findCore(level, state.coreUuid);
        JicangguiEntity boss = findBoss(level, state.bossUuid);

        // 锁定演出期间所有受影响玩家动量
        if (actor != null) {
            state.actorPlayerId = actor.getId();
            actor.fallDistance = 0.0F;
        }

        if (tick < 48) {
            // 0..47t：玩家站在朝之核前伸手触碰
            if (actor != null) {
                double sx = cx;
                double sz = c.getZ() + 2.8D;
                if (actor.distanceToSqr(sx, cy, sz) > 0.09D) {
                    teleportSmooth(actor, level, sx, cy, sz, 180.0F, -8.0F);
                }
                actor.setDeltaMovement(Vec3.ZERO);
                actor.hurtMarked = true;
            }
            if (core != null) {
                core.setPulse(1.15F + Math.min(1.0F, tick / 40.0F) * 0.65F);
            }
        }

        // ---- 27..39t（第一分镜尾部）：季沧癸在远端北侧现身并播放闪现动画 + 3D 骨骼残影疾掠逼近！ ----
        if (tick == 27) {
            boss = JicangguiEntities.JICANGGUI.get().create(level);
            if (boss != null) {
                double spawnZ = c.getZ() - 13.0D;
                boss.moveTo(cx, cy, spawnZ, 0.0F, 0.0F);
                boss.setCombatYaw(0.0F);
                boss.setCutsceneLocked(true);
                boss.setArenaCenter(c);
                boss.setActiveAction("dash_blink_p1", 0);
                level.addFreshEntity(boss);
                state.bossUuid = boss.getUUID();
                state.bossEntityId = boss.getId();
                persistState(level, state);
                level.playSound(null, cx, cy + 1.4D, spawnZ, JicangguiSounds.DASH.get(), SoundSource.HOSTILE, 1.55F, 1.08F);
                broadcastCutsceneVfx(level, state.bossEntityId, VfxKind.DASH_BLINK,
                        new Vec3(cx, cy + 1.3D, spawnZ), 0.0F, 0.0F, 1.55F, 0xFF54FF9A, 14);
            }
        } else if (tick > 27 && tick < 40 && boss != null) {
            double p = (tick - 27) / 13.0D;
            double eased = p * p * (3.0D - 2.0D * p);
            double curZ = Mth.lerp(eased, c.getZ() - 13.0D, c.getZ() - 1.5D);
            boss.moveTo(cx, cy, curZ, 0.0F, 0.0F);
            boss.setCombatYaw(0.0F);
            if (tick % 3 == 0) {
                broadcastCutsceneVfx(level, state.bossEntityId, VfxKind.GEO_AFTERIMAGE,
                        new Vec3(cx, cy, curZ), 0.0F, 0.0F, 1.0F,
                        (tick % 6 == 0) ? 0xFF54FF9A : 0xFFFF5A10, 12);
            }
        }

        // ---- 40t（第二分镜起点）：闪现落位至朝之核侧后方，直接起手纯单刀重斩 p1_heavy_cleave ----
        if (tick == 40 && boss != null) {
            double slashZ = c.getZ() - 1.5D;
            boss.moveTo(cx, cy, slashZ, 0.0F, 0.0F);
            boss.setCombatYaw(0.0F);
            boss.setActiveAction("p1_heavy_cleave", 0);
            boss.setSwordTrailActive(true);
            broadcastCutsceneVfx(level, state.bossEntityId, VfxKind.DASH_BLINK,
                    new Vec3(cx, cy + 1.3D, slashZ), 0.0F, 0.0F, 1.45F, 0xFFFF5A10, 12);
        }

        // ---- 52t（严格卡在 p1_heavy_cleave 刀锋劈落瞬间）：触发单刀刀光、震屏与玩家疾风闪身音效！ ----
        if (tick == 52) {
            Vec3 slashPos = new Vec3(cx, cy + 1.55D, cz + 0.4D);
            level.playSound(null, slashPos.x, slashPos.y, slashPos.z, JicangguiSounds.SWING_GREEN.get(), SoundSource.HOSTILE, 1.75F, 0.88F);
            level.playSound(null, slashPos.x, slashPos.y, slashPos.z, JicangguiSounds.SLAM.get(), SoundSource.HOSTILE, 1.45F, 1.02F);
            level.playSound(null, cx, cy + 1.0D, c.getZ() + 3.2D, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.15F, 1.38F);
            broadcastCutsceneVfx(level, state.bossEntityId, VfxKind.SLASH_ARC_EMERALD, slashPos, 0.0F, -65.0F, 2.35F, 0xFF54FF9A, 14);
            broadcastCutsceneVfx(level, state.bossEntityId, VfxKind.SHOCKWAVE_RING, new Vec3(cx, cy + 0.1D, cz + 0.8D), 0.0F, 0.0F, 4.2F, 0xFF54FF9A, 14);
            broadcastCutsceneVfx(level, state.bossEntityId, VfxKind.CAMERA_SHAKE, slashPos, 0.0F, 0.0F, 1.10F, 0, 13);
        }
        if (tick == 59 && boss != null) {
            boss.setSwordTrailActive(false);
        }

        // ---- 48..70t：玩家丝滑闪身躲开（服务端沿连续弧线同步权威位置；客户端由 120fps 连续驱动零顿挫 + 柔顺残影） ----
        if (tick >= 48 && tick <= 70 && actor != null) {
            Vec3 pPos = computeIntroActorPos(c, tick);
            // 仅在起始/关键帧与落点处同步权威位，避免每 tick teleportTo 硬回拉客户端高帧率插值
            if (tick == 48 || tick == 52 || tick == 58 || tick == 65 || tick == 70) {
                teleportSmooth(actor, level, pPos.x, pPos.y, pPos.z, 180.0F, -6.0F);
            }
            actor.setDeltaMovement(Vec3.ZERO);
            actor.hurtMarked = true;
        } else if (tick > 70 && tick < INTRO_DURATION_TICKS && actor != null) {
            double landZ = c.getZ() + INTRO_PLAYER_LAND_Z;
            if (actor.distanceToSqr(cx, cy, landZ) > 0.09D) {
                teleportSmooth(actor, level, cx, cy, landZ, 180.0F, -6.0F);
            }
            actor.setDeltaMovement(Vec3.ZERO);
            actor.hurtMarked = true;
        }

        // ---- 68t（第三分镜起点）：季沧癸立于广场中心，右手缓缓举起朝之核并逐步魔化（p1_crimson_judgement：0..9t 抬手，9..29t 高举魔化，29..36t=104t 压手爆裂！） ----
        if (tick == 68) {
            if (boss != null) {
                boss.moveTo(cx, cy, cz, 0.0F, 0.0F);
                boss.setCombatYaw(0.0F);
                boss.setSwordTrailActive(false);
                boss.setActiveAction("p1_crimson_judgement", 0);
            }
            if (core != null) {
                core.setMode(DawnCoreEntity.MODE_HELD_BY_BOSS);
                // 从纯净圣金原位起步，绝不单帧瞬移或硬切变红
                core.setCorruption(0.0F);
                core.setPulse(1.65F);
            }
            level.playSound(null, cx, c.getY() + 3.2D, cz, JicangguiSounds.ZONE_TELEGRAPH.get(), SoundSource.HOSTILE, 1.55F, 0.82F);
        }

        if (tick >= 68 && tick < 104 && core != null) {
            double coreY = computeIntroCoreY(c, tick);
            float corrupt = computeIntroCoreCorruption(tick);
            core.setPos(cx, coreY, cz);
            core.setCorruption(corrupt);
            core.setPulse(1.65F + corrupt * 1.45F);

            // 分层魔化低频蓄能音效与微震（78t 初蚀 -> 92t 深度魔化 -> 97t 临爆高压）
            if (tick == 78) {
                level.playSound(null, cx, coreY, cz, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.HOSTILE, 1.45F, 0.68F);
            } else if (tick == 92) {
                level.playSound(null, cx, coreY, cz, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.HOSTILE, 1.65F, 0.50F);
                broadcastCutsceneVfx(level, state.bossEntityId, VfxKind.CAMERA_SHAKE, new Vec3(cx, coreY, cz), 0.0F, 0.0F, 0.42F, 0, 12);
            } else if (tick == 98) {
                level.playSound(null, cx, coreY, cz, JicangguiSounds.GRAB_WARN.get(), SoundSource.HOSTILE, 1.35F, 0.62F);
                broadcastCutsceneVfx(level, state.bossEntityId, VfxKind.CAMERA_SHAKE, new Vec3(cx, coreY, cz), 0.0F, 0.0F, 0.68F, 0, 10);
            }
        }

        // ---- 104t（第四分镜起点）：完全魔化的朝之核轰然爆裂（纯恶魔红，零冰蓝）并释出广场扩散血浪！ ----
        if (tick == 104) {
            state.barrierActive = true;
            // 结界柱壁暂保持 0.0F，待扩散血浪于 112t 触及 r=38.2 边界后再顺势点燃拔起！
            state.barrierProgress = 0.0F;
            Vec3 burstPos = new Vec3(cx, c.getY() + 3.76D, cz);
            level.playSound(null, burstPos.x, burstPos.y, burstPos.z, JicangguiSounds.SLAM.get(), SoundSource.HOSTILE, 1.85F, 0.68F);
            level.playSound(null, burstPos.x, burstPos.y, burstPos.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.15F, 0.56F);
            broadcastCutsceneVfx(level, state.bossEntityId, VfxKind.DAWN_CORE_CORRUPT_BURST, burstPos, 0.0F, 0.0F, 2.5F, 0xFFFF1E18, 26);
            broadcastCutsceneVfx(level, state.bossEntityId, VfxKind.SHOCKWAVE_RING, new Vec3(cx, cy + 0.18D, cz), 0.0F, 0.0F, 18.0F, 0xFFE6161C, 24);
            broadcastCutsceneVfx(level, state.bossEntityId, VfxKind.CAMERA_SHAKE, burstPos, 0.0F, 0.0F, 1.30F, 0, 22);
            if (core != null) {
                core.discard();
                state.coreUuid = null;
            }
            if (boss != null) {
                boss.clearActiveAction();
                boss.setCombatYaw(0.0F);
            }
            persistState(level, state);
        }

        // ---- 112t：广场扩散血浪精准抵达 r=38.2 外环，轰然引燃恶魔红血雾结界拔起！ ----
        if (tick == 112) {
            level.playSound(null, cx, cy + 4.0D, cz, JicangguiSounds.ZONE_TELEGRAPH.get(), SoundSource.HOSTILE, 1.75F, 0.56F);
            level.playSound(null, cx, cy + 4.0D, cz, SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 1.60F, 0.48F);
            broadcastCutsceneVfx(level, state.bossEntityId, VfxKind.CAMERA_SHAKE, new Vec3(cx, cy + 2.0D, cz), 0.0F, 0.0F, 0.72F, 0, 16);
        }

        if (tick >= 112 && tick < INTRO_DURATION_TICKS) {
            state.barrierProgress = Mth.clamp((tick - 112) / 40.0F, 0.0F, 1.0F);
        }

        if (tick >= INTRO_DURATION_TICKS) {
            // 180t：退出演出，正式开战！
            if (actor != null) {
                teleportSmooth(actor, level, cx, cy, c.getZ() + INTRO_PLAYER_LAND_Z, 180.0F, -4.0F);
                actor.setDeltaMovement(Vec3.ZERO);
                actor.hurtMarked = true;
                actor.fallDistance = 0.0F;
            }
            if (boss != null) {
                boss.setCutsceneLocked(false);
                boss.clearActiveAction();
                boss.setCombatYaw(0.0F);
                if (actor != null && actor.isAlive() && !actor.isCreative() && !actor.isSpectator()) {
                    boss.setTarget(actor);
                }
            }
            state.phase = Phase.FIGHTING;
            state.cutsceneTick = 0;
            state.barrierActive = true;
            state.barrierDissolving = false;
            state.barrierProgress = 1.0F;
            state.emptyArenaTicks = 0;
            state.bossMissingTicks = 0;
            persistState(level, state);
            return;
        }

        state.cutsceneTick++;
    }

    private static void tickFighting(ServerLevel level, EncounterState state) {
        BlockPos c = state.arenaCenter;
        double cx = c.getX() + 0.5D;
        double cz = c.getZ() + 0.5D;

        // 0. 读档还原后的首次区块加载收尾：清理残留光核、解除演出锁定；若系开战演出中断晋升，一并复位 Boss 位置与清空半截动作/刀光
        if (state.pendingReloadCleanup && level.isLoaded(c)) {
            discardNonPostDeathDawnCores(level, c);
            JicangguiEntity loadedBoss = findBoss(level, state.bossUuid);
            if (loadedBoss == null) {
                loadedBoss = findArenaBoss(level, c);
                if (loadedBoss != null) {
                    state.bossUuid = loadedBoss.getUUID();
                    state.bossEntityId = loadedBoss.getId();
                    loadedBoss.setArenaCenter(c);
                    persistState(level, state);
                }
            }
            if (loadedBoss != null) {
                loadedBoss.setCutsceneLocked(false);
                loadedBoss.setArenaCenter(c);
                if (state.pendingIntroBossReset) {
                    loadedBoss.getActionManager().interruptCurrent();
                    loadedBoss.clearActiveAction();
                    loadedBoss.setSwordTrailActive(false);
                    loadedBoss.moveTo(cx, c.getY() + 1.0D, cz, 0.0F, 0.0F);
                    loadedBoss.setCombatYaw(0.0F);
                    loadedBoss.setDeltaMovement(Vec3.ZERO);
                    state.pendingIntroBossReset = false;
                    persistState(level, state);
                }
                state.bossEntityId = loadedBoss.getId();
                state.pendingReloadCleanup = false;
            }
        }

        // 0b. 开战演出 1.35s 后中断重进：将触发玩家一次性归位到南侧标准迎战位（避免贴脸在中心光核旁直接挨刀）
        if (state.pendingIntroActorReposition != null) {
            ServerPlayer actor = findPlayer(level, state.pendingIntroActorReposition);
            if (actor != null) {
                repositionInterruptedIntroActor(level, state, actor);
            }
        }

        // 1. 单向极高结界强约束（创造 / 旁观不受限）
        if (state.barrierActive) {
            for (ServerPlayer sp : level.players()) {
                if (!sp.isAlive() || !isTrappable(sp)) continue;

                double dx = sp.getX() - cx;
                double dz = sp.getZ() - cz;
                double horizDist = Math.hypot(dx, dz);
                boolean inHeight = isInsideBarrierHeight(sp, c);

                if (!state.trappedPlayers.contains(sp.getUUID())) {
                    if (horizDist <= ENTER_TRAP_RADIUS && inHeight) {
                        state.trappedPlayers.add(sp.getUUID());
                        state.hadSurvivalChallenger = true;
                        persistState(level, state);
                    }
                } else {
                    boolean outHoriz = horizDist > BARRIER_KEEP_RADIUS;
                    boolean outTop = sp.getY() > c.getY() + BARRIER_CLAMP_Y_TRIGGER;
                    if (outHoriz || outTop) {
                        double targetX = sp.getX();
                        double targetZ = sp.getZ();
                        double nx = 0.0D;
                        double nz = 0.0D;
                        if (outHoriz && horizDist > 1.0E-4D) {
                            nx = dx / horizDist;
                            nz = dz / horizDist;
                            targetX = cx + nx * BARRIER_CLAMP_RADIUS;
                            targetZ = cz + nz * BARRIER_CLAMP_RADIUS;
                        }
                        double targetY = outTop ? (c.getY() + BARRIER_CLAMP_Y_TARGET) : sp.getY();

                        teleportSmooth(sp, level, targetX, targetY, targetZ, sp.getYRot(), sp.getXRot());
                        Vec3 vel = sp.getDeltaMovement();
                        double vx = outHoriz ? -nx * 0.35D : vel.x;
                        double vy = outTop ? Math.min(vel.y, -0.25D) : vel.y;
                        double vz = outHoriz ? -nz * 0.35D : vel.z;
                        sp.setDeltaMovement(vx, vy, vz);
                        sp.hurtMarked = true;
                    }
                }
            }
        }

        // 2. 每 20 tick 检查 Boss 存续与全员团灭兜底（正常生存阵亡已在 LivingDeathEvent 瞬间触发）
        if (level.getServer().getTickCount() % 20 == 0) {
            // 区块尚未加载时绝不误判 Boss 消失或销毁结界
            if (!level.isLoaded(c)) {
                state.bossMissingTicks = 0;
                state.emptyArenaTicks = 0;
                return;
            }

            JicangguiEntity boss = findBoss(level, state.bossUuid);
            if (boss == null) {
                boss = findArenaBoss(level, c);
                if (boss != null) {
                    state.bossUuid = boss.getUUID();
                    state.bossEntityId = boss.getId();
                    boss.setArenaCenter(c);
                    persistState(level, state);
                }
            }
            if (boss == null || boss.isRemoved() || !boss.isAlive()) {
                // 连续 3 秒在已加载区块中均找不到 Boss（如被 /kill）才兜底撤除结界
                state.bossMissingTicks += 20;
                if (state.bossMissingTicks >= 60) {
                    removeEncounter(level, c);
                    syncDimensionPlayers(level);
                }
                return;
            }
            state.bossMissingTicks = 0;

            // 若整场仅由创造模式玩家开启且无任何生存挑战者参与，不自动触发陨落撤场
            if (!state.hadSurvivalChallenger) {
                state.emptyArenaTicks = 0;
                return;
            }

            boolean anyAliveChallenger = hasAliveSurvivalChallenger(level, state, null);
            boolean anyTrackedOffline = hasOfflineTrackedPlayer(level, state);

            if (anyAliveChallenger || anyTrackedOffline) {
                state.emptyArenaTicks = 0;
            } else {
                // 兜底：若生存挑战者通过切维度等方式全部离场，短延时后自然撤场
                state.emptyArenaTicks += 20;
                if (state.emptyArenaTicks >= 40) {
                    beginWipeDissolve(level, state, boss, null);
                }
            }
        }
    }

    private static boolean hasAliveSurvivalChallenger(ServerLevel level, EncounterState state, @Nullable UUID excludeUuid) {
        for (UUID uid : state.trappedPlayers) {
            if (uid.equals(excludeUuid)) continue;
            ServerPlayer sp = level.getServer().getPlayerList().getPlayer(uid);
            if (sp != null && sp.level() == level && sp.isAlive() && isTrappable(sp)) {
                return true;
            }
        }
        for (ServerPlayer sp : level.players()) {
            if (sp.getUUID().equals(excludeUuid)) continue;
            if (sp.isAlive() && isTrappable(sp)
                    && isInsideArenaHoriz(sp, state.arenaCenter, BARRIER_RADIUS)
                    && isInsideBarrierHeight(sp, state.arenaCenter)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasOfflineTrackedPlayer(ServerLevel level, EncounterState state) {
        for (UUID uid : state.trappedPlayers) {
            if (level.getServer().getPlayerList().getPlayer(uid) == null) {
                return true;
            }
        }
        return false;
    }

    /**
     * 挑战者全数陨落：立刻进入 52t（2.6s）自然撤场——
     * 解除结界阻挡并播演出 2 同款烟雾淡出，季沧癸停止攻击原地平滑淡出消失（不掉战利品/不刷战后核），
     * 撤场结束时归位待机态「朝之核」。
     */
    private static void beginWipeDissolve(ServerLevel level, EncounterState state,
                                          @Nullable JicangguiEntity boss, @Nullable ServerPlayer fallenPlayer) {
        if (state.phase == Phase.WIPE_DISSOLVING) return;
        BlockPos center = state.arenaCenter;
        state.phase = Phase.WIPE_DISSOLVING;
        state.wipeDissolveTicks = 0;
        state.barrierActive = false;
        state.barrierDissolving = true;
        state.barrierProgress = 1.0F;
        state.trappedPlayers.clear();

        if (level.isLoaded(center)) {
            if (boss != null && !boss.isRemoved() && boss.isAlive()) {
                boss.beginRetreatFade();
            }
            for (JicangguiEntity extra : findAllArenaBosses(level, center)) {
                if (!extra.isRemoved() && extra.isAlive()) {
                    extra.beginRetreatFade();
                }
            }
        }

        persistState(level, state);
        syncDimensionPlayers(level);

        Component msg = Component.translatable("message.lensouls.arena.reset");
        Set<UUID> notified = new HashSet<>();
        if (fallenPlayer != null) {
            fallenPlayer.sendSystemMessage(msg);
            notified.add(fallenPlayer.getUUID());
        }
        for (ServerPlayer sp : level.players()) {
            if (!notified.contains(sp.getUUID()) && isInsideArenaHoriz(sp, center, 160.0D)) {
                sp.sendSystemMessage(msg);
            }
        }
    }

    private static void tickWipeDissolving(ServerLevel level, EncounterState state) {
        BlockPos center = state.arenaCenter;
        if (level.isLoaded(center)) {
            JicangguiEntity boss = findBoss(level, state.bossUuid);
            if (boss != null && !boss.isRemoved() && boss.isAlive() && !boss.isRetreatFading()) {
                boss.beginRetreatFade();
            }
            for (JicangguiEntity extra : findAllArenaBosses(level, center)) {
                if (!extra.isRemoved() && extra.isAlive() && !extra.isRetreatFading()) {
                    extra.beginRetreatFade();
                }
            }
        }

        state.wipeDissolveTicks++;
        state.barrierProgress = Mth.clamp(1.0F - state.wipeDissolveTicks / (float) WIPE_DISSOLVE_TICKS, 0.0F, 1.0F);

        if (state.wipeDissolveTicks >= WIPE_DISSOLVE_TICKS) {
            if (level.isLoaded(center)) {
                finalizeLoadedArenaReset(level, center);
            } else {
                PENDING_WIPE_CORE_RESTORE.computeIfAbsent(level.dimension(), k -> new HashSet<>()).add(center);
            }
            removeEncounter(level, center);
        }
    }

    private static void finalizeLoadedArenaReset(ServerLevel level, BlockPos center) {
        for (JicangguiEntity extra : findAllArenaBosses(level, center)) {
            if (!extra.isRemoved()) {
                extra.discard();
            }
        }
        FiveFingerArenaLayout.spawnCenterDawnCore(level, center);
    }

    /** 第二段演出 40..96t 朝之核向东方高空 (+18, +52, 0) 破空飞升的统一连续轨迹（服务端与客户端 120fps 共用，零抽搐）。 */
    public static Vec3 computeOutroCorePos(BlockPos center, double t) {
        double ox = center.getX() + 0.5D;
        double oy = center.getY() + FiveFingerArenaLayout.DAWN_CORE_Y_OFFSET;
        double oz = center.getZ() + 0.5D;
        if (t <= 40.0D) {
            return new Vec3(ox, oy, oz);
        }
        double p = Mth.clamp((t - 40.0D) / 56.0D, 0.0D, 1.0D);
        double easedY = p * p * (2.0D - p);
        return new Vec3(ox + 18.0D * p * p, oy + 52.0D * easedY, oz);
    }

    /** 季沧癸死后结界维持封印态：持续维系单向结界并保护战后朝之核，直至玩家再次交互光核触发第二段演出解除。 */
    private static void tickPostDeathSealed(ServerLevel level, EncounterState state) {
        BlockPos c = state.arenaCenter;
        double cx = c.getX() + 0.5D;
        double cz = c.getZ() + 0.5D;

        if (state.barrierActive) {
            for (ServerPlayer sp : level.players()) {
                if (!sp.isAlive() || !isTrappable(sp)) continue;
                double dx = sp.getX() - cx;
                double dz = sp.getZ() - cz;
                double horizDist = Math.hypot(dx, dz);
                boolean inHeight = isInsideBarrierHeight(sp, c);

                if (!state.trappedPlayers.contains(sp.getUUID())) {
                    if (horizDist <= ENTER_TRAP_RADIUS && inHeight) {
                        state.trappedPlayers.add(sp.getUUID());
                        persistState(level, state);
                    }
                } else {
                    boolean outHoriz = horizDist > BARRIER_KEEP_RADIUS;
                    boolean outTop = sp.getY() > c.getY() + BARRIER_CLAMP_Y_TRIGGER;
                    if (outHoriz || outTop) {
                        double targetX = sp.getX();
                        double targetZ = sp.getZ();
                        double nx = 0.0D;
                        double nz = 0.0D;
                        if (outHoriz && horizDist > 1.0E-4D) {
                            nx = dx / horizDist;
                            nz = dz / horizDist;
                            targetX = cx + nx * BARRIER_CLAMP_RADIUS;
                            targetZ = cz + nz * BARRIER_CLAMP_RADIUS;
                        }
                        double targetY = outTop ? (c.getY() + BARRIER_CLAMP_Y_TARGET) : sp.getY();
                        teleportSmooth(sp, level, targetX, targetY, targetZ, sp.getYRot(), sp.getXRot());
                        Vec3 vel = sp.getDeltaMovement();
                        sp.setDeltaMovement(outHoriz ? -nx * 0.35D : vel.x,
                                outTop ? Math.min(vel.y, -0.25D) : vel.y,
                                outHoriz ? -nz * 0.35D : vel.z);
                        sp.hurtMarked = true;
                    }
                }
            }
        }

        // 每 40 tick 兜底确认战后朝之核仍在广场中央（避免被意外移除导致困死在结界内）
        if (level.getServer().getTickCount() % 40 == 0 && level.isLoaded(c)) {
            DawnCoreEntity core = findCore(level, state.coreUuid);
            if (core == null) {
                AABB box = new AABB(cx - 10.0D, c.getY() - 4.0D, cz - 10.0D, cx + 10.0D, c.getY() + 14.0D, cz + 10.0D);
                for (DawnCoreEntity found : level.getEntitiesOfClass(DawnCoreEntity.class, box)) {
                    if (found.getMode() == DawnCoreEntity.MODE_POST_DEATH) {
                        state.coreUuid = found.getUUID();
                        core = found;
                        break;
                    }
                }
            }
            if (core == null) {
                DawnCoreEntity postCore = JicangguiEntities.DAWN_CORE.get().create(level);
                if (postCore != null) {
                    postCore.moveTo(cx, c.getY() + FiveFingerArenaLayout.DAWN_CORE_Y_OFFSET, cz, 0.0F, 0.0F);
                    postCore.setMode(DawnCoreEntity.MODE_POST_DEATH);
                    postCore.setArenaCenter(c);
                    postCore.setPulse(1.2F);
                    level.addFreshEntity(postCore);
                    state.coreUuid = postCore.getUUID();
                    persistState(level, state);
                }
            }
        }
    }

    private static void tickOutroCutscene(ServerLevel level, EncounterState state) {
        int tick = state.cutsceneTick;
        ServerPlayer actor = findPlayer(level, state.actorPlayerUuid);
        DawnCoreEntity core = findCore(level, state.coreUuid);

        if (actor != null) {
            state.actorPlayerId = actor.getId();
            actor.fallDistance = 0.0F;
            float actorYaw = (state.outroActorPos.z > state.outroCoreOrigin.z) ? 180.0F : 0.0F;
            if (actor.distanceToSqr(state.outroActorPos) > 0.09D) {
                teleportSmooth(actor, level, state.outroActorPos.x, state.outroActorPos.y, state.outroActorPos.z, actorYaw, -8.0F);
            }
            actor.setDeltaMovement(Vec3.ZERO);
            actor.hurtMarked = true;
        }

        if (tick < 40) {
            // 镜 1（0..39t）：轻触战后朝之核，圣辉逐帧增强，此时结界仍维持完整等待光核破空驱散
            state.barrierProgress = 1.0F;
            if (core != null) {
                core.setPulse(1.25F + (tick / 40.0F) * 1.45F);
            }
        } else if (tick == 40) {
            // 40t：破空启程，释放温润金白光环、开启东方日出推进并触发恶魔红结界烟雾消散！
            state.cutsceneSunriseActive = true;
            state.barrierActive = false;
            state.barrierDissolving = true;
            state.barrierProgress = 1.0F;
            if (core != null) {
                core.setMode(DawnCoreEntity.MODE_ASCENDING);
                core.setPulse(2.5F);
            }
            broadcastCutsceneVfx(level, -1, VfxKind.SHOCKWAVE_RING,
                    state.outroCoreOrigin.add(0.0D, 0.8D, 0.0D), 0.0F, 0.0F, 5.2F, 0xFFFFEE9C, 20);
            level.playSound(null, state.outroCoreOrigin.x, state.outroCoreOrigin.y, state.outroCoreOrigin.z,
                    SoundEvents.BEACON_ACTIVATE, SoundSource.AMBIENT, 2.0F, 1.15F);
        }

        if (tick >= 40 && tick < 96) {
            // 镜 2（40..95t）：朝之核向东方高空 (+18, +52, 0) 优雅弧线飞升，同时结界在 40..92t 随晨曦烟雾消散
            double p = (tick - 40) / 56.0D;
            state.barrierProgress = Mth.clamp(1.0F - (tick - 40) / 52.0F, 0.0F, 1.0F);
            Vec3 curPos = computeOutroCorePos(state.arenaCenter, tick);
            if (core != null) {
                core.setPos(curPos.x, curPos.y, curPos.z);
                core.setPulse(2.5F + (float) p * 1.2F);
            }
            if (tick % 10 == 0) {
                broadcastCutsceneVfx(level, -1, VfxKind.SHOCKWAVE_RING,
                        new Vec3(curPos.x, curPos.y + 0.8D, curPos.z), 0.0F, 0.0F, 2.8F, 0xFFFFEA98, 16);
            }
            long sunTime = Math.floorMod(22800L + Math.round(p * 850.0D), 24000L);
            state.cutsceneTwilightTime = sunTime;
            TwilightDawnSavedData.setCutsceneSunrise(level, true, sunTime);
        } else if (tick >= 96) {
            state.barrierProgress = 0.0F;
            state.barrierDissolving = false;
        }

        if (tick == 96) {
            // 镜 3 起点（96t）：苍穹金光爆散，仅净化本座结构天空/BGM；永久解锁存档级黎明并将主世界/暮色同步推至黎明！
            Vec3 skyBurst = new Vec3(state.outroCoreOrigin.x + 18.0D, state.outroCoreOrigin.y + 52.0D, state.outroCoreOrigin.z);
            broadcastCutsceneVfx(level, -1, VfxKind.SHOCKWAVE_RING, skyBurst, 0.0F, 0.0F, 20.0F, 0xFFFFF0A0, 32);
            broadcastCutsceneVfx(level, -1, VfxKind.PHASE_TRANS_IGNITE, skyBurst, 0.0F, 0.0F, 3.2F, 0xFFFFE28A, 28);
            if (core != null) {
                core.discard();
                state.coreUuid = null;
            }
            for (ServerPlayer sp : level.players()) {
                level.playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                        SoundEvents.TOTEM_USE, SoundSource.AMBIENT, 0.9F, 1.05F);
            }

            // 1. 单结构净化：仅关闭这座五指悬庭的天空着色器与结构 BGM
            ArenaAnchorSavedData.get(level).markCleansed(state.arenaCenter);
            ArenaAnchorTracker.forceSyncDimension(level);

            // 2. 存档级昼夜解锁 + 全维度时间严格向前推进至日出起点（23650）
            MinecraftServer server = level.getServer();
            TwilightDawnSavedData data = TwilightDawnSavedData.get(level);
            boolean firstUnlock = !data.isDawnRestored();
            data.setDawnRestored(server, true);
            TwilightDawnSavedData.advanceWorldTimeForwardTo(server, 23650L);
            persistState(level, state);
            syncAllDimensions(server);

            Component restoredMsg = Component.translatable("message.lensouls.twilight_dawn.restored");
            if (firstUnlock || TwilightDawnSavedData.isTwilightForest(level)) {
                for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
                    sp.sendSystemMessage(restoredMsg);
                }
            } else {
                for (ServerPlayer sp : level.players()) {
                    sp.sendSystemMessage(restoredMsg);
                }
            }
        }

        if (tick > 96 && tick <= 132) {
            // 镜 3（97..132t）：真太阳在正东方地平线缓缓攀升至清晨黄金高度 (23650 -> 650)
            double p = (tick - 96) / 36.0D;
            long sunTime = Math.floorMod(23650L + Math.round(p * 1000.0D), 24000L);
            state.cutsceneTwilightTime = sunTime;
            TwilightDawnSavedData.setCutsceneSunrise(level, true, sunTime);
        } else if (tick == 133) {
            state.cutsceneSunriseActive = false;
            state.sunriseCompleted = true;
            state.cutsceneTwilightTime = 650L;
            refreshDimensionCutsceneSunrise(level);
            // 将主世界与暮色共同推进至清晨 650（严格向前，不倒拨总 dayTime）
            TwilightDawnSavedData.advanceWorldTimeForwardTo(level.getServer(), 650L);
            persistState(level, state);
        }

        if (tick >= OUTRO_DURATION_TICKS) {
            if (actor != null) {
                float actorYaw = (state.outroActorPos.z > state.outroCoreOrigin.z) ? 180.0F : 0.0F;
                teleportSmooth(actor, level, state.outroActorPos.x, state.outroActorPos.y, state.outroActorPos.z, actorYaw, -4.0F);
                actor.setDeltaMovement(Vec3.ZERO);
                actor.hurtMarked = true;
                actor.fallDistance = 0.0F;
            }
            state.cutsceneSunriseActive = false;
            removeEncounter(level, state.arenaCenter);
            refreshDimensionCutsceneSunrise(level);
            return;
        }

        state.cutsceneTick++;
    }

    private static void refreshDimensionCutsceneSunrise(ServerLevel level) {
        Map<BlockPos, EncounterState> map = ACTIVE_ENCOUNTERS.get(level.dimension());
        if (map != null) {
            for (EncounterState s : map.values()) {
                if (s.phase == Phase.OUTRO_CUTSCENE && s.cutsceneSunriseActive) {
                    TwilightDawnSavedData.setCutsceneSunrise(level, true, s.cutsceneTwilightTime);
                    return;
                }
            }
        }
        TwilightDawnSavedData.setCutsceneSunrise(level, false, 650L);
    }

    // ------------------------------------------------------------------
    //  事件拦截（演出无敌 / 结界防传送逃离 / 生存陨落与 Boss 死亡 / 同步）
    // ------------------------------------------------------------------

    @SubscribeEvent
    public static void onLivingIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ServerLevel level = player.serverLevel();
        if (isPlayerWatchingAnyCutscene(level, player)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onEntityTeleport(EntityTeleportEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!isTrappable(player)) return;
        ServerLevel level = player.serverLevel();
        Map<BlockPos, EncounterState> map = ACTIVE_ENCOUNTERS.get(level.dimension());
        if (map == null || map.isEmpty()) return;

        for (EncounterState state : map.values()) {
            if ((state.phase != Phase.FIGHTING && state.phase != Phase.POST_DEATH_SEALED) || !state.barrierActive) {
                continue;
            }
            if (!state.trappedPlayers.contains(player.getUUID())) {
                continue;
            }
            BlockPos c = state.arenaCenter;
            double dx = event.getTargetX() - (c.getX() + 0.5D);
            double dz = event.getTargetZ() - (c.getZ() + 0.5D);
            double targetHoriz = Math.hypot(dx, dz);
            if (targetHoriz > BARRIER_KEEP_RADIUS || event.getTargetY() > c.getY() + BARRIER_CLAMP_Y_TRIGGER) {
                event.setCanceled(true);
                return;
            }
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        // 1. 生存/冒险玩家在场地内死亡：移出结界受困名单（绝不干扰原版重生点），若本场地已无存活挑战者则立刻开始撤场淡出！
        if (event.getEntity() instanceof ServerPlayer player) {
            ServerLevel level = player.serverLevel();
            ensureRestored(level);
            Map<BlockPos, EncounterState> map = ACTIVE_ENCOUNTERS.get(level.dimension());
            if (map == null || map.isEmpty()) return;

            UUID uid = player.getUUID();
            for (EncounterState state : new ArrayList<>(map.values())) {
                boolean wasTrapped = state.trappedPlayers.remove(uid);
                boolean insideArena = isInsideArenaHoriz(player, state.arenaCenter, BARRIER_RADIUS)
                        && isInsideBarrierHeight(player, state.arenaCenter);
                if (wasTrapped) {
                    persistState(level, state);
                }
                if (state.phase == Phase.FIGHTING && (wasTrapped || insideArena) && isTrappable(player)) {
                    state.hadSurvivalChallenger = true;
                    if (!hasAliveSurvivalChallenger(level, state, uid) && !hasOfflineTrackedPlayer(level, state)) {
                        JicangguiEntity boss = findBoss(level, state.bossUuid);
                        if (boss == null && level.isLoaded(state.arenaCenter)) {
                            boss = findArenaBoss(level, state.arenaCenter);
                        }
                        beginWipeDissolve(level, state, boss, player);
                    }
                }
            }
            return;
        }

        // 2. 季沧癸被正常击杀（撤场自然淡出不会走 die）：原地重现战后朝之核并维持结界封印态
        if (!(event.getEntity() instanceof JicangguiEntity boss)) return;
        if (boss.isRetreatFading()) return;
        if (!(boss.level() instanceof ServerLevel level)) return;
        ensureRestored(level);

        Map<BlockPos, EncounterState> map = ACTIVE_ENCOUNTERS.get(level.dimension());
        EncounterState matched = null;
        if (map != null) {
            for (EncounterState s : map.values()) {
                if (boss.getUUID().equals(s.bossUuid)
                        || (boss.getArenaCenter() != null && isSameArenaCenter(boss.getArenaCenter(), s.arenaCenter))) {
                    matched = s;
                    break;
                }
            }
        }
        BlockPos center;
        Set<UUID> keepTrapped = new HashSet<>();
        if (matched != null) {
            center = matched.arenaCenter;
            keepTrapped.addAll(matched.trappedPlayers);
        } else if (boss.getArenaCenter() != null) {
            center = boss.getArenaCenter().immutable();
        } else {
            return;
        }

        // 击杀后固定于广场正中央标准悬浮位置重现战后「朝之核」，同时结界保持封印直至玩家再次交互光核才随演出解除！
        discardNonPostDeathDawnCores(level, center);
        double spawnX = center.getX() + 0.5D;
        double spawnY = center.getY() + FiveFingerArenaLayout.DAWN_CORE_Y_OFFSET;
        double spawnZ = center.getZ() + 0.5D;

        EncounterState sealed = new EncounterState(Phase.POST_DEATH_SEALED, center);
        sealed.barrierActive = true;
        sealed.barrierDissolving = false;
        sealed.barrierProgress = 1.0F;
        sealed.trappedPlayers.addAll(keepTrapped);

        DawnCoreEntity postCore = JicangguiEntities.DAWN_CORE.get().create(level);
        if (postCore != null) {
            postCore.moveTo(spawnX, spawnY, spawnZ, 0.0F, 0.0F);
            postCore.setMode(DawnCoreEntity.MODE_POST_DEATH);
            postCore.setArenaCenter(center);
            postCore.setPulse(1.2F);
            level.addFreshEntity(postCore);
            sealed.coreUuid = postCore.getUUID();
            broadcastCutsceneVfx(level, -1, VfxKind.SHOCKWAVE_RING,
                    new Vec3(spawnX, center.getY() + 1.2D, spawnZ), 0.0F, 0.0F, 6.0F, 0xFFFFEE9C, 22);
        }

        getDimEncounters(level.dimension()).put(center, sealed);
        persistState(level, sealed);
        syncDimensionPlayers(level);
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        UUID uid = player.getUUID();
        // 兜底移出全服所有结界的受困名单，确保复活严格按原版重生点落地，绝不被拽回场地
        for (Map.Entry<ResourceKey<Level>, Map<BlockPos, EncounterState>> entry : ACTIVE_ENCOUNTERS.entrySet()) {
            ServerLevel lvl = player.getServer().getLevel(entry.getKey());
            for (EncounterState state : entry.getValue().values()) {
                if (state.trappedPlayers.remove(uid) && lvl != null) {
                    persistState(lvl, state);
                }
            }
        }
        syncToPlayer(player);
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ServerLevel level = player.serverLevel();
            ensureRestored(level);
            attachRejoiningPlayerIfInsideArena(level, player);
            syncToPlayer(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ServerLevel level = player.serverLevel();
            ensureRestored(level);
            attachRejoiningPlayerIfInsideArena(level, player);
            syncToPlayer(player);
        }
    }

    @SubscribeEvent
    public static void onLevelLoad(LevelEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level) {
            TwilightDawnSavedData.syncCacheFrom(level);
            ensureRestored(level);
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        ACTIVE_ENCOUNTERS.clear();
        RESTORED_DIMS.clear();
        PENDING_OUTRO_RECOVERY.clear();
        PENDING_INTRO_CORE_RESET.clear();
        PENDING_WIPE_CORE_RESTORE.clear();
        TwilightDawnSavedData.clearServerCache();
    }

    // ------------------------------------------------------------------
    //  调试命令辅助入口
    // ------------------------------------------------------------------

    /** `/lensouls arena dawn <true|false>`：手动切换存档级暮色黎明解锁状态并同步所有维度。 */
    public static void setDawnRestored(ServerLevel level, boolean restored) {
        MinecraftServer server = level.getServer();
        TwilightDawnSavedData data = TwilightDawnSavedData.get(level);
        data.setDawnRestored(server, restored);
        TwilightDawnSavedData.setCutsceneSunrise(level, false, 650L);
        if (restored) {
            TwilightDawnSavedData.advanceWorldTimeForwardTo(server, 600L);
        }
        syncAllDimensions(server);
    }

    /** `/lensouls arena reset`：就近重置玩家所在/最近的一座五指悬庭（撤除结界、清 Boss、恢复天空/BGM 并归位朝之核）。 */
    public static boolean resetNearestArena(ServerLevel level, BlockPos playerPos) {
        ensureRestored(level);
        Map<BlockPos, EncounterState> dimMap = ACTIVE_ENCOUNTERS.get(level.dimension());

        BlockPos targetCenter = null;
        double bestDistSq = Double.MAX_VALUE;
        if (dimMap != null) {
            for (BlockPos c : dimMap.keySet()) {
                double dSq = horizDistSq(playerPos, c);
                if (dSq < bestDistSq) {
                    bestDistSq = dSq;
                    targetCenter = c;
                }
            }
        }
        BlockPos nearestAnchor = ArenaAnchorTracker.findNearestAnchor(level, playerPos);
        if (nearestAnchor != null && (targetCenter == null || horizDistSq(playerPos, nearestAnchor) < bestDistSq)) {
            targetCenter = nearestAnchor;
        }
        if (targetCenter == null) {
            targetCenter = playerPos.immutable();
        }

        EncounterState state = findEncounterForCenter(level, targetCenter);
        BlockPos resetCenter = state != null ? state.arenaCenter : targetCenter;
        boolean hadActive = state != null;
        if (state != null) {
            JicangguiEntity boss = findBoss(level, state.bossUuid);
            if (boss != null && !boss.isRemoved()) {
                boss.discard();
            }
            DawnCoreEntity core = findCore(level, state.coreUuid);
            if (core != null && !core.isRemoved()) {
                core.discard();
            }
            removeEncounter(level, state.arenaCenter);
        }

        Set<BlockPos> outroSet = PENDING_OUTRO_RECOVERY.get(level.dimension());
        if (outroSet != null) {
            outroSet.removeIf(p -> isSameArenaCenter(p, resetCenter));
        }
        Set<BlockPos> introSet = PENDING_INTRO_CORE_RESET.get(level.dimension());
        if (introSet != null) {
            introSet.removeIf(p -> isSameArenaCenter(p, resetCenter));
        }
        Set<BlockPos> wipeSet = PENDING_WIPE_CORE_RESTORE.get(level.dimension());
        if (wipeSet != null) {
            wipeSet.removeIf(p -> isSameArenaCenter(p, resetCenter));
        }

        ArenaAnchorSavedData.get(level).unmarkCleansed(resetCenter);
        ArenaAnchorTracker.forceSyncDimension(level);
        refreshDimensionCutsceneSunrise(level);

        for (JicangguiEntity extra : findAllArenaBosses(level, resetCenter)) {
            if (!extra.isRemoved()) {
                extra.discard();
            }
        }
        discardAllArenaDawnCores(level, resetCenter);
        FiveFingerArenaLayout.spawnCenterDawnCore(level, resetCenter);
        syncDimensionPlayers(level);
        return hadActive;
    }

    /** `/lensouls arena reset all`：强制重置当前维度所有活跃结界、净化标记并归位朝之核。 */
    public static int resetAllInDimension(ServerLevel level, BlockPos fallbackCenter) {
        ensureRestored(level);
        Set<BlockPos> centers = new HashSet<>();
        Map<BlockPos, EncounterState> dimMap = ACTIVE_ENCOUNTERS.remove(level.dimension());
        int activeCount = 0;
        if (dimMap != null) {
            activeCount = dimMap.size();
            for (EncounterState state : dimMap.values()) {
                centers.add(state.arenaCenter);
                JicangguiEntity boss = findBoss(level, state.bossUuid);
                if (boss != null && !boss.isRemoved()) {
                    boss.discard();
                }
                DawnCoreEntity core = findCore(level, state.coreUuid);
                if (core != null && !core.isRemoved()) {
                    core.discard();
                }
            }
        }
        PENDING_OUTRO_RECOVERY.remove(level.dimension());
        PENDING_INTRO_CORE_RESET.remove(level.dimension());
        PENDING_WIPE_CORE_RESTORE.remove(level.dimension());
        ArenaEncounterSavedData.get(level).clearAll();

        ArenaAnchorSavedData anchorData = ArenaAnchorSavedData.get(level);
        centers.addAll(anchorData.getAnchors());
        anchorData.clearCleansed();
        BlockPos nearest = ArenaAnchorTracker.findNearestAnchor(level, fallbackCenter);
        if (nearest != null) {
            centers.add(nearest);
        }
        if (centers.isEmpty()) {
            centers.add(fallbackCenter.immutable());
        }

        for (BlockPos center : centers) {
            if (level.isLoaded(center)) {
                for (JicangguiEntity extra : findAllArenaBosses(level, center)) {
                    if (!extra.isRemoved()) {
                        extra.discard();
                    }
                }
                discardAllArenaDawnCores(level, center);
                FiveFingerArenaLayout.spawnCenterDawnCore(level, center);
            }
        }
        TwilightDawnSavedData.setCutsceneSunrise(level, false, 650L);
        ArenaAnchorTracker.forceSyncDimension(level);
        syncDimensionPlayers(level);
        return activeCount;
    }

    // ------------------------------------------------------------------
    //  大退重进持久化还原与防状态撕裂自愈逻辑
    // ------------------------------------------------------------------

    private static void persistState(ServerLevel level, EncounterState state) {
        ArenaEncounterSavedData.get(level).saveEncounter(state);
    }

    private static void removeEncounter(ServerLevel level, BlockPos center) {
        Map<BlockPos, EncounterState> dimMap = ACTIVE_ENCOUNTERS.get(level.dimension());
        if (dimMap != null) {
            dimMap.remove(center);
            if (dimMap.isEmpty()) {
                ACTIVE_ENCOUNTERS.remove(level.dimension());
            }
        }
        ArenaEncounterSavedData.get(level).removeEncounter(center);
    }

    /** 维度加载或首次交互/登录时从磁盘恢复该维度内全部进行中的战斗、结界或未完成演出。 */
    private static void ensureRestored(ServerLevel level) {
        ResourceKey<Level> dim = level.dimension();
        if (!RESTORED_DIMS.add(dim)) return;

        ArenaEncounterSavedData data = ArenaEncounterSavedData.get(level);
        if (data.getAll().isEmpty()) return;

        List<ArenaEncounterSavedData.SavedEncounter> snapshot = new ArrayList<>(data.getAll());
        for (ArenaEncounterSavedData.SavedEncounter saved : snapshot) {
            BlockPos center = saved.arenaCenter;
            Phase savedPhase = saved.phase;
            if (savedPhase == Phase.FIGHTING) {
                EncounterState restored = new EncounterState(Phase.FIGHTING, center);
                restored.bossUuid = saved.bossUuid;
                restored.barrierActive = true;
                restored.barrierDissolving = false;
                restored.barrierProgress = 1.0F;
                restored.hadSurvivalChallenger = saved.hadSurvivalChallenger;
                restored.trappedPlayers.addAll(saved.trappedPlayers);
                restored.pendingReloadCleanup = true;
                restored.pendingIntroBossReset = saved.promotedFromIntro;
                restored.pendingIntroActorReposition = saved.actorPlayerUuid;
                getDimEncounters(dim).put(center, restored);
            } else if (savedPhase == Phase.POST_DEATH_SEALED) {
                EncounterState sealed = new EncounterState(Phase.POST_DEATH_SEALED, center);
                sealed.coreUuid = saved.coreUuid;
                sealed.barrierActive = true;
                sealed.barrierDissolving = false;
                sealed.barrierProgress = 1.0F;
                sealed.trappedPlayers.addAll(saved.trappedPlayers);
                getDimEncounters(dim).put(center, sealed);
            } else if (savedPhase == Phase.WIPE_DISSOLVING) {
                // 撤场淡出中途大退：读档加载该场地后直接完成清 Boss + 归位待机朝之核
                PENDING_WIPE_CORE_RESTORE.computeIfAbsent(dim, k -> new HashSet<>()).add(center);
                data.removeEncounter(center);
            } else if (savedPhase == Phase.INTRO_CUTSCENE) {
                if (saved.bossUuid != null) {
                    // 开战演出 1.35s 后中断重进：晋升为标准战斗态（立起结界、复位 Boss 至中心清空动作、触发者归位南侧迎战位）
                    EncounterState promoted = new EncounterState(Phase.FIGHTING, center);
                    promoted.bossUuid = saved.bossUuid;
                    promoted.barrierActive = true;
                    promoted.barrierDissolving = false;
                    promoted.barrierProgress = 1.0F;
                    promoted.hadSurvivalChallenger = saved.hadSurvivalChallenger;
                    promoted.trappedPlayers.addAll(saved.trappedPlayers);
                    promoted.pendingReloadCleanup = true;
                    promoted.pendingIntroBossReset = true;
                    promoted.pendingIntroActorReposition = saved.actorPlayerUuid;
                    getDimEncounters(dim).put(center, promoted);
                    data.saveEncounter(promoted);
                } else {
                    // 开战演出前 1.35s（季沧癸尚未刷出）中断重进：取消演出并彻底复位待机朝之核
                    PENDING_INTRO_CORE_RESET.computeIfAbsent(dim, k -> new HashSet<>()).add(center);
                    data.removeEncounter(center);
                }
            } else if (savedPhase == Phase.OUTRO_CUTSCENE) {
                if (!ArenaAnchorSavedData.get(level).isCleansed(center)) {
                    // 战后演出前 4.8s（未爆散）中断重进：恢复至标准战后封印态（保持结界完整 + 补回中心战后朝之核）
                    EncounterState sealed = new EncounterState(Phase.POST_DEATH_SEALED, center);
                    sealed.barrierActive = true;
                    sealed.barrierDissolving = false;
                    sealed.barrierProgress = 1.0F;
                    sealed.trappedPlayers.addAll(saved.trappedPlayers);
                    getDimEncounters(dim).put(center, sealed);
                    data.saveEncounter(sealed);
                    PENDING_OUTRO_RECOVERY.computeIfAbsent(dim, k -> new HashSet<>()).add(center);
                } else {
                    // 战后演出 4.8s 后（已净化）中断重进：若尚未走到清晨 650 刻则补推至清晨白天，与完整看完一致
                    if (!saved.sunriseCompleted) {
                        TwilightDawnSavedData.advanceWorldTimeForwardTo(level.getServer(), 650L);
                    }
                    data.removeEncounter(center);
                }
            }
        }
    }

    private static void resetInterruptedIntroCore(ServerLevel level, BlockPos center) {
        double cx = center.getX() + 0.5D;
        double cy = center.getY() + FiveFingerArenaLayout.DAWN_CORE_Y_OFFSET;
        double cz = center.getZ() + 0.5D;
        AABB box = new AABB(cx - 12.0D, cy - 8.0D, cz - 12.0D, cx + 12.0D, cy + 16.0D, cz + 12.0D);
        DawnCoreEntity foundIdle = null;
        for (DawnCoreEntity core : level.getEntitiesOfClass(DawnCoreEntity.class, box)) {
            int mode = core.getMode();
            if (mode == DawnCoreEntity.MODE_IDLE_CENTER || mode == DawnCoreEntity.MODE_HELD_BY_BOSS) {
                if (foundIdle == null) {
                    foundIdle = core;
                } else {
                    core.discard();
                }
            }
        }
        if (foundIdle != null) {
            foundIdle.setMode(DawnCoreEntity.MODE_IDLE_CENTER);
            foundIdle.setArenaCenter(center);
            foundIdle.moveTo(cx, cy, cz, 0.0F, 0.0F);
            foundIdle.setPulse(1.0F);
            foundIdle.setCorruption(0.0F);
        } else {
            FiveFingerArenaLayout.spawnCenterDawnCore(level, center);
        }
    }

    private static void repositionInterruptedIntroActor(ServerLevel level, EncounterState state, ServerPlayer actor) {
        BlockPos c = state.arenaCenter;
        double cx = c.getX() + 0.5D;
        double cy = c.getY() + 1.0D;
        if (actor.isAlive()
                && isInsideArenaHoriz(actor, c, BARRIER_RADIUS + 4.0D)
                && isInsideBarrierHeight(actor, c)) {
            teleportSmooth(actor, level, cx, cy, c.getZ() + INTRO_PLAYER_LAND_Z, 180.0F, -4.0F);
            actor.setDeltaMovement(Vec3.ZERO);
            actor.hurtMarked = true;
            actor.fallDistance = 0.0F;
            JicangguiEntity boss = findBoss(level, state.bossUuid);
            if (boss != null && boss.isAlive() && !actor.isCreative() && !actor.isSpectator()) {
                boss.setTarget(actor);
            }
        }
        state.pendingIntroActorReposition = null;
        persistState(level, state);
    }

    private static void recoverInterruptedOutro(ServerLevel level, BlockPos center) {
        // 清理升空半途卡住的朝之核并复位/补发标准战后朝之核，绑定回 POST_DEATH_SEALED 封印态
        double cx = center.getX() + 0.5D;
        double cy = center.getY() + FiveFingerArenaLayout.DAWN_CORE_Y_OFFSET;
        double cz = center.getZ() + 0.5D;
        AABB box = new AABB(
                center.getX() - 32.0D, center.getY() - 8.0D, center.getZ() - 32.0D,
                center.getX() + 32.0D, center.getY() + 80.0D, center.getZ() + 32.0D);
        DawnCoreEntity keptPostCore = null;
        for (DawnCoreEntity core : level.getEntitiesOfClass(DawnCoreEntity.class, box)) {
            if (core.getMode() == DawnCoreEntity.MODE_POST_DEATH) {
                if (keptPostCore == null) {
                    keptPostCore = core;
                } else {
                    core.discard();
                }
            } else if (core.getMode() == DawnCoreEntity.MODE_ASCENDING) {
                core.discard();
            }
        }
        if (!ArenaAnchorSavedData.get(level).isCleansed(center)) {
            if (keptPostCore != null) {
                keptPostCore.moveTo(cx, cy, cz, 0.0F, 0.0F);
                keptPostCore.setArenaCenter(center);
                keptPostCore.setPulse(1.2F);
            } else {
                DawnCoreEntity postCore = JicangguiEntities.DAWN_CORE.get().create(level);
                if (postCore != null) {
                    postCore.moveTo(cx, cy, cz, 0.0F, 0.0F);
                    postCore.setMode(DawnCoreEntity.MODE_POST_DEATH);
                    postCore.setArenaCenter(center);
                    postCore.setPulse(1.2F);
                    level.addFreshEntity(postCore);
                    keptPostCore = postCore;
                }
            }
            EncounterState sealed = findEncounterForCenter(level, center);
            if (sealed != null && sealed.phase == Phase.POST_DEATH_SEALED && keptPostCore != null) {
                sealed.coreUuid = keptPostCore.getUUID();
                persistState(level, sealed);
            }
        }
    }

    private static void attachRejoiningPlayerIfInsideArena(ServerLevel level, ServerPlayer player) {
        Map<BlockPos, EncounterState> map = ACTIVE_ENCOUNTERS.get(level.dimension());
        if (map == null || map.isEmpty()) return;
        for (EncounterState state : map.values()) {
            if (state.phase == Phase.FIGHTING && player.getUUID().equals(state.pendingIntroActorReposition)) {
                repositionInterruptedIntroActor(level, state, player);
            }
            if (state.phase != Phase.FIGHTING && state.phase != Phase.POST_DEATH_SEALED) continue;
            if (player.isAlive() && isTrappable(player)
                    && isInsideArenaHoriz(player, state.arenaCenter, BARRIER_RADIUS)
                    && isInsideBarrierHeight(player, state.arenaCenter)) {
                if (state.trappedPlayers.add(player.getUUID())) {
                    if (state.phase == Phase.FIGHTING) {
                        state.hadSurvivalChallenger = true;
                    }
                    persistState(level, state);
                }
                state.emptyArenaTicks = 0;
            }
        }
    }

    /**
     * 自愈兜底：若读档后某座五指悬庭内存在存活且非撤场淡出中的季沧癸，自动为其独立恢复单向结界。
     */
    private static void tryAutoRebindOrphanArenaBoss(ServerLevel level) {
        AABB emptyArea = null;
        boolean multiple = level.players().size() > 1
                && ACTIVE_ENCOUNTERS.getOrDefault(level.dimension(), Map.of()).isEmpty();
        for (ServerPlayer sp : level.players()) {
            AABB near = sp.getBoundingBox().inflate(BARRIER_RADIUS + 28.0D, 48.0D, BARRIER_RADIUS + 28.0D);
            // 同次恢复只复用完全空的区域。只要可能有首领，沿用玩家原边界和原顺序。
            if (emptyArea != null && near.minX >= emptyArea.minX && near.maxX <= emptyArea.maxX
                    && near.minY >= emptyArea.minY && near.maxY <= emptyArea.maxY
                    && near.minZ >= emptyArea.minZ && near.maxZ <= emptyArea.maxZ) continue;
            AABB query = multiple ? near.inflate(8, 4, 8) : near;
            List<JicangguiEntity> bosses = level.getEntitiesOfClass(JicangguiEntity.class, query,
                    e -> e.isAlive() && !e.isRemoved() && !e.isRetreatFading());
            if (bosses.isEmpty()) {
                emptyArea = query;
                continue;
            }
            emptyArea = null;
            if (multiple) {
                multiple = false; // 首领出现后，不再放大后续玩家的查找范围。
                bosses = level.getEntitiesOfClass(JicangguiEntity.class, near,
                        e -> e.isAlive() && !e.isRemoved() && !e.isRetreatFading());
            }
            for (JicangguiEntity boss : bosses) {
                BlockPos center = boss.getArenaCenter();
                if (center == null) {
                    BlockPos anchor = ArenaAnchorTracker.findNearestAnchor(level, boss.blockPosition());
                    if (anchor != null && isInsideArenaHoriz(boss, anchor, BARRIER_RADIUS + 4.0D)) {
                        center = anchor;
                    }
                }
                if (center != null && findEncounterForCenter(level, center) == null) {
                    rebindFightingEncounter(level, center, boss);
                }
            }
        }
    }

    private static void rebindFightingEncounter(ServerLevel level, BlockPos center, JicangguiEntity boss) {
        boss.setArenaCenter(center);
        boss.setCutsceneLocked(false);
        discardNonPostDeathDawnCores(level, center);

        EncounterState state = new EncounterState(Phase.FIGHTING, center);
        state.bossUuid = boss.getUUID();
        state.bossEntityId = boss.getId();
        state.barrierActive = true;
        state.barrierDissolving = false;
        state.barrierProgress = 1.0F;
        for (ServerPlayer sp : level.players()) {
            if (sp.isAlive() && isTrappable(sp)
                    && isInsideArenaHoriz(sp, center, BARRIER_RADIUS)
                    && isInsideBarrierHeight(sp, center)) {
                state.trappedPlayers.add(sp.getUUID());
            }
        }
        state.hadSurvivalChallenger = !state.trappedPlayers.isEmpty();
        getDimEncounters(level.dimension()).put(state.arenaCenter, state);
        persistState(level, state);
        syncDimensionPlayers(level);
    }

    private static void discardAllArenaDawnCores(ServerLevel level, BlockPos center) {
        double cx = center.getX() + 0.5D;
        double cy = center.getY() + FiveFingerArenaLayout.DAWN_CORE_Y_OFFSET;
        double cz = center.getZ() + 0.5D;
        AABB box = new AABB(cx - 12.0D, cy - 8.0D, cz - 12.0D, cx + 12.0D, cy + 16.0D, cz + 12.0D);
        for (DawnCoreEntity core : level.getEntitiesOfClass(DawnCoreEntity.class, box)) {
            core.discard();
        }
    }

    private static void discardNonPostDeathDawnCores(ServerLevel level, BlockPos center) {
        double cx = center.getX() + 0.5D;
        double cy = center.getY() + FiveFingerArenaLayout.DAWN_CORE_Y_OFFSET;
        double cz = center.getZ() + 0.5D;
        AABB box = new AABB(cx - 12.0D, cy - 8.0D, cz - 12.0D, cx + 12.0D, cy + 16.0D, cz + 12.0D);
        for (DawnCoreEntity core : level.getEntitiesOfClass(DawnCoreEntity.class, box)) {
            int mode = core.getMode();
            if (mode == DawnCoreEntity.MODE_IDLE_CENTER || mode == DawnCoreEntity.MODE_HELD_BY_BOSS) {
                core.discard();
            }
        }
    }

    @Nullable
    private static JicangguiEntity findArenaBoss(ServerLevel level, BlockPos center) {
        List<JicangguiEntity> list = findAllArenaBosses(level, center);
        for (JicangguiEntity boss : list) {
            if (boss.isAlive() && !boss.isRemoved()) {
                return boss;
            }
        }
        return null;
    }

    private static List<JicangguiEntity> findAllArenaBosses(ServerLevel level, BlockPos center) {
        double r = BARRIER_RADIUS + 14.0D;
        AABB box = new AABB(
                center.getX() - r, center.getY() + BARRIER_MIN_Y_OFFSET, center.getZ() - r,
                center.getX() + r, center.getY() + BARRIER_MAX_Y_OFFSET, center.getZ() + r);
        return level.getEntitiesOfClass(JicangguiEntity.class, box,
                b -> !b.isRemoved() && (b.getArenaCenter() == null || isSameArenaCenter(b.getArenaCenter(), center)));
    }

    private static double horizDistSq(BlockPos a, BlockPos b) {
        double dx = a.getX() - b.getX();
        double dz = a.getZ() - b.getZ();
        return dx * dx + dz * dz;
    }

    private static boolean isInsideArenaHoriz(Entity entity, BlockPos center, double radius) {
        double dx = entity.getX() - (center.getX() + 0.5D);
        double dz = entity.getZ() - (center.getZ() + 0.5D);
        return dx * dx + dz * dz <= radius * radius;
    }

    // ------------------------------------------------------------------
    //  内部工具方法（按玩家就近独立同步多场地状态）
    // ------------------------------------------------------------------

    private static void syncToPlayer(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        EncounterState selected = selectEncounterForPlayer(level, player);
        PacketDistributor.sendToPlayer(player, buildPayload(level, selected));
    }

    private static void syncDimensionPlayers(ServerLevel level) {
        if (level.players().isEmpty()) return;
        // 同一次同步中，同一个场地的不可变负载可复用，收件人与发送次数不变。
        EncounterState prior = null;
        ArenaEncounterSyncPayload payload = null;
        for (ServerPlayer sp : level.players()) {
            EncounterState selected = selectEncounterForPlayer(level, sp);
            if (payload == null || selected != prior) {
                payload = buildPayload(level, selected);
                prior = selected;
            }
            PacketDistributor.sendToPlayer(sp, payload);
        }
    }

    private static void syncAllDimensions(MinecraftServer server) {
        for (ServerLevel lvl : server.getAllLevels()) {
            syncDimensionPlayers(lvl);
        }
    }

    @Nullable
    private static EncounterState selectEncounterForPlayer(ServerLevel level, ServerPlayer player) {
        Map<BlockPos, EncounterState> map = ACTIVE_ENCOUNTERS.get(level.dimension());
        if (map == null || map.isEmpty()) return null;

        UUID uid = player.getUUID();
        EncounterState nearbyCutscene = null, trapped = null, nearestBarrier = null;
        double bestCutsceneSq = 64.0D * 64.0D;
        double bestBarrierSq = BARRIER_SYNC_RANGE_SQ;
        // 保持原优先级：本人过场 > 最近过场 > 首个受困场地 > 最近屏障。等距仍取后者。
        for (EncounterState s : map.values()) {
            boolean cutscene = s.phase == Phase.INTRO_CUTSCENE || s.phase == Phase.OUTRO_CUTSCENE;
            if (cutscene && uid.equals(s.actorPlayerUuid)) return s;
            if (trapped == null && s.trappedPlayers.contains(uid)) trapped = s;
            boolean barrier = s.barrierActive || s.barrierDissolving;
            if (!cutscene && !barrier) continue;
            double dSq = playerHorizDistSq(player, s.arenaCenter);
            if (cutscene && dSq <= bestCutsceneSq) {
                bestCutsceneSq = dSq;
                nearbyCutscene = s;
            }
            if (barrier && dSq <= bestBarrierSq) {
                bestBarrierSq = dSq;
                nearestBarrier = s;
            }
        }
        if (nearbyCutscene != null) return nearbyCutscene;
        return trapped != null ? trapped : nearestBarrier;
    }

    private static double playerHorizDistSq(ServerPlayer player, BlockPos center) {
        double dx = player.getX() - (center.getX() + 0.5D);
        double dz = player.getZ() - (center.getZ() + 0.5D);
        return dx * dx + dz * dz;
    }

    private static ArenaEncounterSyncPayload buildPayload(ServerLevel level, @Nullable EncounterState state) {
        TwilightDawnSavedData dawnData = TwilightDawnSavedData.get(level);
        boolean dawnRestored = dawnData.isDawnRestored();
        long dayTime = Math.floorMod(level.getServer().overworld().getDayTime(), 24000L);

        if (state == null) {
            return new ArenaEncounterSyncPayload(
                    CUTSCENE_NONE, 0, -1, -1,
                    0, 0, 0,
                    false, false, 0.0F,
                    dawnRestored, dayTime
            );
        }

        int cutsceneType = switch (state.phase) {
            case INTRO_CUTSCENE -> CUTSCENE_INTRO;
            case OUTRO_CUTSCENE -> CUTSCENE_OUTRO;
            case FIGHTING, WIPE_DISSOLVING, POST_DEATH_SEALED -> CUTSCENE_NONE;
        };
        if (state.cutsceneSunriseActive) {
            dayTime = state.cutsceneTwilightTime;
        }

        return new ArenaEncounterSyncPayload(
                cutsceneType,
                state.cutsceneTick,
                state.actorPlayerId,
                state.bossEntityId,
                state.arenaCenter.getX(),
                state.arenaCenter.getY(),
                state.arenaCenter.getZ(),
                state.barrierActive,
                state.barrierDissolving,
                state.barrierProgress,
                dawnRestored,
                dayTime
        );
    }

    private static void broadcastCutsceneVfx(ServerLevel level, int sourceId, VfxKind kind, Vec3 pos,
                                             float yaw, float pitch, float scale, int color, int durationTicks) {
        BossVfxPayload payload = BossVfxPayload.of(sourceId, kind, pos, yaw, pitch, scale, color, durationTicks);
        for (ServerPlayer sp : level.players()) {
            if (sp.distanceToSqr(pos) <= 128.0D * 128.0D) {
                PacketDistributor.sendToPlayer(sp, payload);
            }
        }
    }

    private static boolean isTrappable(ServerPlayer sp) {
        return !sp.isCreative() && !sp.isSpectator();
    }

    private static boolean isInsideArenaHoriz(ServerPlayer sp, BlockPos center, double radius) {
        double dx = sp.getX() - (center.getX() + 0.5D);
        double dz = sp.getZ() - (center.getZ() + 0.5D);
        return dx * dx + dz * dz <= radius * radius;
    }

    private static boolean isInsideBarrierHeight(ServerPlayer sp, BlockPos center) {
        double y = sp.getY();
        return y >= center.getY() + BARRIER_MIN_Y_OFFSET && y <= center.getY() + BARRIER_MAX_Y_OFFSET;
    }

    private static void teleportSmooth(ServerPlayer player, ServerLevel level,
                                       double x, double y, double z, float yaw, float pitch) {
        player.teleportTo(level, x, y, z, yaw, pitch);
    }

    @Nullable
    private static ServerPlayer findPlayer(ServerLevel level, @Nullable UUID uuid) {
        if (uuid == null) return null;
        ServerPlayer sp = level.getServer().getPlayerList().getPlayer(uuid);
        return (sp != null && sp.level() == level) ? sp : null;
    }

    @Nullable
    private static DawnCoreEntity findCore(ServerLevel level, @Nullable UUID uuid) {
        if (uuid == null) return null;
        Entity e = level.getEntity(uuid);
        return e instanceof DawnCoreEntity core && !core.isRemoved() ? core : null;
    }

    @Nullable
    private static JicangguiEntity findBoss(ServerLevel level, @Nullable UUID uuid) {
        if (uuid == null) return null;
        Entity e = level.getEntity(uuid);
        return e instanceof JicangguiEntity boss && !boss.isRemoved() ? boss : null;
    }
}

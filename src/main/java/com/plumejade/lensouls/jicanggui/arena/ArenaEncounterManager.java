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

    public static final int INTRO_DURATION_TICKS = 168;
    public static final int OUTRO_DURATION_TICKS = 160;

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

    public enum Phase {
        INTRO_CUTSCENE,
        FIGHTING,
        POST_DEATH_SEALED,
        OUTRO_CUTSCENE
    }

    public static final class EncounterState {
        Phase phase;
        BlockPos arenaCenter;
        int cutsceneTick;
        @Nullable UUID actorPlayerUuid;
        int actorPlayerId = -1;
        @Nullable UUID bossUuid;
        int bossEntityId = -1;
        @Nullable UUID coreUuid;
        boolean barrierActive;
        float barrierProgress;
        final Set<UUID> trappedPlayers = new HashSet<>();
        int emptyArenaTicks;
        int bossMissingTicks;
        boolean pendingReloadCleanup;
        Vec3 outroCoreOrigin = Vec3.ZERO;
        Vec3 outroActorPos = Vec3.ZERO;
        long cutsceneTwilightTime = TwilightDawnSavedData.DEFAULT_TWILIGHT_TIME;
        boolean cutsceneSunriseActive;

        EncounterState(Phase phase, BlockPos arenaCenter) {
            this.phase = phase;
            this.arenaCenter = arenaCenter.immutable();
        }
    }

    private static final Map<ResourceKey<Level>, EncounterState> ACTIVE_ENCOUNTERS = new HashMap<>();
    /** 记录已完成读档还原的维度，避免重复读取 SavedData。 */
    private static final Set<ResourceKey<Level>> RESTORED_DIMS = new HashSet<>();
    /** 战后演出中途大退且黎明尚未重燃时，待区块加载后恢复战后朝之核的延迟中心队列。 */
    private static final Map<ResourceKey<Level>, BlockPos> PENDING_OUTRO_RECOVERY = new HashMap<>();

    private ArenaEncounterManager() {
    }

    // ------------------------------------------------------------------
    //  朝之核右键交互入口
    // ------------------------------------------------------------------

    public static void onDawnCoreInteract(DawnCoreEntity core, ServerPlayer player) {
        if (!(core.level() instanceof ServerLevel level)) return;
        ensureRestored(level);
        ResourceKey<Level> dim = level.dimension();
        EncounterState existing = ACTIVE_ENCOUNTERS.get(dim);
        int mode = core.getMode();
        if (existing != null) {
            // 季沧癸死后处于 POST_DEATH_SEALED（结界维持封印态），允许再次交互战后朝之核开启第二段演出并同步解除结界
            if (existing.phase == Phase.POST_DEATH_SEALED && mode == DawnCoreEntity.MODE_POST_DEATH) {
                BlockPos center = existing.arenaCenter;
                startOutroCutscene(level, core, player, center);
            }
            return;
        }

        BlockPos center = resolveArenaCenter(core);
        if (mode == DawnCoreEntity.MODE_IDLE_CENTER) {
            // 防护：若场内已有存活季沧癸（例如老存档残留），直接重绑战斗与结界并移除多余待机核，绝不叠刷第二个 Boss
            JicangguiEntity aliveBoss = findArenaBoss(level, center);
            if (aliveBoss != null) {
                rebindFightingEncounter(level, center, aliveBoss);
                return;
            }
            startIntroCutscene(level, core, player, center);
        } else if (mode == DawnCoreEntity.MODE_POST_DEATH) {
            startOutroCutscene(level, core, player, center);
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
            if (isTrappable(sp) && isInsideArenaHoriz(sp, center, INITIAL_TRAP_RADIUS) && isInsideBarrierHeight(sp, center)) {
                state.trappedPlayers.add(sp.getUUID());
            }
        }
        if (isTrappable(actor)) {
            state.trappedPlayers.add(actor.getUUID());
        }

        core.setArenaCenter(center);
        core.setPos(center.getX() + 0.5D, center.getY() + FiveFingerArenaLayout.DAWN_CORE_Y_OFFSET, center.getZ() + 0.5D);
        core.setPulse(1.4F);
        core.setCorruption(0.0F);

        ACTIVE_ENCOUNTERS.put(level.dimension(), state);
        persistState(level, state);
        broadcastState(level, state);
    }

    private static void startOutroCutscene(ServerLevel level, DawnCoreEntity core, ServerPlayer actor, BlockPos center) {
        EncounterState state = new EncounterState(Phase.OUTRO_CUTSCENE, center);
        state.cutsceneTick = 0;
        state.actorPlayerUuid = actor.getUUID();
        state.actorPlayerId = actor.getId();
        state.coreUuid = core.getUUID();
        // 交互战后朝之核后，结界在第二段演出中随朝之核破空飞升同步消融解除（0..40t 维持满态，40..92t 烟雾消散）
        state.barrierActive = false;
        state.barrierProgress = 1.0F;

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

        ACTIVE_ENCOUNTERS.put(level.dimension(), state);
        persistState(level, state);
        broadcastState(level, state);
    }

    // ------------------------------------------------------------------
    //  服务端主 Tick 驱动
    // ------------------------------------------------------------------

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();

        // 0. 延迟处理战后演出中途大退的朝之核防软锁恢复 + 孤立/老存档季沧癸自动重绑结界
        for (ServerLevel level : server.getAllLevels()) {
            ensureRestored(level);
            ResourceKey<Level> dim = level.dimension();
            BlockPos outroRecoverCenter = PENDING_OUTRO_RECOVERY.get(dim);
            if (outroRecoverCenter != null && level.isLoaded(outroRecoverCenter)) {
                PENDING_OUTRO_RECOVERY.remove(dim);
                recoverInterruptedOutro(level, outroRecoverCenter);
            }
            if (server.getTickCount() % 20 == 0
                    && !ACTIVE_ENCOUNTERS.containsKey(dim)
                    && !level.players().isEmpty()) {
                tryAutoRebindOrphanArenaBoss(level);
            }
        }

        // 1. 驱动所有维度活跃的五指悬庭遭遇/演出
        if (!ACTIVE_ENCOUNTERS.isEmpty()) {
            List<ResourceKey<Level>> dims = new ArrayList<>(ACTIVE_ENCOUNTERS.keySet());
            for (ResourceKey<Level> dim : dims) {
                ServerLevel level = server.getLevel(dim);
                EncounterState state = ACTIVE_ENCOUNTERS.get(dim);
                if (level == null || state == null) {
                    ACTIVE_ENCOUNTERS.remove(dim);
                    continue;
                }
                switch (state.phase) {
                    case INTRO_CUTSCENE -> tickIntroCutscene(level, state);
                    case FIGHTING -> tickFighting(level, state);
                    case POST_DEATH_SEALED -> tickPostDeathSealed(level, state);
                    case OUTRO_CUTSCENE -> tickOutroCutscene(level, state);
                }
            }
        }

        // 2. 驱动暮色森林黎明重燃后的正常昼夜推进（每 tick +1，每 40 tick 同步给同维客户端）
        for (ServerLevel level : server.getAllLevels()) {
            if (!TwilightDawnSavedData.isTwilightForest(level)) continue;
            EncounterState active = ACTIVE_ENCOUNTERS.get(level.dimension());
            if (active != null && active.cutsceneSunriseActive) {
                continue; // OUTRO 日出演出期间由演出状态机权威推进
            }
            TwilightDawnSavedData data = TwilightDawnSavedData.get(level);
            if (data.isDawnRestored()) {
                if (level.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)) {
                    data.advanceOneTick(level);
                } else {
                    TwilightDawnSavedData.syncCacheFrom(level);
                }
                if (server.getTickCount() % 40 == 0 && !level.players().isEmpty()) {
                    broadcastState(level, active);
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
            // 168t：退出演出，正式开战！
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
            state.barrierProgress = 1.0F;
            state.emptyArenaTicks = 0;
            state.bossMissingTicks = 0;
            persistState(level, state);
            broadcastState(level, state);
            return;
        }

        broadcastState(level, state);
        state.cutsceneTick++;
    }

    private static void tickFighting(ServerLevel level, EncounterState state) {
        BlockPos c = state.arenaCenter;
        double cx = c.getX() + 0.5D;
        double cz = c.getZ() + 0.5D;

        // 0. 读档还原后的首次区块加载收尾：清理任何残留待机/举起态光核，并确保季沧癸已解除演出锁定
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
                state.bossEntityId = loadedBoss.getId();
                state.pendingReloadCleanup = false;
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

        // 2. 每 20 tick 检查 Boss 存续与全员团灭自动重置（严格区分「区块未加载/大退离线」与「真正死亡团灭」）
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
                    state.barrierActive = false;
                    state.barrierProgress = 0.0F;
                    ACTIVE_ENCOUNTERS.remove(level.dimension());
                    clearPersistedState(level);
                    broadcastState(level, null);
                }
                return;
            }
            state.bossMissingTicks = 0;

            boolean anyAliveChallenger = false;
            boolean anyTrackedPlayerOnline = false;
            for (UUID uid : state.trappedPlayers) {
                ServerPlayer sp = level.getServer().getPlayerList().getPlayer(uid);
                if (sp != null) {
                    anyTrackedPlayerOnline = true;
                    if (sp.level() == level && sp.isAlive() && !sp.isSpectator()) {
                        anyAliveChallenger = true;
                        break;
                    }
                }
            }
            if (!anyAliveChallenger) {
                for (ServerPlayer sp : level.players()) {
                    if (sp.isAlive() && !sp.isSpectator()
                            && isInsideArenaHoriz(sp, c, BARRIER_RADIUS)
                            && isInsideBarrierHeight(sp, c)) {
                        anyAliveChallenger = true;
                        break;
                    }
                }
            }

            if (anyAliveChallenger) {
                state.emptyArenaTicks = 0;
            } else if (!anyTrackedPlayerOnline && level.players().isEmpty()) {
                // 全员离线（大退/无人在线）：暂停团灭计时，完整保留季沧癸与结界待重连恢复！
                state.emptyArenaTicks = 0;
            } else if (!anyTrackedPlayerOnline) {
                // 仅在记录的受困玩家已离线但同维有其他玩家在场外时也不误重置
                state.emptyArenaTicks = 0;
            } else {
                // 受困玩家仍在线但全部已死亡/复活出场外：3 秒后干净团灭重置（先清 Boss 再刷朝之核）
                state.emptyArenaTicks += 20;
                if (state.emptyArenaTicks >= 60) {
                    performWipeReset(level, state, boss);
                }
            }
        }
    }

    private static void performWipeReset(ServerLevel level, EncounterState state, @Nullable JicangguiEntity boss) {
        BlockPos center = state.arenaCenter;
        if (boss != null && !boss.isRemoved()) {
            boss.discard();
        }
        // 兜底清除场内全部归属本广场的季沧癸，确保光核重置时绝不残留活体季沧癸
        for (JicangguiEntity extra : findAllArenaBosses(level, center)) {
            if (!extra.isRemoved()) {
                extra.discard();
            }
        }
        ACTIVE_ENCOUNTERS.remove(level.dimension());
        clearPersistedState(level);
        FiveFingerArenaLayout.spawnCenterDawnCore(level, center);
        broadcastState(level, null);

        Component msg = Component.translatable("message.lensouls.arena.reset");
        for (ServerPlayer sp : level.players()) {
            sp.sendSystemMessage(msg);
        }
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
        }

        if (tick == 96) {
            // 镜 3 起点（96t）：苍穹金光爆散，永久持久化黎明重燃，随后太阳继续从地平线升向正东黄金仰角！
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

            TwilightDawnSavedData data = TwilightDawnSavedData.get(level);
            data.setTwilightDayTime(level, 23650L);
            data.setDawnRestored(level, true);

            Component restoredMsg = Component.translatable("message.lensouls.twilight_dawn.restored");
            if (TwilightDawnSavedData.isTwilightForest(level)) {
                for (ServerPlayer sp : level.getServer().getPlayerList().getPlayers()) {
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
            TwilightDawnSavedData.get(level).setTwilightDayTime(level, sunTime);
        } else if (tick == 133) {
            state.cutsceneSunriseActive = false;
            state.cutsceneTwilightTime = 650L;
            TwilightDawnSavedData.setCutsceneSunrise(level, false, 650L);
            TwilightDawnSavedData.get(level).setTwilightDayTime(level, 650L);
        }

        if (tick >= OUTRO_DURATION_TICKS) {
            ACTIVE_ENCOUNTERS.remove(level.dimension());
            clearPersistedState(level);
            broadcastState(level, null);
            return;
        }

        broadcastState(level, state);
        state.cutsceneTick++;
    }

    // ------------------------------------------------------------------
    //  事件拦截（演出无敌 / 结界防传送逃离 / Boss 死亡刷战后核 / 同步）
    // ------------------------------------------------------------------

    @SubscribeEvent
    public static void onLivingIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ServerLevel level = player.serverLevel();
        EncounterState state = ACTIVE_ENCOUNTERS.get(level.dimension());
        if (state == null) return;
        if (state.phase == Phase.INTRO_CUTSCENE || state.phase == Phase.OUTRO_CUTSCENE) {
            if (player.getUUID().equals(state.actorPlayerUuid)
                    || isInsideArenaHoriz(player, state.arenaCenter, 64.0D)) {
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public static void onEntityTeleport(EntityTeleportEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!isTrappable(player)) return;
        ServerLevel level = player.serverLevel();
        EncounterState state = ACTIVE_ENCOUNTERS.get(level.dimension());
        if (state == null || (state.phase != Phase.FIGHTING && state.phase != Phase.POST_DEATH_SEALED) || !state.barrierActive) return;
        if (!state.trappedPlayers.contains(player.getUUID())) return;

        BlockPos c = state.arenaCenter;
        double dx = event.getTargetX() - (c.getX() + 0.5D);
        double dz = event.getTargetZ() - (c.getZ() + 0.5D);
        double targetHoriz = Math.hypot(dx, dz);
        if (targetHoriz > BARRIER_KEEP_RADIUS || event.getTargetY() > c.getY() + BARRIER_CLAMP_Y_TRIGGER) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof JicangguiEntity boss)) return;
        if (!(boss.level() instanceof ServerLevel level)) return;
        ensureRestored(level);

        EncounterState state = ACTIVE_ENCOUNTERS.get(level.dimension());
        BlockPos center = null;
        Set<UUID> keepTrapped = new HashSet<>();
        if (state != null && (boss.getUUID().equals(state.bossUuid)
                || (boss.getArenaCenter() != null && boss.getArenaCenter().equals(state.arenaCenter)))) {
            center = state.arenaCenter;
            keepTrapped.addAll(state.trappedPlayers);
        } else if (boss.getArenaCenter() != null) {
            center = boss.getArenaCenter();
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

        ACTIVE_ENCOUNTERS.put(level.dimension(), sealed);
        persistState(level, sealed);
        broadcastState(level, sealed);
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
            if (TwilightDawnSavedData.isTwilightForest(level)) {
                TwilightDawnSavedData.syncCacheFrom(level);
            }
            ensureRestored(level);
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        ACTIVE_ENCOUNTERS.clear();
        RESTORED_DIMS.clear();
        PENDING_OUTRO_RECOVERY.clear();
        TwilightDawnSavedData.clearServerCache();
    }

    // ------------------------------------------------------------------
    //  调试命令辅助入口
    // ------------------------------------------------------------------

    /** `/lensouls arena dawn <true|false>`：手动切换当前维度（若在主世界则顺带同步暮色维度）黎明重燃状态。 */
    public static void setDawnRestored(ServerLevel level, boolean restored) {
        TwilightDawnSavedData data = TwilightDawnSavedData.get(level);
        if (restored) {
            data.setTwilightDayTime(level, 600L);
        } else {
            data.setTwilightDayTime(level, TwilightDawnSavedData.DEFAULT_TWILIGHT_TIME);
        }
        data.setDawnRestored(level, restored);
        TwilightDawnSavedData.setCutsceneSunrise(level, false, data.getTwilightDayTime());
        broadcastState(level, ACTIVE_ENCOUNTERS.get(level.dimension()));
    }

    /** `/lensouls arena reset`：强制重置当前维度活跃结界与演出，并归位朝之核。 */
    public static boolean resetDimension(ServerLevel level, BlockPos fallbackCenter) {
        ensureRestored(level);
        EncounterState state = ACTIVE_ENCOUNTERS.remove(level.dimension());
        PENDING_OUTRO_RECOVERY.remove(level.dimension());
        clearPersistedState(level);
        TwilightDawnSavedData.setCutsceneSunrise(level, false, TwilightDawnSavedData.DEFAULT_TWILIGHT_TIME);
        if (state != null) {
            JicangguiEntity boss = findBoss(level, state.bossUuid);
            if (boss != null && !boss.isRemoved()) {
                boss.discard();
            }
            for (JicangguiEntity extra : findAllArenaBosses(level, state.arenaCenter)) {
                if (!extra.isRemoved()) {
                    extra.discard();
                }
            }
            DawnCoreEntity core = findCore(level, state.coreUuid);
            if (core != null && !core.isRemoved()) {
                core.discard();
            }
            FiveFingerArenaLayout.spawnCenterDawnCore(level, state.arenaCenter);
            broadcastState(level, null);
            return true;
        }
        // 若没有活跃遭遇，尝试在最近锚点或玩家当前位置归位朝之核并清空客户端残留状态
        ArenaAnchorSavedData anchors = ArenaAnchorSavedData.get(level);
        BlockPos center = anchors.getAnchors().isEmpty() ? fallbackCenter : anchors.getAnchors().get(0);
        for (JicangguiEntity extra : findAllArenaBosses(level, center)) {
            if (!extra.isRemoved()) {
                extra.discard();
            }
        }
        FiveFingerArenaLayout.spawnCenterDawnCore(level, center);
        broadcastState(level, null);
        return false;
    }

    // ------------------------------------------------------------------
    //  大退重进持久化还原与防状态撕裂自愈逻辑
    // ------------------------------------------------------------------

    private static void persistState(ServerLevel level, EncounterState state) {
        ArenaEncounterSavedData.get(level).saveFrom(state);
    }

    private static void clearPersistedState(ServerLevel level) {
        ArenaEncounterSavedData.get(level).clear();
    }

    /** 维度加载或首次交互/登录时从磁盘恢复进行中的战斗、结界或未完成演出。 */
    private static void ensureRestored(ServerLevel level) {
        ResourceKey<Level> dim = level.dimension();
        if (!RESTORED_DIMS.add(dim)) return;

        ArenaEncounterSavedData data = ArenaEncounterSavedData.get(level);
        if (!data.isActive()) return;

        BlockPos center = data.getArenaCenter();
        Phase savedPhase = data.getPhase();
        if (savedPhase == Phase.FIGHTING) {
            EncounterState restored = new EncounterState(Phase.FIGHTING, center);
            restored.bossUuid = data.getBossUuid();
            restored.barrierActive = true;
            restored.barrierProgress = 1.0F;
            restored.trappedPlayers.addAll(data.getTrappedPlayers());
            restored.pendingReloadCleanup = true;
            ACTIVE_ENCOUNTERS.put(dim, restored);
        } else if (savedPhase == Phase.POST_DEATH_SEALED) {
            EncounterState sealed = new EncounterState(Phase.POST_DEATH_SEALED, center);
            sealed.coreUuid = data.getCoreUuid();
            sealed.barrierActive = true;
            sealed.barrierProgress = 1.0F;
            sealed.trappedPlayers.addAll(data.getTrappedPlayers());
            ACTIVE_ENCOUNTERS.put(dim, sealed);
        } else if (savedPhase == Phase.INTRO_CUTSCENE) {
            if (data.getBossUuid() != null) {
                // 开战演出中段大退且季沧癸已刷出：无缝转为战斗态并立起结界、清理残留光核
                EncounterState promoted = new EncounterState(Phase.FIGHTING, center);
                promoted.bossUuid = data.getBossUuid();
                promoted.barrierActive = true;
                promoted.barrierProgress = 1.0F;
                promoted.trappedPlayers.addAll(data.getTrappedPlayers());
                promoted.pendingReloadCleanup = true;
                ACTIVE_ENCOUNTERS.put(dim, promoted);
                data.saveFrom(promoted);
            } else {
                // 0..26t 季沧癸尚未刷出即大退：直接取消演出，保留干净待交互态朝之核
                data.clear();
            }
        } else if (savedPhase == Phase.OUTRO_CUTSCENE) {
            if (!TwilightDawnSavedData.get(level).isDawnRestored()) {
                PENDING_OUTRO_RECOVERY.put(dim, center);
            }
            data.clear();
        }
    }

    private static void recoverInterruptedOutro(ServerLevel level, BlockPos center) {
        // 清理升空半途卡住的朝之核并补发战后朝之核，避免玩家永远无法重燃黎明
        AABB box = new AABB(
                center.getX() - 32.0D, center.getY() - 8.0D, center.getZ() - 32.0D,
                center.getX() + 32.0D, center.getY() + 80.0D, center.getZ() + 32.0D);
        boolean hasPostDeath = false;
        for (DawnCoreEntity core : level.getEntitiesOfClass(DawnCoreEntity.class, box)) {
            if (core.getMode() == DawnCoreEntity.MODE_POST_DEATH) {
                hasPostDeath = true;
            } else if (core.getMode() == DawnCoreEntity.MODE_ASCENDING) {
                core.discard();
            }
        }
        if (!hasPostDeath && !TwilightDawnSavedData.get(level).isDawnRestored()) {
            DawnCoreEntity postCore = JicangguiEntities.DAWN_CORE.get().create(level);
            if (postCore != null) {
                postCore.moveTo(center.getX() + 0.5D,
                        center.getY() + FiveFingerArenaLayout.DAWN_CORE_Y_OFFSET,
                        center.getZ() + 0.5D, 0.0F, 0.0F);
                postCore.setMode(DawnCoreEntity.MODE_POST_DEATH);
                postCore.setArenaCenter(center);
                postCore.setPulse(1.2F);
                level.addFreshEntity(postCore);
            }
        }
    }

    private static void attachRejoiningPlayerIfInsideArena(ServerLevel level, ServerPlayer player) {
        EncounterState state = ACTIVE_ENCOUNTERS.get(level.dimension());
        if (state == null || (state.phase != Phase.FIGHTING && state.phase != Phase.POST_DEATH_SEALED)) return;
        if (isTrappable(player)
                && isInsideArenaHoriz(player, state.arenaCenter, BARRIER_RADIUS)
                && isInsideBarrierHeight(player, state.arenaCenter)) {
            if (state.trappedPlayers.add(player.getUUID())) {
                persistState(level, state);
            }
            state.emptyArenaTicks = 0;
        }
    }

    /**
     * 自愈兜底：若读档后场内存在存活的五指悬庭季沧癸（兼容旧存档尚未写入 SavedData / Boss ArenaCenter 的情况），
     * 自动恢复单向结界并移除场中错误重置的待机/举起态朝之核。
     */
    private static void tryAutoRebindOrphanArenaBoss(ServerLevel level) {
        for (ServerPlayer sp : level.players()) {
            AABB near = sp.getBoundingBox().inflate(BARRIER_RADIUS + 28.0D, 48.0D, BARRIER_RADIUS + 28.0D);
            List<JicangguiEntity> bosses = level.getEntitiesOfClass(
                    JicangguiEntity.class, near, e -> e.isAlive() && !e.isRemoved());
            for (JicangguiEntity boss : bosses) {
                BlockPos center = boss.getArenaCenter();
                if (center == null) {
                    BlockPos anchor = ArenaAnchorTracker.findNearestAnchor(level, boss.blockPosition());
                    if (anchor != null && isInsideArenaHoriz(boss, anchor, BARRIER_RADIUS + 4.0D)) {
                        center = anchor;
                    }
                }
                if (center != null) {
                    rebindFightingEncounter(level, center, boss);
                    return;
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
        state.barrierProgress = 1.0F;
        for (ServerPlayer sp : level.players()) {
            if (isTrappable(sp) && isInsideArenaHoriz(sp, center, BARRIER_RADIUS) && isInsideBarrierHeight(sp, center)) {
                state.trappedPlayers.add(sp.getUUID());
            }
        }
        ACTIVE_ENCOUNTERS.put(level.dimension(), state);
        persistState(level, state);
        broadcastState(level, state);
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
                b -> !b.isRemoved() && (b.getArenaCenter() == null || center.equals(b.getArenaCenter())));
    }

    private static boolean isInsideArenaHoriz(Entity entity, BlockPos center, double radius) {
        double dx = entity.getX() - (center.getX() + 0.5D);
        double dz = entity.getZ() - (center.getZ() + 0.5D);
        return dx * dx + dz * dz <= radius * radius;
    }

    // ------------------------------------------------------------------
    //  内部工具方法
    // ------------------------------------------------------------------

    private static void syncToPlayer(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        EncounterState state = ACTIVE_ENCOUNTERS.get(level.dimension());
        PacketDistributor.sendToPlayer(player, buildPayload(level, state));
    }

    private static void broadcastState(ServerLevel level, @Nullable EncounterState state) {
        if (level.players().isEmpty()) return;
        ArenaEncounterSyncPayload payload = buildPayload(level, state);
        for (ServerPlayer sp : level.players()) {
            PacketDistributor.sendToPlayer(sp, payload);
        }
    }

    private static ArenaEncounterSyncPayload buildPayload(ServerLevel level, @Nullable EncounterState state) {
        TwilightDawnSavedData dawnData = TwilightDawnSavedData.get(level);
        boolean dawnRestored = dawnData.isDawnRestored();
        long dayTime = dawnData.getTwilightDayTime();

        if (state == null) {
            return new ArenaEncounterSyncPayload(
                    CUTSCENE_NONE, 0, -1, -1,
                    0, 0, 0,
                    false, 0.0F,
                    dawnRestored, dayTime
            );
        }

        int cutsceneType = switch (state.phase) {
            case INTRO_CUTSCENE -> CUTSCENE_INTRO;
            case OUTRO_CUTSCENE -> CUTSCENE_OUTRO;
            case FIGHTING, POST_DEATH_SEALED -> CUTSCENE_NONE;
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

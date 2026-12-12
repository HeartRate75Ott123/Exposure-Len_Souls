package com.plumejade.lensouls.jicanggui.client.arena;

import com.plumejade.lensouls.jicanggui.arena.ArenaEncounterManager;
import com.plumejade.lensouls.jicanggui.arena.FiveFingerArenaLayout;
import com.plumejade.lensouls.jicanggui.arena.TwilightDawnSavedData;
import com.plumejade.lensouls.jicanggui.client.vfx.GeoAfterimageManager;
import com.plumejade.lensouls.jicanggui.client.vfx.PhotonVfxBridge;
import com.plumejade.lensouls.jicanggui.entity.DawnCoreEntity;
import com.plumejade.lensouls.jicanggui.network.ArenaEncounterSyncPayload;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import javax.annotation.Nullable;

/**
 * 客户端五指悬庭电影演出相机曲线、120fps 玩家闪身轨迹与柔顺残影采样、朝之核魔化同步、结界因果过渡与暮色黎明时间同步中心。
 * <p>
 * 相机与演出角色轨迹均采用<b>单调高帧率墙钟计时器</b>（{@code System.nanoTime()}）连续推进，
 * 彻底根治过场镜头颤动、玩家 20 TPS 瞬移顿挫以及残影生硬盖章感。
 */
@OnlyIn(Dist.CLIENT)
public final class ArenaCutsceneClient {

    public record CameraFrame(Vec3 pos, float yaw, float pitch) {
    }

    /** 两段演出交还玩家视角时的统一俯仰角（与服务端结束锁定值一致，消除切回抬头跳变）。 */
    private static final float END_PITCH = -4.0F;
    private static final float INTRO_SHOT4_START_TICK = 104.0F;
    private static final float INTRO_RETURN_START_TICK = 152.0F;
    private static final float INTRO_SHOT4_DURATION = INTRO_RETURN_START_TICK - INTRO_SHOT4_START_TICK;
    private static final float INTRO_RETURN_DURATION = ArenaEncounterManager.INTRO_DURATION_TICKS - INTRO_RETURN_START_TICK;
    private static final float OUTRO_RETURN_START_TICK = 132.0F;
    /** 演出 1 镜 4 宏大弧线拉远抬升并在末段自然收弧的三次贝塞尔控制点（相对广场中心 c）。 */
    private static final Vec3 INTRO_SHOT4_Q0 = new Vec3(1.56D, 4.20D, 11.09D);
    private static final Vec3 INTRO_SHOT4_Q1 = new Vec3(11.60D, 11.40D, 14.50D);
    private static final Vec3 INTRO_SHOT4_Q2 = new Vec3(22.60D, 24.40D, 21.80D);
    private static final Vec3 INTRO_SHOT4_Q3 = new Vec3(13.80D, 17.80D, 27.00D);
    /** 镜 4 末段与镜 5 起点的 C¹ 速度衔接参数：u4'(1) = 1.05，u5'(0) = 1.40。 */
    private static final double INTRO_SHOT4_END_SLOPE = 1.05D;
    private static final double INTRO_SHOT5_START_SLOPE = 1.40D;
    /** 收尾镜头进入此距离起开始模板点阵溶解；到达 FADE_NEAR_DIST 前完全溶解完毕防穿头骨。 */
    private static final double INTRO_FADE_FAR_DIST = 4.00D;
    private static final double OUTRO_FADE_FAR_DIST = 3.50D;
    private static final double FADE_NEAR_DIST = 0.65D;
    /** 极端驱动不支持模板缓冲时的安全硬隐藏兜底距离。 */
    private static final double FALLBACK_HARD_HIDE_DIST = 1.35D;

    private static int cutsceneType = ArenaEncounterManager.CUTSCENE_NONE;
    private static int serverCutsceneTick = 0;
    /** 客户端单调推进的连续演出帧（仅在演出切换时重置，偏差 > 6t 时温和追赶，绝不倒退抽搐）。 */
    private static float renderCutsceneTick = 0.0F;
    private static long lastFrameNanos = 0L;

    private static int actorPlayerId = -1;
    private static int bossEntityId = -1;
    private static BlockPos arenaCenter = BlockPos.ZERO;
    private static boolean barrierActive = false;
    private static boolean barrierDissolving = false;
    private static float targetBarrierProgress = 0.0F;
    private static float smoothBarrierProgress = 0.0F;
    private static boolean dawnRestored = false;
    private static long twilightDayTime = TwilightDawnSavedData.DEFAULT_TWILIGHT_TIME;
    private static long prevTwilightDayTime = TwilightDawnSavedData.DEFAULT_TWILIGHT_TIME;

    private static int cutsceneWatchdogTicks = 0;
    private static Vec3 outroFocusPos = null;
    /** 演出开始前记录玩家原始视角模式（第一人称 / 第三人称背面 / 正面），退出时原样恢复。 */
    @Nullable
    private static CameraType savedCameraType = null;

    // 玩家闪身残影与风尘高帧率一次性采样状态（每次 INTRO 演出自动重置）
    @Nullable
    private static Vec3 lastDodgeGhostPos = null;
    private static boolean dodgeLaunchWhooshFired = false;
    private static boolean dodgeLandWhooshFired = false;

    // 结界边界被血浪点燃时的两波交错 Photon 血焰柱触发标记
    private static boolean perimeterIgniteWave1Fired = false;
    private static boolean perimeterIgniteWave2Fired = false;

    // 季沧癸右手掌心实时骨骼世界坐标缓存（驱动魔化螺旋能量丝带从掌心直涌朝之核）
    @Nullable
    private static Vec3 bossHandAnchorPos = null;
    private static long bossHandAnchorNanos = 0L;

    private ArenaCutsceneClient() {
    }

    public static void handleSync(ArenaEncounterSyncPayload p) {
        int oldType = cutsceneType;
        int oldActorId = actorPlayerId;
        Vec3 oldOutroFocus = outroFocusPos;
        BlockPos oldCenter = arenaCenter;
        boolean wasBarrierActive = barrierActive;
        boolean wasBarrierDissolving = barrierDissolving;
        cutsceneType = p.cutsceneType();
        serverCutsceneTick = p.cutsceneTick();
        actorPlayerId = p.actorPlayerId();
        bossEntityId = p.bossEntityId();
        arenaCenter = new BlockPos(p.centerX(), p.centerY(), p.centerZ());
        barrierActive = p.barrierActive();
        barrierDissolving = p.barrierDissolving();
        targetBarrierProgress = Mth.clamp(p.barrierProgress(), 0.0F, 1.0F);
        boolean centerChanged = !oldCenter.equals(arenaCenter);
        if (!barrierActive && !barrierDissolving && cutsceneType == ArenaEncounterManager.CUTSCENE_NONE) {
            smoothBarrierProgress = 0.0F;
        } else if ((centerChanged || (!wasBarrierActive && !wasBarrierDissolving))
                && cutsceneType == ArenaEncounterManager.CUTSCENE_NONE) {
            // 重连/切维/走近新场地或开始陨落烟雾消散时，结界进度直接与服务端对齐，不从 0 误播升起
            smoothBarrierProgress = targetBarrierProgress;
        }
        dawnRestored = p.dawnRestored();

        prevTwilightDayTime = twilightDayTime;
        twilightDayTime = Math.floorMod(p.twilightDayTime(), 24000L);

        if (cutsceneType != ArenaEncounterManager.CUTSCENE_NONE) {
            cutsceneWatchdogTicks = 60;
            if (oldType != cutsceneType) {
                Minecraft mc = Minecraft.getInstance();
                if (oldType == ArenaEncounterManager.CUTSCENE_NONE && mc.options != null) {
                    savedCameraType = mc.options.getCameraType();
                    mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                }
                // 进入演出瞬间清空原版右键挥手残留，避免先挥手再抬手伸向光核的二次交互动画
                if (mc.player != null && mc.player.getId() == actorPlayerId) {
                    mc.player.swinging = false;
                    mc.player.swingTime = 0;
                    mc.player.attackAnim = 0.0F;
                    mc.player.oAttackAnim = 0.0F;
                }
                renderCutsceneTick = serverCutsceneTick;
                lastFrameNanos = System.nanoTime();
                smoothBarrierProgress = targetBarrierProgress;
                ArenaActorStencilFade.reset();
                resetIntroTransientFlags();
                if (cutsceneType == ArenaEncounterManager.CUTSCENE_OUTRO) {
                    captureOutroFocus();
                }
            }
        } else {
            cutsceneWatchdogTicks = 0;
            outroFocusPos = null;
            renderCutsceneTick = 0.0F;
            lastFrameNanos = 0L;
            ArenaActorStencilFade.reset();
            resetIntroTransientFlags();
            restoreSavedCameraType();
            // 演出结束瞬间，将触发玩家本地朝向与收尾镜头终点精确对齐（口径 A），消除交还帧抬头跳变
            if (oldType == ArenaEncounterManager.CUTSCENE_INTRO) {
                Minecraft mc = Minecraft.getInstance();
                if (mc.player != null && mc.player.getId() == oldActorId) {
                    lockLocalPlayerLook(mc, 180.0F, END_PITCH);
                }
            } else if (oldType == ArenaEncounterManager.CUTSCENE_OUTRO) {
                Minecraft mc = Minecraft.getInstance();
                if (mc.player != null && mc.player.getId() == oldActorId) {
                    float endYaw = (oldOutroFocus != null && mc.player.getZ() < oldOutroFocus.z) ? 0.0F : 180.0F;
                    lockLocalPlayerLook(mc, endYaw, END_PITCH);
                }
            }
        }
    }

    private static void resetIntroTransientFlags() {
        lastDodgeGhostPos = null;
        dodgeLaunchWhooshFired = false;
        dodgeLandWhooshFired = false;
        perimeterIgniteWave1Fired = false;
        perimeterIgniteWave2Fired = false;
        GeoAfterimageManager.clearPlayerDodge();
    }

    private static void captureOutroFocus() {
        outroFocusPos = new Vec3(arenaCenter.getX() + 0.5D,
                arenaCenter.getY() + FiveFingerArenaLayout.DAWN_CORE_Y_OFFSET, arenaCenter.getZ() + 0.5D);
    }

    /** 渲染线程每帧调用：用单调墙钟无抖动推进演出时间、高帧率角色位置、柔顺残影与边界点燃特效。 */
    private static float advanceMonotonicRenderTick() {
        long now = System.nanoTime();
        float dtSec = (lastFrameNanos == 0L) ? 0.0F : (now - lastFrameNanos) / 1.0E9F;
        lastFrameNanos = now;
        dtSec = Mth.clamp(dtSec, 0.0F, 0.08F);

        Minecraft mc = Minecraft.getInstance();
        if (!mc.isPaused()) {
            float maxTick = (cutsceneType == ArenaEncounterManager.CUTSCENE_INTRO)
                    ? ArenaEncounterManager.INTRO_DURATION_TICKS
                    : ArenaEncounterManager.OUTRO_DURATION_TICKS;
            renderCutsceneTick += dtSec * 20.0F;
            // 仅当客户端明显落后于服务端 (> 6t) 时温和加速追齐；绝不向后硬拉回导致画面抽搐！
            float drift = serverCutsceneTick - renderCutsceneTick;
            if (drift > 6.0F) {
                renderCutsceneTick += Math.min(drift * 0.15F, dtSec * 30.0F);
            } else if (drift < -10.0F) {
                renderCutsceneTick -= dtSec * 12.0F;
            }
            renderCutsceneTick = Mth.clamp(renderCutsceneTick, 0.0F, maxTick);
        }
        return renderCutsceneTick;
    }

    /** 由 {@code JicangguiRenderer} 每帧更新季沧癸右手掌心实时骨骼世界坐标。 */
    public static void updateBossHandAnchor(int entityId, Vec3 worldPos) {
        if (bossEntityId < 0 || entityId == bossEntityId) {
            bossHandAnchorPos = worldPos;
            bossHandAnchorNanos = System.nanoTime();
        }
    }

    /** 获取近期（0.25s 内）更新的季沧癸右手掌心世界坐标；过期时回退至传入参考位。 */
    public static Vec3 getBossHandAnchor(Vec3 fallback) {
        if (bossHandAnchorPos != null && (System.nanoTime() - bossHandAnchorNanos) < 250_000_000L) {
            return bossHandAnchorPos;
        }
        return fallback;
    }

    public static void onClientTick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            reset();
            return;
        }

        if (cutsceneType != ArenaEncounterManager.CUTSCENE_NONE) {
            // 演出主体期锁第三人称背面以展示主角完整动作；第一人称收尾等模板溶解干净后再切回第一人称
            boolean inFirstPersonHandoff = isInFirstPersonHandoff();
            if (mc.options != null) {
                CameraType desired = inFirstPersonHandoff ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK;
                if (mc.options.getCameraType() != desired) {
                    mc.options.setCameraType(desired);
                }
            }
            if (mc.player.getId() == actorPlayerId) {
                lockLocalPlayerLook(mc, resolveActorYaw(mc.player), END_PITCH);
            }
            if (--cutsceneWatchdogTicks <= 0) {
                cutsceneType = ArenaEncounterManager.CUTSCENE_NONE;
                serverCutsceneTick = 0;
                renderCutsceneTick = 0.0F;
                lastFrameNanos = 0L;
                outroFocusPos = null;
                ArenaActorStencilFade.reset();
                resetIntroTransientFlags();
                restoreSavedCameraType();
            }
        } else if (dawnRestored && !mc.isPaused()) {
            prevTwilightDayTime = twilightDayTime;
            twilightDayTime = (twilightDayTime + 1L) % 24000L;
        }
    }

    public static void onMovementInput(MovementInputUpdateEvent event) {
        if (!isCutsceneActive()) return;
        var input = event.getInput();
        input.forwardImpulse = 0.0F;
        input.leftImpulse = 0.0F;
        input.up = false;
        input.down = false;
        input.left = false;
        input.right = false;
        input.jumping = false;
        input.shiftKeyDown = false;
    }

    public static boolean isCutsceneActive() {
        return cutsceneType != ArenaEncounterManager.CUTSCENE_NONE;
    }

    public static int getCutsceneType() {
        return cutsceneType;
    }

    public static int getCutsceneTick() {
        return serverCutsceneTick;
    }

    public static boolean isCutsceneActor(@Nullable Entity entity) {
        return isCutsceneActive() && entity != null && entity.getId() == actorPlayerId;
    }

    /** 玩家在触核阶段（INTRO 0..44t / OUTRO 0..44t）右臂平滑抬起前伸的权重（0..1）。 */
    public static float getReachArmProgress(float partialTick) {
        if (!isCutsceneActive()) return 0.0F;
        float t = renderCutsceneTick;
        if (cutsceneType == ArenaEncounterManager.CUTSCENE_INTRO
                || cutsceneType == ArenaEncounterManager.CUTSCENE_OUTRO) {
            if (t > 44.0F) return 0.0F;
            float rise = Mth.clamp(t / 14.0F, 0.0F, 1.0F);
            float drop = t > 38.0F ? Mth.clamp((44.0F - t) / 6.0F, 0.0F, 1.0F) : 1.0F;
            return smoothstep(rise) * smoothstep(drop);
        }
        return 0.0F;
    }

    /** INTRO 47..52t：察觉斩击后的瞬间戒备屈膝蓄势权重（0..1）。 */
    public static float getDodgeBraceWeight() {
        if (cutsceneType != ArenaEncounterManager.CUTSCENE_INTRO) return 0.0F;
        float t = renderCutsceneTick;
        if (t < 47.0F || t > 52.8F) return 0.0F;
        float in = smoothstep((t - 47.0F) / 3.2F);
        float out = smoothstep((52.8F - t) / 2.0F);
        return in * out;
    }

    /** INTRO 51..66t：凌空侧身闪步姿态权重（0..1）。 */
    public static float getDodgeAirWeight() {
        if (cutsceneType != ArenaEncounterManager.CUTSCENE_INTRO) return 0.0F;
        float t = renderCutsceneTick;
        if (t < 51.0F || t > 66.2F) return 0.0F;
        float in = smoothstep((t - 51.0F) / 2.2F);
        float out = smoothstep((66.2F - t) / 3.0F);
        return in * out;
    }

    /** INTRO 64.5..72t：落地低伏缓冲滑步并平滑起身的权重（0..1）。 */
    public static float getDodgeLandWeight() {
        if (cutsceneType != ArenaEncounterManager.CUTSCENE_INTRO) return 0.0F;
        float t = renderCutsceneTick;
        if (t < 64.5F || t > 72.5F) return 0.0F;
        float in = smoothstep((t - 64.5F) / 2.0F);
        float out = smoothstep((72.5F - t) / 5.5F);
        return in * out;
    }

    /** 120fps 连续朝之核魔化进度（INTRO 68..104t 无 20 TPS 阶梯跳变，常规态回退实体同步值）。 */
    public static float resolveDawnCoreCorruption(DawnCoreEntity core) {
        if (cutsceneType == ArenaEncounterManager.CUTSCENE_INTRO
                && core.getMode() == DawnCoreEntity.MODE_HELD_BY_BOSS
                && renderCutsceneTick >= 68.0F && renderCutsceneTick <= 105.0F) {
            return ArenaEncounterManager.computeIntroCoreCorruption(renderCutsceneTick);
        }
        return core.getCorruption();
    }

    /** 96..104t 朝之核终末内缩蓄压进度（0..1），驱动核心坍缩与光环收紧。 */
    public static float getDawnCoreImplosion() {
        if (cutsceneType != ArenaEncounterManager.CUTSCENE_INTRO) return 0.0F;
        if (renderCutsceneTick < 96.0F || renderCutsceneTick > 104.5F) return 0.0F;
        float u = Mth.clamp((renderCutsceneTick - 96.0F) / 8.0F, 0.0F, 1.0F);
        return u * u;
    }

    public static boolean isBarrierActive() {
        return barrierActive;
    }

    /** 是否绘制结界地表因果过渡层（92..144t：预兆暗红余烬 -> 中心扩散血浪 -> 边界点燃火环）。 */
    public static boolean shouldRenderBarrierGroundWave() {
        return cutsceneType == ArenaEncounterManager.CUTSCENE_INTRO
                && !arenaCenter.equals(BlockPos.ZERO)
                && renderCutsceneTick >= 92.0F
                && renderCutsceneTick <= 144.0F;
    }

    /**
     * 地表因果过渡阶段标量（传给 {@code arena_barrier.fsh} 的 {@code BarrierWave}）：
     * <ul>
     *   <li>{@code [-1, 0)}（92..104t）：朝之核临爆前的边界余烬预兆；</li>
     *   <li>{@code [0, 1]}（104..114t）：朝之核爆裂后自中心向 r=38.2 席卷广场的猩红扩散血浪；</li>
     *   <li>{@code (1, 2]}（114..144t）：血浪点燃 r=38.2 边界基座火环并柔和融入升腾血雾。</li>
     * </ul>
     */
    public static float getBarrierGroundWaveStage() {
        if (cutsceneType != ArenaEncounterManager.CUTSCENE_INTRO) return 2.0F;
        float t = renderCutsceneTick;
        if (t < 104.0F) {
            return Mth.clamp((t - 92.0F) / 12.0F, 0.0F, 1.0F) - 1.0F;
        }
        if (t <= 114.0F) {
            return Mth.clamp((t - 104.0F) / 10.0F, 0.0F, 1.0F);
        }
        return 1.0F + Mth.clamp((t - 114.0F) / 30.0F, 0.0F, 1.0F);
    }

    /** 结界是否处于烟雾消散模式（第二段演出 40t 起或挑战者陨落撤场 52t 期间共用同一套烟雾退散效果）。 */
    public static boolean isBarrierDissolving() {
        if (barrierDissolving) {
            return true;
        }
        return cutsceneType == ArenaEncounterManager.CUTSCENE_OUTRO
                && !barrierActive
                && renderCutsceneTick >= 40.0F;
    }

    /** 兼容旧调用名。 */
    public static boolean isOutroBarrierDissolving() {
        return isBarrierDissolving();
    }

    /** 高帧率平滑结界展开/消散进度，彻底消除 20 TPS 阶梯跳变。 */
    public static float getBarrierProgress() {
        if (cutsceneType == ArenaEncounterManager.CUTSCENE_INTRO && barrierActive) {
            // 104..112t 地表血浪尚未抵达外环，柱壁严格保持 0；112..152t 随边界火环顺势冲天拔起
            float p = Mth.clamp((renderCutsceneTick - 112.0F) / 40.0F, 0.0F, 1.0F);
            smoothBarrierProgress = Math.max(smoothBarrierProgress, p);
            return smoothBarrierProgress;
        }
        if (cutsceneType == ArenaEncounterManager.CUTSCENE_OUTRO && !barrierActive) {
            if (renderCutsceneTick < 40.0F) {
                smoothBarrierProgress = 1.0F;
            } else {
                smoothBarrierProgress = Mth.clamp(1.0F - (renderCutsceneTick - 40.0F) / 52.0F, 0.0F, 1.0F);
            }
            return smoothBarrierProgress;
        }
        smoothBarrierProgress = Mth.lerp(0.18F, smoothBarrierProgress, targetBarrierProgress);
        return smoothBarrierProgress;
    }

    public static boolean shouldRenderBarrier() {
        return (barrierActive
                || ((barrierDissolving || cutsceneType == ArenaEncounterManager.CUTSCENE_OUTRO)
                && getBarrierProgress() > 0.005F))
                && !arenaCenter.equals(BlockPos.ZERO);
    }

    public static BlockPos getArenaCenter() {
        return arenaCenter;
    }

    public static boolean isDawnRestored() {
        return dawnRestored;
    }

    public static long getTwilightDayTime() {
        return twilightDayTime;
    }

    /** 演出 2 日出推进期（38..133t，主世界与暮色皆播放平滑日出）。 */
    public static boolean isCutsceneSunriseActive() {
        return cutsceneType == ArenaEncounterManager.CUTSCENE_OUTRO
                && renderCutsceneTick >= 38.0F
                && renderCutsceneTick <= 133.0F;
    }

    public static boolean shouldUseDynamicTwilightTime() {
        return dawnRestored || isCutsceneSunriseActive();
    }

    /**
     * 仅在当前正播放 OUTRO 演出且指向同一座五指悬庭时提前淡出天空着色器与结构 BGM；
     * 净化完成后由服务端 {@code ArenaAnchorTracker} 永久移除该结构锚点，其它未净化结构不受影响。
     */
    public static boolean shouldSuppressArenaAtmosphere(@Nullable BlockPos anchor) {
        if (cutsceneType != ArenaEncounterManager.CUTSCENE_OUTRO || renderCutsceneTick < 32.0F) {
            return false;
        }
        if (anchor == null || arenaCenter.equals(BlockPos.ZERO)) {
            return true;
        }
        return Math.abs(anchor.getX() - arenaCenter.getX()) <= 6
                && Math.abs(anchor.getY() - arenaCenter.getY()) <= 6
                && Math.abs(anchor.getZ() - arenaCenter.getZ()) <= 6;
    }

    public static float getClientCutsceneSunriseTimeOfDay(float partialTick) {
        double dt;
        if (renderCutsceneTick <= 96.0F) {
            double p = Mth.clamp((renderCutsceneTick - 40.0D) / 56.0D, 0.0D, 1.0D);
            dt = 22800.0D + p * 850.0D;
        } else {
            double p = Mth.clamp((renderCutsceneTick - 96.0D) / 36.0D, 0.0D, 1.0D);
            dt = 23650.0D + p * 1000.0D;
        }
        return TwilightDawnSavedData.computeVanillaTimeOfDay(dt);
    }

    /** 计算电影演出当前帧的相机世界坐标与朝向（120fps 单调平滑运镜 + 连续角色/残影驱动，零颤动）。 */
    @Nullable
    public static CameraFrame computeCameraFrame(float partialTick, Camera camera, BlockGetter level,
                                                 Entity cameraEntity, float eyeHeightInterp) {
        if (!isCutsceneActive()) return null;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.getId() == actorPlayerId) {
            lockLocalPlayerLook(mc, resolveActorYaw(mc.player), END_PITCH);
        }
        float t = advanceMonotonicRenderTick();
        CameraFrame frame = null;
        if (cutsceneType == ArenaEncounterManager.CUTSCENE_INTRO) {
            syncIntroVisualEntitiesAndVfx(mc, t);
            frame = computeIntroCamera(t, partialTick, camera, level, cameraEntity, eyeHeightInterp);
        } else if (cutsceneType == ArenaEncounterManager.CUTSCENE_OUTRO) {
            syncOutroVisualCore(mc, t);
            frame = computeOutroCamera(t, partialTick, camera, level, cameraEntity, eyeHeightInterp);
        }
        if (frame != null) {
            updateActorFade(frame, cameraEntity, partialTick, eyeHeightInterp);
        }
        return frame;
    }

    /**
     * 相机是否保持第三人称分离（渲染本地玩家模型）：
     * <ul>
     *   <li>演出原本为第三人称时终点在身前/身后碰撞安全距，全程保持分离态；</li>
     *   <li>演出原本为第一人称时，中段近镜全程 100% 实心，仅在收尾镜头靠近头骨前按 8×8 模板点阵溶解，
     *       溶解至不可见后切回非分离态再落入眼位；无模板缓冲环境自动退回安全硬阈值。</li>
     * </ul>
     */
    public static boolean shouldDetachCamera(CameraFrame frame, Entity cameraEntity,
                                             float partialTick, float eyeHeightInterp) {
        if (savedCameraType != CameraType.FIRST_PERSON) {
            return true;
        }
        if (!isInReturnShot()) {
            return true;
        }
        if (!ArenaActorStencilFade.isVisible()) {
            return false;
        }
        if (!ArenaActorStencilFade.isStencilSupported()
                && cameraEntity != null && cameraEntity.getId() == actorPlayerId) {
            Vec3 eye = resolveEntityEyePos(cameraEntity, partialTick, eyeHeightInterp);
            if (frame.pos().distanceToSqr(eye) < FALLBACK_HARD_HIDE_DIST * FALLBACK_HARD_HIDE_DIST) {
                return false;
            }
        }
        return true;
    }

    private static boolean isInReturnShot() {
        if (cutsceneType == ArenaEncounterManager.CUTSCENE_INTRO) {
            return renderCutsceneTick >= INTRO_RETURN_START_TICK;
        }
        if (cutsceneType == ArenaEncounterManager.CUTSCENE_OUTRO) {
            return renderCutsceneTick >= OUTRO_RETURN_START_TICK;
        }
        return false;
    }

    private static boolean isInFirstPersonHandoff() {
        return savedCameraType == CameraType.FIRST_PERSON
                && isInReturnShot()
                && !ArenaActorStencilFade.isVisible();
    }

    private static void updateActorFade(CameraFrame frame, @Nullable Entity cameraEntity,
                                        float partialTick, float eyeHeightInterp) {
        if (savedCameraType != CameraType.FIRST_PERSON || !isInReturnShot()
                || cameraEntity == null || cameraEntity.getId() != actorPlayerId) {
            ArenaActorStencilFade.setOpacity(1.0F);
            return;
        }
        Vec3 eye = resolveEntityEyePos(cameraEntity, partialTick, eyeHeightInterp);
        double dist = frame.pos().distanceTo(eye);
        double farDist = (cutsceneType == ArenaEncounterManager.CUTSCENE_INTRO)
                ? INTRO_FADE_FAR_DIST
                : OUTRO_FADE_FAR_DIST;
        ArenaActorStencilFade.setOpacity(ArenaActorStencilFade.distanceRamp(dist, FADE_NEAR_DIST, farDist));
    }

    /** 第二段演出 120+ FPS 连续同步朝之核飞升坐标，消除服务端 20 TPS 发包导致的飞天抽搐。 */
    private static void syncOutroVisualCore(Minecraft mc, float t) {
        if (mc.level == null || arenaCenter.equals(BlockPos.ZERO) || t >= 96.5F) return;
        Vec3 pos = ArenaEncounterManager.computeOutroCorePos(arenaCenter, t);
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof DawnCoreEntity core && !core.isRemoved()) {
                int mode = core.getMode();
                if (mode == DawnCoreEntity.MODE_POST_DEATH || mode == DawnCoreEntity.MODE_ASCENDING) {
                    core.xOld = pos.x;
                    core.yOld = pos.y;
                    core.zOld = pos.z;
                    core.xo = pos.x;
                    core.yo = pos.y;
                    core.zo = pos.z;
                    core.setPosRaw(pos.x, pos.y, pos.z);
                    break;
                }
            }
        }
    }

    /**
     * 每渲染帧（120+ FPS）连续驱动演出主角位置、玩家闪身柔顺残影/气流丝带、朝之核平滑升空与边界点燃微粒。
     */
    private static void syncIntroVisualEntitiesAndVfx(Minecraft mc, float t) {
        if (mc.level == null || arenaCenter.equals(BlockPos.ZERO)) return;

        // 1. 120fps 连续锁定主角渲染位置（彻底消灭服务端 20 TPS teleportTo 跳格顿挫！）
        Entity actor = mc.level.getEntity(actorPlayerId);
        if (actor != null) {
            Vec3 pos = ArenaEncounterManager.computeIntroActorPos(arenaCenter, t);
            actor.xOld = pos.x;
            actor.yOld = pos.y;
            actor.zOld = pos.z;
            actor.xo = pos.x;
            actor.yo = pos.y;
            actor.zo = pos.z;
            actor.setPosRaw(pos.x, pos.y, pos.z);
            actor.setYRot(180.0F);
            actor.yRotO = 180.0F;

            // 51.5..65.0t 闪身躲开期间：按连续弧线距离均匀采样柔顺淡入淡出残影 + 疾风丝带
            if (t >= 51.6F && t <= 64.8F) {
                float p = Mth.clamp((t - 51.5F) / 14.0F, 0.0F, 1.0F);
                Vec3 nextPos = ArenaEncounterManager.computeIntroActorPos(arenaCenter, Math.min(65.5D, t + 0.35D));
                Vec3 moveDir = nextPos.subtract(pos);
                Vec3 driftBack = moveDir.lengthSqr() > 1.0E-5D ? moveDir.normalize().scale(-1.0D) : new Vec3(0.0D, 0.0D, -1.0D);

                if (!dodgeLaunchWhooshFired && t >= 51.8F) {
                    dodgeLaunchWhooshFired = true;
                    PhotonVfxBridge.playPlayerDodgeWhoosh(mc.level, pos.add(0.0D, 0.25D, 0.0D), false);
                }

                // 每移动 ~1.45 格自然析出一枚轻盈残影（共 ~10 枚，随减速逐渐拉开并在落点前优雅收束）
                double stepSpacing = Mth.lerp(p, 1.32D, 1.95D);
                if (lastDodgeGhostPos == null || lastDodgeGhostPos.distanceToSqr(pos) >= stepSpacing * stepSpacing) {
                    lastDodgeGhostPos = pos;
                    float leanBack = 0.10F + 0.12F * Mth.sin(p * Mth.PI);
                    float sideLean = -0.14F * Mth.sin(p * Mth.PI);
                    // 峰值透明度适中（0.24..0.32），且首尾更轻柔，搭配平滑淡入绝不显得“硬写”
                    float peakAlpha = 0.22F + 0.11F * Mth.sin(p * Mth.PI);
                    int ghostColor = (p < 0.45F) ? 0x9EE8FF : 0xC8F0FF;
                    GeoAfterimageManager.addPlayerDodge(
                            pos, driftBack, 180.0F, leanBack, sideLean, p,
                            ghostColor, peakAlpha, 0.42F + 0.08F * (1.0F - p));
                }

                // 连续采样跟随肩部与腰部的疾风丝带
                GeoAfterimageManager.addDodgeRibbonSample(pos.add(0.18D, 1.38D, -0.05D), pos.add(-0.18D, 0.62D, -0.05D));
            } else if (!dodgeLandWhooshFired && t >= 65.0F && t <= 68.0F) {
                dodgeLandWhooshFired = true;
                PhotonVfxBridge.playPlayerDodgeWhoosh(mc.level, pos.add(0.0D, 0.12D, 0.0D), true);
            }
        }

        // 2. 68..104t：120fps 同步朝之核平滑升空高度，与季沧癸抬手骨骼动画严丝合缝
        if (t >= 68.0F && t < 104.0F) {
            double cx = arenaCenter.getX() + 0.5D;
            double cz = arenaCenter.getZ() + 0.5D;
            double coreY = ArenaEncounterManager.computeIntroCoreY(arenaCenter, t);
            for (Entity e : mc.level.entitiesForRendering()) {
                if (e instanceof DawnCoreEntity core && !core.isRemoved()
                        && core.getMode() == DawnCoreEntity.MODE_HELD_BY_BOSS) {
                    core.xOld = cx;
                    core.yOld = coreY;
                    core.zOld = cz;
                    core.xo = cx;
                    core.yo = coreY;
                    core.zo = cz;
                    core.setPosRaw(cx, coreY, cz);
                    break;
                }
            }
        }

        // 3. 112t & 115t：广场血浪触及 r=38.2 边界瞬间，两波交错点燃 12 处外环血焰粒子束！
        if (!perimeterIgniteWave1Fired && t >= 111.8F) {
            perimeterIgniteWave1Fired = true;
            spawnPerimeterIgnitionBurst(mc, 0);
        }
        if (!perimeterIgniteWave2Fired && t >= 114.6F) {
            perimeterIgniteWave2Fired = true;
            spawnPerimeterIgnitionBurst(mc, 1);
        }
    }

    private static void spawnPerimeterIgnitionBurst(Minecraft mc, int phaseOffset) {
        if (mc.level == null) return;
        double cx = arenaCenter.getX() + 0.5D;
        double cy = arenaCenter.getY() + 1.1D;
        double cz = arenaCenter.getZ() + 0.5D;
        double r = ArenaEncounterManager.BARRIER_RADIUS;
        int total = 12;
        for (int i = phaseOffset; i < total; i += 2) {
            double ang = (Math.PI * 2.0D * i) / total;
            Vec3 p = new Vec3(cx + Math.cos(ang) * r, cy, cz + Math.sin(ang) * r);
            PhotonVfxBridge.playBarrierPerimeterIgnition(mc.level, p);
        }
    }

    private static CameraFrame computeIntroCamera(float t, float partialTick, Camera camera, BlockGetter level,
                                                  @Nullable Entity cameraEntity, float eyeHeightInterp) {
        Vec3 c = new Vec3(arenaCenter.getX() + 0.5D, arenaCenter.getY(), arenaCenter.getZ() + 0.5D);
        Vec3 pos;
        Vec3 look;

        if (t < 40.0F) {
            // 镜 1（0..40t）：低角过肩推近 — 前景玩家空手伸手，中景朝之核，远景北侧可见季沧癸 27t 闪现疾掠逼近
            float u = smoothstep(Mth.clamp(t / 40.0F, 0.0F, 1.0F));
            pos = lerpVec(c.add(2.85D, 2.25D, 6.45D), c.add(2.05D, 2.40D, 4.55D), u);
            float alert = smoothstep(Mth.clamp((t - 26.0F) / 14.0F, 0.0F, 1.0F));
            look = lerpVec(c.add(0.0D, 2.45D, 0.2D), c.add(0.0D, 2.55D, -2.6D), alert);
        } else if (t < 68.0F) {
            // 镜 2（40..68t）：低角侧广角 — 完整捕捉季沧癸单刀重劈蓄力、52t 挥落与玩家丝滑侧身闪步拉出轻盈残影！
            float u = smoothstep(Mth.clamp((t - 40.0F) / 28.0F, 0.0F, 1.0F));
            pos = lerpVec(c.add(9.2D, 2.35D, 5.2D), c.add(13.2D, 3.05D, 14.2D), u);
            float trackDodge = smoothstep(Mth.clamp((t - 51.0F) / 15.0F, 0.0F, 1.0F));
            look = lerpVec(c.add(0.0D, 2.35D, 0.6D), c.add(0.2D, 2.15D, 14.0D), trackDodge);
        } else if (t < 104.0F) {
            // 镜 3（68..104t）：低机位广角仰拍缓绕推近 — 完整展现季沧癸抬手升核、掌心魔能丝带、脚下仪式阵与核体从金转魔红坍缩！
            float u = smoothstep(Mth.clamp((t - 68.0F) / 36.0F, 0.0F, 1.0F));
            pos = lerpVec(c.add(-2.35D, 1.92D, 7.25D), c.add(1.45D, 2.15D, 5.55D), u);
            look = lerpVec(c.add(0.0D, 2.70D, 0.0D), c.add(0.0D, 4.35D, 0.0D), u);
        } else if (t < INTRO_RETURN_START_TICK) {
            // 镜 4（104..152t）：宏大弧线拉远抬升并在末段顺势收弧 — 先俯收 104..114t 扩散血浪，再仰收 112..152t 结界拔起，
            // 末段保留自然切向速度（无 152t 急刹死点），与镜 5 俯冲弧线严格 C¹ 连续衔接
            double s = Mth.clamp((t - INTRO_SHOT4_START_TICK) / INTRO_SHOT4_DURATION, 0.0D, 1.0D);
            double uPos = introShot4PosEase(s);
            double uLook = smoothstep((float) s);
            pos = evalCubicBezier(c.add(INTRO_SHOT4_Q0), c.add(INTRO_SHOT4_Q1),
                    c.add(INTRO_SHOT4_Q2), c.add(INTRO_SHOT4_Q3), uPos);
            look = c.add(0.0D, Mth.lerp(uLook, 3.6D, 13.8D), 0.0D);
        } else {
            // 镜 5（152..180t）：C¹ 承接镜 4 惯性绕弧至主角正后方中轴过肩俯冲，全程 LookAt 锁住季沧癸，
            // 再以重尾 C² 缓刹沿视线中轴精确落入玩家原始视角位（第一人称近身背影清晰掠过后再平滑点阵溶解）
            double s = Mth.clamp((t - INTRO_RETURN_START_TICK) / INTRO_RETURN_DURATION, 0.0D, 1.0D);
            Vec3 fallbackEye = new Vec3(arenaCenter.getX() + 0.5D, arenaCenter.getY() + 2.62D,
                    arenaCenter.getZ() + ArenaEncounterManager.INTRO_PLAYER_LAND_Z);
            Vec3 eyePos = (cameraEntity != null && cameraEntity.getId() == actorPlayerId)
                    ? resolveEntityEyePos(cameraEntity, partialTick, eyeHeightInterp)
                    : fallbackEye;
            CameraFrame endFrame = resolveReturnCameraFrame(camera, level, cameraEntity, eyePos, 180.0F, END_PITCH);
            return computeIntroReturnFrame(c, endFrame, s);
        }

        return lookAtFrame(safePlazaCam(pos, c), look);
    }

    private static CameraFrame computeOutroCamera(float t, float partialTick, Camera camera, BlockGetter level,
                                                  @Nullable Entity cameraEntity, float eyeHeightInterp) {
        Vec3 c = new Vec3(arenaCenter.getX() + 0.5D, arenaCenter.getY(), arenaCenter.getZ() + 0.5D);
        Vec3 fBase = outroFocusPos != null
                ? outroFocusPos
                : new Vec3(arenaCenter.getX() + 0.5D,
                        arenaCenter.getY() + FiveFingerArenaLayout.DAWN_CORE_Y_OFFSET, arenaCenter.getZ() + 0.5D);
        Vec3 f = new Vec3(fBase.x, Math.max(fBase.y, arenaCenter.getY() + FiveFingerArenaLayout.DAWN_CORE_Y_OFFSET) + 0.8D, fBase.z);

        Vec3 pos;
        Vec3 look;

        if (t < 40.0F) {
            float u = smoothstep(Mth.clamp(t / 40.0F, 0.0F, 1.0F));
            pos = lerpVec(f.add(2.85D, 0.45D, 2.55D), f.add(2.05D, 0.55D, 1.75D), u);
            look = lerpVec(f.add(0.0D, -0.05D, 0.35D), f, u);
        } else if (t < 96.0F) {
            double p = Mth.clamp((t - 40.0D) / 56.0D, 0.0D, 1.0D);
            float su = smoothstep((float) p);
            pos = lerpVec(f.add(-4.6D, -0.15D, 4.6D), f.add(-8.2D, 0.85D, 5.4D), su);
            double coreX = 18.0D * p * p;
            double coreY = 52.0D * (p * p * (2.0D - p));
            look = f.add(coreX, coreY, 0.0D);
        } else if (t < OUTRO_RETURN_START_TICK) {
            float u = smoothstep(Mth.clamp((t - 96.0F) / 36.0F, 0.0F, 1.0F));
            pos = lerpVec(f.add(-8.2D, 0.85D, 5.4D), f.add(-10.4D, 3.2D, 6.2D), u);
            look = lerpVec(f.add(18.0D, 52.0D, 0.0D), f.add(42.0D, 11.5D, -1.5D), u);
        } else {
            float u = smoothstep(Mth.clamp((t - OUTRO_RETURN_START_TICK) / 28.0F, 0.0F, 1.0F));
            CameraFrame startFrame = lookAtFrame(safePlazaCam(f.add(-10.4D, 3.2D, 6.2D), c), f.add(42.0D, 11.5D, -1.5D));
            Vec3 eyePos = (cameraEntity != null && cameraEntity.getId() == actorPlayerId)
                    ? resolveEntityEyePos(cameraEntity, partialTick, eyeHeightInterp)
                    : getActorEyeFallback(f);
            float endYaw = (cameraEntity != null) ? resolveActorYaw(cameraEntity) : 180.0F;
            CameraFrame endFrame = resolveReturnCameraFrame(camera, level, cameraEntity, eyePos, endYaw, END_PITCH);
            return blendToReturnFrame(startFrame, endFrame, c, u);
        }

        return lookAtFrame(safePlazaCam(pos, c), look);
    }

    /**
     * 演出 1 镜 5（152..180t）一镜到底俯冲过肩回位曲线：
     * <ul>
     *   <li>起点 {@code P0} 与切向控制点 {@code P1} 严格匹配镜 4 末帧位置与速度（C¹ 连续，无空中停顿折返）；</li>
     *   <li>控制点 {@code P2} 锚定至主角正南后方中轴过肩位（第三人称正面则柔和绕至身前外侧避穿身）；</li>
     *   <li>时间曲线采用重尾 C² 缓刹 {@code 1 - (1-s)^2.25 * (1 + 0.85s)}，前段利落脱高空、末段沉稳落位；</li>
     *   <li>第一人称与第三人称背面以连续 LookAt 目标曲线全程锁定正北季沧癸并精准收敛至 {@code endFrame}。</li>
     * </ul>
     */
    private static CameraFrame computeIntroReturnFrame(Vec3 center, CameraFrame endFrame, double s) {
        if (s >= 1.0D - 1.0E-5D) {
            return endFrame;
        }
        Vec3 p0 = center.add(INTRO_SHOT4_Q3);
        Vec3 p3 = endFrame.pos();
        // 镜 4 末帧速度 v_seam = 3*(Q3 - Q2) * u4'(1) / T4，反推 P1 使镜 5 起步速度精确等于 v_seam
        Vec3 qEndDeriv = INTRO_SHOT4_Q3.subtract(INTRO_SHOT4_Q2).scale(3.0D);
        Vec3 vSeam = qEndDeriv.scale(INTRO_SHOT4_END_SLOPE / INTRO_SHOT4_DURATION);
        Vec3 p1 = p0.add(vSeam.scale(INTRO_RETURN_DURATION / (3.0D * INTRO_SHOT5_START_SLOPE)));

        Vec3 endForward = forwardFromYawPitch(endFrame.yaw(), endFrame.pitch());
        double horizLen = Math.hypot(endForward.x, endForward.z);
        Vec3 backHoriz = horizLen > 1.0E-5D
                ? new Vec3(-endForward.x / horizLen, 0.0D, -endForward.z / horizLen)
                : new Vec3(0.0D, 0.0D, 1.0D);
        boolean frontView = savedCameraType == CameraType.THIRD_PERSON_FRONT;
        Vec3 p2Raw;
        if (frontView) {
            // 第三人称正面终点位于主角身前朝南，控制点绕东南前方入位，避免穿越主角身体
            p2Raw = p3.add(3.60D, 1.85D, -2.80D);
        } else if (savedCameraType == CameraType.THIRD_PERSON_BACK) {
            // 第三人称背面：沿最终水平视线反方向退至中轴后上方，顺滑掠过主角背后落入背位
            p2Raw = p3.add(backHoriz.scale(5.20D)).add(0.0D, 1.75D, 0.0D);
        } else {
            // 第一人称：先兜至主角正后方中轴过肩处，再沿视线中轴直推入眼位（配合 8×8 模板溶解）
            p2Raw = p3.add(backHoriz.scale(6.00D)).add(0.0D, 1.53D, 0.0D);
        }
        Vec3 p2 = safePlazaCam(p2Raw, center);

        double uPos = introShot5PosEase(s);
        Vec3 rawPos = evalCubicBezier(p0, p1, p2, p3, uPos);
        Vec3 pos = lerpVec(safePlazaCam(rawPos, center), rawPos, s * s);

        Vec3 startLook = center.add(0.0D, 13.8D, 0.0D);
        if (frontView) {
            CameraFrame startFrame = lookAtFrame(safePlazaCam(p0, center), startLook);
            float uRot = (float) smootherstep(s);
            float yaw = Mth.rotLerp(uRot, startFrame.yaw(), endFrame.yaw());
            float pitch = Mth.lerp(uRot, startFrame.pitch(), endFrame.pitch());
            return new CameraFrame(pos, yaw, pitch);
        }

        // 将终点视线沿 forward 投射至广场中心深度，作为 LookAt 终点，保证全程锁住季沧癸且末帧与 endFrame 零偏差
        double projDist = Math.max(8.0D, Math.hypot(p3.x - center.x, p3.z - center.z));
        Vec3 endLook = p3.add(endForward.scale(projDist));
        double uLook = introShot5LookEase(s);
        Vec3 lookTarget = lerpVec(startLook, endLook, uLook);
        return lookAtFrame(pos, lookTarget);
    }

    /** 镜 4 位置时间曲线：u4(0)=0, u4'(0)=0, u4(1)=1, u4'(1)=1.05（保留自然切向速度进入镜 5）。 */
    private static double introShot4PosEase(double s) {
        double c = Mth.clamp(s, 0.0D, 1.0D);
        return c * c * (1.95D - 0.95D * c);
    }

    /** 镜 5 位置时间曲线：u5(0)=0, u5'(0)=1.40, u5(1)=1, u5'(1)=0, u5''(1)=0（重尾 C² 沉稳缓刹）。 */
    private static double introShot5PosEase(double s) {
        double c = Mth.clamp(s, 0.0D, 1.0D);
        double r = 1.0D - c;
        return 1.0D - Math.pow(r, 2.25D) * (1.0D + 0.85D * c);
    }

    /** 镜 5 视点下沉曲线：u'(0)=0（与镜 4 smoothstep 视点 C¹ 衔接）, u'(1)=0, u''(1)=0（前快后稳，零俯仰过冲）。 */
    private static double introShot5LookEase(double s) {
        double c = Mth.clamp(s, 0.0D, 1.0D);
        double r = 1.0D - c;
        return 1.0D - (r * r * r) * (1.0D + 3.0D * c);
    }

    private static double smootherstep(double x) {
        double c = Mth.clamp(x, 0.0D, 1.0D);
        return c * c * c * (c * (c * 6.0D - 15.0D) + 10.0D);
    }

    private static Vec3 evalCubicBezier(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, double u) {
        double m = 1.0D - u;
        double b0 = m * m * m;
        double b1 = 3.0D * m * m * u;
        double b2 = 3.0D * m * u * u;
        double b3 = u * u * u;
        return new Vec3(
                b0 * p0.x + b1 * p1.x + b2 * p2.x + b3 * p3.x,
                b0 * p0.y + b1 * p1.y + b2 * p2.y + b3 * p3.y,
                b0 * p0.z + b1 * p1.z + b2 * p2.z + b3 * p3.z
        );
    }

    /** 与 {@link #lookAtFrame(Vec3, Vec3)} 严格互逆的标准 Minecraft 前向单位向量。 */
    private static Vec3 forwardFromYawPitch(float yawDeg, float pitchDeg) {
        double yawRad = Math.toRadians(yawDeg);
        double pitchRad = Math.toRadians(pitchDeg);
        double cosPitch = Math.cos(pitchRad);
        return new Vec3(
                -Math.sin(yawRad) * cosPitch,
                -Math.sin(pitchRad),
                Math.cos(yawRad) * cosPitch
        );
    }

    /** 将收尾分镜从起始帧平滑过渡至精确交还帧：中段守广场安全边界，末帧与原版 Camera.setup 零偏差。 */
    private static CameraFrame blendToReturnFrame(CameraFrame startFrame, CameraFrame endFrame, Vec3 center, float u) {
        Vec3 rawPos = lerpVec(startFrame.pos(), endFrame.pos(), u);
        Vec3 pos = lerpVec(safePlazaCam(rawPos, center), rawPos, u * u);
        float yaw = Mth.rotLerp(u, startFrame.yaw(), endFrame.yaw());
        float pitch = Mth.lerp(u, startFrame.pitch(), endFrame.pitch());
        return new CameraFrame(pos, yaw, pitch);
    }

    /**
     * 按原版 {@code Camera#setup} 的精确数学计算演出释放那一帧的相机位姿：
     * <ul>
     *   <li>第一人称：直接落实时眼位，朝向 {@code (endYaw, endPitch)}；</li>
     *   <li>第三人称背/正面：按原版 4.0×scale 及方块防穿墙裁剪距离沿视线退回，正面翻转朝向。</li>
     * </ul>
     */
    private static CameraFrame resolveReturnCameraFrame(Camera camera, @Nullable BlockGetter level,
                                                        @Nullable Entity entity, Vec3 eyePos,
                                                        float endYaw, float endPitch) {
        if (savedCameraType == CameraType.FIRST_PERSON || savedCameraType == null) {
            return new CameraFrame(eyePos, endYaw, endPitch);
        }
        boolean reverse = savedCameraType == CameraType.THIRD_PERSON_FRONT;
        float camYaw = reverse ? Mth.wrapDegrees(endYaw + 180.0F) : endYaw;
        float camPitch = reverse ? -endPitch : endPitch;

        float scale = (entity instanceof LivingEntity living) ? living.getScale() : 1.0F;
        float desiredDist = ClientHooks.getDetachedCameraDistance(camera, reverse, scale, 4.0F) * scale;
        Quaternionf rot = new Quaternionf().rotationYXZ(
                (float) Math.PI - camYaw * Mth.DEG_TO_RAD,
                -camPitch * Mth.DEG_TO_RAD,
                0.0F);
        Vector3f forwards = new Vector3f(0.0F, 0.0F, -1.0F).rotate(rot);
        float clippedDist = clipCameraZoom(level, entity, eyePos, forwards, desiredDist);
        Vec3 camPos = eyePos.add(
                (double) (-forwards.x * clippedDist),
                (double) (-forwards.y * clippedDist),
                (double) (-forwards.z * clippedDist));
        return new CameraFrame(camPos, camYaw, camPitch);
    }

    private static float clipCameraZoom(@Nullable BlockGetter level, @Nullable Entity entity,
                                        Vec3 eyePos, Vector3f forwards, float maxZoom) {
        if (level == null || entity == null) {
            return maxZoom;
        }
        float zoom = maxZoom;
        Vec3 backDir = new Vec3(forwards).scale(-zoom);
        for (int i = 0; i < 8; i++) {
            float ox = (float) ((i & 1) * 2 - 1) * 0.1F;
            float oy = (float) ((i >> 1 & 1) * 2 - 1) * 0.1F;
            float oz = (float) ((i >> 2 & 1) * 2 - 1) * 0.1F;
            Vec3 from = eyePos.add(ox, oy, oz);
            Vec3 to = from.add(backDir);
            HitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, entity));
            if (hit.getType() != HitResult.Type.MISS) {
                float distSqr = (float) hit.getLocation().distanceToSqr(eyePos);
                if (distSqr < Mth.square(zoom)) {
                    zoom = Mth.sqrt(distSqr);
                    backDir = new Vec3(forwards).scale(-zoom);
                }
            }
        }
        return zoom;
    }

    private static Vec3 resolveEntityEyePos(Entity entity, float partialTick, float eyeHeightInterp) {
        return new Vec3(
                Mth.lerp(partialTick, entity.xo, entity.getX()),
                Mth.lerp(partialTick, entity.yo, entity.getY()) + eyeHeightInterp,
                Mth.lerp(partialTick, entity.zo, entity.getZ()));
    }

    /** 防止电影镜头跌破广场地面或穿过外圈立柱（R <= 34.0，Y >= 地面上方 1.85 格）。 */
    private static Vec3 safePlazaCam(Vec3 pos, Vec3 center) {
        double safeY = Math.max(pos.y, center.y + 1.85D);
        double dx = pos.x - center.x;
        double dz = pos.z - center.z;
        double r = Math.hypot(dx, dz);
        if (r > 34.0D && r > 1.0E-4D) {
            double scale = 34.0D / r;
            return new Vec3(center.x + dx * scale, safeY, center.z + dz * scale);
        }
        return new Vec3(pos.x, safeY, pos.z);
    }

    private static Vec3 getActorEyeFallback(Vec3 focus) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            Entity actor = mc.level.getEntity(actorPlayerId);
            if (actor != null) {
                return actor.getEyePosition(1.0F);
            }
        }
        return focus.add(0.0D, 0.45D, 2.4D);
    }

    private static float smoothstep(float x) {
        float c = Mth.clamp(x, 0.0F, 1.0F);
        return c * c * (3.0F - 2.0F * c);
    }

    private static Vec3 lerpVec(Vec3 a, Vec3 b, double t) {
        return new Vec3(
                Mth.lerp(t, a.x, b.x),
                Mth.lerp(t, a.y, b.y),
                Mth.lerp(t, a.z, b.z)
        );
    }

    private static CameraFrame lookAtFrame(Vec3 pos, Vec3 target) {
        Vec3 d = target.subtract(pos);
        double horiz = Math.hypot(d.x, d.z);
        float yaw = horiz > 1.0E-5D
                ? (float) (Math.toDegrees(Math.atan2(d.z, d.x)) - 90.0D)
                : 180.0F;
        float pitch = (float) (-Math.toDegrees(Math.atan2(d.y, Math.max(1.0E-5D, horiz))));
        return new CameraFrame(pos, yaw, Mth.clamp(pitch, -89.0F, 89.0F));
    }

    private static float resolveActorYaw(Entity player) {
        if (cutsceneType == ArenaEncounterManager.CUTSCENE_OUTRO && outroFocusPos != null) {
            return (player.getZ() >= outroFocusPos.z) ? 180.0F : 0.0F;
        }
        return 180.0F;
    }

    private static void restoreSavedCameraType() {
        if (savedCameraType != null) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.options != null) {
                mc.options.setCameraType(savedCameraType);
            }
            savedCameraType = null;
        }
    }

    private static void lockLocalPlayerLook(Minecraft mc, float yaw, float pitch) {
        if (mc.player == null) return;
        mc.player.setYRot(yaw);
        mc.player.setXRot(pitch);
        mc.player.yRotO = yaw;
        mc.player.xRotO = pitch;
        mc.player.setYHeadRot(yaw);
        mc.player.yHeadRotO = yaw;
        mc.player.yBodyRot = yaw;
        mc.player.yBodyRotO = yaw;
    }

    public static void reset() {
        restoreSavedCameraType();
        ArenaActorStencilFade.reset();
        resetIntroTransientFlags();
        bossHandAnchorPos = null;
        bossHandAnchorNanos = 0L;
        cutsceneType = ArenaEncounterManager.CUTSCENE_NONE;
        serverCutsceneTick = 0;
        renderCutsceneTick = 0.0F;
        lastFrameNanos = 0L;
        actorPlayerId = -1;
        bossEntityId = -1;
        arenaCenter = BlockPos.ZERO;
        barrierActive = false;
        barrierDissolving = false;
        targetBarrierProgress = 0.0F;
        smoothBarrierProgress = 0.0F;
        dawnRestored = false;
        twilightDayTime = TwilightDawnSavedData.DEFAULT_TWILIGHT_TIME;
        prevTwilightDayTime = TwilightDawnSavedData.DEFAULT_TWILIGHT_TIME;
        cutsceneWatchdogTicks = 0;
        outroFocusPos = null;
    }
}

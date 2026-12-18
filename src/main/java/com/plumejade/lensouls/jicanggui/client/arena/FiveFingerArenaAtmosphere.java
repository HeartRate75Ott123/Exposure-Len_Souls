package com.plumejade.lensouls.jicanggui.client.arena;

import com.plumejade.lensouls.jicanggui.client.sound.JicangguiBgmHandler;
import com.plumejade.lensouls.jicanggui.network.ArenaAnchorSyncPayload;
import com.plumejade.lensouls.jicanggui.registry.JicangguiSounds;
import com.plumejade.lensouls.wenjing.client.sound.WenJingBgmHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 「终焉圣骸 · 五指悬庭」客户端氛围统一驱动器：
 * <ul>
 *   <li>根据服务端同步的最近结构中心锚点计算距离平滑权重（{@code R_OUTER=230} → {@code R_INNER=95}）；</li>
 *   <li>使用同一条平滑强度曲线 {@code intensity ∈ [0, 1]} <b>同步驱动</b>：
 *       <ol>
 *         <li>结构背景音乐 {@code jicanggui.bgm_structure}（单例流式淡入淡出，Boss 战曲响起时自动平滑退让）；</li>
 *         <li>动态天空着色器 {@link FiveFingerArenaSky} 同步淡入淡出；</li>
 *         <li>高空圣骸双色飘落灰烬（{@code ASH} / {@code WHITE_ASH}）。</li>
 *       </ol>
 *   </li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public final class FiveFingerArenaAtmosphere {

    /** 开始淡入的外圈距离（格）。 */
    public static final double R_OUTER = 230.0D;
    /** 达到 100% 满强度的内圈距离（格）。 */
    public static final double R_INNER = 95.0D;

    /** 淡入 / 淡出时长（秒）：宁慢勿突，与音乐渐强自然贴合。 */
    private static final float FADE_IN_SEC = 3.5F;
    private static final float FADE_OUT_SEC = 4.2F;
    private static final float EPSILON = 0.003F;

    private static final float MAX_BGM_VOLUME = 0.90F;
    private static final float STOP_VOLUME_EPS = 0.010F;

    private static BlockPos anchorPos;
    private static float targetIntensity;
    private static float intensity;
    private static long lastRenderNanos;

    private static StructureBgmInstance activeBgm;
    private static int startGraceTicks;

    private FiveFingerArenaAtmosphere() {
    }

    public static void handleAnchorSync(ArenaAnchorSyncPayload payload) {
        if (payload.hasAnchor()) {
            anchorPos = new BlockPos(payload.x(), payload.y(), payload.z());
        } else {
            anchorPos = null;
            targetIntensity = 0.0F;
        }
    }

    public static float getIntensity() {
        return intensity;
    }

    public static BlockPos getAnchorPos() {
        return anchorPos;
    }

    /** 渲染帧推进平滑强度（60+ FPS 丝滑淡入，不按 20 TPS 跳变）。 */
    public static float advanceRenderIntensity() {
        long now = System.nanoTime();
        float dt = lastRenderNanos == 0L ? 0.0F : (now - lastRenderNanos) / 1.0E9F;
        lastRenderNanos = now;
        dt = Mth.clamp(dt, 0.0F, 0.10F);

        if (intensity < targetIntensity) {
            intensity = Math.min(targetIntensity, intensity + dt / FADE_IN_SEC);
        } else if (intensity > targetIntensity) {
            intensity = Math.max(targetIntensity, intensity - dt / FADE_OUT_SEC);
        }
        return intensity;
    }

    /** 客户端每 tick 更新距离目标、同步驱动结构 BGM 与高空落灰粒子。 */
    public static void onClientTick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            reset();
            return;
        }

        if (startGraceTicks > 0) {
            startGraceTicks--;
        }

        if (anchorPos == null || ArenaCutsceneClient.shouldSuppressArenaAtmosphere(anchorPos)) {
            targetIntensity = 0.0F;
        } else {
            Vec3 p = mc.player.position();
            double dx = p.x - (anchorPos.getX() + 0.5D);
            double dz = p.z - (anchorPos.getZ() + 0.5D);
            double dy = (p.y - anchorPos.getY()) * 0.45D; // 高度差权重较轻，站在高原下仰望也能提前感受到氛围
            double dist = Math.sqrt(dx * dx + dz * dz + dy * dy);
            double t = Mth.clamp((R_OUTER - dist) / (R_OUTER - R_INNER), 0.0D, 1.0D);
            // smoothstep: 3t^2 - 2t^3
            targetIntensity = (float) (t * t * (3.0D - 2.0D * t));
        }

        tickStructureBgm(mc);
    }

    private static void tickStructureBgm(Minecraft mc) {
        SoundManager sm = mc.getSoundManager();
        boolean bossActive = JicangguiBgmHandler.isBossBgmActive() || WenJingBgmHandler.isBossBgmActive();
        // 音乐目标音量与天空当前平滑强度 100% 同步；若 Boss 战斗曲响起则平滑压低让位
        float bgmTarget = bossActive ? 0.0F : (intensity * MAX_BGM_VOLUME);

        if (bgmTarget <= 0.004F) {
            if (activeBgm != null) {
                activeBgm.targetVolume = 0.0F;
                if (activeBgm.isStopped()
                        || (startGraceTicks == 0 && !sm.isActive(activeBgm))
                        || activeBgm.getRawVolume() <= STOP_VOLUME_EPS) {
                    stopBgm();
                }
            }
            return;
        }

        if (activeBgm != null && !activeBgm.isStopped()) {
            activeBgm.targetVolume = bgmTarget;
            if (startGraceTicks == 0 && !sm.isActive(activeBgm)) {
                restartSingleBgm(sm, bgmTarget);
            }
            return;
        }

        restartSingleBgm(sm, bgmTarget);
    }

    private static void restartSingleBgm(SoundManager sm, float targetVol) {
        if (activeBgm != null) {
            sm.stop(activeBgm);
            activeBgm.forceStop();
            activeBgm = null;
        }
        sm.stop(JicangguiSounds.BGM_STRUCTURE.getId(), SoundSource.MUSIC);

        StructureBgmInstance next = new StructureBgmInstance();
        next.targetVolume = targetVol;
        activeBgm = next;
        startGraceTicks = 8;
        sm.play(next);
    }

    static boolean isCurrentBgm(StructureBgmInstance inst) {
        return activeBgm == inst;
    }

    public static void stopBgm() {
        Minecraft mc = Minecraft.getInstance();
        SoundManager sm = mc.getSoundManager();
        if (activeBgm != null) {
            StructureBgmInstance prev = activeBgm;
            activeBgm = null;
            prev.forceStop();
            if (sm != null) {
                sm.stop(prev);
            }
        }
        startGraceTicks = 0;
        if (sm != null) {
            sm.stop(JicangguiSounds.BGM_STRUCTURE.getId(), SoundSource.MUSIC);
        }
    }

    public static void reset() {
        stopBgm();
        anchorPos = null;
        targetIntensity = 0.0F;
        intensity = 0.0F;
        lastRenderNanos = 0L;
    }

    private static final class StructureBgmInstance extends AbstractTickableSoundInstance {
        float targetVolume = 0.0F;
        private int tickCount = 0;

        StructureBgmInstance() {
            super(JicangguiSounds.BGM_STRUCTURE.get(), SoundSource.MUSIC, RandomSource.create());
            this.looping = true;
            this.delay = 0;
            this.volume = 0.015F;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
        }

        float getRawVolume() {
            return this.volume;
        }

        void forceStop() {
            this.stop();
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public boolean canPlaySound() {
            return FiveFingerArenaAtmosphere.isCurrentBgm(this);
        }

        @Override
        public void tick() {
            if (!FiveFingerArenaAtmosphere.isCurrentBgm(this)) {
                this.stop();
                return;
            }
            tickCount++;
            float diff = targetVolume - this.volume;
            this.volume += Mth.clamp(diff, -0.035F, 0.03F);
            // 防止原版背景音乐与五指悬庭结构曲叠放
            if (tickCount % 80 == 0 && targetVolume > 0.05F) {
                Minecraft.getInstance().getMusicManager().stopPlaying();
            }
            if (targetVolume <= EPSILON && this.volume <= STOP_VOLUME_EPS) {
                this.stop();
                if (activeBgm == this) {
                    activeBgm = null;
                }
                SoundManager sm = Minecraft.getInstance().getSoundManager();
                if (sm != null) {
                    sm.stop(JicangguiSounds.BGM_STRUCTURE.getId(), SoundSource.MUSIC);
                }
            }
        }
    }
}

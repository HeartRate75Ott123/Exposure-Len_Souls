package com.plumejade.lensouls.wenjing.client.sound;

import com.plumejade.lensouls.wenjing.entity.WenJingEntity;
import com.plumejade.lensouls.wenjing.registry.WenJingSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * 文镜·机誓·秘法·a面的残响 — 统一战斗 BGM 控制器（单首 {@code wenjing/bgm_boss.ogg} 贯穿三阶段）。
 * <p>
 * <ul>
 *   <li>初次进入战斗范围时从极低音量平滑淡入（约 2.0 秒到达满音量），随后由原版流式循环无缝续播；</li>
 *   <li>文镜死亡（含死亡瓦解演出期）或玩家脱离战斗距离后平滑淡出（约 2.5 秒归零）并彻底释放声道；</li>
 *   <li>严格单例协议：{@link BossBgmInstance#canPlaySound()} 互斥 + 启停按 SoundEvent ID 清声道，杜绝双声道叠放或孤儿循环。</li>
 * </ul>
 */
public final class WenJingBgmHandler {

    /** 适配文镜三阶段高机动空战与远距拉扯的听觉范围（满音量 28 格内，28~64 格平滑衰减） */
    private static final double RANGE = 64.0D;
    private static final double RANGE_SQ = RANGE * RANGE;
    private static final double FULL_RANGE = 28.0D;
    /** 与全模组 Boss BGM 对齐的满音量上限（音频已对齐至 -10.2 LUFS） */
    private static final float MAX_VOLUME = 1.0F;
    /** 初次播放起始音量（极低近无声，严格高于 STOP_VOLUME_EPS 避免首刻误判停播） */
    private static final float START_VOLUME = 0.015F;
    /** 初次播放 / 重入范围淡入步长：0.025/tick ≈ 2.0s 满音量 */
    private static final float FADE_IN_STEP = 0.025F;
    /** 死亡 / 离场淡出步长：0.020/tick ≈ 2.5s 归零（贴合文镜 56t 死亡瓦解演出） */
    private static final float FADE_OUT_STEP = 0.020F;
    private static final float STOP_VOLUME_EPS = 0.008F;

    private static BossBgmInstance active;
    /** 刚调用 sm.play() 后的流式声道初始化宽限刻，避免多 Boss 瞬时刷怪卡顿或流尚未挂入时误判失活重开第二条流 */
    private static int startGraceTicks;

    private WenJingBgmHandler() {
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            stop();
            return;
        }
        // 单人 ESC 暂停时冻结宽限刻与状态机，避免暂停期间误判失活反复重播
        if (mc.isPaused()) {
            return;
        }
        // 主音量或音乐滑块为 0 时 SoundEngine 会直接丢弃播放请求，主动停播避免周期性重试
        if (mc.options.getSoundSourceVolume(SoundSource.MASTER) <= 0.0F
                || mc.options.getSoundSourceVolume(SoundSource.MUSIC) <= 0.0F) {
            if (active != null) {
                stop();
            }
            return;
        }

        if (startGraceTicks > 0) {
            startGraceTicks--;
        }

        List<WenJingEntity> bosses = mc.level.getEntitiesOfClass(WenJingEntity.class,
                AABB.ofSize(mc.player.position(), RANGE * 2.0D, RANGE * 2.0D, RANGE * 2.0D));
        WenJingEntity nearest = null;
        double bestSq = Double.MAX_VALUE;
        for (WenJingEntity b : bosses) {
            if (!isAliveForBgm(b)) continue;
            double d = mc.player.distanceToSqr(b);
            if (d > RANGE_SQ) continue;
            if (d < bestSq) {
                bestSq = d;
                nearest = b;
            }
        }

        SoundManager sm = mc.getSoundManager();
        if (nearest == null) {
            if (active != null) {
                active.targetVolume = 0.0F;
                if (active.isStopped()
                        || (startGraceTicks == 0 && !sm.isActive(active))
                        || active.getRawVolume() <= STOP_VOLUME_EPS) {
                    stop();
                }
            }
            return;
        }

        double dist = Math.sqrt(bestSq);
        float targetVol = MAX_VOLUME * (float) Mth.clamp(
                1.0D - (dist - FULL_RANGE) / (RANGE - FULL_RANGE), 0.0D, 1.0D);
        if (targetVol <= 0.002F) {
            if (active != null) {
                active.targetVolume = 0.0F;
                if (active.isStopped() || active.getRawVolume() <= STOP_VOLUME_EPS) {
                    stop();
                }
            }
            return;
        }

        // 若前一只文镜死亡淡出期间又召唤新文镜：直接复用当前活跃单例并平滑拉回音量，绝不开第二条流
        if (active != null && !active.isStopped()) {
            active.targetVolume = targetVol;
            if (startGraceTicks == 0 && !sm.isActive(active)) {
                restartSingle(sm, targetVol);
            }
            return;
        }

        restartSingle(sm, targetVol);
    }

    private static void restartSingle(SoundManager sm, float targetVol) {
        if (active != null) {
            sm.stop(active);
            active.forceStop();
            active = null;
        }
        sm.stop(WenJingSounds.BGM_BOSS.getId(), SoundSource.MUSIC);
        // 立即压停原版背景音乐，避免开战首拍与原版音乐叠放
        Minecraft.getInstance().getMusicManager().stopPlaying();

        BossBgmInstance next = new BossBgmInstance();
        next.targetVolume = targetVol;
        active = next;
        startGraceTicks = 15;
        sm.play(next);
    }

    private static boolean isAliveForBgm(WenJingEntity b) {
        return b.isAlive()
                && !b.isRemoved()
                && !b.isDeadOrDying()
                && b.deathTime <= 0
                && !b.isSilent()
                && !"death".equals(b.getActiveActionAnim());
    }

    static boolean isCurrent(BossBgmInstance inst) {
        return active == inst;
    }

    /** 文镜 Boss 战曲是否处于活跃播放态（供其它区域氛围曲平滑退让）。 */
    public static boolean isBossBgmActive() {
        return active != null && !active.isStopped() && active.targetVolume > 0.02F;
    }

    public static void stop() {
        Minecraft mc = Minecraft.getInstance();
        SoundManager sm = mc.getSoundManager();
        if (active != null) {
            BossBgmInstance prev = active;
            active = null;
            prev.forceStop();
            if (sm != null) {
                sm.stop(prev);
            }
        }
        startGraceTicks = 0;
        if (sm != null) {
            sm.stop(WenJingSounds.BGM_BOSS.getId(), SoundSource.MUSIC);
        }
    }

    private static final class BossBgmInstance extends AbstractTickableSoundInstance {
        float targetVolume = 0.0F;
        private int tickCount = 0;

        BossBgmInstance() {
            super(WenJingSounds.BGM_BOSS.get(), SoundSource.MUSIC, RandomSource.create());
            this.looping = true;
            this.delay = 0;
            this.volume = START_VOLUME;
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
            return WenJingBgmHandler.isCurrent(this);
        }

        @Override
        public void tick() {
            if (!WenJingBgmHandler.isCurrent(this)) {
                this.stop();
                return;
            }
            tickCount++;
            float diff = targetVolume - this.volume;
            this.volume += Mth.clamp(diff, -FADE_OUT_STEP, FADE_IN_STEP);
            if (this.volume < 0.0F) {
                this.volume = 0.0F;
            } else if (this.volume > MAX_VOLUME) {
                this.volume = MAX_VOLUME;
            }

            if (tickCount % 100 == 0 && targetVolume > 0.05F) {
                Minecraft.getInstance().getMusicManager().stopPlaying();
            }

            if (targetVolume <= 0.001F && this.volume <= STOP_VOLUME_EPS) {
                this.stop();
                if (active == this) {
                    active = null;
                }
                SoundManager sm = Minecraft.getInstance().getSoundManager();
                if (sm != null) {
                    sm.stop(WenJingSounds.BGM_BOSS.getId(), SoundSource.MUSIC);
                }
            }
        }
    }
}

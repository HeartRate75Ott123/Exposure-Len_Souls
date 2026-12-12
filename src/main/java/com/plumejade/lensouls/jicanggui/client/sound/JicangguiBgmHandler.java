package com.plumejade.lensouls.jicanggui.client.sound;

import com.plumejade.lensouls.jicanggui.entity.JicangguiEntity;
import com.plumejade.lensouls.jicanggui.registry.JicangguiSounds;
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
 * 季沧癸统一战斗 BGM 控制器（单首 {@code bgm_boss.ogg} 贯穿双阶段，不切换、不断流、距离平滑淡入淡出）。
 * <p>
 * 严格单例协议：
 * <ul>
 *   <li>通过 {@link BossBgmInstance#canPlaySound()} 单例互斥 + 启动/停播前按 SoundEvent ID 彻底清理声道，
 *       杜绝“前一只死亡淡出未结束时召唤下一只”触发双声道叠放或死亡后孤儿流循环不止；</li>
 *   <li>严格按球形距离 {@code RANGE} 与完整存活态（排除 {@code isDeadOrDying / deathTime > 0 / "death"}）过滤，
 *       杜绝 AABB 边角超距 Boss 反复创建空音量实例。</li>
 * </ul>
 */
public final class JicangguiBgmHandler {

    private static final double RANGE = 56.0D;
    private static final double RANGE_SQ = RANGE * RANGE;
    private static final double FULL_RANGE = 16.0D;
    /** 与 Level2StaffBgmSound 保持一致的 1.0F 上限（BGM 文件已对齐至同一响度基准） */
    private static final float MAX_VOLUME = 1.0F;
    private static final float STOP_VOLUME_EPS = 0.012F;

    private static BossBgmInstance active;
    /** 刚调用 sm.play() 后的流式声道初始化宽限刻，避免流尚未挂入 instanceToChannel 时误判失活重复播放 */
    private static int startGraceTicks;

    private JicangguiBgmHandler() {
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            stop();
            return;
        }

        if (startGraceTicks > 0) {
            startGraceTicks--;
        }

        List<JicangguiEntity> bosses = mc.level.getEntitiesOfClass(JicangguiEntity.class,
                AABB.ofSize(mc.player.position(), RANGE * 2.0D, RANGE * 2.0D, RANGE * 2.0D));
        JicangguiEntity nearest = null;
        double bestSq = Double.MAX_VALUE;
        for (JicangguiEntity b : bosses) {
            if (!isAliveForBgm(b)) continue;
            double d = mc.player.distanceToSqr(b);
            if (d > RANGE_SQ) continue; // 严格球形半径，排除 AABB 边角 56~97 格超距误触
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
        float targetVol = MAX_VOLUME * (float) Mth.clamp(1.0D - (dist - FULL_RANGE) / (RANGE - FULL_RANGE), 0.0D, 1.0D);
        if (targetVol <= 0.002F) {
            if (active != null) {
                active.targetVolume = 0.0F;
                if (active.isStopped() || active.getRawVolume() <= STOP_VOLUME_EPS) {
                    stop();
                }
            }
            return;
        }

        // 若前一只刚死正在淡出、此时召唤了新季沧癸：直接复用当前仍在活跃的单一实例并平滑拉回音量，绝不另开第二个流！
        if (active != null && !active.isStopped()) {
            active.targetVolume = targetVol;
            if (startGraceTicks == 0 && !sm.isActive(active)) {
                // 声道因 F3+T / 音频设备切换等真正丢失：先按 SoundEvent ID 清空所有残留流再重建单例，绝不对同实例二次 play()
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
        // 启动前强制清理该 BGM 事件在 SoundEngine 中的全部旧声道，从根源杜绝双声道叠放与孤儿循环流
        sm.stop(JicangguiSounds.BGM_BOSS.getId(), SoundSource.MUSIC);

        BossBgmInstance next = new BossBgmInstance();
        next.targetVolume = targetVol;
        active = next;
        startGraceTicks = 8;
        sm.play(next);
    }

    private static boolean isAliveForBgm(JicangguiEntity b) {
        return b.isAlive()
                && !b.isRemoved()
                && !b.isDeadOrDying()
                && !b.isRetreatFading()
                && b.deathTime <= 0
                && !b.isSilent()
                && !"death".equals(b.getActionAnim());
    }

    static boolean isCurrent(BossBgmInstance inst) {
        return active == inst;
    }

    /** Boss 战斗曲是否正在播放（供结构靠近曲在开战时平滑退让，避免双曲叠放）。 */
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
            sm.stop(JicangguiSounds.BGM_BOSS.getId(), SoundSource.MUSIC);
        }
    }

    private static final class BossBgmInstance extends AbstractTickableSoundInstance {
        float targetVolume = 0.0F;
        private int tickCount = 0;

        BossBgmInstance() {
            super(JicangguiSounds.BGM_BOSS.get(), SoundSource.MUSIC, RandomSource.create());
            this.looping = true;
            this.delay = 0;
            this.volume = 0.02F;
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

        /** 单例互斥：若本实例已不是当前活跃单例，SoundEngine.tickNonPaused 会立即销毁其 OpenAL 声道。 */
        @Override
        public boolean canPlaySound() {
            return JicangguiBgmHandler.isCurrent(this);
        }

        @Override
        public void tick() {
            if (!JicangguiBgmHandler.isCurrent(this)) {
                this.stop();
                return;
            }
            tickCount++;
            float diff = targetVolume - this.volume;
            this.volume += Mth.clamp(diff, -0.05F, 0.04F);
            // 防止原版背景音乐与 Boss 战斗曲叠放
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
                    sm.stop(JicangguiSounds.BGM_BOSS.getId(), SoundSource.MUSIC);
                }
            }
        }
    }
}

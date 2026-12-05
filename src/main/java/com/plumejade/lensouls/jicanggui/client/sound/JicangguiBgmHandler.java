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
 */
public final class JicangguiBgmHandler {

    private static final double RANGE = 56.0D;
    private static final double FULL_RANGE = 16.0D;
    /** 与 Level2StaffBgmSound 保持一致的 1.0F 上限（BGM 文件已对齐至同一响度基准） */
    private static final float MAX_VOLUME = 1.0F;

    private static BossBgmInstance active;

    private JicangguiBgmHandler() {
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            stop();
            return;
        }

        List<JicangguiEntity> bosses = mc.level.getEntitiesOfClass(JicangguiEntity.class,
                AABB.ofSize(mc.player.position(), RANGE * 2, RANGE * 2, RANGE * 2));
        JicangguiEntity nearest = null;
        double bestSq = Double.MAX_VALUE;
        for (JicangguiEntity b : bosses) {
            if (!b.isAlive()) continue;
            double d = mc.player.distanceToSqr(b);
            if (d < bestSq) {
                bestSq = d;
                nearest = b;
            }
        }

        SoundManager sm = mc.getSoundManager();
        if (nearest == null) {
            if (active != null) active.targetVolume = 0.0F;
            return;
        }

        double dist = Math.sqrt(bestSq);
        float targetVol = MAX_VOLUME * (float) Mth.clamp(1.0D - (dist - FULL_RANGE) / (RANGE - FULL_RANGE), 0.0D, 1.0D);

        if (active == null || active.isStopped()) {
            active = new BossBgmInstance();
            active.targetVolume = targetVol;
            sm.play(active);
        } else {
            active.targetVolume = targetVol;
            if (!sm.isActive(active)) {
                sm.play(active);
            }
        }
    }

    public static void stop() {
        Minecraft mc = Minecraft.getInstance();
        if (active != null) {
            if (mc.getSoundManager() != null) mc.getSoundManager().stop(active);
            active.forceStop();
            active = null;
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

        void forceStop() {
            this.stop();
        }

        @Override
        public void tick() {
            tickCount++;
            float diff = targetVolume - this.volume;
            this.volume += Mth.clamp(diff, -0.04F, 0.04F);
            // 防止原版背景音乐与 Boss 战斗曲叠放
            if (tickCount % 100 == 0 && targetVolume > 0.05F) {
                Minecraft.getInstance().getMusicManager().stopPlaying();
            }
            if (targetVolume <= 0.001F && this.volume <= 0.01F) {
                this.stop();
                active = null;
            }
        }
    }
}

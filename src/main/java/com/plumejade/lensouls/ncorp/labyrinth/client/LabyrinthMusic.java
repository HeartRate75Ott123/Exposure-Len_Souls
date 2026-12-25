package com.plumejade.lensouls.ncorp.labyrinth.client;

import com.plumejade.lensouls.sound.ModSounds;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import static com.plumejade.lensouls.ncorp.labyrinth.Labyrinth.*;

/**
 * 镜像迷宫音乐控制器：
 * ARRIVE/CORRIDOR/TALK 循环播放场景探索 BGM（{@code labyrinth_bgm.ogg}）；
 * TWITCH 阶段淡出，进入 FIGHT 后交给 {@code Level2StaffBossBgmHandler} 接管战斗 {@code bgm.ogg}。
 */
@OnlyIn(Dist.CLIENT)
final class LabyrinthMusic extends AbstractTickableSoundInstance {
    private static LabyrinthMusic active;
    private static boolean wantAmbient;
    private float fadeStep;

    private LabyrinthMusic(SoundEvent event) {
        super(event, SoundSource.MUSIC, RandomSource.create());
        this.looping = true;
        this.relative = true;
        this.attenuation = Attenuation.NONE;
        this.volume = 0.02F;
    }

    static void onStageChange(int stage) {
        wantAmbient = (stage == ARRIVE || stage == CORRIDOR || stage == TALK);
        if (!wantAmbient && active != null) {
            active.fadeStep = active.volume / 18.0F;
        }
        if (wantAmbient) manage();
    }

    static void manage() {
        var mc = LabyrinthClient.mc();
        if (mc.options.getSoundSourceVolume(SoundSource.MUSIC) <= 0.0F
                || mc.options.getSoundSourceVolume(SoundSource.MASTER) <= 0.0F) {
            clear();
            return;
        }
        if (wantAmbient) {
            mc.getMusicManager().stopPlaying();
            if (active == null) {
                active = new LabyrinthMusic(ModSounds.LEVEL2_STAFF_LABYRINTH_BGM.get());
                mc.getSoundManager().play(active);
            } else if (!mc.getSoundManager().isActive(active)) {
                mc.getSoundManager().play(active);
            }
        }
    }

    static void clear() {
        wantAmbient = false;
        if (active != null) {
            active.stop();
            LabyrinthClient.mc().getSoundManager().stop(active);
            active = null;
        }
    }

    @Override
    public void tick() {
        if (!wantAmbient) {
            float step = fadeStep > 0.001F ? fadeStep : 0.05F;
            volume = Math.max(0.0F, volume - step);
            if (volume <= 0.004F) {
                stop();
                if (active == this) active = null;
            }
        } else {
            volume = Math.min(0.88F, volume + 0.05F);
        }
    }
}

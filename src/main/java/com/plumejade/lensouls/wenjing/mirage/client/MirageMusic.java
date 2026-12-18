package com.plumejade.lensouls.wenjing.mirage.client;

import com.plumejade.lensouls.wenjing.registry.WenJingSounds;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import static com.plumejade.lensouls.wenjing.mirage.Mirage.*;
import static com.plumejade.lensouls.wenjing.mirage.client.MirageClient.mc;

final class MirageMusic extends AbstractTickableSoundInstance {
    private static MirageMusic current, tail;
    private static SoundEvent wanted;
    private static int grace;
    private float fade;

    private MirageMusic(SoundEvent music) {
        super(music, SoundSource.MUSIC, RandomSource.create());
        looping = music != WenJingSounds.OVERTURE.get();
        relative = true;
        attenuation = Attenuation.NONE;
        // Overture already has a soft musical intro; start at 1.0f immediately to eliminate 0.4s fade-in lag!
        volume = (music == WenJingSounds.OVERTURE.get()) ? 1.0f : 0.02f;
    }

    static void change(int stage) {
        if (stage == FIGHT && wanted == WenJingSounds.OVERTURE.get()) return;
        SoundEvent next = switch (stage) {
            case INTRO -> WenJingSounds.OVERTURE.get();
            case FIGHT -> WenJingSounds.DUEL.get();
            case LEAVE -> null;
            case POEM, EXIT -> WenJingSounds.POEM.get();
            default -> WenJingSounds.MEMORY.get();
        };
        if (wanted == next) return;
        wanted = next;
        halt(tail);
        tail = current;
        current = null;
        if (tail != null) tail.fade = tail.volume / (stage == POEM ? 50 : stage == INTRO ? 4 : 8);
        manage();
    }

    static void manage() {
        var sm = mc().getSoundManager();
        if (mc().options.getSoundSourceVolume(SoundSource.MUSIC) <= 0 || mc().options.getSoundSourceVolume(SoundSource.MASTER) <= 0) {
            halt(current);
            halt(tail);
            current = tail = null;
            return;
        }
        if (current != null && --grace <= 0 && !sm.isActive(current)) {
            halt(current);
            current = null;
            if (wanted == WenJingSounds.OVERTURE.get() && MirageClient.stage() == FIGHT) wanted = WenJingSounds.DUEL.get();
        }
        if (current == null && wanted != null) {
            if (MirageClient.stage() == FIGHT && wanted == WenJingSounds.OVERTURE.get()) wanted = WenJingSounds.DUEL.get();
            mc().getMusicManager().stopPlaying();
            current = new MirageMusic(wanted);
            grace = 30;
            sm.play(current);
        }
    }

    private static void halt(MirageMusic track) {
        if (track != null) {
            track.stop();
            mc().getSoundManager().stop(track);
        }
    }

    static void clear() {
        halt(current);
        halt(tail);
        current = tail = null;
        wanted = null;
    }

    @Override
    public void tick() {
        if (this == tail) {
            volume = Math.max(0, volume - fade);
            if (volume <= 0.002f) {
                stop();
                tail = null;
            }
        } else if (this == current) {
            volume = Math.min(1f, volume + 0.125f);
            if (mc().player != null && mc().player.tickCount % 80 == 0) mc().getMusicManager().stopPlaying();
        } else {
            stop();
        }
    }
}

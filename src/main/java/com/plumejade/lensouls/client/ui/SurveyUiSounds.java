package com.plumejade.lensouls.client.ui;

import com.plumejade.lensouls.sound.ModSounds;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * 「白雾测绘」UI 轻量交互微音效播放器（Wyzowl SFX Kit）。
 * <p>
 * 统一节流冷却与克制音量，保证清脆跟手、绝不喧宾夺主或连发炸耳。
 */
@OnlyIn(Dist.CLIENT)
public final class SurveyUiSounds {

    private static long lastHoverMs = 0L;
    private static long lastTapMs = 0L;
    private static long lastConfirmMs = 0L;
    private static long lastToggleMs = 0L;
    private static long lastSwitchMs = 0L;
    private static long lastOpenMs = 0L;
    private static long lastCloseMs = 0L;

    private SurveyUiSounds() {}

    public static void playHover() {
        playHover(0f);
    }

    public static void playHover(float pitchOffset) {
        long now = Util.getMillis();
        if (now - lastHoverMs < 55L) return;
        lastHoverMs = now;
        float pitch = Math.max(0.92f, Math.min(1.15f, 1.0f + pitchOffset));
        play(ModSounds.UI_SURVEY_HOVER, pitch, 0.42f);
    }

    public static void playTap() {
        long now = Util.getMillis();
        if (now - lastTapMs < 35L) return;
        lastTapMs = now;
        play(ModSounds.UI_SURVEY_TAP, 1.0f, 0.66f);
    }

    public static void playConfirm() {
        long now = Util.getMillis();
        if (now - lastConfirmMs < 45L) return;
        lastConfirmMs = now;
        play(ModSounds.UI_SURVEY_CONFIRM, 1.0f, 0.80f);
    }

    public static void playToggle(boolean on) {
        long now = Util.getMillis();
        if (now - lastToggleMs < 35L) return;
        lastToggleMs = now;
        play(on ? ModSounds.UI_SURVEY_TOGGLE_ON : ModSounds.UI_SURVEY_TOGGLE_OFF, 1.0f, 0.66f);
    }

    public static void playSwitch() {
        long now = Util.getMillis();
        if (now - lastSwitchMs < 50L) return;
        lastSwitchMs = now;
        play(ModSounds.UI_SURVEY_SWITCH, 1.04f, 0.70f);
    }

    public static void playOpen() {
        long now = Util.getMillis();
        if (now - lastOpenMs < 80L) return;
        lastOpenMs = now;
        play(ModSounds.UI_SURVEY_OPEN, 1.0f, 0.60f);
    }

    public static void playClose() {
        long now = Util.getMillis();
        if (now - lastCloseMs < 80L) return;
        lastCloseMs = now;
        play(ModSounds.UI_SURVEY_CLOSE, 1.0f, 0.56f);
    }

    private static void play(DeferredHolder<SoundEvent, SoundEvent> holder, float pitch, float volume) {
        if (holder == null || !holder.isBound()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getSoundManager() == null) return;
        mc.getSoundManager().play(SimpleSoundInstance.forUI(holder.get(), pitch, volume));
    }
}

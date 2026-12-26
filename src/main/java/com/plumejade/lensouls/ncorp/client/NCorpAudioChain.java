package com.plumejade.lensouls.ncorp.client;

import com.plumejade.lensouls.sound.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * N公司2级员工音效串联器（客户端）。
 * <p>
 * 负责将「蓄焦（charge）」与「快门释放（shot）」毫秒级串联：
 * 蓄焦播完（或到达预设衔接时刻）立即触发快门释放；
 * 若关联实体在蓄焦期间被破刹/打断/死亡/移除，则自动中止尚未触发的释放音效。
 */
@OnlyIn(Dist.CLIENT)
public final class NCorpAudioChain {

    private static final class PendingShot {
        final int entityId; // -1 表示 UI 全屏音效（不随实体中断）
        final long triggerAtNanos;
        final float volume;
        final float pitch;
        final boolean ui;
        final SoundInstance chargeInstance;
        final SoundEvent followUpEvent;

        PendingShot(int entityId, long triggerAtNanos, float volume, float pitch, boolean ui,
                    SoundInstance chargeInstance, SoundEvent followUpEvent) {
            this.entityId = entityId;
            this.triggerAtNanos = triggerAtNanos;
            this.volume = volume;
            this.pitch = pitch;
            this.ui = ui;
            this.chargeInstance = chargeInstance;
            this.followUpEvent = followUpEvent;
        }
    }

    private static final List<PendingShot> PENDING = new ArrayList<>();

    private NCorpAudioChain() {
    }

    /** 战斗用蓄焦（1.20s，对齐 2.00s 三段式聚焦拍摄 tick 5 -> tick 29）→ 无缝衔接快门释放（camera_shot）。 */
    public static void playCombatCameraChain(Entity entity, float volume, float pitch) {
        // 使用 camera_charge.ogg（有效段 0.02~0.95s，0.85 音高拉至 ~1.12s 紧接 1.20s 快门）
        playEntityChain(entity, ModSounds.LEVEL2_STAFF_CAMERA_CHARGE.get(), 1.20F, volume, pitch * 0.85F);
    }

    /** 开罐进维屏幕特效第一下：立即播放 camera_shoot（UI 声道）；第二下 camera_shot 在进入维度（ARRIVE）瞬间触发。 */
    public static void playEntryCameraChain(float volume, float pitch) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        mc.getSoundManager().play(SimpleSoundInstance.forUI(
                ModSounds.LEVEL2_STAFF_CAMERA_SHOOT.get(), pitch, volume));
    }

    /** 在指定实体位置播放蓄焦并在 {@code delaySec} 秒后串联播放快门释放。 */
    public static void playEntityChain(Entity entity, SoundEvent chargeEvent, float delaySec, float volume, float pitch) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || entity == null) return;
        SimpleSoundInstance charge = new SimpleSoundInstance(
                chargeEvent, SoundSource.HOSTILE, volume, pitch,
                mc.level.random, entity.getX(), entity.getEyeY(), entity.getZ());
        mc.getSoundManager().play(charge);
        long delayNanos = (long) (delaySec * 1_000_000_000L);
        PENDING.add(new PendingShot(entity.getId(), System.nanoTime() + delayNanos, volume, pitch, false,
                charge, ModSounds.LEVEL2_STAFF_CAMERA_SHOT.get()));
    }

    /** 中止指定实体的蓄焦-释放链路（破刹/打断/死亡时调用）。 */
    public static void cancelForEntity(int entityId) {
        Minecraft mc = Minecraft.getInstance();
        Iterator<PendingShot> it = PENDING.iterator();
        while (it.hasNext()) {
            PendingShot p = it.next();
            if (p.entityId == entityId) {
                if (p.chargeInstance != null && mc.getSoundManager() != null) {
                    mc.getSoundManager().stop(p.chargeInstance);
                }
                it.remove();
            }
        }
    }

    public static void clear() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getSoundManager() != null) {
            for (PendingShot p : PENDING) {
                if (p.chargeInstance != null) mc.getSoundManager().stop(p.chargeInstance);
            }
        }
        PENDING.clear();
    }

    public static void onClientTick(ClientTickEvent.Post event) {
        if (PENDING.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;
        long now = System.nanoTime();
        Iterator<PendingShot> it = PENDING.iterator();
        while (it.hasNext()) {
            PendingShot p = it.next();
            if (!p.ui && p.entityId >= 0) {
                Entity e = mc.level.getEntity(p.entityId);
                if (e == null || !e.isAlive()) {
                    if (p.chargeInstance != null) mc.getSoundManager().stop(p.chargeInstance);
                    it.remove();
                    continue;
                }
                if (now >= p.triggerAtNanos) {
                    if (p.chargeInstance != null && mc.getSoundManager() != null) {
                        mc.getSoundManager().stop(p.chargeInstance);
                    }
                    it.remove();
                    SimpleSoundInstance shot = new SimpleSoundInstance(
                            p.followUpEvent, SoundSource.HOSTILE,
                            p.volume * 1.15F, 1.0F, mc.level.random,
                            e.getX(), e.getEyeY(), e.getZ());
                    mc.getSoundManager().play(shot);
                }
            } else if (now >= p.triggerAtNanos) {
                it.remove();
                mc.getSoundManager().play(SimpleSoundInstance.forUI(
                        p.followUpEvent, p.pitch, p.volume));
            }
        }
    }
}

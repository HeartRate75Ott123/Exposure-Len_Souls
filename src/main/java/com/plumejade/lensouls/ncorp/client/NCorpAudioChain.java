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

        PendingShot(int entityId, long triggerAtNanos, float volume, float pitch, boolean ui, SoundInstance chargeInstance) {
            this.entityId = entityId;
            this.triggerAtNanos = triggerAtNanos;
            this.volume = volume;
            this.pitch = pitch;
            this.ui = ui;
            this.chargeInstance = chargeInstance;
        }
    }

    private static final List<PendingShot> PENDING = new ArrayList<>();

    private NCorpAudioChain() {
    }

    /** 战斗用蓄焦（1.20s，对齐 2.00s 三段式聚焦拍摄 tick 5 -> tick 29）→ 无缝衔接快门释放（camera_shot）。 */
    public static void playCombatCameraChain(Entity entity, float volume, float pitch) {
        playEntityChain(entity, ModSounds.LEVEL2_STAFF_CAMERA_CHARGE_COMBAT.get(), 1.20F, volume, pitch * 1.38F);
    }

    /** 进维演出用蓄焦（2.80s）→ 无缝衔接快门释放（camera_shot），走 UI 声道。 */
    public static void playEntryCameraChain(float volume, float pitch) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        SoundInstance charge = SimpleSoundInstance.forUI(ModSounds.LEVEL2_STAFF_CAMERA_CHARGE_ENTRY.get(), pitch, volume);
        mc.getSoundManager().play(charge);
        long delayNanos = (long) (2.76F * 1_000_000_000L);
        PENDING.add(new PendingShot(-1, System.nanoTime() + delayNanos, volume, pitch, true, charge));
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
        PENDING.add(new PendingShot(entity.getId(), System.nanoTime() + delayNanos, volume, pitch, false, charge));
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
                            ModSounds.LEVEL2_STAFF_CAMERA_SHOT.get(), SoundSource.HOSTILE,
                            p.volume * 1.15F, 1.0F, mc.level.random,
                            e.getX(), e.getEyeY(), e.getZ());
                    mc.getSoundManager().play(shot);
                }
            } else if (now >= p.triggerAtNanos) {
                it.remove();
                mc.getSoundManager().play(SimpleSoundInstance.forUI(
                        ModSounds.LEVEL2_STAFF_CAMERA_SHOT.get(), p.pitch, p.volume));
            }
        }
    }
}

package com.plumejade.lensouls.client;

import com.plumejade.lensouls.boss.FreezeRejectParticlePacket;
import com.plumejade.lensouls.boss.ToughnessFeedbackPacket;
import com.plumejade.lensouls.boss.ToughnessHitSoundPacket;
import com.plumejade.lensouls.boss.ToughnessParticlePacket;
import com.plumejade.lensouls.client.phantom.SwarmPhantomClient;
import com.plumejade.lensouls.network.SwarmPhantomPacket;
import com.plumejade.lensouls.sound.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.Random;

/**
 * S2C 包客户端处理（音效 / 世界特效 / 弹窗）。
 */
public class ClientPacketHandlers {

    private ClientPacketHandlers() {
    }

    public static void handleSwarmPhantom(SwarmPhantomPacket packet) {
        Level level = Minecraft.getInstance().level;
        if (level == null) return;
        SwarmPhantomClient.put(packet.getEntityId(), packet.getRemainingTicks(), level.getGameTime());
    }

    public static void handleToughnessFeedback(ToughnessFeedbackPacket packet) {
        com.plumejade.lensouls.client.fx.ToughnessImpactScreenFx.trigger(
                packet.getEntityId(),
                packet.getShooterEntityId(),
                packet.getHitKind(),
                packet.getPower(), packet.gold());
    }

    public static void handleFilterAppliedFx(com.plumejade.lensouls.network.FilterAppliedFxPacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.level instanceof ClientLevel clientLevel)) return;
        Entity target = clientLevel.getEntity(packet.getEntityId());
        if (target == null) return;
        if (packet.isSuppress()) {
            com.plumejade.lensouls.client.fx.WorldFxBursts.elementSuppress(
                    clientLevel, target, packet.getR(), packet.getG(), packet.getB());
        } else {
            com.plumejade.lensouls.client.fx.WorldFxBursts.filterApplied(
                    clientLevel, target, packet.getR(), packet.getG(), packet.getB());
        }
    }

    public static void handleFilterItemPopup(com.plumejade.lensouls.network.FilterItemPopupPacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        ItemStack icon = packet.icon();
        if (icon == null || icon.isEmpty()) return;
        mc.gameRenderer.displayItemActivation(icon);
    }

    public static void handleHudHint(com.plumejade.lensouls.network.HudHintPacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        com.plumejade.lensouls.client.feather.FeatherToast.show(packet.text());
        if (mc.gui != null) mc.gui.setOverlayMessage(net.minecraft.network.chat.Component.empty(), false);
    }

    public static void handleToughnessHitSound(ToughnessHitSoundPacket packet) {
        Minecraft mc = Minecraft.getInstance();
        Level level = mc.level;
        if (level == null) return;

        Entity entity = level.getEntity(packet.getEntityId());
        if (!(entity instanceof LivingEntity le) || !le.isAlive()) return;

        SoundEvent sound = packet.isFail() ? ModSounds.TOUGHNESS_FAIL.get() : ModSounds.TOUGHNESS_CHANGE.get();
        Random rng = new Random();
        float volume = 0.7f + rng.nextFloat() * 0.5f;
        float pitch = 0.8f + rng.nextFloat() * 0.4f;

        level.playLocalSound(
                le.getX(), le.getY() + le.getBbHeight() * 0.5, le.getZ(),
                sound,
                SoundSource.PLAYERS,
                volume, pitch,
                false
        );
    }

    /** 旧白霸体 HUD 叉号 / 虚弱图标已由胸口菱形核心微电反馈接管，此入口静默兼容旧包。 */
    public static void handleVitalStrikeReject(com.plumejade.lensouls.network.VitalStrikeRejectPacket packet) {
    }

    /** 兼容入口：转交胸口核心要害贯穿爆发。 */
    public static void handleVitalStrikeFx(com.plumejade.lensouls.network.VitalStrikeFxPacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.level instanceof ClientLevel clientLevel)) return;
        Entity target = clientLevel.getEntity(packet.getEntityId());
        if (!(target instanceof LivingEntity le)) return;
        com.plumejade.lensouls.client.fx.WorldFxBursts.toughnessCoreBurst(
                clientLevel, le, ToughnessFeedbackPacket.KIND_VITAL, 1.1f);
    }

    /** 旧韧性飞溅/十字/冲击波粒子已彻底移除。 */
    public static void handleToughnessParticle(ToughnessParticlePacket packet) {
    }

    /** 时间定格被拒：改为半成型银冰时计碎裂（无旧天青平行四边形与蓝魂火粒子）。 */
    public static void handleFreezeRejectParticle(FreezeRejectParticlePacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.level instanceof ClientLevel cl)) return;
        Entity entity = cl.getEntity(packet.getEntityId());
        if (!(entity instanceof LivingEntity le) || !le.isAlive()) return;
        com.plumejade.lensouls.client.fx.WorldFxBursts.freezeReject(cl, le);
    }
}

package com.plumejade.lensouls.handler;

import com.plumejade.lensouls.network.TargetHudSyncPacket;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 服务端注视目标同步管理器：仅向每个玩家按需推送其当前准星指向的那一只生物的数据。
 */
public final class TargetHudServerTracker {

    private static final double MAX_TRACK_DIST_SQR = 48.0 * 48.0;
    private static final int POLL_INTERVAL_TICKS = 4;
    private static final int FORCE_REFRESH_TICKS = 20;

    private static final class SubState {
        int entityId;
        long lastSignature = Long.MIN_VALUE;
        long lastSentTick = Long.MIN_VALUE;

        SubState(int entityId) {
            this.entityId = entityId;
        }
    }

    private static final Map<UUID, SubState> SUBS = new ConcurrentHashMap<>();
    private static long serverTicks = 0L;

    private TargetHudServerTracker() {}

    public static void onSubscribe(ServerPlayer player, int entityId) {
        if (entityId < 0) {
            SUBS.remove(player.getUUID());
            return;
        }
        SubState state = new SubState(entityId);
        SUBS.put(player.getUUID(), state);
        pushSnapshot(player, state, true);
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        SUBS.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        serverTicks++;
        if ((serverTicks % POLL_INTERVAL_TICKS) != 0 || SUBS.isEmpty()) return;

        MinecraftServer server = event.getServer();
        Iterator<Map.Entry<UUID, SubState>> it = SUBS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, SubState> entry = it.next();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null || player.isRemoved()) {
                it.remove();
                continue;
            }
            if (!pushSnapshot(player, entry.getValue(), false)) {
                it.remove();
            }
        }
    }

    public static void clearAll() {
        SUBS.clear();
        serverTicks = 0L;
    }

    /**
     * @return false 表示目标已不存在或超出距离，调用方可移除订阅
     */
    private static boolean pushSnapshot(ServerPlayer player, SubState state, boolean force) {
        Entity raw = player.level().getEntity(state.entityId);
        if (!(raw instanceof LivingEntity target) || raw.isRemoved() || !target.isAlive()) {
            return false;
        }
        if (target.distanceToSqr(player) > MAX_TRACK_DIST_SQR) {
            return false;
        }

        float hp = target.getHealth();
        float maxHp = target.getMaxHealth();
        float armor = (float) target.getAttributeValue(Attributes.ARMOR);
        float armorTough = (float) target.getAttributeValue(Attributes.ARMOR_TOUGHNESS);

        List<TargetHudSyncPacket.EffectEntry> effects = new ArrayList<>();
        for (MobEffectInstance inst : target.getActiveEffects()) {
            if (!inst.isVisible() && inst.getDuration() == 0) continue;
            ResourceLocation id = BuiltInRegistries.MOB_EFFECT.getKey(inst.getEffect().value());
            if (id == null) continue;
            int dur = inst.isInfiniteDuration() ? -1 : inst.getDuration();
            effects.add(new TargetHudSyncPacket.EffectEntry(id, inst.getAmplifier(), dur, inst.isAmbient()));
        }
        // 稳定排序：优先保持 ID 顺序，防止药水顺序来回跳动
        effects.sort(Comparator.comparing(e -> e.effectId().toString()));

        long sig = computeSignature(hp, maxHp, armor, armorTough, effects);
        if (force || sig != state.lastSignature || (serverTicks - state.lastSentTick) >= FORCE_REFRESH_TICKS) {
            state.lastSignature = sig;
            state.lastSentTick = serverTicks;
            PacketDistributor.sendToPlayer(player, new TargetHudSyncPacket(
                    state.entityId, hp, maxHp, armor, armorTough, effects));
        }
        return true;
    }

    private static long computeSignature(float hp, float maxHp, float armor, float armorTough,
                                         List<TargetHudSyncPacket.EffectEntry> effects) {
        long h = 1469598103934665603L;
        h = (h ^ Float.floatToIntBits(hp)) * 1099511628211L;
        h = (h ^ Float.floatToIntBits(maxHp)) * 1099511628211L;
        h = (h ^ Float.floatToIntBits(armor)) * 1099511628211L;
        h = (h ^ Float.floatToIntBits(armorTough)) * 1099511628211L;
        for (TargetHudSyncPacket.EffectEntry e : effects) {
            h = (h ^ e.effectId().hashCode()) * 1099511628211L;
            h = (h ^ e.amplifier()) * 1099511628211L;
            // 倒计时按秒级参与签名，避免每秒 20 tick 变化导致高频发包（客户端帧间自行平滑递减）
            int durSec = e.durationTicks() < 0 ? -1 : (e.durationTicks() / 20);
            h = (h ^ durSec) * 1099511628211L;
        }
        return h;
    }
}

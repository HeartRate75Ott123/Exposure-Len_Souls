package com.plumejade.lensouls.negative.economy;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.plumejade.lensouls.LenSouls;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.HashMap;
import java.util.Map;

/**
 * 负能量个人货币持久化附件（服务端权威，不占物品栏格子）。
 * <p>
 * 死亡与下线保留；通过 {@link NegativeEnergySyncPacket} 同步到客户端用于背包左下角外缘 HUD 与商店顶栏。
 */
public final class NegativeEnergyAttachments {

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, LenSouls.MODID);

    public static final int MAX_TRACKED_KILL_COUNT = 5;

    public record KillResult(Data data, int gain, int nextGain) {}

    public record Data(boolean unlocked, int balance, Map<String, Integer> killCounts) {
        public static final Data EMPTY = new Data(false, 0, Map.of());

        public static final Codec<Data> CODEC = RecordCodecBuilder.create(inst -> inst.group(
                Codec.BOOL.fieldOf("unlocked").forGetter(Data::unlocked),
                Codec.INT.fieldOf("balance").forGetter(Data::balance),
                Codec.unboundedMap(Codec.STRING, Codec.INT)
                        .optionalFieldOf("killCounts", Map.of())
                        .forGetter(Data::killCounts)
        ).apply(inst, (unlocked, balance, map) ->
                new Data(unlocked, Math.max(0, balance), Map.copyOf(map))));

        public Data unlock() {
            if (this.unlocked) return this;
            return new Data(true, this.balance, this.killCounts);
        }

        public Data addBalance(int delta) {
            if (delta == 0) return this;
            long next = (long) this.balance + (long) delta;
            int clamped = (int) Math.max(0L, Math.min(Integer.MAX_VALUE, next));
            return new Data(this.unlocked, clamped, this.killCounts);
        }

        public Data trySpend(int cost) {
            if (cost < 0 || this.balance < cost) {
                return null;
            }
            return new Data(this.unlocked, this.balance - cost, this.killCounts);
        }

        public KillResult recordValidKill(String entityId) {
            int prior = Math.max(0, this.killCounts.getOrDefault(entityId, 0));
            int gain = gainForPriorKills(prior);
            int updatedCount = Math.min(MAX_TRACKED_KILL_COUNT, prior + 1);
            int nextGain = gainForPriorKills(updatedCount);
            Map<String, Integer> nextMap = new HashMap<>(this.killCounts);
            nextMap.put(entityId, updatedCount);
            long nextBal = (long) this.balance + (long) gain;
            int clampedBal = (int) Math.min(Integer.MAX_VALUE, nextBal);
            return new KillResult(new Data(this.unlocked, clampedBal, Map.copyOf(nextMap)), gain, nextGain);
        }
    }

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Data>> NEGATIVE_ENERGY =
            ATTACHMENTS.register("negative_energy", () ->
                    AttachmentType.builder(() -> Data.EMPTY)
                            .serialize(Data.CODEC)
                            .copyOnDeath()
                            .build());

    private NegativeEnergyAttachments() {}

    /** 按已有同种击杀次数计算本次负能量收益：8 / 6 / 4 / 2 / 1（之后恒为 1）。 */
    public static int gainForPriorKills(int priorKills) {
        return switch (priorKills) {
            case 0 -> 8;
            case 1 -> 6;
            case 2 -> 4;
            case 3 -> 2;
            default -> 1;
        };
    }

    public static void register(IEventBus modEventBus) {
        ATTACHMENTS.register(modEventBus);
    }

    public static void registerEvents() {
        NeoForge.EVENT_BUS.addListener(NegativeEnergyAttachments::onPlayerLoggedIn);
        NeoForge.EVENT_BUS.addListener(NegativeEnergyAttachments::onPlayerRespawn);
        NeoForge.EVENT_BUS.addListener(NegativeEnergyAttachments::onPlayerChangedDimension);
    }

    private static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            NegativeEnergySyncPacket.syncTo(sp);
        }
    }

    private static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            NegativeEnergySyncPacket.syncTo(sp);
        }
    }

    private static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            NegativeEnergySyncPacket.syncTo(sp);
        }
    }
}

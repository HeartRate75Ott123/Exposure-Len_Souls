package com.plumejade.lensouls.network;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.client.hud.TargetHudClientCache;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * S2C：单只注视目标生物的精确信息快照（血量、护甲、原版盔甲韧性、完整药水列表）。
 * <p>
 * 原版客户端不接收非玩家生物的药水实例列表，因此通过按需单目标同步补齐。
 */
public record TargetHudSyncPacket(
        int entityId,
        float health,
        float maxHealth,
        float armor,
        float armorToughness,
        List<EffectEntry> effects
) implements CustomPacketPayload {

    public record EffectEntry(ResourceLocation effectId, int amplifier, int durationTicks, boolean ambient) {}

    public static final CustomPacketPayload.Type<TargetHudSyncPacket> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "target_hud_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, TargetHudSyncPacket> STREAM_CODEC =
            StreamCodec.ofMember(TargetHudSyncPacket::encode, TargetHudSyncPacket::new);

    private TargetHudSyncPacket(RegistryFriendlyByteBuf buf) {
        this(
                buf.readVarInt(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readFloat(),
                decodeEffects(buf)
        );
    }

    private static List<EffectEntry> decodeEffects(RegistryFriendlyByteBuf buf) {
        int count = Math.min(64, Math.max(0, buf.readVarInt()));
        List<EffectEntry> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            ResourceLocation id = buf.readResourceLocation();
            int amp = buf.readVarInt();
            int dur = buf.readVarInt();
            boolean ambient = buf.readBoolean();
            list.add(new EffectEntry(id, amp, dur, ambient));
        }
        return List.copyOf(list);
    }

    private void encode(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(entityId);
        buf.writeFloat(health);
        buf.writeFloat(maxHealth);
        buf.writeFloat(armor);
        buf.writeFloat(armorToughness);
        int count = Math.min(64, effects.size());
        buf.writeVarInt(count);
        for (int i = 0; i < count; i++) {
            EffectEntry e = effects.get(i);
            buf.writeResourceLocation(e.effectId());
            buf.writeVarInt(e.amplifier());
            buf.writeVarInt(e.durationTicks());
            buf.writeBoolean(e.ambient());
        }
    }

    @Override
    @NotNull
    public CustomPacketPayload.Type<TargetHudSyncPacket> type() {
        return TYPE;
    }

    public static void handle(TargetHudSyncPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> TargetHudClientCache.update(packet));
    }
}

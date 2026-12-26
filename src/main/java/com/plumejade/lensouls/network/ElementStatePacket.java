package com.plumejade.lensouls.network;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.damage.ElementDamage;
import com.plumejade.lensouls.effect.ElementInfusionEffect;
import com.plumejade.lensouls.effect.ModEffects;
import com.plumejade.lensouls.effect.SoulDotEffect;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// Bits 0..3 are active elements, bits 4..7 are suppressions. No gameplay state is changed.
public record ElementStatePacket(int entityId, int mask) implements CustomPacketPayload {
    public static final Type<ElementStatePacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "element_visual_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ElementStatePacket> CODEC =
            StreamCodec.of((buf, p) -> buf.writeVarInt(p.entityId).writeByte(p.mask),
                    buf -> new ElementStatePacket(buf.readVarInt(), buf.readUnsignedByte()));

    public static int bit(ElementDamage element) {
        return switch (element) {
            case FIRE -> 1;
            case WATER -> 2;
            case EARTH -> 4;
            case ENDER -> 8;
            default -> 0;
        };
    }

    public static int capture(LivingEntity entity) {
        int mask = 0;
        for (var instance : entity.getActiveEffects()) {
            var effect = instance.getEffect().value();
            if (effect instanceof ElementInfusionEffect infusion) mask |= bit(infusion.getElement());
            else if (effect instanceof SoulDotEffect soul) mask |= bit(soul.getElement());
            else if (effect == ModEffects.SUPPRESS_FIRE.get()) mask |= 16;
            else if (effect == ModEffects.SUPPRESS_WATER.get()) mask |= 32;
            else if (effect == ModEffects.SUPPRESS_EARTH.get()) mask |= 64;
            else if (effect == ModEffects.SUPPRESS_ENDER.get()) mask |= 128;
        }
        return mask;
    }

    @Override public Type<ElementStatePacket> type() { return TYPE; }

    public static void handle(ElementStatePacket packet, IPayloadContext context) {
        context.enqueueWork(() -> com.plumejade.lensouls.client.fx.ElementAuraRenderer.sync(
                packet.entityId, packet.mask));
    }
}

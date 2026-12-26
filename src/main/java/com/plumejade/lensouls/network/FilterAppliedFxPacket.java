package com.plumejade.lensouls.network;

import com.plumejade.lensouls.LenSouls;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/**
 * S2C：药水玻璃板滤镜施加（{@code suppress = false}）与元素抑制（{@code suppress = true}）分流包。
 */
public class FilterAppliedFxPacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<FilterAppliedFxPacket> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "filter_applied_fx"));

    public static final StreamCodec<RegistryFriendlyByteBuf, FilterAppliedFxPacket> STREAM_CODEC =
            StreamCodec.ofMember(FilterAppliedFxPacket::encode, FilterAppliedFxPacket::new);

    private final int entityId;
    private final float r;
    private final float g;
    private final float b;
    private final boolean suppress;

    public FilterAppliedFxPacket(int entityId, float r, float g, float b) {
        this(entityId, r, g, b, false);
    }

    public FilterAppliedFxPacket(int entityId, float r, float g, float b, boolean suppress) {
        this.entityId = entityId;
        this.r = r;
        this.g = g;
        this.b = b;
        this.suppress = suppress;
    }

    private FilterAppliedFxPacket(RegistryFriendlyByteBuf buf) {
        this.entityId = buf.readInt();
        this.r = buf.readFloat();
        this.g = buf.readFloat();
        this.b = buf.readFloat();
        this.suppress = buf.readBoolean();
    }

    private void encode(RegistryFriendlyByteBuf buf) {
        buf.writeInt(entityId);
        buf.writeFloat(r);
        buf.writeFloat(g);
        buf.writeFloat(b);
        buf.writeBoolean(suppress);
    }

    @Override
    @NotNull
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public int getEntityId() {
        return entityId;
    }

    public float getR() {
        return r;
    }

    public float getG() {
        return g;
    }

    public float getB() {
        return b;
    }

    public boolean isSuppress() {
        return suppress;
    }

    public static void handle(FilterAppliedFxPacket packet, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            try {
                com.plumejade.lensouls.client.ClientPacketHandlers.handleFilterAppliedFx(packet);
            } catch (RuntimeException ex) {
                com.plumejade.lensouls.LenSouls.LOGGER.error("Filter/suppression FX", ex);
            }
        });
    }
}

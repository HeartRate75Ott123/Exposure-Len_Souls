package com.plumejade.lensouls.boss;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.client.ClientPacketHandlers;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/**
 * S2C：韧性核心受拍爆发反馈（广播给追踪者；仅 {@code shooterEntityId == 本地玩家} 触发镜头震动）。
 */
public class ToughnessFeedbackPacket implements CustomPacketPayload {

    public static final byte KIND_GRAY = 0;
    public static final byte KIND_GOLD = 1;
    public static final byte KIND_BREAK = 2;
    public static final byte KIND_IMMUNE = 3;
    public static final byte KIND_VITAL = 4;
    public static final byte KIND_STUNNED_HIT = 5;

    public static final CustomPacketPayload.Type<ToughnessFeedbackPacket> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "toughness_feedback"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ToughnessFeedbackPacket> STREAM_CODEC =
            StreamCodec.ofMember(ToughnessFeedbackPacket::encode, ToughnessFeedbackPacket::new);

    private final int entityId;
    private final int shooterEntityId;
    private final byte hitKind;
    private final float power;
    private final float gold;
    public float gold() { return gold; }

    public ToughnessFeedbackPacket(int entityId, int shooterEntityId, byte hitKind, float power) {
        this(entityId, shooterEntityId, hitKind, power, 0F);
    }

    public ToughnessFeedbackPacket(int entityId, int shooterEntityId, byte hitKind, float power, float gold) {
        this.gold = gold;
        this.entityId = entityId;
        this.shooterEntityId = shooterEntityId;
        this.hitKind = hitKind;
        this.power = power;
    }

    private ToughnessFeedbackPacket(RegistryFriendlyByteBuf buf) {
        this.entityId = buf.readInt();
        this.shooterEntityId = buf.readInt();
        this.hitKind = buf.readByte();
        this.power = buf.readFloat();
        gold = buf.readFloat();
    }

    private void encode(RegistryFriendlyByteBuf buf) {
        buf.writeInt(entityId);
        buf.writeInt(shooterEntityId);
        buf.writeByte(hitKind);
        buf.writeFloat(power);
        buf.writeFloat(gold);
    }

    @Override
    @NotNull
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public int getEntityId() {
        return entityId;
    }

    public int getShooterEntityId() {
        return shooterEntityId;
    }

    public byte getHitKind() {
        return hitKind;
    }

    public float getPower() {
        return power;
    }

    public static void handle(ToughnessFeedbackPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> ClientPacketHandlers.handleToughnessFeedback(packet));
    }
}

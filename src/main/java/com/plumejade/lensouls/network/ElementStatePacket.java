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
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * S2C：同步实体元素活性（bits 0..3）与元素抑制（bits 4..7）的视觉状态及本次刷新掩码。
 * <ul>
 *   <li>{@code mask}：当前生效的效果位图；</li>
 *   <li>{@code refreshMask}：本次新增/有效刷新的效果位图（客户端用于批准非玩家生物的 5 秒限时展示窗口）。</li>
 * </ul>
 */
public record ElementStatePacket(int entityId, int mask, int refreshMask) implements CustomPacketPayload {

    public static final Type<ElementStatePacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "element_visual_state"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ElementStatePacket> CODEC =
            StreamCodec.of(
                    (buf, p) -> buf.writeVarInt(p.entityId).writeByte(p.mask).writeByte(p.refreshMask),
                    buf -> new ElementStatePacket(buf.readVarInt(), buf.readUnsignedByte(), buf.readUnsignedByte()));

    public ElementStatePacket(int entityId, int mask) {
        this(entityId, mask, 0);
    }

    public static int bit(ElementDamage element) {
        return switch (element) {
            case FIRE -> 1;
            case WATER -> 2;
            case EARTH -> 4;
            case ENDER -> 8;
            default -> 0;
        };
    }

    /** 将受支持的元素活性/镜魂/抑制药水映射到 0..7 位（返回位掩码，不支持的药水返回 0）。 */
    public static int effectBit(MobEffect effect) {
        if (effect instanceof ElementInfusionEffect infusion) return bit(infusion.getElement());
        if (effect instanceof SoulDotEffect soul) return bit(soul.getElement());
        if (effect == ModEffects.SUPPRESS_FIRE.get()) return 16;
        if (effect == ModEffects.SUPPRESS_WATER.get()) return 32;
        if (effect == ModEffects.SUPPRESS_EARTH.get()) return 64;
        if (effect == ModEffects.SUPPRESS_ENDER.get()) return 128;
        return 0;
    }

    public static int capture(LivingEntity entity) {
        int mask = 0;
        for (var instance : entity.getActiveEffects()) {
            mask |= effectBit(instance.getEffect().value());
        }
        return mask;
    }

    @Override
    public Type<ElementStatePacket> type() {
        return TYPE;
    }

    public static void handle(ElementStatePacket packet, IPayloadContext context) {
        context.enqueueWork(() -> com.plumejade.lensouls.client.fx.ElementAuraRenderer.sync(
                packet.entityId, packet.mask, packet.refreshMask));
    }
}

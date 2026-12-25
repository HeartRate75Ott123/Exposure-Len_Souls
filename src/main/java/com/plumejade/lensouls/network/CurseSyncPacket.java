package com.plumejade.lensouls.network;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.client.CurseClientCache;
import com.plumejade.lensouls.feather.CurseDefs;
import com.plumejade.lensouls.feather.CurseManager;
import com.plumejade.lensouls.feather.CurseStateData;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/**
 * S2C：把「反转位掩码 + 逐条进度」同步给客户端。
 * <p>
 * 客户端不持有权威数据（{@link CurseStateData} 是纯服务端附件），但物品 tooltip
 * 必须显示「已反转 N / M」与逐条进度，所以这里推一份只读镜像到
 * {@link CurseClientCache}。
 * <p>
 * 编码只发<b>非 0 的进度项</b>（绝大多数条目长期为 0），一次同步通常几十字节。
 * <p>
 * <b>{@code activeMask}（1.5.28 追加）</b>：一位一款诅咒 = 「该款此刻被装进槽位」。
 * 反转掩码已经占满 64 位，塞不下「是否选中」，所以单独一个 {@code int} 跟着发；
 * 客户端据此才能做 {@code on} / {@code rev} 的等价判断（⑦ e5 封库的客户端拦截要用）。
 * <p>
 * <b>{@code ownDays}（1.8.88 追加）</b>：该玩家<b>自己的已过天数</b>
 * （{@code WorldDays.elapsedDays}）。「限天数类」条件（④ e3 安魂曲 / ④ e10 失忆）的 tooltip 要
 * 显示「已过 X 天」并在逾期时改口，而天数是服务端按世界时钟算的，客户端只拿得到这一份。
 * 窗口天数本身<b>不发</b>：它由「佩戴了几款诅咒」（{@code activeMask} 的位数）现算，
 * 见 {@code CurseDayLimit}（创造模式随时能卸下/装上，发过来的固定值会立刻过时）。
 */
public class CurseSyncPacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<CurseSyncPacket> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "curse_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, CurseSyncPacket> STREAM_CODEC =
            StreamCodec.of(CurseSyncPacket::encode, CurseSyncPacket::decode);

    private final long mask;
    private final long[] progress;
    private final int activeMask;
    private final int ownDays;

    public CurseSyncPacket(long mask, long[] progress, int activeMask, int ownDays) {
        this.mask = mask;
        this.progress = progress;
        this.activeMask = activeMask;
        this.ownDays = ownDays;
    }

    public long mask() {
        return mask;
    }

    public long[] progress() {
        return progress;
    }

    /** 该玩家当前「选中」了哪几款诅咒（位序同 {@code CurseDefs.ALL}） */
    public int activeMask() {
        return activeMask;
    }

    /** 该玩家自己的已过天数（0 起，服务端按世界时钟算，见 {@code WorldDays}） */
    public int ownDays() {
        return ownDays;
    }

    private static void encode(RegistryFriendlyByteBuf buf, CurseSyncPacket packet) {
        buf.writeLong(packet.mask);
        buf.writeVarInt(packet.activeMask);
        buf.writeVarInt(packet.ownDays);
        int nonZero = 0;
        for (long value : packet.progress) {
            if (value != 0L) nonZero++;
        }
        buf.writeVarInt(nonZero);
        for (int i = 0; i < packet.progress.length; i++) {
            if (packet.progress[i] == 0L) continue;
            buf.writeVarInt(i);
            buf.writeLong(packet.progress[i]);
        }
    }

    private static CurseSyncPacket decode(RegistryFriendlyByteBuf buf) {
        long mask = buf.readLong();
        int activeMask = buf.readVarInt();
        int ownDays = buf.readVarInt();
        int nonZero = buf.readVarInt();
        long[] progress = new long[CurseDefs.MASK_BITS];
        for (int k = 0; k < nonZero; k++) {
            int index = buf.readVarInt();
            long value = buf.readLong();
            if (index >= 0 && index < progress.length) progress[index] = value;
        }
        return new CurseSyncPacket(mask, progress, activeMask, ownDays);
    }

    /** 服务端把该玩家的当前状态推给本人 */
    public static void send(ServerPlayer player) {
        send(player, CurseManager.activeMask(player));
    }

    public static void send(ServerPlayer player, int activeMask) {
        CurseStateData data = CurseManager.state(player);
        PacketDistributor.sendToPlayer(player,
                new CurseSyncPacket(data.mask(), data.progressCopy(), activeMask,
                        com.plumejade.lensouls.handler.WorldDays.elapsedDays(player)));
    }

    @Override
    @NotNull
    public CustomPacketPayload.Type<CurseSyncPacket> type() {
        return TYPE;
    }

    public static void handle(CurseSyncPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> CurseClientCache.set(packet.mask, packet.progress, packet.activeMask,
                packet.ownDays));
    }
}

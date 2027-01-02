package com.plumejade.lensouls.flow;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import java.util.function.Consumer;

public final class SideWire {
    public static Consumer<View> receiver;
    private SideWire() {}

    public record View(int shade,int index,BlockPos origin,Rotation turn,int mask,boolean opened) implements CustomPacketPayload {
        static final Type<View> ID=new Type<>(ResourceLocation.parse("lensouls:site_view"));
        public static final StreamCodec<ByteBuf,View> CODEC=new StreamCodec<>() {
            public View decode(ByteBuf b) {
                return new View(b.readByte(),b.readByte(),BlockPos.of(b.readLong()),Rotation.values()[b.readByte()],b.readByte(),b.readBoolean());
            }
            public void encode(ByteBuf b,View v) {
                b.writeByte(v.shade).writeByte(v.index).writeLong(v.origin.asLong()).writeByte(v.turn.ordinal()).writeByte(v.mask).writeBoolean(v.opened);
            }
        };
        @Override public Type<View> type() { return ID; }
        public SideSite site() { return index<0 ? null : SideSite.values()[index]; }
        public Vec3 world(Vec3 local) { return site().world(Vec3.atLowerCornerOf(origin),turn,local); }
        public Vec3 point(int i) { return world(site().points[i]); }
    }

    public record Toggle() implements CustomPacketPayload {
        static final Type<Toggle> ID=new Type<>(ResourceLocation.parse("lensouls:shade_toggle"));
        @Override public Type<Toggle> type() { return ID; }
    }

    public static void register(PayloadRegistrar r) {
        r.playToClient(View.ID,View.CODEC,(v,ctx)->ctx.enqueueWork(()->{
            if (receiver!=null) receiver.accept(v);
        }));
        r.playToServer(Toggle.ID,StreamCodec.unit(new Toggle()),(v,ctx)->ctx.enqueueWork(()->{
            if (ctx.player() instanceof ServerPlayer p) SiteInvestigation.toggle(p);
        }));
    }
}

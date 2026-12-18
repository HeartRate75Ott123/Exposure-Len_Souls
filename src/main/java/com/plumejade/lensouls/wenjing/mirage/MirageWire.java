package com.plumejade.lensouls.wenjing.mirage;

import io.netty.buffer.ByteBuf;
import java.util.function.Consumer;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class MirageWire {
    private MirageWire() {}
    public static Consumer<State> receive;
    public record State(int serial, int stage, int origin, int memory, int page, int actor, int phase,
                        boolean viewed, double elapsed) implements CustomPacketPayload {
        static final Type<State> ID = new Type<>(Mirage.id("mirage_state"));
        @Override public Type<State> type() { return ID; }
        static final StreamCodec<ByteBuf,State> CODEC = new StreamCodec<>() {
            public State decode(ByteBuf b) {
                return new State(b.readInt(),b.readInt(),b.readInt(),b.readInt(),b.readInt(),b.readInt(),
                    b.readInt(),b.readBoolean(),b.readDouble());
            }
            public void encode(ByteBuf b, State s) {
                b.writeInt(s.serial).writeInt(s.stage).writeInt(s.origin).writeInt(s.memory).writeInt(s.page)
                    .writeInt(s.actor).writeInt(s.phase).writeBoolean(s.viewed).writeDouble(s.elapsed);
            }
        };
    }
    public record Input(int serial,int page,int action) implements CustomPacketPayload {
        static final Type<Input> ID = new Type<>(Mirage.id("mirage_input"));
        @Override public Type<Input> type() { return ID; }
        static final StreamCodec<ByteBuf,Input> CODEC = new StreamCodec<>() {
            public Input decode(ByteBuf b) { return new Input(b.readInt(),b.readInt(),b.readInt()); }
            public void encode(ByteBuf b,Input s) { b.writeInt(s.serial).writeInt(s.page).writeInt(s.action); }
        };
    }
    public static void register(PayloadRegistrar r) {
        r.playToClient(State.ID,State.CODEC,(s,c)->c.enqueueWork(()->{if(receive!=null) receive.accept(s);}));
        r.playToServer(Input.ID,Input.CODEC,(s,c)->c.enqueueWork(()->{
            if(c.player() instanceof ServerPlayer p) MirageServer.input(p,s);
        }));
    }
}

package com.plumejade.lensouls.ncorp.labyrinth;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.function.Consumer;

/**
 * 镜像迷宫网络同步包。
 */
public final class LabyrinthWire {
    private LabyrinthWire() {}

    public static Consumer<State> onState;
    public static Runnable onEntryPreFx;

    public record State(int serial, int stage, int origin, int actorId, double elapsed) implements CustomPacketPayload {
        public static final Type<State> ID = new Type<>(Labyrinth.id("labyrinth_state"));
        @Override public Type<State> type() { return ID; }

        public static final StreamCodec<ByteBuf, State> CODEC = new StreamCodec<>() {
            @Override
            public State decode(ByteBuf b) {
                return new State(b.readInt(), b.readInt(), b.readInt(), b.readInt(), b.readDouble());
            }

            @Override
            public void encode(ByteBuf b, State s) {
                b.writeInt(s.serial).writeInt(s.stage).writeInt(s.origin).writeInt(s.actorId).writeDouble(s.elapsed);
            }
        };
    }

    public record Input(int serial, int action) implements CustomPacketPayload {
        public static final int CONFIRM = 0;
        public static final int CLOSE = 1;

        public static final Type<Input> ID = new Type<>(Labyrinth.id("labyrinth_input"));
        @Override public Type<Input> type() { return ID; }

        public static final StreamCodec<ByteBuf, Input> CODEC = new StreamCodec<>() {
            @Override
            public Input decode(ByteBuf b) {
                return new Input(b.readInt(), b.readInt());
            }

            @Override
            public void encode(ByteBuf b, Input s) {
                b.writeInt(s.serial).writeInt(s.action);
            }
        };
    }

    /** 通知客户端播放「经验罐头入维前」拍摄闪白 + 渐强模糊 + 蓄焦音频。 */
    public record EntryPreFx() implements CustomPacketPayload {
        public static final Type<EntryPreFx> ID = new Type<>(Labyrinth.id("labyrinth_entry_pre_fx"));
        @Override public Type<EntryPreFx> type() { return ID; }

        public static final StreamCodec<ByteBuf, EntryPreFx> CODEC =
                StreamCodec.unit(new EntryPreFx());
    }

    public static void register(PayloadRegistrar r) {
        r.playToClient(State.ID, State.CODEC, (s, ctx) -> ctx.enqueueWork(() -> {
            if (onState != null) onState.accept(s);
        }));
        r.playToClient(EntryPreFx.ID, EntryPreFx.CODEC, (s, ctx) -> ctx.enqueueWork(() -> {
            if (onEntryPreFx != null) onEntryPreFx.run();
        }));
        r.playToServer(Input.ID, Input.CODEC, (s, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer p) LabyrinthServer.input(p, s);
        }));
    }
}

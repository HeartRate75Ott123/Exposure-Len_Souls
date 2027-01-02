package com.plumejade.lensouls.finale;

import com.plumejade.lensouls.LenSouls;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.function.Consumer;

/** One per arena. Only the target and the two world clocks cross the network. */
public record FinaleScene(boolean heart, int phase, int previous, long start,
                          boolean red, float oldTint, long switched, boolean standIn) implements CustomPacketPayload {
    public static final int Y = 80;
    public static final ResourceKey<Level> HEART = dimension("heart_demon");
    public static final ResourceKey<Level> TERMINUS = dimension("arcane_terminus");
    private static final Type<FinaleScene> TYPE = new Type<>(id("finale_scene"));
    public static Consumer<FinaleScene> receiver = s -> {};

    public static ResourceLocation id(String key) {
        return ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, key);
    }

    private static ResourceKey<Level> dimension(String key) {
        return ResourceKey.create(Registries.DIMENSION, id(key));
    }

    public static boolean matches(Level world) {
        return world != null && (world.dimension() == HEART || world.dimension() == TERMINUS);
    }

    public static FinaleScene initial(boolean heart) {
        return new FinaleScene(heart, 1, 1, 0, false, 0, 0, true);
    }

    FinaleScene change(int next, long now, boolean animate) {
        return new FinaleScene(heart, next, animate ? phase : next, now, red, oldTint, switched, standIn);
    }

    FinaleScene color(boolean next, long now) {
        return new FinaleScene(heart, phase, previous, start, next, tint(now,0), now, standIn);
    }

    FinaleScene toggle() {
        return new FinaleScene(heart, phase, previous, start, red, oldTint, switched, !standIn);
    }

    public static float ease(float a, float b, float t) {
        float x = Math.clamp((t-a)/(b-a), 0f, 1f);
        return x*x*(3-2*x);
    }

    public float tint(long now, float partial) {
        return oldTint + ((red ? 1 : 0)-oldTint)*ease(4,38,now-switched+partial);
    }

    public boolean collapsing() {
        return !heart && previous == 3 && phase == 4;
    }

    public float collapse(long now, float partial) {
        if (heart || phase < 4) return 0;
        return collapsing() ? Math.clamp((now-start+partial)/120f,0f,1f) : 1;
    }

    public float radius(float collapse) {
        return heart ? 21 : 25-3*ease(.33f,.51f,collapse);
    }

    public float north(float collapse) {
        return -25+10*ease(.50f,.67f,collapse);
    }

    @Override public Type<FinaleScene> type() { return TYPE; }

    public static void register(PayloadRegistrar registrar) {
        StreamCodec<RegistryFriendlyByteBuf,FinaleScene> codec = StreamCodec.of((buf,s) -> {
            buf.writeBoolean(s.heart);
            buf.writeByte(s.phase);
            buf.writeByte(s.previous);
            buf.writeLong(s.start);
            buf.writeBoolean(s.red);
            buf.writeFloat(s.oldTint);
            buf.writeLong(s.switched);
            buf.writeBoolean(s.standIn);
        }, b -> new FinaleScene(b.readBoolean(), b.readByte(), b.readByte(), b.readLong(),
                b.readBoolean(), b.readFloat(), b.readLong(), b.readBoolean()));
        registrar.playToClient(TYPE, codec, (s,ctx) -> ctx.enqueueWork(() -> receiver.accept(s)));
    }
}

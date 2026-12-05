package com.plumejade.lensouls.jicanggui.registry;

import com.plumejade.lensouls.jicanggui.network.BossVfxPayload;
import com.plumejade.lensouls.jicanggui.network.GrabStrugglePayload;
import com.plumejade.lensouls.jicanggui.network.GrabSyncPayload;
import com.plumejade.lensouls.jicanggui.network.TelegraphZonePayload;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * 季沧癸网络通道注册（由 {@code PacketHandler} 统一挂载）。
 */
public final class JicangguiPackets {

    private JicangguiPackets() {
    }

    public static void register(PayloadRegistrar registrar) {
        registrar.playToClient(BossVfxPayload.TYPE, BossVfxPayload.STREAM_CODEC, BossVfxPayload::handle);
        registrar.playToClient(TelegraphZonePayload.TYPE, TelegraphZonePayload.STREAM_CODEC, TelegraphZonePayload::handle);
        registrar.playToClient(GrabSyncPayload.TYPE, GrabSyncPayload.STREAM_CODEC, GrabSyncPayload::handle);
        registrar.playToServer(GrabStrugglePayload.TYPE, GrabStrugglePayload.STREAM_CODEC, GrabStrugglePayload::handle);
    }
}

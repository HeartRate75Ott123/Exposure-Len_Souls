package com.plumejade.lensouls.wenjing.registry;

import com.plumejade.lensouls.wenjing.network.WenJingVfxPayload;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * 文镜网络通道注册（由 {@code PacketHandler} 统一挂载）。
 */
public final class WenJingPackets {

    private WenJingPackets() {
    }

    public static void register(PayloadRegistrar registrar) {
        registrar.playToClient(WenJingVfxPayload.TYPE, WenJingVfxPayload.STREAM_CODEC, WenJingVfxPayload::handle);
        com.plumejade.lensouls.wenjing.mirage.MirageWire.register(registrar);
    }
}

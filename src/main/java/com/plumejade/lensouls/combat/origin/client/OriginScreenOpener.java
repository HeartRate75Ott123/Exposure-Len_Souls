package com.plumejade.lensouls.combat.origin.client;

import com.plumejade.lensouls.combat.origin.ClientOriginCache;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/** 客户端专用出身界面打开桥接（隔离服务端类加载）。 */
@OnlyIn(Dist.CLIENT)
public final class OriginScreenOpener {

    private OriginScreenOpener() {}

    public static void open() {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new OriginSelectScreen(ClientOriginCache.local()));
    }
}

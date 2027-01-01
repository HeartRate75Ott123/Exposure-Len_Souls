package com.plumejade.lensouls.gacha.client;

import com.plumejade.lensouls.gacha.GachaDrawResultPacket;
import com.plumejade.lensouls.gacha.GachaOpenPacket;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 客户端抽卡界面打开与回执路由桥（与网络包隔离，避免专用服务端加载 Screen 类）。
 */
@OnlyIn(Dist.CLIENT)
public final class GachaClientBridge {

    private GachaClientBridge() {}

    public static void open(GachaOpenPacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;
        mc.setScreen(new GachaSurveyScreen(packet));
    }

    public static void onResult(GachaDrawResultPacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;
        if (mc.screen instanceof GachaSurveyScreen screen) {
            screen.onDrawResult(packet);
        }
    }
}

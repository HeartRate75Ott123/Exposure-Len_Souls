package com.plumejade.lensouls.client.particle;

import com.plumejade.lensouls.client.fx.ElementAuraRenderer;
import com.plumejade.lensouls.client.fx.WorldFxBursts;
import com.plumejade.lensouls.damage.ElementDamage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * 客户端元素活性命中爆发分派器（已移除旧版 UP 粒子与 Photon 默认圆点辅助）。
 * <p>
 * 按火 / 水 / 土 / 末影 / 弱点透镜从命中点播放 3A 专属着色器斩击 + 冲击阵 + 切向 GPU 程序化微粒。
 */
public class ClientElementSpiralHandler {

    private static final ClientElementSpiralHandler INSTANCE = new ClientElementSpiralHandler();

    public static ClientElementSpiralHandler getInstance() {
        return INSTANCE;
    }

    public void startSpiral(int entityId, int elementOrdinal, boolean weaknessLens) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.level instanceof ClientLevel level)) return;

        Entity entity = level.getEntity(entityId);
        if (!(entity instanceof LivingEntity le) || !le.isAlive()) return;

        ElementDamage element = null;
        if (!weaknessLens) {
            if (elementOrdinal >= 0 && elementOrdinal < ElementDamage.ALL.size()) {
                element = ElementDamage.ALL.get(elementOrdinal);
            }
            if (element == ElementDamage.PROJECTILE) return; // 弹射物弱点已移除
        }

        int elId = weaknessLens ? 4 : ElementAuraRenderer.elementId(element);
        int rgb = weaknessLens ? 0x62E2F4 : ElementAuraRenderer.elementRgb(element);
        WorldFxBursts.elementHitSplash(level, le, elId, rgb);
    }

    public static void onClientTick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        // 已迁移至 WorldFxPass 逐帧驱动
    }
}

package com.plumejade.lensouls.client.fx;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.Random;

/**
 * 客户端目标 DoT 持续态缓存（由 {@link com.plumejade.lensouls.network.SoulDotVisualPacket} 刷新与触发跳伤脉冲）。
 */
public final class ClientSoulDotCache {

    private static final Random RNG = new Random();

    public static final class Entry {
        /** 0=FIRE, 1=WATER, 2=EARTH, 3=ENDER 的剩余秒数。 */
        public final float[] remaining = new float[4];
        /** 平滑淡入淡出包络 [0..1]。 */
        public final float[] alpha = new float[4];
        /** 每 5 tick 跳伤瞬间触发的脉冲强度 [1..0]。 */
        public final float[] pulse = new float[4];
        /** 多层并发 DoT 同 tick 节流冷却（秒）。 */
        public final float[] pulseCooldown = new float[4];
        /** 跳伤爆点随机偏移与旋转角（避免每次贴在同一位置）。 */
        public final float[] pulseAngle = new float[4];
        public final float[] pulseOffsetY = new float[4];
        public float moteTimer;
    }

    private static final Int2ObjectOpenHashMap<Entry> ENTRIES = new Int2ObjectOpenHashMap<>();

    private ClientSoulDotCache() {
    }

    public static void add(int entityId, int elementId, int durationTicks) {
        if (elementId < 0 || elementId >= 4) return;
        Entry entry = ENTRIES.computeIfAbsent(entityId, k -> new Entry());
        float seconds = Math.max(0.05F, durationTicks / 20.0F);
        entry.remaining[elementId] = Math.max(entry.remaining[elementId], seconds);
    }

    /** 收到服务端 DoT 跳伤包时触发一次克制的元素脉冲爆点与微粒迸射。 */
    public static void pulse(int entityId, int elementId) {
        if (elementId < 0 || elementId >= 4) return;
        Entry entry = ENTRIES.computeIfAbsent(entityId, k -> new Entry());
        entry.remaining[elementId] = Math.max(entry.remaining[elementId], 0.24F);
        if (entry.pulseCooldown[elementId] > 0.0F) return;

        entry.pulse[elementId] = 1.0F;
        entry.pulseCooldown[elementId] = 0.18F;
        entry.pulseAngle[elementId] = RNG.nextFloat() * 6.283185F;
        entry.pulseOffsetY[elementId] = (RNG.nextFloat() - 0.5F) * 0.34F;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            Entity e = mc.level.getEntity(entityId);
            if (e instanceof LivingEntity le && le.isAlive()) {
                float span = (float) Math.sqrt(le.getBbWidth() * le.getBbWidth() + le.getBbHeight() * le.getBbHeight());
                float scale = Math.max(0.55F, Math.min(3.30F, span / 1.90F));
                ElementGpuParticles.spawnDotTickPulse(le, elementId, scale);
            }
        }
    }

    public static Int2ObjectOpenHashMap<Entry> entries() {
        return ENTRIES;
    }

    public static void clear() {
        ENTRIES.clear();
    }
}

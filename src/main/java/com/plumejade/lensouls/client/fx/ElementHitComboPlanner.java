package com.plumejade.lensouls.client.fx;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.Random;

/**
 * 活性命中多角度防重复规划器：
 * <ul>
 *   <li>8 方向动态攻击 + 固定 ±12° 抖动；</li>
 *   <li>4 种加权构图（弧形斩击 40%、双重交错 25%、侧向爆燃 20%、环绕切入 15%）；</li>
 *   <li>按目标独立记录最近 3 次命中，避免连续同方向/同构图，降低刚用过区域权重，左右交替与顺势承接，超 0.8s 重置；</li>
 *   <li>按元素差异化轨迹权重与时长（火/水/地/末影）。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
final class ElementHitComboPlanner {

    static final int COMP_ARC = 0;    // 弧形斩击 40%
    static final int COMP_CROSS = 1;  // 双重交错 25%
    static final int COMP_FLARE = 2;  // 侧向爆燃 20%
    static final int COMP_WRAP = 3;   // 环绕切入 15%

    // 8 方向基准弧度：0左下->右上, 1右下->左上, 2左上->右下, 3右上->左下, 4左->右, 5右->左, 6上升, 7下贯
    private static final float[] DIR_ANGLES = {
            (float) Math.toRadians(42.0),
            (float) Math.toRadians(138.0),
            (float) Math.toRadians(-42.0),
            (float) Math.toRadians(-138.0),
            0.0F,
            (float) Math.PI,
            (float) Math.toRadians(86.0),
            (float) Math.toRadians(-86.0)
    };
    // 起始半球：-1 偏左, +1 偏右, 0 中轴
    private static final int[] DIR_START_SIDE = {-1, 1, -1, 1, -1, 1, 0, 0};
    // 结束半球：用于下一击左右交替与顺势承接
    private static final int[] DIR_END_SIDE = {1, -1, 1, -1, 1, -1, 0, 0};

    private static final float[] BASE_COMP_WEIGHTS = {0.40F, 0.25F, 0.20F, 0.15F};
    private static final long RESET_IDLE_NANOS = 800_000_000L; // 0.8s
    private static final long PRUNE_IDLE_NANOS = 5_000_000_000L; // 5.0s

    static final class Plan {
        final int dirIndex;
        final int compIndex;
        final int zoneIndex; // 0=upper, 1=mid, 2=lower
        final float angleRad;
        final float secondaryAngleRad;
        final float durationSec;
        final float zoneYOffset;
        final float zoneXOffset;
        final float curveSign;

        Plan(int dirIndex, int compIndex, int zoneIndex, float angleRad, float secondaryAngleRad,
             float durationSec, float zoneYOffset, float zoneXOffset, float curveSign) {
            this.dirIndex = dirIndex;
            this.compIndex = compIndex;
            this.zoneIndex = zoneIndex;
            this.angleRad = angleRad;
            this.secondaryAngleRad = secondaryAngleRad;
            this.durationSec = durationSec;
            this.zoneYOffset = zoneYOffset;
            this.zoneXOffset = zoneXOffset;
            this.curveSign = curveSign;
        }
    }

    private static final class History {
        final int[] dirs = {-1, -1, -1};
        final int[] comps = {-1, -1, -1};
        final int[] zones = {-1, -1, -1};
        int count;
        long lastNanos;

        void reset() {
            dirs[0] = dirs[1] = dirs[2] = -1;
            comps[0] = comps[1] = comps[2] = -1;
            zones[0] = zones[1] = zones[2] = -1;
            count = 0;
        }

        void push(int d, int c, int z, long now) {
            dirs[2] = dirs[1]; dirs[1] = dirs[0]; dirs[0] = d;
            comps[2] = comps[1]; comps[1] = comps[0]; comps[0] = c;
            zones[2] = zones[1]; zones[1] = zones[0]; zones[0] = z;
            count = Math.min(3, count + 1);
            lastNanos = now;
        }
    }

    private static final Int2ObjectOpenHashMap<History> HISTORIES = new Int2ObjectOpenHashMap<>();

    private ElementHitComboPlanner() {
    }

    static void clear() {
        HISTORIES.clear();
    }

    static Plan next(int targetId, int elementId, Random rng) {
        long now = System.nanoTime();
        if (HISTORIES.size() > 64) {
            HISTORIES.values().removeIf(hist -> now - hist.lastNanos > PRUNE_IDLE_NANOS);
        }
        History h = HISTORIES.computeIfAbsent(targetId, k -> new History());
        if (h.count > 0 && now - h.lastNanos > RESET_IDLE_NANOS) {
            h.reset();
        }

        // 1. 选方向（8 方向 + 元素偏好 + 防连续相同 + 左右交替/顺势承接）
        float[] dW = new float[8];
        int lastDir = h.count > 0 ? h.dirs[0] : -1;
        int lastEndSide = lastDir >= 0 ? DIR_END_SIDE[lastDir] : 0;
        for (int i = 0; i < 8; i++) {
            float w = elementDirBias(elementId, i);
            if (i == lastDir) w = 0.0F; // 严禁连续相同方向
            else {
                if (h.count >= 2 && i == h.dirs[1]) w *= 0.35F;
                if (h.count >= 3 && i == h.dirs[2]) w *= 0.60F;
                // 鼓励从上一击结束侧顺势承接，或左右交替
                if (lastEndSide != 0) {
                    if (DIR_START_SIDE[i] == lastEndSide) w *= 1.55F;
                    else if (DIR_START_SIDE[i] == -lastEndSide) w *= 0.72F;
                }
            }
            dW[i] = w;
        }
        int dir = pickWeighted(dW, rng);

        // 2. 选构图（4 种加权构图 + 元素偏好 + 防连续相同）
        float[] cW = new float[4];
        int lastComp = h.count > 0 ? h.comps[0] : -1;
        for (int i = 0; i < 4; i++) {
            float w = BASE_COMP_WEIGHTS[i] * elementCompBias(elementId, i);
            if (i == lastComp) w = 0.0F; // 严禁连续相同构图
            else if (h.count >= 2 && i == h.comps[1]) w *= 0.55F;
            cW[i] = w;
        }
        int comp = pickWeighted(cW, rng);

        // 3. 选命中区域（降低刚使用过的区域权重）
        float[] zW = {1.0F, 1.15F, 1.0F};
        if (h.count >= 1 && h.zones[0] >= 0) zW[h.zones[0]] *= 0.28F;
        if (h.count >= 2 && h.zones[1] >= 0) zW[h.zones[1]] *= 0.62F;
        int zone = pickWeighted(zW, rng);

        h.push(dir, comp, zone, now);

        float jitter = (rng.nextFloat() * 2.0F - 1.0F) * (float) Math.toRadians(12.0);
        float angle = DIR_ANGLES[dir] + jitter;
        float secOffset = (rng.nextBoolean() ? 1.0F : -1.0F) * (float) Math.toRadians(52.0 + rng.nextFloat() * 26.0);
        float secondaryAngle = angle + secOffset;

        float duration = switch (elementId) {
            case 0 -> 0.40F + rng.nextFloat() * 0.09F; // FIRE 400~490ms
            case 1 -> 0.44F + rng.nextFloat() * 0.10F; // WATER 440~540ms
            case 2 -> 0.42F + rng.nextFloat() * 0.10F; // EARTH 420~520ms
            default -> 0.38F + rng.nextFloat() * 0.10F; // ENDER 380~480ms
        };

        float zoneY = switch (zone) {
            case 0 -> 0.19F;
            case 2 -> -0.17F;
            default -> 0.02F;
        };
        float zoneX = (DIR_START_SIDE[dir] != 0 ? DIR_START_SIDE[dir] * 0.08F : (rng.nextFloat() - 0.5F) * 0.16F);
        float curveSign = DIR_START_SIDE[dir] >= 0 ? 1.0F : -1.0F;
        return new Plan(dir, comp, zone, angle, secondaryAngle, duration, zoneY, zoneX, curveSign);
    }

    private static float elementDirBias(int el, int dir) {
        return switch (el) {
            case 0 -> (dir == 0 || dir == 1 || dir == 6) ? 1.75F : 0.85F; // FIRE: 上挑/升腾
            case 1 -> (dir == 4 || dir == 5 || dir == 0 || dir == 1) ? 1.65F : 0.78F; // WATER: 横扫/斜掠
            case 2 -> (dir == 2 || dir == 3 || dir == 7) ? 1.85F : 0.75F; // EARTH: 下劈/沉降
            default -> (dir == 2 || dir == 3 || dir == 5 || dir == 7) ? 1.55F : 0.90F; // ENDER: 反向/贯穿
        };
    }

    private static float elementCompBias(int el, int comp) {
        return switch (el) {
            case 0 -> (comp == COMP_FLARE || comp == COMP_CROSS) ? 1.45F : 0.92F; // FIRE: 爆燃/交错
            case 1 -> (comp == COMP_WRAP || comp == COMP_ARC) ? 1.45F : 0.85F;    // WATER: 环绕/横扫
            case 2 -> (comp == COMP_ARC || comp == COMP_FLARE) ? 1.35F : 0.85F;   // EARTH: 劈斩/冲击
            default -> (comp == COMP_CROSS || comp == COMP_WRAP) ? 1.45F : 0.88F; // ENDER: 错位/反向切入
        };
    }

    private static int pickWeighted(float[] weights, Random rng) {
        float sum = 0.0F;
        for (float w : weights) sum += Math.max(0.0F, w);
        if (sum <= 1.0E-5F) return rng.nextInt(weights.length);
        float pick = rng.nextFloat() * sum;
        float acc = 0.0F;
        for (int i = 0; i < weights.length; i++) {
            acc += Math.max(0.0F, weights[i]);
            if (pick <= acc) return i;
        }
        return weights.length - 1;
    }
}
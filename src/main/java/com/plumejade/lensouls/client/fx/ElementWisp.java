package com.plumejade.lensouls.client.fx;

import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** 仅用于元素活性，按当前可见的元素轮流点火。 */
final class ElementWisp {
    private static final int[] TINTS = {0xFF481F, 0x12DAFF, 0xFFB62A, 0xB456FF};
    private static final int GRID = 72; // 36、24、12 段共用一张采样表

    // 从下摆、髋侧和腰后起笔。正负弧度分别控制左右回勾，升程以实体高度为单位。
    private record Sweep(float azimuth, float arc, float base, float rise, float bow) {}
    private static final Sweep[] SWEEPS = {
            new Sweep(-0.76F,  4.08F, 0.11F, 0.69F, -0.012F),
            new Sweep( 4.72F, -4.12F, 0.18F, 0.52F, -0.055F),
            new Sweep( 2.40F,  3.85F, 0.14F, 0.59F,  0.043F),
            new Sweep(-0.52F,  3.74F, 0.22F, 0.54F, -0.055F),
            new Sweep( 1.64F, -4.15F, 0.21F, 0.56F,  0.034F),
            new Sweep( 4.46F, -4.08F, 0.09F, 0.71F, -0.015F)
    };

    private record Sample(float x, float y, float z, float dx, float dy, float dz) {}
    private static final Sample[][] CURVES = new Sample[SWEEPS.length][GRID + 1];
    static {
        for (int k = 0; k < SWEEPS.length; k++) {
            Sweep path = SWEEPS[k];
            for (int i = 0; i <= GRID; i++) {
                float u = (float) i / GRID;
                double turn = 4 * Math.PI * u;
                double angle = path.arc * (u + 0.023 * Math.sin(turn));
                float cs = (float) Math.cos(angle), sn = (float) Math.sin(angle);
                float bend = (float) Math.sin(Math.PI * u);
                float radial = 0.92F + 0.16F * bend - 0.17F * u * u;
                float climb = u - 0.018F * bend * (1 - u);
                float db = (float) (Math.PI * Math.cos(Math.PI * u));
                float dr = 0.16F * db - 0.34F * u;
                float da = path.arc * (float) (1 + 0.023 * 4 * Math.PI * Math.cos(turn));
                CURVES[k][i] = new Sample(radial * cs, path.base + path.rise * climb + path.bow * bend,
                        radial * sn, dr * cs - radial * da * sn,
                        path.rise * (1 - 0.018F * (db * (1 - u) - bend)) + path.bow * db,
                        dr * sn + radial * da * cs);
            }
        }
    }

    private ElementWisp() {}

    // 只调整后续发射间隔，已飞出的焰继续走自己的时间线。轮到空位直接跳过。
    static final class Timing {
        private final float[] started = new float[4];
        private final int[] beats = new int[4];
        private double next = Double.NaN;
        private int slot;

        void advance(float time, int id, float[] alpha) {
            int mask = 0;
            for (int i = 0; i < 4; i++) if (alpha[i] >= 0.015F) mask |= 1 << i;
            if (mask == 0) return;
            int count = Integer.bitCount(mask);
            double interval = switch (count) {
                case 1 -> 0.5;
                case 2 -> 0.4;
                case 3 -> 1.0 / 2.7;
                default -> 1.0 / 3;
            };
            if (Double.isNaN(next) || time - next > 1 || next - time > 0.5) {
                java.util.Arrays.fill(started, Float.NEGATIVE_INFINITY);
                double phase = time / interval + (id & 255) * 0.692;
                int first = (int) Math.floor(phase) - 1;
                slot = Math.floorDiv(first, count) * 4;
                for (int n = Math.floorMod(first, count); n > 0; slot++) {
                    if ((mask & (1 << (-slot & 3))) != 0) n--;
                }
                next = time - (phase - first) * interval;
            }
            while (next <= time) {
                int el = -slot & 3;
                slot++;
                if ((mask & (1 << el)) == 0) continue;
                started[el] = (float) next;
                beats[el] = (slot - 1 + el) / 4;
                next += interval;
            }
        }
    }

    // 单线程渲染，quad 在返回前已把坐标写入顶点缓冲。
    private static final Vector3f lo = new Vector3f(), hi = new Vector3f(), mid = new Vector3f();
    private static final Vector3f nextLo = new Vector3f(), nextHi = new Vector3f(), nextMid = new Vector3f();
    private static final Vector3f across = new Vector3f();

    static void draw(BufferBuilder buf, Matrix4f pose, Vec3 root, Vec3 drift, float width, float height,
                     float scale, int id, float[] alpha, float time, Timing timing) {
        float radius = Math.max(0.63F * scale, width * 0.79F);
        float distance = (float) root.length() / Math.max(1F, scale);
        int segments = distance < 16 ? 36 : distance < 32 ? 24 : 12;
        float morph = segments == 36 ? ease((distance - 12) / 4) : ease((distance - 26) / 6);
        for (int el = 0; el < 4; el++) {
            if (alpha[el] < 0.015F) continue;
            int beat = timing.beats[el];
            float age = 2 * (time - timing.started[el]);
            if (age >= 1) continue;
            int pathIndex = Math.floorMod(beat, SWEEPS.length);
            Sweep path = SWEEPS[pathIndex];
            double start = path.azimuth + (el - 1) * (Math.PI * 0.5) + id * 0.61;
            float lift = (el - 1.5F) * 0.025F;
            int color = TINTS[el];
            int opacity = Math.round(255 * alpha[el] * ease(age / 0.15F) * ease((0.50F - age) / 0.25F));
            if (opacity > 0) {
                // 下摆先向外甩，掠过胸前后向肩侧收拢，接近顶端时减速。
                float band = scale * 0.168F;
                float sweep = ease(age / 0.36F) - 0.58F;
                float variant = 4 * Math.floorMod(beat, 3);
                double rotation = start + path.arc * 0.085 * sweep;
                float c = radius * (float) Math.cos(rotation), s = radius * (float) Math.sin(rotation);
                // 与 element_wisp.fsh 的 tip/tail 同步，保留插值段及柔光余量。
                float first = 0.62F * ease((age - 0.23F) / 0.255F) - 0.015F;
                float last = 0.12F + 0.88F * ease(age / 0.235F) + 0.015F;
                float prevU = -1;
                for (int i = Math.max(0, (int) (first * segments) - 1); i <= segments; i++) {
                    // 每 1/12 圈内的多余节点逐渐并到下一节点，换档不跳位。
                    float shift = segments == 36 ? (i % 3) * morph : segments == 24 ? (i % 2) * 3 * morph : 0;
                    float grid = i * (GRID / segments) + shift;
                    int idx = (int) grid;
                    float u = grid / GRID;
                    Sample a = CURVES[pathIndex][idx], b = CURVES[pathIndex][Math.min(idx + 1, GRID)];
                    float f = grid - idx;
                    float px = a.x + f * (b.x - a.x), pz = a.z + f * (b.z - a.z);
                    float tx = a.dx + f * (b.dx - a.dx), tz = a.dz + f * (b.dz - a.dz);
                    float tail = 1 - u;
                    float lag = tail * tail * 0.56F;
                    float x = (float) (root.x + c * px - s * pz - drift.x * lag);
                    float y = (float) (root.y + height * (a.y + f * (b.y - a.y) + lift + 0.048F * sweep) - drift.y * lag);
                    float z = (float) (root.z + s * px + c * pz - drift.z * lag);
                    // 用曲线切向和视线的叉积定宽。回勾处自然收窄，避免固定竖向偏移产生折面。
                    float dx = c * tx - s * tz + (float) drift.x * tail * 1.12F;
                    float dy = height * (a.dy + f * (b.dy - a.dy)) + (float) drift.y * tail * 1.12F;
                    float dz = s * tx + c * tz + (float) drift.z * tail * 1.12F;
                    across.set(dx, dy, dz).cross(x, y, z);
                    float denom = (dx * dx + dy * dy + dz * dz) * (x * x + y * y + z * z);
                    across.mul(band * 1.19F / (float) Math.sqrt(across.lengthSquared() + 0.42F * denom + 1.0E-7F));
                    nextLo.set(x, y, z).sub(across);
                    nextHi.set(x, y, z).add(across);
                    nextMid.set(x, y, z);
                    if (prevU >= 0) {
                        // 回勾内外侧弧长相差大，沿中心线分成两片，避免插值跨过弯心形成锯齿。
                        float prev = variant + prevU;
                        quad(buf, pose, lo, mid, nextLo, nextMid, prev, variant + u, color, opacity, -1 - age, age);
                        quad(buf, pose, mid, hi, nextMid, nextHi, prev, variant + u, color, opacity, age, 1 + age);
                    }
                    if (u >= last) break;
                    prevU = u;
                    lo.set(nextLo);
                    hi.set(nextHi);
                    mid.set(nextMid);
                }
            }

            // 从主焰轨迹分离的短梭，沿切线向外、向上飘散，和主焰同批绘制。
            for (int k = 0; k < 3; k++) {
                boolean opposite = k == 2;
                float life = opposite ? (age - 0.10F) / 0.46F
                        : (age - 0.27F - k * 0.09F) / (0.49F + k * 0.12F);
                if (life <= 0 || life >= 1) continue;
                float fade = ease(life * 5) * ease((1 - life) * 1.6F);
                int a = Math.round(235 * alpha[el] * fade);
                if (a == 0) continue;
                float origin = opposite ? 0.5F : 0.36F + k * 0.39F;
                double angle = start + path.arc * (origin + 0.16F * life) + (opposite ? Math.PI : 0);
                float cs = (float) Math.cos(angle), sn = (float) Math.sin(angle);
                float dist = radius * (1.01F + 0.27F * life);
                float x = (float) (root.x + cs * dist - drift.x * life);
                float y = (float) (root.y + height * (path.base + lift + origin * path.rise
                        + life * (0.14F + 0.04F * k)) - drift.y * life);
                float z = (float) (root.z + sn * dist - drift.z * life);
                float len = scale * (opposite ? 0.095F : 0.15F - 0.028F * k) * (1 - 0.67F * life);
                float rise = Math.copySign(len * (k == 0 ? 0.42F : 1.15F), path.arc);
                across.set(-sn * len, rise, cs * len).cross(x, y, z);
                across.mul(len * 0.48F / (float) Math.sqrt(across.lengthSquared() + 1.0E-7F));
                lo.set(x + sn * len, y - rise, z - cs * len).sub(across);
                hi.set(x + sn * len, y - rise, z - cs * len).add(across);
                nextLo.set(lo).add(-2 * sn * len, 2 * rise, 2 * cs * len);
                nextHi.set(hi).add(-2 * sn * len, 2 * rise, 2 * cs * len);
                quad(buf, pose, lo, hi, nextLo, nextHi, 2, 3, color, a, -1, 1);
            }
        }
    }

    private static float ease(float t) {
        t = Math.clamp(t, 0F, 1F);
        return t * t * (3 - 2 * t);
    }

    private static void quad(BufferBuilder buf, Matrix4f pose, Vector3f l, Vector3f h,
                             Vector3f l2, Vector3f h2, float u, float u2, int rgb, int a, float low, float high) {
        int argb = a << 24 | rgb;
        buf.addVertex(pose, l.x, l.y, l.z).setUv(u, low).setColor(argb);
        buf.addVertex(pose, h.x, h.y, h.z).setUv(u, high).setColor(argb);
        buf.addVertex(pose, l2.x, l2.y, l2.z).setUv(u2, low).setColor(argb);
        buf.addVertex(pose, h.x, h.y, h.z).setUv(u, high).setColor(argb);
        buf.addVertex(pose, h2.x, h2.y, h2.z).setUv(u2, high).setColor(argb);
        buf.addVertex(pose, l2.x, l2.y, l2.z).setUv(u2, low).setColor(argb);
    }
}

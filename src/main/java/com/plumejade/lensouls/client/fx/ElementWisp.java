package com.plumejade.lensouls.client.fx;

import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** 仅用于元素活性。每个元素占一个固定相位，增减状态时其它焰不会换位。 */
final class ElementWisp {
    private static final int[] TINTS = {0xFF481F, 0x12DAFF, 0xFFB62A, 0xB456FF};
    private static final int SEGMENTS = 36;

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

    private ElementWisp() {}

    // 记录每道焰的起始时间。进出四色时仅改变下一次点火间隔，飞行中的焰不跳帧。
    static final class Timing {
        private final float[] started = new float[4];
        private final int[] beats = new int[4];
        private double next = Double.NaN;
        private int slot;

        void advance(float time, int id, float[] alpha) {
            boolean four = true;
            for (float a : alpha) four &= a >= 0.015F;
            float interval = four ? 0.25F : 0.125F;
            if (Double.isNaN(next) || time - next > 1 || next - time > 0.25F) {
                double phase = time / interval + (id & 255) * 0.692;
                slot = (int) Math.floor(phase) - 3;
                next = time - (phase - slot) * interval;
            }
            while (next <= time) {
                int el = Math.floorMod(-slot, 4);
                started[el] = (float) next;
                beats[el] = (slot + el) / 4;
                slot++;
                next += interval;
            }
        }
    }

    static void draw(BufferBuilder buf, Matrix4f pose, Vec3 root, Vec3 drift, float width, float height,
                     float scale, int id, float[] alpha, float time, Timing timing) {
        float radius = Math.max(0.63F * scale, width * 0.79F);
        timing.advance(time, id, alpha);
        Vector3f lo = new Vector3f(), hi = new Vector3f(), nextLo = new Vector3f(), nextHi = new Vector3f();
        Vector3f across = new Vector3f();
        Vector3f mid = new Vector3f(), nextMid = new Vector3f();
        for (int el = 0; el < 4; el++) {
            if (alpha[el] < 0.015F) continue;
            int beat = timing.beats[el];
            float age = 2 * (time - timing.started[el]);
            if (age >= 1) continue;
            Sweep path = SWEEPS[Math.floorMod(beat, SWEEPS.length)];
            double start = path.azimuth + (el - 1) * (Math.PI * 0.5) + id * 0.61;
            float lift = (el - 1.5F) * 0.025F;
            int color = TINTS[el];
            int opacity = Math.round(255 * alpha[el] * ease(age / 0.15F) * ease((0.50F - age) / 0.25F));
            if (opacity > 0) {
                // 下摆先向外甩，掠过胸前后向肩侧收拢，接近顶端时减速。
                float band = scale * 0.168F;
                float sweep = ease(age / 0.36F) - 0.58F;
                float variant = 4 * Math.floorMod(beat, 3);
                for (int i = 0; i <= SEGMENTS; i++) {
                    float u = (float) i / SEGMENTS;
                    float tail = 1 - u;
                    double turn = 4 * Math.PI * u;
                    double angle = start + path.arc * (u + 0.023 * Math.sin(turn) + 0.085F * sweep);
                    float cs = (float) Math.cos(angle), sn = (float) Math.sin(angle);
                    float bend = (float) Math.sin(Math.PI * u);
                    float radial = radius * (0.92F + 0.16F * bend - 0.17F * u * u);
                    float climb = u - 0.018F * bend * tail;
                    float lag = tail * tail * 0.56F;
                    float x = (float) (root.x + cs * radial - drift.x * lag);
                    float y = (float) (root.y + height * (path.base + lift + path.rise * climb
                            + path.bow * bend + 0.048F * sweep) - drift.y * lag);
                    float z = (float) (root.z + sn * radial - drift.z * lag);
                    // 用曲线切向和视线的叉积定宽。回勾处自然收窄，避免固定竖向偏移产生折面。
                    float db = (float) (Math.PI * Math.cos(Math.PI * u));
                    float dr = radius * (0.16F * db - 0.34F * u);
                    float da = path.arc * (float) (1 + 0.023 * 4 * Math.PI * Math.cos(turn));
                    float dx = dr * cs - radial * da * sn + (float) drift.x * tail * 1.12F;
                    float dy = height * (path.rise * (1 - 0.018F * (db * tail - bend)) + path.bow * db)
                            + (float) drift.y * tail * 1.12F;
                    float dz = dr * sn + radial * da * cs + (float) drift.z * tail * 1.12F;
                    across.set(dx, dy, dz).cross(x, y, z);
                    float denom = (dx * dx + dy * dy + dz * dz) * (x * x + y * y + z * z);
                    across.mul(band * 1.19F / (float) Math.sqrt(across.lengthSquared() + 0.42F * denom + 1.0E-7F));
                    nextLo.set(x, y, z).sub(across);
                    nextHi.set(x, y, z).add(across);
                    nextMid.set(x, y, z);
                    if (i > 0) {
                        // 回勾内外侧弧长相差大，沿中心线分成两片，避免插值跨过弯心形成锯齿。
                        float prev = variant + (float) (i - 1) / SEGMENTS;
                        quad(buf, pose, lo, mid, nextLo, nextMid, prev, variant + u, color, opacity, -1 - age, age);
                        quad(buf, pose, mid, hi, nextMid, nextHi, prev, variant + u, color, opacity, age, 1 + age);
                    }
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

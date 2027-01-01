package com.plumejade.lensouls.wenjing.mirage.client;

import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import static java.lang.Math.*;

/**
 * Pure color-coded sculptural silhouettes & volumetric billboard watercolor washes for Awakening Mirage.
 * - Clean Steve/Alex anatomy with inverted-hull brushstroke outline extrusion support (OUTLINE mode).
 * - Always-camera-facing multi-layer watercolor blooms (HALO mode) — never seen flat edge-on!
 * - Organic floor watercolor ink puddles (PUDDLE mode) — replaces thin wireframe rings.
 * - Frantic RGB-split scanline Glitch silhouettes (GLITCH mode) for Scene 5.
 */
final class MirageMesh {
    // 0: Cheng Yin (cold ink-teal), 1: Bear Da Nian (warm ochre-copper), 2: Wen Jing (moon-silver-blue), 3: Li Yu (arcane indigo)
    static final int[] COLORS = {0x1c7379, 0xc87436, 0x4b7ca6, 0x474596};
    static final double[] SLOTS = {3.25, 1.45, -1.45, -3.25};
    static final int SKY = 0, WATER = 1, INK = 2, MIRROR = 3, LIGHT = 4, TOP = 5, EDGE = 6,
            PORTAL_INK = 7, HALO = 8, OUTLINE = 9, PUDDLE = 10, GLITCH = 11, MOTE = 12, SHARD = 13, STREAK = 14;

    interface Sink {
        void vertex(double x, double y, double z, int color, double alpha, int kind, double shade, float nx, float ny, float nz);
    }

    final Sink sink;
    final double t;
    final Vec3 eye;
    int mode = INK;
    double extrude = 0.0;

    MirageMesh(Sink sink, double clock, Vec3 eye) {
        this.sink = sink;
        this.t = clock;
        this.eye = eye;
    }

    static double ease(double a, double b, double t) {
        double u = clamp((t - a) / (b - a), 0, 1);
        return u * u * (3 - 2 * u);
    }

    static Matrix4f at(double x, double y, double z) {
        return new Matrix4f().translation((float) x, (float) y, (float) z);
    }

    static Matrix4f joint(Matrix4f m, double x, double y, double z) {
        return new Matrix4f(m).translate((float) x, (float) y, (float) z);
    }

    private void v(Matrix4f m, double x, double y, double z, int color, double a, double shade, double lnx, double lny, double lnz) {
        float wx = (float) (m.m00() * x + m.m10() * y + m.m20() * z + m.m30());
        float wy = (float) (m.m01() * x + m.m11() * y + m.m21() * z + m.m31());
        float wz = (float) (m.m02() * x + m.m12() * y + m.m22() * z + m.m32());
        float nx = (float) (m.m00() * lnx + m.m10() * lny + m.m20() * lnz);
        float ny = (float) (m.m01() * lnx + m.m11() * lny + m.m21() * lnz);
        float nz = (float) (m.m02() * lnx + m.m12() * lny + m.m22() * lnz);
        float len = (float) sqrt(nx * nx + ny * ny + nz * nz);
        if (len > 1e-5f) {
            nx /= len;
            ny /= len;
            nz /= len;
        } else {
            nx = 0;
            ny = 1;
            nz = 0;
        }
        sink.vertex(wx, wy, wz, color, a, mode, shade, nx, ny, nz);
    }

    void plane(Matrix4f m, double x, double y, double z, double w, double h, int col, double alpha, double shade) {
        v(m, x - w, y - h, z, col, alpha, shade, 0, 0, -1);
        v(m, x + w, y - h, z, col, alpha, shade, 0, 0, -1);
        v(m, x + w, y + h, z, col, alpha, shade, 0, 0, -1);
        v(m, x - w, y + h, z, col, alpha, shade, 0, 0, -1);
    }

    /** Camera-facing cylindrical billboard watercolor bloom — never flat edge-on from any angle! */
    void billboardHalo(double cx, double cy, double cz, double halfW, double halfH, int color, double alpha, double seed) {
        if (alpha < 0.004) return;
        double dx = eye.x - cx, dz = eye.z - cz;
        double len = hypot(dx, dz);
        double rx = len > 1e-4 ? -dz / len : 1.0;
        double rz = len > 1e-4 ? dx / len : 0.0;
        // Slightly push behind center along camera ray so figures pop cleanly in front of the ink wash
        double bx = len > 1e-4 ? -dx / len * 0.35 : 0.0;
        double bz = len > 1e-4 ? -dz / len * 0.35 : 0.35;
        double x = cx + bx, z = cz + bz;
        sink.vertex(x - rx * halfW, cy - halfH, z - rz * halfW, color, alpha, HALO, seed, -1f, -1f, 0f);
        sink.vertex(x + rx * halfW, cy - halfH, z + rz * halfW, color, alpha, HALO, seed, 1f, -1f, 0f);
        sink.vertex(x + rx * halfW, cy + halfH, z + rz * halfW, color, alpha, HALO, seed, 1f, 1f, 0f);
        sink.vertex(x - rx * halfW, cy + halfH, z - rz * halfW, color, alpha, HALO, seed, -1f, 1f, 0f);
    }

    /** Organic floor watercolor puddle under characters' feet (replaces thin wireframe rings). */
    void puddle(double cx, double cz, double radius, int color, double alpha, double seed) {
        if (alpha < 0.004) return;
        double y = 0.014;
        sink.vertex(cx - radius, y, cz - radius, color, alpha, PUDDLE, seed, -1f, -1f, 0f);
        sink.vertex(cx + radius, y, cz - radius, color, alpha, PUDDLE, seed, 1f, -1f, 0f);
        sink.vertex(cx + radius, y, cz + radius, color, alpha, PUDDLE, seed, 1f, 1f, 0f);
        sink.vertex(cx - radius, y, cz + radius, color, alpha, PUDDLE, seed, -1f, 1f, 0f);
    }

    /** Directional stretched watercolor wake puddle flowing smoothly along movement direction (dirX, dirZ). */
    void wakePuddle(double cx, double cz, double radius, double stretch, double dirX, double dirZ,
                    int color, double alpha, double seed) {
        if (alpha < 0.004) return;
        double len = hypot(dirX, dirZ);
        double fx = len > 1e-4 ? dirX / len : 0.0;
        double fz = len > 1e-4 ? dirZ / len : 1.0;
        double rx = -fz, rz = fx;
        double ax = fx * radius * stretch, az = fz * radius * stretch;
        double bx = rx * radius, bz = rz * radius;
        double y = 0.014;
        sink.vertex(cx - ax - bx, y, cz - az - bz, color, alpha, PUDDLE, seed, -1f, -1f, 0f);
        sink.vertex(cx + ax - bx, y, cz + az - bz, color, alpha, PUDDLE, seed, 1f, -1f, 0f);
        sink.vertex(cx + ax + bx, y, cz + az + bz, color, alpha, PUDDLE, seed, 1f, 1f, 0f);
        sink.vertex(cx - ax + bx, y, cz - az + bz, color, alpha, PUDDLE, seed, -1f, 1f, 0f);
    }

    /** Minimalist watercolor ink rift portal (encodes [-1,1] in normal xy; layer=1.0 core, 0.0 outer mist veil). */
    void portalOval(double cx, double cy, double cz, double halfW, double halfH, double alpha, double layer) {
        if (alpha < 0.004) return;
        sink.vertex(cx - halfW, cy - halfH, cz, 0x164468, alpha, PORTAL_INK, layer, -1f, -1f, 0f);
        sink.vertex(cx + halfW, cy - halfH, cz, 0x164468, alpha, PORTAL_INK, layer, 1f, -1f, 0f);
        sink.vertex(cx + halfW, cy + halfH, cz, 0x164468, alpha, PORTAL_INK, layer, 1f, 1f, 0f);
        sink.vertex(cx - halfW, cy + halfH, cz, 0x164468, alpha, PORTAL_INK, layer, -1f, 1f, 0f);
    }

    /** Soft feathered camera-facing bokeh / ink-petal mote (replaces ugly floating rectangular blocks). */
    void mote(double cx, double cy, double cz, double radius, int color, double alpha) {
        if (alpha < 0.004) return;
        double dx = eye.x - cx, dz = eye.z - cz;
        double len = hypot(dx, dz);
        double rx = len > 1e-4 ? -dz / len : 1.0;
        double rz = len > 1e-4 ? dx / len : 0.0;
        sink.vertex(cx - rx * radius, cy - radius, cz - rz * radius, color, alpha, MOTE, 1.0, -1f, -1f, 0f);
        sink.vertex(cx + rx * radius, cy - radius, cz + rz * radius, color, alpha, MOTE, 1.0, 1f, -1f, 0f);
        sink.vertex(cx + rx * radius, cy + radius, cz + rz * radius, color, alpha, MOTE, 1.0, 1f, 1f, 0f);
        sink.vertex(cx - rx * radius, cy + radius, cz - rz * radius, color, alpha, MOTE, 1.0, -1f, 1f, 0f);
    }

    /** Sleek camera-facing kinetic diagonal wind-swept silver-ice / ink streak (Arc Resonance!). */
    void streak(double cx, double cy, double cz, double halfLen, double halfW, int color, double alpha) {
        if (alpha < 0.004) return;
        double dx = eye.x - cx, dz = eye.z - cz;
        double len = hypot(dx, dz);
        double rx = len > 1e-4 ? -dz / len : 1.0;
        double rz = len > 1e-4 ? dx / len : 0.0;
        // Slanted at -28 deg for kinetic wind-swept snow/ink elegance
        double ca = 0.883, sa = 0.469;
        double ax = rx * ca * halfLen, ay = sa * halfLen, az = rz * ca * halfLen;
        double bx = -rx * sa * halfW, by = ca * halfW, bz = -rz * sa * halfW;
        sink.vertex(cx - ax - bx, cy - ay - by, cz - az - bz, color, alpha, STREAK, 1.0, -1f, -1f, 0f);
        sink.vertex(cx + ax - bx, cy + ay - by, cz + az - bz, color, alpha, STREAK, 1.0, 1f, -1f, 0f);
        sink.vertex(cx + ax + bx, cy + ay + by, cz + az + bz, color, alpha, STREAK, 1.0, 1f, 1f, 0f);
        sink.vertex(cx - ax + bx, cy - ay + by, cz - az + bz, color, alpha, STREAK, 1.0, -1f, 1f, 0f);
    }

    /**
     * Genuine 3D faceted elongated asymmetric crystal shard (Arc Resonance silver-ice / obsidian-ink prism!)
     * Emits 8 triangular facets with exact outward face normals for crisp Fresnel rim & diamond specular highlights.
     */
    void crystalShard(Matrix4f m, double len, double rad, int color, double alpha, boolean obsidian) {
        if (alpha < 0.004) return;
        int old = mode;
        mode = SHARD;
        double mat = obsidian ? 1.0 : 0.0;
        double[][] ring = {
                {rad, 0, 0},
                {0, 0, rad * 0.82},
                {-rad * 0.90, 0, 0},
                {0, 0, -rad * 0.88}
        };
        double[] tipTop = {0.06 * rad, len * 0.62, 0.0};
        double[] tipBot = {-0.05 * rad, -len * 0.38, 0.0};
        for (int i = 0; i < 4; i++) {
            double[] a = ring[i], b = ring[(i + 1) & 3];
            emitTriFacet(m, tipTop, b, a, color, alpha, mat);
            emitTriFacet(m, tipBot, a, b, color, alpha, mat);
        }
        mode = old;
    }

    private void emitTriFacet(Matrix4f m, double[] p0, double[] p1, double[] p2, int col, double a, double shade) {
        double ux = p1[0] - p0[0], uy = p1[1] - p0[1], uz = p1[2] - p0[2];
        double vx = p2[0] - p0[0], vy = p2[1] - p0[1], vz = p2[2] - p0[2];
        double nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
        v(m, p0[0], p0[1], p0[2], col, a, shade, nx, ny, nz);
        v(m, p1[0], p1[1], p1[2], col, a, shade, nx, ny, nz);
        v(m, p2[0], p2[1], p2[2], col, a, shade, nx, ny, nz);
        v(m, p2[0], p2[1], p2[2], col, a, shade, nx, ny, nz);
    }

    /** Consistently wound outward-facing box (CCW from outside) supporting inverted-hull outline extrusion. */
    void box(Matrix4f m, double x, double y, double z, double w, double h, double d, int col, double a) {
        if (a < 0.003) return;
        double ex = (mode == OUTLINE) ? extrude : 0.0;
        w = w * 0.5 + ex;
        h = h * 0.5 + ex;
        d = d * 0.5 + ex;

        // Front (-Z): CCW looking from -Z
        v(m, x + w, y - h, z - d, col, a, 1.0, 0, 0, -1);
        v(m, x - w, y - h, z - d, col, a, 1.0, 0, 0, -1);
        v(m, x - w, y + h, z - d, col, a, 1.0, 0, 0, -1);
        v(m, x + w, y + h, z - d, col, a, 1.0, 0, 0, -1);

        // Back (+Z): CCW looking from +Z
        v(m, x - w, y - h, z + d, col, a, 0.85, 0, 0, 1);
        v(m, x + w, y - h, z + d, col, a, 0.85, 0, 0, 1);
        v(m, x + w, y + h, z + d, col, a, 0.85, 0, 0, 1);
        v(m, x - w, y + h, z + d, col, a, 0.85, 0, 0, 1);

        // Left (-X): CCW looking from -X
        v(m, x - w, y - h, z - d, col, a, 0.82, -1, 0, 0);
        v(m, x - w, y - h, z + d, col, a, 0.82, -1, 0, 0);
        v(m, x - w, y + h, z + d, col, a, 0.82, -1, 0, 0);
        v(m, x - w, y + h, z - d, col, a, 0.82, -1, 0, 0);

        // Right (+X): CCW looking from +X
        v(m, x + w, y - h, z + d, col, a, 0.72, 1, 0, 0);
        v(m, x + w, y - h, z - d, col, a, 0.72, 1, 0, 0);
        v(m, x + w, y + h, z - d, col, a, 0.72, 1, 0, 0);
        v(m, x + w, y + h, z + d, col, a, 0.72, 1, 0, 0);

        // Bottom (-Y): CCW looking from -Y
        v(m, x - w, y - h, z - d, col, a, 0.65, 0, -1, 0);
        v(m, x + w, y - h, z - d, col, a, 0.65, 0, -1, 0);
        v(m, x + w, y - h, z + d, col, a, 0.65, 0, -1, 0);
        v(m, x - w, y - h, z + d, col, a, 0.65, 0, -1, 0);

        // Top (+Y): CCW looking from +Y
        int old = mode;
        if (mode == EDGE) mode = TOP;
        if (mode == TOP) {
            v(m, x - w, y + h, z + d, 0xf2f8ff, a, -w, 0, 1, 0);
            v(m, x + w, y + h, z + d, 0xf2f8ff, a, w, 0, 1, 0);
            v(m, x + w, y + h, z - d, 0xf2f8ff, a, w, 0, 1, 0);
            v(m, x - w, y + h, z - d, 0xf2f8ff, a, -w, 0, 1, 0);
        } else {
            v(m, x - w, y + h, z + d, col, a, 1.05, 0, 1, 0);
            v(m, x + w, y + h, z + d, col, a, 1.05, 0, 1, 0);
            v(m, x + w, y + h, z - d, col, a, 1.05, 0, 1, 0);
            v(m, x - w, y + h, z - d, col, a, 1.05, 0, 1, 0);
        }
        mode = old;
    }

    void plainFigure(Matrix4f base, int pigment, float yaw, float pitch, float stride, float swing) {
        figure(base, pigment, 1.0, -1, false, 0.0, yaw, pitch,
                -stride + swing, stride, 0.068, -0.068, stride);
    }

    /**
     * Clean sculptural Minecraft silhouette with expressive posture and silhouette traits.
     * prop: -1 none, 0 Cheng Yin (katana+crow), 1 Bear Da Nian (massive forged shoulder warhammer),
     *       2 Wen Jing, 3 Li Yu (open grimoire), 4 Su Wan (long hair + skirt + vintage camera pose),
     *       5 Mother (long hair + coat silhouette).
     */
    void figure(Matrix4f base, int col, double a, int prop, boolean slim,
                double bow, double headYaw, double headPitch,
                double rightArmX, double leftArmX, double rightArmZ, double leftArmZ, double stride) {
        if (a < 0.005) return;
        double armW = slim ? 0.1875 : 0.25;
        double armX = slim ? 0.34375 : 0.375;

        Matrix4f hips = joint(base, 0, 0.75, 0);
        Matrix4f body = new Matrix4f(hips).rotateX((float) bow);

        // Torso
        box(body, 0, 0.375, 0, 0.50, 0.75, 0.25, col, a);

        // Graceful long-coat / skirt lower silhouette for Su Wan (4) & Mother (5)
        if (prop == 4 || prop == 5) {
            box(joint(hips, 0, -0.18, 0.02).rotateX(0.06f), 0, 0, 0, 0.54, 0.42, 0.31, col, a);
        }

        // Head
        Matrix4f head = joint(body, 0, 0.75, 0)
                .rotateY((float) headYaw)
                .rotateX((float) (headPitch + 0.022 * sin(t * 1.4 + prop)));
        box(head, 0, 0.25, 0, 0.50, 0.50, 0.50, col, a);

        // Clean flowing long-hair silhouette behind head for Su Wan (4) & Mother (5)
        if (prop == 4 || prop == 5) {
            Matrix4f hair = joint(head, 0, 0.12, 0.27).rotateX((float) (0.10 + 0.04 * sin(t * 1.6)));
            box(hair, 0, -0.22, 0, 0.46, 0.62, 0.11, col, a);
        }

        // Legs
        double legSpread = (prop == 1) ? 0.08 : 0.0;
        for (int side = -1; side <= 1; side += 2) {
            Matrix4f leg = joint(hips, 0.125 * side, 0, 0)
                    .rotateZ((float) (side * legSpread))
                    .rotateX((float) (side * stride));
            box(leg, 0, -0.375, 0, 0.25, 0.75, 0.25, col, a);
        }

        // Arms
        for (int side = -1; side <= 1; side += 2) {
            Matrix4f arm = joint(body, side * armX, 0.625, 0)
                    .rotateZ((float) (side == 1 ? rightArmZ : leftArmZ))
                    .rotateX((float) (side == 1 ? rightArmX : leftArmX));
            box(arm, 0, -0.25, 0, armW, 0.75, 0.25, col, a);
            Matrix4f hand = joint(arm, 0, -0.56, 0);

            if (side == 1 && prop == 0) {
                // Cheng Yin: katana held low at ready
                Matrix4f blade = new Matrix4f(hand).rotateZ(-1.05f).rotateX(0.18f);
                box(blade, 0, 0.12, 0, 0.055, 0.30, 0.055, col, a);
                box(blade, 0, -0.04, 0, 0.18, 0.038, 0.09, col, a);
                box(blade, 0, -0.58, 0, 0.075, 1.06, 0.032, col, a);
            } else if (side == -1 && prop == 3) {
                // Li Yu: open floating grimoire
                openBook(new Matrix4f(hand).translate(0.16f, 0.04f, -0.20f).rotateX(-0.92f), col, a);
            }
        }

        // Bear Da Nian (prop == 1): Two-handed forged warhammer aligned millimeter-exact from Right Hand grip -> Left Hand cradle!
        if (prop == 1) {
            // Exact hand positions in body local space:
            // Right Hand (grip): (+0.24, 0.22, -0.35), Left Hand (cradling under hammerhead): (-0.26, 0.36, -0.48)
            float dx = -0.50f, dy = 0.14f, dz = -0.13f;
            float dLen = (float) sqrt(dx * dx + dy * dy + dz * dz);
            Quaternionf align = new Quaternionf().rotateTo(0f, 1f, 0f, dx / dLen, dy / dLen, dz / dLen);
            Matrix4f hammer = joint(body, 0.24, 0.22, -0.35).rotate(align);
            // Thick reinforced haft + pommel cap extending past right hand
            box(hammer, 0, -0.26, 0, 0.135, 0.10, 0.135, col, a);
            box(hammer, 0, 0.28, 0, 0.115, 1.08, 0.115, col, a);
            // Heavy dual-bevel forged warhammer head resting right at & past the cradling left hand (y = 0.72)
            box(hammer, 0, 0.72, 0, 0.36, 0.38, 0.56, col, a);
            box(hammer, 0, 0.72, 0.30, 0.40, 0.42, 0.09, col, a);
            box(hammer, 0, 0.72, -0.30, 0.40, 0.42, 0.09, col, a);
            box(hammer, 0, 0.72, 0, 0.42, 0.22, 0.42, col, a);
        }

        // Cheng Yin's perched crow on left shoulder
        if (prop == 0) {
            Matrix4f crow = joint(body, -0.34, 0.79, -0.02).rotateY((float) (0.28 + sin(t * 1.1) * 0.22));
            box(crow, 0, 0.09, 0.01, 0.15, 0.18, 0.23, col, a);
            box(crow, 0, 0.22, -0.07, 0.12, 0.12, 0.12, col, a);
            box(crow, 0, 0.21, -0.16, 0.05, 0.04, 0.09, col, a);
            box(new Matrix4f(crow).rotateX(-0.42f), 0, 0.04, 0.15, 0.09, 0.045, 0.23, col, a);
        }

        // Wen Jing (prop == 2): exact pixel-faithful silhouette of his iconic twin-thruster mechanical backpack
        // (derived 1:1 from wen_jing_guide.geo.json `backpack` bone, torso base y = 12px = 0.75m, back = +Z)
        if (prop == 2) {
            box(body, 0.0, 0.71875, 0.21875, 0.50, 0.0625, 0.1875, col, a);    // top rail
            box(body, 0.0, 0.28125, 0.21875, 0.50, 0.0625, 0.1875, col, a);    // bottom rail
            box(body, 0.0, 0.50,    0.1875,  0.25, 0.375,  0.125,  col, a);    // center core housing
            for (int side : new int[]{-1, 1}) {
                box(body, side * 0.1875, 0.50, 0.21875, 0.125, 0.375, 0.125, col, a); // side pods
                Matrix4f nozzle = joint(body, side * 0.1875, 0.1875, 0.25)
                        .rotateX((float) toRadians(26.0))
                        .rotateZ((float) toRadians(-side * 12.0));
                box(nozzle, 0.0,  0.0,    0.0, 0.125,  0.125, 0.125,  col, a); // upper duct
                box(nozzle, 0.0, -0.125,  0.0, 0.1875, 0.125, 0.1875, col, a); // flared thruster bell
            }
        }
    }

    private void openBook(Matrix4f m, int col, double a) {
        for (int i : new int[]{-1, 1}) {
            Matrix4f cover = new Matrix4f(m).rotateZ(i * 0.36f);
            box(cover, i * 0.13, 0, 0, 0.26, 0.040, 0.36, col, a);
            Matrix4f page = new Matrix4f(cover).rotateZ((float) (i * (0.28 + 0.14 * sin(t * 1.8))));
            box(page, i * 0.115, 0.036, 0, 0.22, 0.016, 0.32, col, a * 0.92);
        }
    }

    /** Four Companions group (Scene 6 & epilogue reflection). */
    void group(double z, double alpha, double reach, double step, double poem) {
        for (int i = 0; i < 4; i++) {
            double a = alpha;
            if (poem >= 0) a *= ease(i == 2 ? 1.7 : 4.7 + i * 0.49, i == 2 ? 2.8 : 5.8 + i * 0.49, poem);
            double x = SLOTS[i] + (i == 2 ? 0.48 * (1 - step) : 0);
            Matrix4f base = at(x, 0, z + abs(x) * 0.10).rotateY((float) (x * 0.085));
            if (i == 1) base.scale(1.12f, 1.08f, 1.12f); // Bear Da Nian broad heroic build
            if (i == 2 && poem >= 0) base.rotateY((float) PI);
            boolean slim = (i == 3);
            // Bear Da Nian (i == 1): Right hand grips haft at (+0.24,0.22,-0.35), Left hand cradles hammerhead at (-0.26,0.36,-0.48)!
            double rArmX = switch (i) {
                case 0 -> 0.22;
                case 1 -> 0.675;
                case 2 -> 0.10 + reach * 0.30;
                default -> 0.14;
            };
            double lArmX = switch (i) {
                case 1 -> 1.030;
                case 3 -> 1.18;
                default -> 0.08;
            };
            double rArmZ = switch (i) {
                case 0 -> 0.30;
                case 1 -> -0.310;
                case 2 -> 0.10;
                default -> 0.08;
            };
            double lArmZ = switch (i) {
                case 1 -> 0.411;
                case 3 -> -0.18;
                default -> -0.08;
            };
            figure(base, COLORS[i], a, i, slim,
                    0.015 * sin(t * 1.3 + i), x * 0.04, 0.0,
                    rArmX, lArmX, rArmZ, lArmZ, 0.04);
        }
    }

    /** Surface watercolor ink rings ("墨圈") matching Scene 1 for the Four Companions' epilogue reflection. */
    void groupPuddles(double z, double alpha, double step, double poem) {
        if (alpha < 0.004) return;
        for (int i = 0; i < 4; i++) {
            double a = alpha;
            if (poem >= 0) a *= ease(i == 2 ? 1.7 : 4.7 + i * 0.49, i == 2 ? 2.8 : 5.8 + i * 0.49, poem);
            if (a < 0.004) continue;
            double x = SLOTS[i] + (i == 2 ? 0.48 * (1 - step) : 0);
            double fz = z + abs(x) * 0.10;
            puddle(x, fz, 1.85, COLORS[i], a * 0.90, 8.2 + i * 1.3);
        }
    }

    /** Multi-layer always-camera-facing volumetric watercolor ink clouds + floor ink puddles for Act 1. */
    void sceneVolumetricInk(int i, double z, double a, double pz) {
        if (a < 0.005) return;
        switch (i) {
            case 0 -> {
                billboardHalo(-0.4, 1.55, z + 0.35, 3.0, 2.5, 0x35829a, a * 0.95, 1.1);
                billboardHalo(0.65, 1.25, z - 0.05, 2.4, 2.1, 0x4ca9b4, a * 0.85, 1.7);
                puddle(-0.75, z + 0.45, 1.9, 0x35829a, a * 0.9, 1.3);
                puddle(0.68, z - 0.10, 1.5, 0x4ca9b4, a * 0.85, 1.9);
            }
            case 1 -> {
                billboardHalo(0.0, 1.65, z + 0.3, 4.2, 3.0, 0x6d367c, a * 1.0, 2.1);
                billboardHalo(-0.9, 1.20, z + 0.5, 2.8, 2.4, 0x9b2c4e, a * 0.85, 2.7);
                billboardHalo(0.95, 1.50, z + 0.1, 2.6, 2.5, 0x522964, a * 0.80, 2.9);
                puddle(0.0, z + 0.3, 3.2, 0x6d367c, a * 0.95, 2.4);
            }
            case 2 -> {
                billboardHalo(0.5, 1.55, z - 0.4, 2.8, 2.3, 0x2c5c7a, a * 0.9, 3.1);
                billboardHalo(0.0, 1.85, z + 1.8, 4.8, 3.2, 0x1b3044, a * 0.95, 3.8);
                puddle(0.70, z - 0.75, 1.8, 0x2c5c7a, a * 0.85, 3.4);
                puddle(0.0, z + 1.95, 3.4, 0x1b3044, a * 0.80, 3.9);
            }
            case 3 -> {
                billboardHalo(-0.4, 1.70, z + 0.2, 3.4, 2.8, 0xc98b36, a * 0.95, 4.2);
                billboardHalo(0.3, 2.15, z - 0.2, 2.4, 2.2, 0xe0b563, a * 0.72, 4.8);
                puddle(-0.65, z, 2.2, 0xc98b36, a * 0.9, 4.5);
            }
            case 4 -> {
                billboardHalo(0.35, 1.65, z + 0.25, 3.2, 2.8, 0xc87494, a * 0.95, 5.1);
                billboardHalo(-0.3, 1.45, z + 0.45, 2.5, 2.3, 0xdba0b6, a * 0.75, 5.7);
                puddle(0.45, z, 2.1, 0xc87494, a * 0.95, 5.4);
            }
            case 5 -> {
                billboardHalo(0.0, 1.65, z + 0.4, 4.8, 3.0, 0x5c3e98, a * 0.95, 6.2);
                billboardHalo(1.1, 1.40, z - 0.4, 2.8, 2.2, 0x188fa8, a * 0.75, 6.8);
                puddle(0.0, z + 0.4, 3.6, 0x5c3e98, a * 0.92, 6.5);
            }
            case 6 -> {
                // Lush individual watercolor ink halos + wide organic floor puddles under all Four Companions!
                for (int k = 0; k < 4; k++) {
                    double x = SLOTS[k], fz = z + abs(x) * 0.10;
                    billboardHalo(x, 1.60, fz + 0.25, 2.25, 2.55, COLORS[k], a * 0.92, 7.1 + k * 1.7);
                    puddle(x, fz, 1.85, COLORS[k], a * 0.95, 8.2 + k * 1.3);
                }
            }
        }
    }

    /**
     * Bespoke female swordswoman / knight silhouette for Su Wan (苏晚):
     * Slender tapered knightly proportions, high ponytail, wind-swept split half-cape,
     * shoulder pauldrons, and poised back-facing stance resting her right hand on a longsword planted in the mirror floor.
     */
    private void suWanKnight(Matrix4f base, int col, double a) {
        if (a < 0.005) return;
        double breeze = sin(t * 1.55);

        // Elevated slender stance (hips at y = 0.84)
        Matrix4f hips = joint(base, 0, 0.84, 0);
        Matrix4f torso = new Matrix4f(hips).rotateX(0.03f);

        // Slender tapered waist + armored chestplate silhouette (distinct from boxy Steve!)
        box(torso, 0, 0.15, 0, 0.34, 0.30, 0.20, col, a);          // tapered waist
        box(torso, 0, 0.46, -0.01, 0.44, 0.38, 0.23, col, a);      // upper cuirass
        // Asymmetric knightly shoulder pauldrons
        box(joint(torso, 0.28, 0.62, 0).rotateZ(-0.22f), 0, 0, 0, 0.18, 0.14, 0.25, col, a);
        box(joint(torso, -0.28, 0.62, 0).rotateZ(0.18f), 0, 0, 0, 0.16, 0.12, 0.23, col, a);

        // Graceful split knightly tasset / battle-skirt panels flaring slightly
        box(joint(hips, 0.15, -0.18, 0.02).rotateZ(-0.14f).rotateX(0.08f), 0, 0, 0, 0.22, 0.44, 0.24, col, a);
        box(joint(hips, -0.15, -0.18, 0.02).rotateZ(0.14f).rotateX(0.08f), 0, 0, 0, 0.22, 0.44, 0.24, col, a);

        // Flowing wind-swept knight's half-cape drifting off her back (+Z local, visible to the player!)
        Matrix4f capeUpper = joint(torso, 0, 0.62, 0.14).rotateX((float) (0.20 + 0.05 * breeze));
        box(capeUpper, 0, -0.32, 0.03, 0.48, 0.64, 0.05, col, a * 0.94);
        Matrix4f capeLower = joint(capeUpper, 0, -0.62, 0.03).rotateX((float) (0.16 + 0.08 * sin(t * 1.55 - 0.7)));
        box(capeLower, 0.04, -0.34, 0.02, 0.56, 0.68, 0.04, col, a * 0.88);

        // Slender head with subtle nostalgic half-glance back over her right shoulder
        Matrix4f head = joint(torso, 0, 0.68, 0).rotateY(-0.52f).rotateX((float) (0.04 + 0.02 * breeze));
        box(head, 0, 0.22, 0, 0.44, 0.44, 0.44, col, a);
        // Flowing high ponytail trailing down her back (+Z local)
        Matrix4f ponyRoot = joint(head, 0, 0.34, 0.24).rotateX((float) (0.28 + 0.06 * breeze));
        box(ponyRoot, 0, -0.22, 0.04, 0.16, 0.44, 0.12, col, a);
        Matrix4f ponyTail = joint(ponyRoot, 0, -0.42, 0.04).rotateX((float) (0.18 + 0.08 * sin(t * 1.55 - 0.8)));
        box(ponyTail, 0.02, -0.22, 0.02, 0.12, 0.42, 0.08, col, a * 0.92);

        // Graceful knightly leg stance (slight contrapposto poise)
        Matrix4f rLeg = joint(hips, 0.11, 0, 0).rotateX(-0.06f).rotateZ(-0.04f);
        box(rLeg, 0, -0.42, 0, 0.19, 0.84, 0.20, col, a);
        Matrix4f lLeg = joint(hips, -0.11, 0, 0).rotateX(0.09f).rotateZ(0.05f);
        box(lLeg, 0, -0.42, 0, 0.19, 0.84, 0.20, col, a);

        // Right arm extended gently outward-forward resting on the pommel of her planted knightly longsword!
        Matrix4f rArm = joint(torso, 0.30, 0.58, 0).rotateZ(0.28f).rotateX(0.42f);
        box(rArm, 0, -0.27, 0, 0.155, 0.66, 0.165, col, a);

        // Left arm relaxed cleanly by her side, slightly poised
        Matrix4f lArm = joint(torso, -0.30, 0.58, 0).rotateZ(-0.14f).rotateX(-0.10f);
        box(lArm, 0, -0.27, 0, 0.155, 0.66, 0.165, col, a);

        // Slender knightly longsword planted gracefully into the mirror water beside her right hand!
        Matrix4f sword = joint(base, 0.52, 0.0, -0.18).rotateZ(0.07f).rotateX(-0.05f);
        box(sword, 0, 0.54, 0, 0.068, 1.08, 0.024, col, a);         // tapered slender blade
        box(sword, 0, 1.08, 0, 0.32, 0.042, 0.055, col, a);        // sleek knightly crossguard
        box(sword, 0, 1.21, 0, 0.048, 0.22, 0.048, col, a);        // grip
        box(sword, 0, 1.34, 0, 0.082, 0.082, 0.082, col, a);       // pommel
    }

    /** Renders all 7 Act 1 memory vignettes (supports INK, OUTLINE, MIRROR, and frantic GLITCH passes). */
    void scene(int i, double z, double a, double pz) {
        if (a < 0.005) return;
        int cyan = 0x357c96, purple = 0x683c88;
        Matrix4f m = at(0, 0, z);
        switch (i) {
            case 0 -> {
                // 1: Mother walking away (long hair & coat silhouette), child reaching out
                figure(joint(m, -0.82, 0, 0.55).rotateY(2.78f), cyan, a, 5, true,
                        0.08, -0.28, -0.05, 0.25, -0.35, 0.10, -0.10, 0.34);
                figure(joint(m, 0.72, 0.0, -0.12).rotateY(2.05f).scale(0.64f), 0x4aa8b2, a, -1, false,
                        -0.16, 0.18, -0.12, 1.95, 1.35, 0.10, -0.14, 0.14);
            }
            case 1 -> {
                // 2: Essence leak — figures shielding faces / collapsing
                figure(joint(m, 1.12, 0, 0.0).rotateY(-0.22f), purple, a, -1, false,
                        -0.36, 0.25, -0.25, 2.55, 2.48, -0.32, 0.32, 0.24);
                figure(joint(m, -1.10, -0.36, 0.45).rotateY(-0.48f), 0x8e4266, a, -1, true,
                        -0.52, 0.15, 0.30, 1.15, 1.35, 0.08, -0.16, 1.15);
                figure(joint(m, -0.05, -0.45, 0.95).rotateY(0.35f), 0x5c326e, a * 0.85, -1, false,
                        -0.65, -0.12, 0.42, 0.85, 0.95, 0.18, -0.18, 1.25);
            }
            case 2 -> {
                // 3: Fleeing — lone bowed runner ahead, dark towering pursuers behind
                figure(joint(m, 0.75, 0, -0.80).rotateY(2.60f), 0x2f5f7e, a, -1, false,
                        0.46, -1.35, 0.10, 0.95, -0.95, 0.16, -0.14, 0.78);
                for (int k = -1; k <= 1; k++) {
                    figure(joint(m, k * 1.72, 0, 1.85 + abs(k) * 0.9).rotateY(3.14f).scale(1.26f),
                            0x22384e, a * 0.72, -1, false,
                            0.18, 0, 0.05, 0.16, -0.22, 0.06, -0.06, 0.30);
                }
            }
            case 3 -> {
                // 4: Arriving in the Intertwined Continent — looking up, gently reaching toward rising light motes
                figure(joint(m, -0.68, 0, 0).rotateY(-0.82f), 0xc48a3a, a, -1, false,
                        -0.12, 0.16, -0.32, 2.05, 0.35, 0.12, -0.12, 0.10);
            }
            case 4 -> {
                // 5: Su Wan — bespoke female swordswoman/knight waiting back-silhouette facing down the +Z road!
                // Fades strictly by distance like all other memory vignettes (stays visible when walking around to her front!)
                suWanKnight(joint(m, 0.42, 0, 0).rotateY((float) (PI - 0.18)), 0xc87494, a);
                if (mode == INK) {
                    int old = mode;
                    mode = LIGHT;
                    frame(0.42, 1.65, z - 0.55, 0.64, a * 0.78);
                    mode = old;
                }
            }
            case 5 -> {
                // 6: Annihilation lost in the End — FRANTIC unhinged temporal Glitch + RGB split ghosts!
                int old = mode;
                if (mode == INK) mode = GLITCH;
                double burst = sin(t * 23.0) * sin(t * 7.3);
                double snapX = abs(burst) > 0.55 ? 0.24 * Math.signum(burst) * fract(t * 19.0) : 0.0;
                double snapY = abs(burst) > 0.72 ? 0.12 * sin(t * 61.0) : 0.0;

                figure(joint(m, 1.38 + snapX, -0.30 + snapY, -0.58).rotateY(2.58f), purple, a, -1, false,
                        -0.52, -0.14, 0.22, 1.48, -0.45, 0.10, -0.18, 1.12);
                for (int k = 0; k < 3; k++) {
                    double tilt = (old == MIRROR ? 2 - k : k) * 0.72 + 0.35;
                    double jx = (k == 1 ? -snapX * 1.4 : snapX * 0.7);
                    figure(joint(m, k * 1.95 - 1.9 + jx, 0.12 * sin(tilt), 1.35).rotateX((float) tilt),
                            k == 1 ? cyan : purple, a * 0.90, -1, false,
                            -0.10, 0.14, 0.10, 0.30, 0.14, 0.12, -0.28, 0.12);
                }

                // Frantic RGB chromatic aberration ghost copies + glitch data-tear bars (INK pass only)
                if (old == INK) {
                    double j1 = 0.18 + 0.22 * abs(sin(t * 29.0));
                    double j2 = -0.18 - 0.20 * abs(cos(t * 37.0));
                    figure(joint(m, 1.38 + j1, -0.28, -0.62).rotateY(2.58f), 0x00f0ff, a * 0.45, -1, false,
                            -0.52, -0.14, 0.22, 1.48, -0.45, 0.10, -0.18, 1.12);
                    figure(joint(m, 1.38 + j2, -0.32, -0.54).rotateY(2.58f), 0xff1e78, a * 0.42, -1, false,
                            -0.52, -0.14, 0.22, 1.48, -0.45, 0.10, -0.18, 1.12);
                    // Horizontal signal-tear bars slicing across the space
                    mode = LIGHT;
                    for (int g = 0; g < 10; g++) {
                        double phase = floor(t * 14.0 + g * 3.7);
                        double gx = sin(phase * 12.9898 + g) * 2.4;
                        double gy = 0.35 + fract(sin(phase * 78.233 + g * 2.1) * 43758.5) * 2.2;
                        double gz = z - 0.5 + sin(phase * 4.3 + g) * 1.4;
                        double gw = 0.45 + fract(sin(phase * 9.1 + g) * 91.7) * 1.3;
                        int gCol = (g % 3 == 0) ? 0x00f0ff : (g % 3 == 1) ? 0xff1e78 : 0x8b4dff;
                        if (fract(sin(phase * 17.3 + g) * 133.1) > 0.35) {
                            box(at(gx, gy, gz), 0, 0, 0, gw, 0.032, 0.025, gCol, a * 0.82);
                        }
                    }
                }
                mode = old;
            }
            case 6 -> group(z, a, 1 - ease(2, 4, pz - z - (mode == MIRROR ? 1 : 0)), ease(-10, -5, pz - z), -1);
        }
    }

    private static double fract(double v) { return v - floor(v); }

    /** Camera viewfinder corner frame floating subtly near Su Wan. */
    void frame(double x, double y, double z, double size, double a) {
        if (a < 0.005) return;
        for (int ix : new int[]{-1, 1}) {
            for (int iy : new int[]{-1, 1}) {
                Matrix4f m = at(x + size * ix, y + size * 0.62 * iy, z);
                box(m, -0.11 * ix, 0, 0, 0.22, 0.022, 0.018, 0xd87c9a, a);
                box(m, 0, -0.09 * iy, 0, 0.022, 0.18, 0.018, 0xd87c9a, a);
            }
        }
    }
}

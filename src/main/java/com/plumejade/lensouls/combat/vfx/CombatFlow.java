package com.plumejade.lensouls.combat.vfx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.plumejade.lensouls.combat.xuyushi.XuYuShiShaders;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * 专职双频滚动风噪连续拖尾丝带批处理绘制器（绑定 combat_flow 着色器）。
 * 仅用于疾行风带、突进残带、剑气尾丝、飞弹尾迹与切槽单弧残影。
 */
final class CombatFlow {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private final Vec3 eye;
    private final Matrix4f pose;
    private BufferBuilder buffer;

    CombatFlow(Vec3 eye, Matrix4f pose) {
        this.eye = eye;
        this.pose = pose;
    }

    void finish(float time) {
        if (buffer == null) return;
        var shader = XuYuShiShaders.flow();
        MeshData mesh = buffer.build();
        buffer = null;
        if (mesh == null) return;
        if (shader == null) {
            mesh.close();
            return;
        }
        RenderSystem.setShader(() -> shader);
        var uTime = shader.getUniform("FlowTime");
        if (uTime != null) uTime.set(time);
        BufferUploader.drawWithShader(mesh);
    }

    private boolean ensureOpen() {
        if (XuYuShiShaders.flow() == null) return false;
        if (buffer == null) {
            buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
                    DefaultVertexFormat.POSITION_TEX_COLOR);
        }
        return true;
    }

    /** 面向相机的单道直拉流光尾迹（u: 0 尾 -> 1 头）。 */
    void straightRibbon(Vec3 tail, Vec3 head, double halfWidth, int rgb, float alpha) {
        if (alpha < 0.008f || halfWidth <= 1e-4) return;
        Vec3 span = head.subtract(tail);
        if (span.lengthSqr() < 1e-5) return;
        Vec3 mid = tail.add(head).scale(0.5);
        Vec3 across = span.cross(eye.subtract(mid));
        if (across.lengthSqr() < 1e-6) across = new Vec3(0, 1, 0);
        arcRibbon(tail, head, Vec3.ZERO, across.normalize().scale(halfWidth), rgb, alpha, 4);
    }

    /** 平滑弯曲单道风噪丝带（bend 为中点拱起偏移，halfAcross 为半宽轴）。 */
    void arcRibbon(Vec3 a, Vec3 b, Vec3 bend, Vec3 halfAcross, int rgb, float alpha, int segments) {
        if (alpha < 0.008f || segments < 1 || !ensureOpen()) return;
        float red = ((rgb >> 16) & 255) / 255f;
        float green = ((rgb >> 8) & 255) / 255f;
        float blue = (rgb & 255) / 255f;
        float opacity = Math.min(alpha, 1f);

        double x0 = a.x - eye.x, y0 = a.y - eye.y, z0 = a.z - eye.z;
        double dx = b.x - a.x, dy = b.y - a.y, dz = b.z - a.z;
        double px = x0, py = y0, pz = z0;
        double prevScale = 0.16;
        float prevU = 0f;

        for (int i = 1; i <= segments; i++) {
            float u = (float) i / segments;
            float arch = 4f * u * (1f - u);
            double nx = x0 + dx * u + bend.x * arch;
            double ny = y0 + dy * u + bend.y * arch;
            double nz = z0 + dz * u + bend.z * arch;
            double nextScale = 0.16 + 0.84 * Math.sqrt(Math.max(0f, arch));

            emitVertex(px, py, pz, halfAcross, -prevScale, prevU, -1f, red, green, blue, opacity);
            emitVertex(px, py, pz, halfAcross, prevScale, prevU, 1f, red, green, blue, opacity);
            emitVertex(nx, ny, nz, halfAcross, nextScale, u, 1f, red, green, blue, opacity);
            emitVertex(nx, ny, nz, halfAcross, -nextScale, u, -1f, red, green, blue, opacity);

            px = nx;
            py = ny;
            pz = nz;
            prevScale = nextScale;
            prevU = u;
        }
    }

    /**
     * 连续无缝轨迹丝带（pts[0] 为最旧尾部 u=0，pts[count-1] 为最新头部 u=1）。
     */
    void trailRibbon(Vec3[] pts, double[] halfWidths, float[] alphas, int count, int rgb) {
        if (count < 2 || !ensureOpen()) return;
        float red = ((rgb >> 16) & 255) / 255f;
        float green = ((rgb >> 8) & 255) / 255f;
        float blue = (rgb & 255) / 255f;
        float denom = (float) (count - 1);

        for (int i = 0; i < count - 1; i++) {
            float a0 = Math.min(alphas[i], 1f);
            float a1 = Math.min(alphas[i + 1], 1f);
            if (a0 < 0.006f && a1 < 0.006f) continue;

            Vec3 p0 = pts[i];
            Vec3 p1 = pts[i + 1];
            if (p0.distanceToSqr(p1) < 1e-6) continue;

            double w0 = halfWidths[i];
            double w1 = halfWidths[i + 1];
            float u0 = i / denom;
            float u1 = (i + 1) / denom;

            double x0 = p0.x - eye.x, y0 = p0.y - eye.y, z0 = p0.z - eye.z;
            double x1 = p1.x - eye.x, y1 = p1.y - eye.y, z1 = p1.z - eye.z;

            emitVertex(x0, y0, z0, UP, -w0, u0, -1f, red, green, blue, a0);
            emitVertex(x0, y0, z0, UP, w0, u0, 1f, red, green, blue, a0);
            emitVertex(x1, y1, z1, UP, w1, u1, 1f, red, green, blue, a1);
            emitVertex(x1, y1, z1, UP, -w1, u1, -1f, red, green, blue, a1);
        }
    }

    private void emitVertex(double x, double y, double z, Vec3 axis, double scale,
                            float u, float v, float r, float g, float b, float a) {
        buffer.addVertex(pose,
                        (float) (x + axis.x * scale),
                        (float) (y + axis.y * scale),
                        (float) (z + axis.z * scale))
                .setUv(u, v)
                .setColor(r, g, b, a);
    }
}


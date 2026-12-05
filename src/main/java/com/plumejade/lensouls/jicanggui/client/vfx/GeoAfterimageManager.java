package com.plumejade.lensouls.jicanggui.client.vfx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 真实人形 + 巨剑骨骼剪影残影管理器（告别旧版单调方盒，完整渲染 1.4x 头/躯干/双臂/双腿/巨剑发光虚影）。
 */
public final class GeoAfterimageManager {

    private static final class Snapshot {
        final Vec3 pos;
        final float yawDeg;
        final int color;
        final float durationSec;
        final long bornNanos;

        Snapshot(Vec3 pos, float yawDeg, int color, int durTicks) {
            this.pos = pos;
            this.yawDeg = yawDeg;
            this.color = color;
            this.durationSec = Math.max(0.25F, durTicks / 20.0F);
            this.bornNanos = System.nanoTime();
        }
    }

    private static final List<Snapshot> SNAPSHOTS = new ArrayList<>();

    private GeoAfterimageManager() {
    }

    public static void add(Vec3 pos, float yawDeg, int color, int durationTicks) {
        if (SNAPSHOTS.size() > 24) SNAPSHOTS.remove(0);
        SNAPSHOTS.add(new Snapshot(pos, yawDeg, color, durationTicks));
    }

    public static boolean hasAfterimages() {
        return !SNAPSHOTS.isEmpty();
    }

    public static void clear() {
        SNAPSHOTS.clear();
    }

    public static void render(Vec3 cam, long now) {
        if (SNAPSHOTS.isEmpty()) return;
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        boolean any = false;

        Iterator<Snapshot> it = SNAPSHOTS.iterator();
        while (it.hasNext()) {
            Snapshot s = it.next();
            float t = (now - s.bornNanos) / 1.0E9F / s.durationSec;
            if (t >= 1.0F) {
                it.remove();
                continue;
            }
            any = true;
            float a = (1.0F - t) * 0.42F;
            float r = ((s.color >> 16) & 0xFF) / 255.0F;
            float g = ((s.color >> 8) & 0xFF) / 255.0F;
            float b = (s.color & 0xFF) / 255.0F;

            // 构建 1.4x 完整人形 + 巨剑冲刺残影（6 肢体 + 巨剑剪影）
            Matrix4f pose = new Matrix4f()
                    .translate((float) (s.pos.x - cam.x), (float) (s.pos.y - cam.y), (float) (s.pos.z - cam.z))
                    .rotateY((float) Math.toRadians(180.0F - s.yawDeg));

            // 头部 (1.4x)
            drawBox(buf, pose, -0.35F, 2.10F, -0.35F, 0.35F, 2.80F, 0.35F, r, g, b, a);
            // 躯干前倾冲刺姿态
            drawBox(buf, pose, -0.35F, 1.05F, -0.18F, 0.35F, 2.10F, 0.18F, r, g, b, a);
            // 右臂（前伸爪击姿态）
            drawBox(buf, pose, -0.70F, 1.45F, -0.65F, -0.35F, 1.85F, 0.10F, r, g, b, a * 1.15F);
            // 左臂（后拉持剑）
            drawBox(buf, pose, 0.35F, 1.15F, -0.10F, 0.70F, 1.95F, 0.45F, r, g, b, a);
            // 巨剑残影剪影（高亮）
            drawBox(buf, pose, 0.48F, 1.25F, 0.25F, 0.68F, 1.65F, 2.55F, 1.0F, 1.0F, 1.0F, a * 1.35F);
            // 双腿跨步
            drawBox(buf, pose, -0.34F, 0.02F, -0.36F, -0.02F, 1.05F, 0.04F, r, g, b, a * 0.85F);
            drawBox(buf, pose, 0.02F, 0.02F, 0.02F, 0.34F, 1.05F, 0.42F, r, g, b, a * 0.85F);
        }
        if (any) {
            MeshData mesh = buf.build();
            if (mesh != null) BufferUploader.drawWithShader(mesh);
        }
    }

    private static void drawBox(BufferBuilder buf, Matrix4f m,
                                float x0, float y0, float z0, float x1, float y1, float z1,
                                float r, float g, float b, float a) {
        // 6 faces (12 triangles)
        face(buf, m, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, b, a);
        face(buf, m, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, r, g, b, a);
        face(buf, m, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r, g, b, a);
        face(buf, m, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, r, g, b, a);
        face(buf, m, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, r, g, b, a);
        face(buf, m, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r, g, b, a);
    }

    private static void face(BufferBuilder buf, Matrix4f m,
                             float x0, float y0, float z0,
                             float x1, float y1, float z1,
                             float x2, float y2, float z2,
                             float x3, float y3, float z3,
                             float r, float g, float b, float a) {
        Vector3f v0 = m.transformPosition(new Vector3f(x0, y0, z0));
        Vector3f v1 = m.transformPosition(new Vector3f(x1, y1, z1));
        Vector3f v2 = m.transformPosition(new Vector3f(x2, y2, z2));
        Vector3f v3 = m.transformPosition(new Vector3f(x3, y3, z3));
        Matrix4f id = new Matrix4f();
        buf.addVertex(id, v0.x, v0.y, v0.z).setColor(r, g, b, a);
        buf.addVertex(id, v1.x, v1.y, v1.z).setColor(r, g, b, a);
        buf.addVertex(id, v2.x, v2.y, v2.z).setColor(r, g, b, a);
        buf.addVertex(id, v0.x, v0.y, v0.z).setColor(r, g, b, a);
        buf.addVertex(id, v2.x, v2.y, v2.z).setColor(r, g, b, a);
        buf.addVertex(id, v3.x, v3.y, v3.z).setColor(r, g, b, a);
    }
}

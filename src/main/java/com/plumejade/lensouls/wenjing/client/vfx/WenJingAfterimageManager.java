package com.plumejade.lensouls.wenjing.client.vfx;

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
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * 选型 C1：真实骨骼快照残影管理器（与季沧癸同源高饱和青蓝半透明渲染，完整保留越顶空翻/开枪/悬停的当帧真实姿势）。
 * <p>
 * <ul>
 *   <li>服务端发送 {@code BONE_AFTERIMAGE} 时调用 {@link #queueCapture(int, int, int)} 登记抓取请求；</li>
 *   <li>{@code WenJingRenderer} 在当帧渲染骨骼树时将每块非隐藏立方体的真实世界顶点直接烘焙进 {@link Snapshot}；</li>
 *   <li>在 {@code RenderLevelStageEvent.AFTER_LEVEL} 统一以双层高饱和青蓝半透明（初始 Alpha 0.75，阶梯衰减至 0）绘制，
 *       彻底避免假人实体开销，且 100% 兼容 Iris 光影。</li>
 * </ul>
 */
public final class WenJingAfterimageManager {

    public record CaptureRequest(int color, int durationTicks) {}

    public static final class Snapshot {
        /** 烘焙好的世界坐标四边形顶点数组，每 4 个顶点构成一个面，共 12 个 float（x,y,z × 4）。 */
        final float[] quads;
        final int quadCount;
        final int color;
        final float durationSec;
        final long bornNanos;

        Snapshot(float[] quads, int quadCount, int color, int durationTicks) {
            this.quads = quads;
            this.quadCount = quadCount;
            this.color = color;
            this.durationSec = Math.max(0.25F, durationTicks / 20.0F);
            this.bornNanos = System.nanoTime();
        }
    }

    private static final Map<Integer, CaptureRequest> PENDING_CAPTURES = new HashMap<>();
    private static final List<Snapshot> SNAPSHOTS = new ArrayList<>();

    private WenJingAfterimageManager() {
    }

    public static void queueCapture(int entityId, int color, int durationTicks) {
        PENDING_CAPTURES.put(entityId, new CaptureRequest(color, durationTicks));
    }

    public static CaptureRequest pollCapture(int entityId) {
        return PENDING_CAPTURES.remove(entityId);
    }

    public static void submitBakedSnapshot(float[] quads, int quadCount, int color, int durationTicks) {
        if (quadCount <= 0) return;
        if (SNAPSHOTS.size() > 28) SNAPSHOTS.remove(0);
        SNAPSHOTS.add(new Snapshot(quads, quadCount, color, durationTicks));
    }

    public static boolean hasSnapshots() {
        return !SNAPSHOTS.isEmpty();
    }

    public static void clear() {
        PENDING_CAPTURES.clear();
        SNAPSHOTS.clear();
    }

    public static void render(Vec3 cam, long now) {
        if (SNAPSHOTS.isEmpty()) return;
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        boolean any = false;
        Matrix4f id = new Matrix4f();

        Iterator<Snapshot> it = SNAPSHOTS.iterator();
        while (it.hasNext()) {
            Snapshot s = it.next();
            float t = (now - s.bornNanos) / 1.0E9F / s.durationSec;
            if (t >= 1.0F) {
                it.remove();
                continue;
            }
            any = true;
            // 卡通阶梯感透明度衰减：初始 0.75，末段硬切消散
            float stepped = t > 0.80F ? (1.0F - (t - 0.80F) / 0.20F) * 0.35F : (1.0F - t * 0.65F);
            float a = Math.max(0.02F, stepped * 0.72F);
            float br = ((s.color >> 16) & 0xFF) / 255.0F;
            float bg = ((s.color >> 8) & 0xFF) / 255.0F;
            float bb = (s.color & 0xFF) / 255.0F;
            // 初始高光偏纯白-电光青，随后过渡到高饱和主青色
            float hi = Math.max(0.0F, 1.0F - t * 2.5F) * 0.45F;
            float r = Math.min(1.0F, br + (1.0F - br) * hi);
            float g = Math.min(1.0F, bg + (1.0F - bg) * hi);
            float b = Math.min(1.0F, bb + (1.0F - bb) * hi);

            float cx = (float) cam.x;
            float cy = (float) cam.y;
            float cz = (float) cam.z;
            float[] q = s.quads;
            int total = s.quadCount * 12;
            for (int i = 0; i < total; i += 12) {
                float x0 = q[i] - cx,     y0 = q[i + 1] - cy,  z0 = q[i + 2] - cz;
                float x1 = q[i + 3] - cx, y1 = q[i + 4] - cy,  z1 = q[i + 5] - cz;
                float x2 = q[i + 6] - cx, y2 = q[i + 7] - cy,  z2 = q[i + 8] - cz;
                float x3 = q[i + 9] - cx, y3 = q[i + 10] - cy, z3 = q[i + 11] - cz;

                buf.addVertex(id, x0, y0, z0).setColor(r, g, b, a);
                buf.addVertex(id, x1, y1, z1).setColor(r, g, b, a);
                buf.addVertex(id, x2, y2, z2).setColor(r, g, b, a);
                buf.addVertex(id, x0, y0, z0).setColor(r, g, b, a);
                buf.addVertex(id, x2, y2, z2).setColor(r, g, b, a);
                buf.addVertex(id, x3, y3, z3).setColor(r, g, b, a);
            }
        }
        if (any) {
            MeshData mesh = buf.build();
            if (mesh != null) BufferUploader.drawWithShader(mesh);
        }
    }

    /** 辅助：将局部矩阵变换后的立方体 6 个面写入目标缓冲区（用于渲染器直接烘焙骨骼快照）。 */
    public static void appendQuad(List<Float> out, Matrix4f worldMat, Vector3f v0, Vector3f v1, Vector3f v2, Vector3f v3) {
        Vector3f p0 = worldMat.transformPosition(new Vector3f(v0));
        Vector3f p1 = worldMat.transformPosition(new Vector3f(v1));
        Vector3f p2 = worldMat.transformPosition(new Vector3f(v2));
        Vector3f p3 = worldMat.transformPosition(new Vector3f(v3));
        out.add(p0.x); out.add(p0.y); out.add(p0.z);
        out.add(p1.x); out.add(p1.y); out.add(p1.z);
        out.add(p2.x); out.add(p2.y); out.add(p2.z);
        out.add(p3.x); out.add(p3.y); out.add(p3.z);
    }
}

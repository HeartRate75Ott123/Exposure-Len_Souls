package com.plumejade.lensouls.wenjing.client.vfx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.plumejade.lensouls.wenjing.client.shader.WenJingShaders;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * 3A 级真视角菲涅尔全息残影管理器（{@code wenjing_holo_ghost.fsh}）：
 * <ul>
 *   <li>烘焙当帧全部非隐藏骨骼立方体的真实世界顶点 + 真实法线 + 相对脚底高度比；</li>
 *   <li>通过 {@code wenjing_holo_ghost} 着色器呈现锐利电光白青菲涅尔轮廓、高速全息扫描线、
 *       体素格逐格气化消融以及脚底柔化羽化，彻底告别呆板纯色盒子感；</li>
 *   <li>平滑淡入（防硬盖章）+ 轻微上浮滞空感，并在无自定义着色器时自动降级兜底。</li>
 * </ul>
 */
public final class WenJingAfterimageManager {

    public record CaptureRequest(int color, int durationTicks) {}

    /**
     * 每面存 19 个 float：
     * 4 个顶点坐标 (12) + 面法线 nx,ny,nz (3) + 4 个顶点归一化高度 vY0..vY3 (4) = 19。
     */
    public static final int STRIDE = 19;

    public static final class Snapshot {
        final float[] quads;
        final int quadCount;
        final int color;
        final float durationSec;
        final float alphaBoost;
        final long bornNanos;

        Snapshot(float[] quads, int quadCount, int color, int durationTicks, float alphaBoost) {
            this.quads = quads;
            this.quadCount = quadCount;
            this.color = color;
            this.durationSec = Math.max(0.28F, durationTicks / 20.0F);
            this.alphaBoost = alphaBoost;
            this.bornNanos = System.nanoTime();
        }
    }

    private static final int[] SANDEVISTAN_PALETTE = {
            0x4C44FF, // 深靛紫
            0x00C8FF, // 高饱和电青
            0x3CEEFF, // 冰青高光
            0x78E6FF  // 浅冰青金边
    };

    private static final Map<Integer, CaptureRequest> PENDING_CAPTURES = new HashMap<>();
    private static final List<Snapshot> SNAPSHOTS = new ArrayList<>();
    private static int chromaticSeq = 0;

    private WenJingAfterimageManager() {
    }

    public static void queueCapture(int entityId, int color, int durationTicks) {
        int resolved = (color == 0 || color == 0x00F0FF)
                ? SANDEVISTAN_PALETTE[(chromaticSeq++) % SANDEVISTAN_PALETTE.length]
                : color;
        PENDING_CAPTURES.put(entityId, new CaptureRequest(resolved, durationTicks));
    }

    public static CaptureRequest pollCapture(int entityId) {
        return PENDING_CAPTURES.remove(entityId);
    }

    public static void submitBakedSnapshot(float[] quads, int quadCount, int color, int durationTicks) {
        submitBakedSnapshot(quads, quadCount, color, durationTicks, 1.0F);
    }

    public static void submitBakedSnapshot(float[] quads, int quadCount, int color, int durationTicks, float alphaBoost) {
        if (quadCount <= 0) return;
        if (SNAPSHOTS.size() > 28) SNAPSHOTS.remove(0);
        SNAPSHOTS.add(new Snapshot(quads, quadCount, color, durationTicks, alphaBoost));
    }

    public static boolean hasSnapshots() {
        return !SNAPSHOTS.isEmpty();
    }

    public static void clear() {
        PENDING_CAPTURES.clear();
        SNAPSHOTS.clear();
    }

    public static void render(Vec3 cam, long now, float timeSec) {
        if (SNAPSHOTS.isEmpty()) return;

        ShaderInstance shader = WenJingShaders.holoGhostShader;
        Matrix4f id = new Matrix4f();
        float cx = (float) cam.x;
        float cy = (float) cam.y;
        float cz = (float) cam.z;

        if (shader != null) {
            // 使用标准 Alpha 混合 + 背面剔除（仅绘制外表面）：彻底消除加法叠加与双面叠色导致的惨白过曝！
            RenderSystem.defaultBlendFunc();
            RenderSystem.enableCull();
            WenJingShaders.setUniform(shader, "Time", timeSec);
            WenJingShaders.setUniform(shader, "Mode", 0.0F);
            WenJingShaders.setUniform(shader, "Intensity", 0.96F);
            RenderSystem.setShader(() -> shader);

            Iterator<Snapshot> it = SNAPSHOTS.iterator();
            while (it.hasNext()) {
                Snapshot s = it.next();
                float t = (now - s.bornNanos) / 1.0E9F / s.durationSec;
                if (t >= 1.0F) {
                    it.remove();
                    continue;
                }
                float fadeIn = smoothstep(0.0F, 0.12F, t);
                float fadeOut = (1.0F - t) * (1.0F - t * 0.55F);
                float alpha = Mth.clamp(fadeIn * fadeOut * 0.62F * s.alphaBoost, 0.0F, 0.88F);
                if (alpha <= 0.01F) continue;

                float br = ((s.color >> 16) & 0xFF) / 255.0F;
                float bg = ((s.color >> 8) & 0xFF) / 255.0F;
                float bb = (s.color & 0xFF) / 255.0F;
                float liftY = t * 0.055F;

                WenJingShaders.setUniform(shader, "Progress", t);

                BufferBuilder buf = Tesselator.getInstance().begin(
                        VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
                float[] q = s.quads;
                int total = s.quadCount * STRIDE;
                for (int i = 0; i < total; i += STRIDE) {
                    float x0 = q[i] - cx,     y0 = q[i + 1] + liftY - cy,  z0 = q[i + 2] - cz;
                    float x1 = q[i + 3] - cx, y1 = q[i + 4] + liftY - cy,  z1 = q[i + 5] - cz;
                    float x2 = q[i + 6] - cx, y2 = q[i + 7] + liftY - cy,  z2 = q[i + 8] - cz;
                    float x3 = q[i + 9] - cx, y3 = q[i + 10] + liftY - cy, z3 = q[i + 11] - cz;
                    float nx = q[i + 12], ny = q[i + 13], nz = q[i + 14];
                    float h0 = q[i + 15], h1 = q[i + 16], h2 = q[i + 17], h3 = q[i + 18];

                    buf.addVertex(id, x0, y0, z0).setUv(0.0F, h0).setColor(br, bg, bb, alpha).setNormal(nx, ny, nz);
                    buf.addVertex(id, x1, y1, z1).setUv(1.0F, h1).setColor(br, bg, bb, alpha).setNormal(nx, ny, nz);
                    buf.addVertex(id, x2, y2, z2).setUv(1.0F, h2).setColor(br, bg, bb, alpha).setNormal(nx, ny, nz);

                    buf.addVertex(id, x0, y0, z0).setUv(0.0F, h0).setColor(br, bg, bb, alpha).setNormal(nx, ny, nz);
                    buf.addVertex(id, x2, y2, z2).setUv(1.0F, h2).setColor(br, bg, bb, alpha).setNormal(nx, ny, nz);
                    buf.addVertex(id, x3, y3, z3).setUv(0.0F, h3).setColor(br, bg, bb, alpha).setNormal(nx, ny, nz);
                }
                MeshData mesh = buf.build();
                if (mesh != null) BufferUploader.drawWithShader(mesh);
            }
            RenderSystem.disableCull();
            RenderSystem.defaultBlendFunc();
            return;
        }

        // 兜底：无自定义着色器时走平滑脚底渐变半透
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
            float a = smoothstep(0.0F, 0.12F, t) * (1.0F - t) * 0.65F;
            float br = ((s.color >> 16) & 0xFF) / 255.0F;
            float bg = ((s.color >> 8) & 0xFF) / 255.0F;
            float bb = (s.color & 0xFF) / 255.0F;
            float[] q = s.quads;
            int total = s.quadCount * STRIDE;
            for (int i = 0; i < total; i += STRIDE) {
                float x0 = q[i] - cx,     y0 = q[i + 1] - cy,  z0 = q[i + 2] - cz;
                float x1 = q[i + 3] - cx, y1 = q[i + 4] - cy,  z1 = q[i + 5] - cz;
                float x2 = q[i + 6] - cx, y2 = q[i + 7] - cy,  z2 = q[i + 8] - cz;
                float x3 = q[i + 9] - cx, y3 = q[i + 10] - cy, z3 = q[i + 11] - cz;
                buf.addVertex(id, x0, y0, z0).setColor(br, bg, bb, a);
                buf.addVertex(id, x1, y1, z1).setColor(br, bg, bb, a);
                buf.addVertex(id, x2, y2, z2).setColor(br, bg, bb, a);
                buf.addVertex(id, x0, y0, z0).setColor(br, bg, bb, a);
                buf.addVertex(id, x2, y2, z2).setColor(br, bg, bb, a);
                buf.addVertex(id, x3, y3, z3).setColor(br, bg, bb, a);
            }
        }
        if (any) {
            MeshData mesh = buf.build();
            if (mesh != null) BufferUploader.drawWithShader(mesh);
        }
    }

    /** 烘焙局部变换后的四边面：世界坐标 + 真实面法线 + 相对脚底高度比（供菲涅尔 & 脚底羽化着色）。 */
    public static void appendQuad(List<Float> out, Matrix4f worldMat, float entityBaseY,
                                  Vector3f v0, Vector3f v1, Vector3f v2, Vector3f v3) {
        Vector3f p0 = worldMat.transformPosition(new Vector3f(v0));
        Vector3f p1 = worldMat.transformPosition(new Vector3f(v1));
        Vector3f p2 = worldMat.transformPosition(new Vector3f(v2));
        Vector3f p3 = worldMat.transformPosition(new Vector3f(v3));

        Vector3f e1 = new Vector3f(p1).sub(p0);
        Vector3f e2 = new Vector3f(p2).sub(p0);
        Vector3f n = e1.cross(e2);
        if (n.lengthSquared() > 1.0E-8F) {
            n.normalize();
        } else {
            n.set(0.0F, 1.0F, 0.0F);
        }

        float invH = 1.0F / 2.2F;
        float h0 = Mth.clamp((p0.y - entityBaseY) * invH, 0.0F, 1.0F);
        float h1 = Mth.clamp((p1.y - entityBaseY) * invH, 0.0F, 1.0F);
        float h2 = Mth.clamp((p2.y - entityBaseY) * invH, 0.0F, 1.0F);
        float h3 = Mth.clamp((p3.y - entityBaseY) * invH, 0.0F, 1.0F);

        out.add(p0.x); out.add(p0.y); out.add(p0.z);
        out.add(p1.x); out.add(p1.y); out.add(p1.z);
        out.add(p2.x); out.add(p2.y); out.add(p2.z);
        out.add(p3.x); out.add(p3.y); out.add(p3.z);
        out.add(n.x);  out.add(n.y);  out.add(n.z);
        out.add(h0);   out.add(h1);   out.add(h2);   out.add(h3);
    }

    private static float smoothstep(float e0, float e1, float x) {
        float t = Mth.clamp((x - e0) / Math.max(1.0E-5F, e1 - e0), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }
}

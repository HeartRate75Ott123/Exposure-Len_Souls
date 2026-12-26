package com.plumejade.lensouls.ncorp.client.vfx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.plumejade.lensouls.wenjing.client.shader.WenJingShaders;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * N公司2级员工专属<b>动作猩红残影</b>管理器。
 * <p>
 * 复用 {@code wenjing_holo_ghost} 着色器与真实骨骼面片烘焙管线，
 * 以深猩红到亮血红梯度呈现撤步/冲步/滑步/瞬移时的凌厉残影。
 */
@OnlyIn(Dist.CLIENT)
public final class NCorpAfterimageManager {
    public static final int STRIDE = 19;

    public record CaptureReq(int color, float durationSec) {}

    private static final class Ghost {
        final float[] quads;
        final int quadCount;
        final int color;
        final float durationSec;
        final long bornNanos;

        Ghost(float[] quads, int quadCount, int color, float durationSec) {
            this.quads = quads;
            this.quadCount = quadCount;
            this.color = color;
            this.durationSec = Math.max(0.22F, durationSec);
            this.bornNanos = System.nanoTime();
        }
    }

    private static final int[] CRIMSON_PALETTE = {0x9E0B1F, 0xD8112E, 0xFF1F3D, 0x7A0614};
    private static final Map<Integer, CaptureReq> PENDING = new HashMap<>();
    private static final List<Ghost> GHOSTS = new ArrayList<>();
    private static int seq = 0;

    private NCorpAfterimageManager() {}

    public static void queueCapture(int entityId, float durationSec) {
        int col = CRIMSON_PALETTE[(seq++) % CRIMSON_PALETTE.length];
        PENDING.put(entityId, new CaptureReq(col, durationSec));
    }

    public static CaptureReq pollCapture(int entityId) {
        return PENDING.remove(entityId);
    }

    public static void submit(float[] quads, int quadCount, int color, float durationSec) {
        if (quadCount <= 0) return;
        while (GHOSTS.size() > 24) GHOSTS.removeFirst();
        GHOSTS.add(new Ghost(quads, quadCount, color, durationSec));
    }

    public static void appendQuad(List<Float> out, Matrix4f worldMat, float footY,
                                  org.joml.Vector3f v0, org.joml.Vector3f v1,
                                  org.joml.Vector3f v2, org.joml.Vector3f v3) {
        worldMat.transformPosition(v0);
        worldMat.transformPosition(v1);
        worldMat.transformPosition(v2);
        worldMat.transformPosition(v3);
        org.joml.Vector3f e1 = new org.joml.Vector3f(v1).sub(v0);
        org.joml.Vector3f e2 = new org.joml.Vector3f(v2).sub(v0);
        org.joml.Vector3f n = e1.cross(e2);
        if (n.lengthSquared() < 1.0E-8F) n.set(0.0F, 1.0F, 0.0F);
        else n.normalize();
        out.add(v0.x); out.add(v0.y); out.add(v0.z);
        out.add(v1.x); out.add(v1.y); out.add(v1.z);
        out.add(v2.x); out.add(v2.y); out.add(v2.z);
        out.add(v3.x); out.add(v3.y); out.add(v3.z);
        out.add(n.x); out.add(n.y); out.add(n.z);
        out.add(Mth.clamp((v0.y - footY) / 2.0F, 0.0F, 1.0F));
        out.add(Mth.clamp((v1.y - footY) / 2.0F, 0.0F, 1.0F));
        out.add(Mth.clamp((v2.y - footY) / 2.0F, 0.0F, 1.0F));
        out.add(Mth.clamp((v3.y - footY) / 2.0F, 0.0F, 1.0F));
    }

    public static boolean wantsRender() {
        return !GHOSTS.isEmpty();
    }

    public static void clear() {
        PENDING.clear();
        GHOSTS.clear();
    }

    public static void render(Vec3 cam, float timeSec) {
        if (GHOSTS.isEmpty()) return;
        long now = System.nanoTime();
        ShaderInstance shader = WenJingShaders.holoGhostShader;
        Matrix4f id = new Matrix4f();
        float cx = (float) cam.x, cy = (float) cam.y, cz = (float) cam.z;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        RenderSystem.enableCull();

        if (shader != null) {
            WenJingShaders.setUniform(shader, "Time", timeSec);
            WenJingShaders.setUniform(shader, "Mode", 0.0F);
            WenJingShaders.setUniform(shader, "Intensity", 1.18F);
        }

        Iterator<Ghost> it = GHOSTS.iterator();
        while (it.hasNext()) {
            Ghost g = it.next();
            float t = (now - g.bornNanos) / 1.0E9F / g.durationSec;
            if (t >= 1.0F) {
                it.remove();
                continue;
            }
            float fadeIn = Mth.clamp(t / 0.10F, 0.0F, 1.0F);
            float fadeOut = (1.0F - t) * (1.0F - t * 0.45F);
            float alpha = 0.84F * fadeIn * fadeOut;
            if (alpha <= 0.02F) continue;

            float r = ((g.color >> 16) & 0xFF) / 255.0F;
            float gr = ((g.color >> 8) & 0xFF) / 255.0F;
            float b = (g.color & 0xFF) / 255.0F;

            BufferBuilder buf;
            if (shader != null) {
                WenJingShaders.setUniform(shader, "Progress", t);
                RenderSystem.setShader(() -> shader);
                buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
            } else {
                RenderSystem.setShader(GameRenderer::getPositionColorShader);
                buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
            }

            float[] q = g.quads;
            for (int i = 0; i < g.quadCount; i++) {
                int o = i * STRIDE;
                float nx = q[o + 12], ny = q[o + 13], nz = q[o + 14];
                int[] triIdx = {0, 1, 2, 0, 2, 3};
                for (int v : triIdx) {
                    float vx = q[o + v * 3] - cx;
                    float vy = q[o + v * 3 + 1] - cy;
                    float vz = q[o + v * 3 + 2] - cz;
                    if (shader != null) {
                        buf.addVertex(id, vx, vy, vz)
                                .setUv(v == 1 || v == 2 ? 1.0F : 0.0F, q[o + 15 + v])
                                .setColor(r, gr, b, alpha)
                                .setNormal(nx, ny, nz);
                    } else {
                        buf.addVertex(id, vx, vy, vz).setColor(r, gr, b, alpha);
                    }
                }
            }
            MeshData mesh = buf.build();
            if (mesh != null) BufferUploader.drawWithShader(mesh);
        }

        RenderSystem.disableCull();
        RenderSystem.blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE);
    }
}

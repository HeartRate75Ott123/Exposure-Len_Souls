package com.plumejade.lensouls.client.fx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * 3A 元素活性魂炎 / 命中爆发 / 秘仪抑制 / GPU 程序化微粒专用着色器封装。
 * <p>
 * 全部运行在 {@link WorldFxPass} 的 AFTER_LEVEL 预乘混合管线下（Iris 100% 兼容）。
 */
@OnlyIn(Dist.CLIENT)
public final class ElementVfxShaders {

    public static ShaderInstance auraShader;
    public static ShaderInstance wispShader;
    public static ShaderInstance sigilShader;
    public static ShaderInstance sparkShader;

    // element_aura.fsh 模式编码
    public static final int AURA_FIRE = 0;
    public static final int AURA_WATER = 1;
    public static final int AURA_EARTH = 2;
    public static final int AURA_ENDER = 3;
    public static final int SLASH_FIRE = 4;
    public static final int SLASH_WATER = 5;
    public static final int SLASH_EARTH = 6;
    public static final int SLASH_ENDER = 7;
    public static final int SUPPRESS_DRAIN = 8;

    // element_sigil.fsh 模式编码
    public static final int SIGIL_HIT_STAR = 0;
    public static final int SIGIL_FIRE_RING = 1;
    public static final int SIGIL_WATER_RING = 2;
    public static final int SIGIL_EARTH_FRACTURE = 3;
    public static final int SIGIL_ENDER_RIFT = 4;
    public static final int SIGIL_SUPPRESS_TRIGGER = 5;
    public static final int SIGIL_SUPPRESS_ONGOING = 6;
    public static final int SIGIL_WEAKNESS_LOCK = 7;

    private ElementVfxShaders() {
    }

    public static BufferBuilder beginAura(float time, float progress, float alpha) {
        if (auraShader != null) {
            setUniform(auraShader, "ElTime", time);
            setUniform(auraShader, "ElProgress", progress);
            setUniform(auraShader, "ElAlpha", alpha);
        }
        return Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES,
                DefaultVertexFormat.POSITION_TEX_COLOR);
    }

    public static void flushAura(BufferBuilder buf) {
        flushWith(buf, auraShader);
    }

    static BufferBuilder beginWisp() {
        return Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
    }

    static void flushWisp(BufferBuilder buf) {
        flushWith(buf, wispShader);
    }

    public static BufferBuilder beginSigil(float time, float progress, int mode, float intensity) {
        if (sigilShader != null) {
            setUniform(sigilShader, "SgTime", time);
            setUniform(sigilShader, "SgProgress", progress);
            setUniform(sigilShader, "SgMode", (float) mode);
            setUniform(sigilShader, "SgIntensity", intensity);
        }
        return Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES,
                DefaultVertexFormat.POSITION_TEX_COLOR);
    }

    public static void flushSigil(BufferBuilder buf) {
        flushWith(buf, sigilShader);
    }

    public static BufferBuilder beginSpark(float time) {
        if (sparkShader != null) {
            setUniform(sparkShader, "SpTime", time);
        }
        return Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES,
                DefaultVertexFormat.POSITION_TEX_COLOR);
    }

    public static void flushSpark(BufferBuilder buf) {
        flushWith(buf, sparkShader);
    }

    public static void discard(BufferBuilder buf) {
        if (buf == null) return;
        MeshData mesh = buf.build();
        if (mesh != null) mesh.close();
    }

    /** 发出一个标准 [0,1]^2 极坐标平面四边形（用于冲击波 / 星芒 / 虚空裂隙 / 秘仪抑制环）。 */
    public static void emitSigilQuad(BufferBuilder buf, Matrix4f pose, Vector3f center,
                                     Vector3f axisU, Vector3f axisV, float halfU, float halfV,
                                     int r, int g, int b, int a) {
        if (a <= 0 || !finite(center) || !finite(axisU) || !finite(axisV)) return;
        float ux = axisU.x * halfU, uy = axisU.y * halfU, uz = axisU.z * halfU;
        float vx = axisV.x * halfV, vy = axisV.y * halfV, vz = axisV.z * halfV;

        float x00 = center.x - ux - vx, y00 = center.y - uy - vy, z00 = center.z - uz - vz;
        float x10 = center.x + ux - vx, y10 = center.y + uy - vy, z10 = center.z + uz - vz;
        float x11 = center.x + ux + vx, y11 = center.y + uy + vy, z11 = center.z + uz + vz;
        float x01 = center.x - ux + vx, y01 = center.y - uy + vy, z01 = center.z - uz + vz;

        buf.addVertex(pose, x00, y00, z00).setUv(0.0F, 0.0F).setColor(r, g, b, a);
        buf.addVertex(pose, x10, y10, z10).setUv(1.0F, 0.0F).setColor(r, g, b, a);
        buf.addVertex(pose, x11, y11, z11).setUv(1.0F, 1.0F).setColor(r, g, b, a);

        buf.addVertex(pose, x00, y00, z00).setUv(0.0F, 0.0F).setColor(r, g, b, a);
        buf.addVertex(pose, x11, y11, z11).setUv(1.0F, 1.0F).setColor(r, g, b, a);
        buf.addVertex(pose, x01, y01, z01).setUv(0.0F, 1.0F).setColor(r, g, b, a);
    }

    /**
     * 发出双边自定义轮廓的新月/刀光带（innerPts 对应 v=0 内侧撕裂边，outerPts 对应 v=1 锋利外刃）。
     */
    public static void emitSlashBand(BufferBuilder buf, Matrix4f pose,
                                     Vector3f[] innerPts, Vector3f[] outerPts,
                                     int r, int g, int b, int a, int elMode) {
        int n = Math.min(innerPts.length, outerPts.length);
        if (n < 2 || a <= 0) return;
        float uBase = elMode * 2.0F;
        for (int i = 0; i < n - 1; i++) {
            Vector3f in0 = innerPts[i];
            Vector3f out0 = outerPts[i];
            Vector3f in1 = innerPts[i + 1];
            Vector3f out1 = outerPts[i + 1];
            if (!finite(in0) || !finite(out0) || !finite(in1) || !finite(out1)) continue;
            float u0 = uBase + (float) i / (n - 1);
            float u1 = uBase + (float) (i + 1) / (n - 1);

            buf.addVertex(pose, in0.x, in0.y, in0.z).setUv(u0, 0.0F).setColor(r, g, b, a);
            buf.addVertex(pose, out0.x, out0.y, out0.z).setUv(u0, 1.0F).setColor(r, g, b, a);
            buf.addVertex(pose, in1.x, in1.y, in1.z).setUv(u1, 0.0F).setColor(r, g, b, a);

            buf.addVertex(pose, out0.x, out0.y, out0.z).setUv(u0, 1.0F).setColor(r, g, b, a);
            buf.addVertex(pose, in1.x, in1.y, in1.z).setUv(u1, 0.0F).setColor(r, g, b, a);
            buf.addVertex(pose, out1.x, out1.y, out1.z).setUv(u1, 1.0F).setColor(r, g, b, a);
        }
    }

    private static void flushWith(BufferBuilder buf, ShaderInstance targetShader) {
        if (buf == null) return;
        MeshData mesh = buf.build();
        if (mesh == null) return;
        if (targetShader == null) {
            mesh.close();
            return;
        }
        RenderSystem.setShader(() -> targetShader);
        BufferUploader.drawWithShader(mesh);
    }

    private static void setUniform(ShaderInstance shader, String name, float val) {
        var u = shader.getUniform(name);
        if (u != null) u.set(val);
    }

    private static boolean finite(Vector3f v) {
        return v != null && Float.isFinite(v.x) && Float.isFinite(v.y) && Float.isFinite(v.z);
    }
}

package com.plumejade.lensouls.ability.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

/**
 * 空间扭曲黄金 3D 折射穹顶（球半径已扩大为原触及距离的 2×）。
 * <p>
 * 抛弃旧铁丝网球，改为内部极通透、边缘暖金 Fresnel 辉光 + 淡淡玻璃经纬接缝 +
 * 两道金隙折光；展开与关闭均带平滑淡入淡出与折叠涟漪。
 */
public class SpatialWarpOutlineRenderer {

    public static ShaderInstance domeShader;

    private static final int LON_SEGMENTS = 48;
    private static final int LAT_SEGMENTS = 28;

    private static float alpha;
    private static float openWave = 1.0F;
    private static Vec3 lastCenter;
    private static float lastRadius = 4.5F;
    private static boolean wasActive;

    public static void clear() {
        alpha = 0.0F;
        openWave = 1.0F;
        lastCenter = null;
        wasActive = false;
    }

    public static boolean wantsRender() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || Minecraft.getInstance().level == null) return false;
        boolean active = isEffectivelyActive(player);
        return active || alpha > 0.008F;
    }

    private static boolean isEffectivelyActive(LocalPlayer player) {
        if (!ClientAbilityCache.isSpatialWarpActive()) return false;
        Vec3 center = ClientAbilityCache.getWarpCenter();
        if (center == null) return false;
        String dim = ClientAbilityCache.getWarpDimension();
        return dim != null && dim.equals(player.level().dimension().location().toString());
    }

    public static void render(Vec3 camPos, Matrix4f identity, float time, float dt) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) return;

        boolean active = isEffectivelyActive(player);
        if (active) {
            lastCenter = ClientAbilityCache.getWarpCenter();
            lastRadius = (float) Math.max(1.0, player.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE) * 2.0);
            if (!wasActive) {
                openWave = 0.0F;
            }
            alpha = Math.min(1.0F, alpha + dt * 3.8F);
            openWave = Math.min(1.0F, openWave + dt * 1.45F);
        } else {
            alpha = Math.max(0.0F, alpha - dt * 3.0F);
        }
        wasActive = active;

        if (alpha <= 0.008F || lastCenter == null || domeShader == null) return;

        boolean inside = player.position().distanceTo(lastCenter) <= lastRadius;
        float cx = (float) (lastCenter.x - camPos.x);
        float cy = (float) (lastCenter.y - camPos.y);
        float cz = (float) (lastCenter.z - camPos.z);

        set3("SwCenter", cx, cy, cz);
        set("SwTime", time);
        set("SwAlpha", alpha);
        set("SwOpen", openWave);
        set("SwInside", inside ? 1.0F : 0.0F);

        RenderSystem.blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES,
                DefaultVertexFormat.POSITION_TEX);

        for (int lat = 0; lat < LAT_SEGMENTS; lat++) {
            float v0 = (float) lat / LAT_SEGMENTS;
            float v1 = (float) (lat + 1) / LAT_SEGMENTS;
            double phi0 = Math.PI * v0;
            double phi1 = Math.PI * v1;
            float y0 = (float) Math.cos(phi0), r0 = (float) Math.sin(phi0);
            float y1 = (float) Math.cos(phi1), r1 = (float) Math.sin(phi1);

            for (int lon = 0; lon < LON_SEGMENTS; lon++) {
                float u0 = (float) lon / LON_SEGMENTS;
                float u1 = (float) (lon + 1) / LON_SEGMENTS;
                double t0 = Math.PI * 2.0 * u0;
                double t1 = Math.PI * 2.0 * u1;
                float ct0 = (float) Math.cos(t0), st0 = (float) Math.sin(t0);
                float ct1 = (float) Math.cos(t1), st1 = (float) Math.sin(t1);

                emitTri(buf, identity, cx, cy, cz, lastRadius,
                        ct0 * r0, y0, st0 * r0, u0, v0,
                        ct1 * r0, y0, st1 * r0, u1, v0,
                        ct0 * r1, y1, st0 * r1, u0, v1);
                emitTri(buf, identity, cx, cy, cz, lastRadius,
                        ct1 * r0, y0, st1 * r0, u1, v0,
                        ct1 * r1, y1, st1 * r1, u1, v1,
                        ct0 * r1, y1, st0 * r1, u0, v1);
            }
        }

        MeshData mesh = buf.build();
        if (mesh != null) {
            RenderSystem.setShader(() -> domeShader);
            BufferUploader.drawWithShader(mesh);
        }
    }

    private static void emitTri(BufferBuilder b, Matrix4f pose, float cx, float cy, float cz, float rad,
                                float x0, float y0, float z0, float u0, float v0,
                                float x1, float y1, float z1, float u1, float v1,
                                float x2, float y2, float z2, float u2, float v2) {
        b.addVertex(pose, cx + x0 * rad, cy + y0 * rad, cz + z0 * rad).setUv(u0, v0);
        b.addVertex(pose, cx + x1 * rad, cy + y1 * rad, cz + z1 * rad).setUv(u1, v1);
        b.addVertex(pose, cx + x2 * rad, cy + y2 * rad, cz + z2 * rad).setUv(u2, v2);
    }

    private static void set(String name, float value) {
        if (domeShader == null) return;
        var u = domeShader.getUniform(name);
        if (u != null) u.set(value);
    }

    private static void set3(String name, float x, float y, float z) {
        if (domeShader == null) return;
        var u = domeShader.getUniform(name);
        if (u != null) u.set(x, y, z);
    }
}

package com.plumejade.lensouls.ncorp.labyrinth.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.integration.IrisCompat;
import com.plumejade.lensouls.ncorp.labyrinth.Labyrinth;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.*;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import static com.plumejade.lensouls.ncorp.labyrinth.Labyrinth.*;

/**
 * 镜像迷宫纯 GPU 3D 着色器场景渲染器（复刻参考图：暗红血泊反光地板、工业钢墙、猩红荧光灯管、档案架剪影）。
 * 兼容 Iris 光影（与 {@code MirageArt} 相同的 {@code AFTER_SKY / AFTER_LEVEL} 分流策略）。
 */
@OnlyIn(Dist.CLIENT)
public final class LabyrinthArt {
    private static ShaderInstance shader;
    private static final int MAT_FLOOR = 0, MAT_WALL = 1, MAT_CEIL = 2, MAT_LAMP = 3, MAT_RACK = 4, MAT_GATE = 5;

    private LabyrinthArt() {}

    static void clear() {}

    static void registerShaders(RegisterShadersEvent e) {
        shader = null;
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), Labyrinth.id("ncorp_labyrinth"),
                    DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL), s -> shader = s);
        } catch (Exception ex) {
            LenSouls.LOGGER.warn("Failed to load ncorp_labyrinth shader, using fallback", ex);
        }
    }

    static void registerDimensionEffects(RegisterDimensionSpecialEffectsEvent e) {
        e.register(KEY.location(), new DimensionSpecialEffects(Float.NaN, false, DimensionSpecialEffects.SkyType.NONE, true, true) {
            @Override
            public Vec3 getBrightnessDependentFogColor(Vec3 color, float brightness) {
                return new Vec3(0.09, 0.008, 0.015);
            }
            @Override public boolean isFoggyAt(int x, int z) { return false; }
            @Override public boolean renderSky(ClientLevel level, int ticks, float pt, Matrix4f mv, Camera cam, Matrix4f proj, boolean fog, Runnable setup) {
                setup.run();
                return true;
            }
            @Override public boolean renderSnowAndRain(ClientLevel l, int ticks, float pt, LightTexture tex, double x, double y, double z) { return true; }
            @Override public boolean tickRain(ClientLevel l, int ticks, Camera cam) { return true; }
        });
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent e) {
        var mc = LabyrinthClient.mc();
        if (!in(mc.level) || mc.player == null || IrisCompat.isRenderingShadowPass()) return;
        boolean later = e.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL;
        if (!later && e.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) return;
        if (later != IrisCompat.isShadersActive()) return;

        if (later) mc.getMainRenderTarget().bindWrite(true);
        RenderSystem.backupProjectionMatrix();
        var mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        try {
            mv.set(e.getModelViewMatrix());
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(new Matrix4f(e.getProjectionMatrix()), VertexSorting.DISTANCE_TO_ORIGIN);
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.disableCull();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

            double ox = LabyrinthClient.originX();
            Vec3 eye = e.getCamera().getPosition().subtract(ox, FLOOR, 0.0D);
            float t = (float) LabyrinthClient.session;
            float phaseMix = (LabyrinthClient.stage() == FIGHT) ? 1.0F : 0.0F;

            if (shader != null) {
                var uTime = shader.getUniform("LabTime");
                var uPhase = shader.getUniform("LabPhase");
                var uPos = shader.getUniform("LabPlayerPos");
                if (uTime != null) uTime.set(t);
                if (uPhase != null) uPhase.set(phaseMix);
                if (uPos != null) uPos.set((float) eye.x, (float) eye.y, (float) eye.z);
            }

            BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
                    shader == null ? DefaultVertexFormat.POSITION_COLOR : DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);

            buildCorridor(bb, eye);
            buildHall(bb, eye);
            if (LabyrinthClient.stage() >= VICTORY) {
                buildExitGate(bb, eye);
            }

            if (shader != null) RenderSystem.setShader(() -> shader);
            else RenderSystem.setShader(GameRenderer::getPositionColorShader);
            BufferUploader.drawWithShader(bb.buildOrThrow());
        } finally {
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            RenderSystem.depthMask(true);
            mv.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
        }
    }

    private static void buildCorridor(BufferBuilder bb, Vec3 eye) {
        double hw = CORRIDOR_HALF_W + 0.6D;
        double h = 8.2D;
        double z0 = -1.0D;
        double z1 = HALL_JOIN_Z + 4.5D;

        // 地板、天花板、左右墙、入口封墙
        quad(bb, eye, -hw, 0.0, z0, hw, 0.0, z0, hw, 0.0, z1, -hw, 0.0, z1, MAT_FLOOR, 0.5F, 0xFF3A0C12, 0, 1, 0);
        quad(bb, eye, -hw, h, z1, hw, h, z1, hw, h, z0, -hw, h, z0, MAT_CEIL, 0.5F, 0xFF140508, 0, -1, 0);
        quad(bb, eye, -hw, 0.0, z0, -hw, 0.0, z1, -hw, h, z1, -hw, h, z0, MAT_WALL, 0.5F, 0xFF280B10, 1, 0, 0);
        quad(bb, eye, hw, 0.0, z1, hw, 0.0, z0, hw, h, z0, hw, h, z1, MAT_WALL, 0.5F, 0xFF280B10, -1, 0, 0);
        quad(bb, eye, -hw, 0.0, z0, hw, 0.0, z0, hw, h, z0, -hw, h, z0, MAT_WALL, 0.5F, 0xFF1A070A, 0, 0, 1);

        // 猩红条形荧光灯管 + 两侧暗影立柱/档案架
        for (double z = 6.0; z < HALL_JOIN_Z; z += 12.0) {
            // 顶部主灯管
            quad(bb, eye, -2.6, h - 0.35, z - 0.22, 2.6, h - 0.35, z - 0.22, 2.6, h - 0.35, z + 0.22, -2.6, h - 0.35, z + 0.22,
                    MAT_LAMP, 1.0F, 0xFFFF2436, 0, -1, 0);
            // 两侧柱子
            pillar(bb, eye, -hw + 0.35, z, 0.65, h);
            pillar(bb, eye, hw - 0.35, z, 0.65, h);
        }
    }

    private static void buildHall(BufferBuilder bb, Vec3 eye) {
        int segs = 32;
        double r = HALL_RADIUS + 0.8D;
        double h = 13.0D;
        double cz = CENTRE_Z;

        for (int i = 0; i < segs; i++) {
            double a0 = (Math.PI * 2.0 * i) / segs;
            double a1 = (Math.PI * 2.0 * (i + 1)) / segs;
            double x0 = Math.sin(a0) * r, z0 = cz + Math.cos(a0) * r;
            double x1 = Math.sin(a1) * r, z1 = cz + Math.cos(a1) * r;

            // 地板扇面
            quad(bb, eye, 0.0, 0.0, cz, x0, 0.0, z0, x1, 0.0, z1, 0.0, 0.0, cz,
                    MAT_FLOOR, 0.5F, 0xFF3E0A12, 0, 1, 0);
            // 天花板扇面
            quad(bb, eye, 0.0, h, cz, x1, h, z1, x0, h, z0, 0.0, h, cz,
                    MAT_CEIL, 0.5F, 0xFF140508, 0, -1, 0);

            // 走廊入口处（-Z 方向）留出开口，无缝连接血腥长廊
            double midZ = (z0 + z1) * 0.5D;
            double midX = (x0 + x1) * 0.5D;
            boolean isDoorway = (midZ < cz - r * 0.72D) && (Math.abs(midX) < CORRIDOR_HALF_W + 1.2D);
            if (!isDoorway) {
                float nx = (float) (-Math.sin((a0 + a1) * 0.5D));
                float nz = (float) (-Math.cos((a0 + a1) * 0.5D));
                quad(bb, eye, x0, 0.0, z0, x1, 0.0, z1, x1, h, z1, x0, h, z0,
                        MAT_WALL, 0.5F, 0xFF280B10, nx, 0, nz);
                // 大厅周边间隔布置档案架剪影与工业立柱
                if (i % 4 == 0) {
                    rack(bb, eye, x0 * 0.90, z0 + (cz - z0) * 0.10, (float) a0, 4.2, 5.2);
                }
            }
        }

        // 复刻参考图：大厅顶部悬吊多道刺眼的猩红色斜向/横向条形荧光灯管
        double[][] tubes = {
                {-16.0, 9.6, cz - 12.0, -7.0, 9.2, cz - 14.0},
                { 16.0, 9.8, cz - 10.0,  6.5, 9.5, cz - 12.0},
                {-18.0, 10.4, cz + 6.0, -8.5, 10.4, cz + 6.0},
                { 18.0, 10.2, cz + 8.0,  8.0, 10.5, cz + 9.0},
                { -6.0, 11.4, cz + 16.0, 6.0, 11.4, cz + 16.0},
                { -4.5, 11.2, cz - 2.0,  4.5, 11.2, cz - 2.0}
        };
        for (double[] tb : tubes) {
            quad(bb, eye, tb[0], tb[1], tb[2] - 0.25, tb[3], tb[4], tb[5] - 0.25,
                    tb[3], tb[4], tb[5] + 0.25, tb[0], tb[1], tb[2] + 0.25,
                    MAT_LAMP, 1.0F, 0xFFFF2436, 0, -1, 0);
        }
    }

    private static void buildExitGate(BufferBuilder bb, Vec3 eye) {
        double gz = EXIT_GATE_Z;
        quad(bb, eye, -2.0, 0.0, gz, 2.0, 0.0, gz, 2.0, 4.8, gz, -2.0, 4.8, gz,
                MAT_GATE, 1.0F, 0xE6FF3348, 0, 0, -1);
    }

    private static void pillar(BufferBuilder bb, Vec3 eye, double px, double pz, double hw, double h) {
        quad(bb, eye, px - hw, 0, pz - hw, px + hw, 0, pz - hw, px + hw, h, pz - hw, px - hw, h, pz - hw, MAT_RACK, 0.35F, 0xFF1A080C, 0, 0, -1);
        quad(bb, eye, px + hw, 0, pz + hw, px - hw, 0, pz + hw, px - hw, h, pz + hw, px + hw, h, pz + hw, MAT_RACK, 0.35F, 0xFF1A080C, 0, 0, 1);
        quad(bb, eye, px - hw, 0, pz + hw, px - hw, 0, pz - hw, px - hw, h, pz - hw, px - hw, h, pz + hw, MAT_RACK, 0.85F, 0xFF1E080C, -1, 0, 0);
        quad(bb, eye, px + hw, 0, pz - hw, px + hw, 0, pz + hw, px + hw, h, pz + hw, px + hw, h, pz - hw, MAT_RACK, 0.85F, 0xFF1E080C, 1, 0, 0);
    }

    private static void rack(BufferBuilder bb, Vec3 eye, double cx, double cz, float yaw, double w, double h) {
        double cos = Math.cos(yaw), sin = Math.sin(yaw);
        double hw = w * 0.5D;
        double x0 = cx - cos * hw, z0 = cz + sin * hw;
        double x1 = cx + cos * hw, z1 = cz - sin * hw;
        quad(bb, eye, x0, 0, z0, x1, 0, z1, x1, h, z1, x0, h, z0, MAT_RACK, 0.65F, 0xFF160609, (float) -sin, 0, (float) -cos);
    }

    private static void quad(BufferBuilder bb, Vec3 eye,
                             double x0, double y0, double z0,
                             double x1, double y1, double z1,
                             double x2, double y2, double z2,
                             double x3, double y3, double z3,
                             int mat, float aux, int argb, float nx, float ny, float nz) {
        vtx(bb, eye, x0, y0, z0, mat, aux, argb, nx, ny, nz);
        vtx(bb, eye, x1, y1, z1, mat, aux, argb, nx, ny, nz);
        vtx(bb, eye, x2, y2, z2, mat, aux, argb, nx, ny, nz);
        vtx(bb, eye, x3, y3, z3, mat, aux, argb, nx, ny, nz);
    }

    private static void vtx(BufferBuilder bb, Vec3 eye, double x, double y, double z,
                            int mat, float aux, int argb, float nx, float ny, float nz) {
        var v = bb.addVertex((float) (x - eye.x), (float) (y - eye.y), (float) (z - eye.z));
        if (shader != null) {
            v.setUv(mat, aux).setColor(argb).setNormal(nx, ny, nz);
        } else {
            v.setColor(argb);
        }
    }
}

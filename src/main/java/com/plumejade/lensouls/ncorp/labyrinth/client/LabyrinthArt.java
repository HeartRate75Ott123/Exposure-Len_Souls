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
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import static com.plumejade.lensouls.ncorp.labyrinth.Labyrinth.*;

/**
 * 镜像迷宫纯 GPU 3D 着色器场景渲染器（暗红血泊反光地板、工业钢梁与混凝土墙、3D 档案架、猩红荧光灯管与体积光幕）。
 * <p>
 * 原版与 Iris 的绘制顺序：
 * <ul>
 *   <li>Pass 1（天空虚空底幕）：半径 24 格随相机包围盒，关光影时在 {@code AFTER_SKY} 关闭深度测试绘制，开光影时在 {@code AFTER_LEVEL} 用 {@code glDepthRange(1,1)} 补全未绘制天空；</li>
 *   <li>Pass 2（不透明 3D 工业建筑）：统一外法线逆时针绕序并开启背面剔除（{@code enableCull()}），复用静态顶点缓冲；</li>
 *   <li>Pass 3（叠加体积光幕/灯晕/封锁闸幕/出口门）：始终在 {@code AFTER_LEVEL} 绘制，确保无论是否开光影都与实体深度正确前后遮挡。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public final class LabyrinthArt {
    private static ShaderInstance shader;
    private static final int MAT_FLOOR = 0, MAT_WALL = 1, MAT_CEIL = 2, MAT_LAMP = 3, MAT_RACK = 4, MAT_GATE = 5, MAT_GLOW = 6, MAT_SKY = 7;

    // 墙面子标记仅用于选择墙高，纹理统一按场景坐标采样。
    private static final float WALL_FLAT = 0.0F;
    private static final float WALL_HALL = 1.0F;

    // 钢构/档案架子标记（vMeta.y）：>0.70 = 档案架正面柜格，<=0.70 = 工业钢梁/立柱/背板
    private static final float RACK_FRONT = 0.85F;
    private static final float STEEL_DARK = 0.30F;
    private static final float STEEL_MID = 0.45F;
    private static final float STEEL_BRIGHT = 0.58F;

    private static final double FLOOR_Y = -0.02D;
    private static final double EPS = 0.008D; // 构件嵌接余量

    // 与 ncorp_labyrinth.fsh 中 HALL_TUBES 严格对齐的 6 盏圆厅悬吊灯具坐标
    private static final double[][] HALL_TUBES_REL = {
            {-16.5, 9.5, -12.0, -6.5, 9.1, -14.0},
            {  6.0, 9.4, -12.0, 16.5, 9.7, -10.0},
            {-18.5, 10.2,  6.0, -8.0, 10.2,  6.0},
            {  7.5, 10.3,  9.0, 18.5, 10.0,  8.0},
            { -7.0, 11.2, 16.5,  7.0, 11.2, 16.5},
            { -5.2, 11.0, -1.5,  5.2, 11.0, -1.5}
    };

    // 圆厅 48 段中对称排布的 12 根落地钢柱与 8 座居中档案架
    private static final int HALL_SEGS = 48;
    private static final int[] HALL_PILLAR_IDX = {3, 7, 11, 15, 19, 22, 26, 29, 33, 37, 41, 45};
    private static final double[] HALL_RACK_MID = {5.0, 9.0, 13.0, 17.0, 31.0, 35.0, 39.0, 43.0};

    private LabyrinthArt() {}

    private static VertexBuffer architecture;
    private static double hallStart = Double.NaN;

    static void clear() {
        hallStart = Double.NaN;
        if (architecture != null) {
            architecture.close();
            architecture = null;
        }
    }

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
                return new Vec3(0.11, 0.012, 0.020);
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

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void render(RenderLevelStageEvent e) {
        var mc = LabyrinthClient.mc();
        if (!in(mc.level) || mc.player == null || IrisCompat.isRenderingShadowPass()) return;
        boolean later = e.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL;
        if (!later && e.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) return;

        boolean drawWorld = (later == IrisCompat.isShadersActive());
        boolean drawGlow = later;
        if (!drawWorld && !drawGlow) return;

        if (later) mc.getMainRenderTarget().bindWrite(true);
        RenderSystem.backupProjectionMatrix();
        var mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        try {
            mv.set(e.getModelViewMatrix());
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(new Matrix4f(e.getProjectionMatrix()), VertexSorting.DISTANCE_TO_ORIGIN);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

            double ox = LabyrinthClient.originX();
            Vec3 eye = e.getCamera().getPosition().subtract(ox, FLOOR, 0.0D);
            float t = (float) LabyrinthClient.session;
            int stage = LabyrinthClient.stage();
            float age = (float) LabyrinthClient.stageElapsed();
            if (Double.isNaN(hallStart) && stage >= CORRIDOR && mc.player.getZ() >= JOIN_Z - 5.0D) {
                hallStart = LabyrinthClient.session;
            }
            float hall = Double.isNaN(hallStart) ? 0F : (float) ((LabyrinthClient.session - hallStart) / 1.8D);
            float phaseMix = stage == FIGHT ? Math.clamp(age / 0.65F, 0F, 1F)
                    : stage == VICTORY ? 1F - Math.clamp(age / 1.2F, 0F, 1F) : 0F;
            float victory = stage == VICTORY ? Math.clamp(age / 2.4F, 0F, 1F) : stage > VICTORY ? 1F : 0F;

            if (shader != null) {
                var uTime = shader.getUniform("LabTime");
                var uPhase = shader.getUniform("LabPhase");
                var uHall = shader.getUniform("LabHall");
                var uVictory = shader.getUniform("LabVictory");
                var uPos = shader.getUniform("LabPlayerPos");
                if (uTime != null) uTime.set(t);
                if (uPhase != null) uPhase.set(phaseMix);
                if (uHall != null) uHall.set(stage >= TALK ? 1F : Math.clamp(hall, 0F, 1F));
                if (uVictory != null) uVictory.set(victory);
                if (uPos != null) uPos.set((float) eye.x, (float) eye.y, (float) eye.z);
            }

            VertexFormat fmt = shader == null
                    ? DefaultVertexFormat.POSITION_COLOR
                    : DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL;

            if (drawWorld) {
                // ── Pass 1: 猩红虚空底幕（半径 24 格，绝不被远裁切面切角） ──
                RenderSystem.depthMask(false);
                RenderSystem.disableBlend();
                RenderSystem.disableCull();
                if (later) {
                    RenderSystem.enableDepthTest();
                    RenderSystem.depthFunc(GL11.GL_LEQUAL);
                    GL11.glDepthRange(1.0, 1.0);
                } else {
                    RenderSystem.disableDepthTest();
                }
                BufferBuilder skyBb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, fmt);
                buildSkyBackdrop(skyBb);
                drawMesh(skyBb);
                if (later) GL11.glDepthRange(0.0, 1.0);

                // ── Pass 2: 不透明 3D 工业建筑主体（开启背面剔除 + 写入深度） ──
                RenderSystem.enableDepthTest();
                RenderSystem.depthFunc(GL11.GL_LEQUAL);
                RenderSystem.depthMask(true);
                RenderSystem.disableBlend();
                RenderSystem.enableCull();
                GL11.glCullFace(GL11.GL_BACK);
                drawArchitecture(fmt, eye);
            }

            if (drawGlow) {
                // ── Pass 3: 叠加体积猩红光幕、灯管辉光晕、战斗封锁闸幕与出口门（总在实体之后渲染） ──
                RenderSystem.enableDepthTest();
                RenderSystem.depthFunc(GL11.GL_LEQUAL);
                RenderSystem.depthMask(false);
                RenderSystem.disableCull();
                RenderSystem.enableBlend();
                RenderSystem.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE);
                BufferBuilder glowBb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, fmt);
                buildVolumetricGlow(glowBb, eye);
                if (LabyrinthClient.stage() == FIGHT) {
                    buildFightLockdownGate(glowBb, eye);
                }
                if (LabyrinthClient.stage() >= VICTORY) {
                    buildExitGate(glowBb, eye);
                }
                drawMesh(glowBb);
            }
        } finally {
            GL11.glDepthRange(0.0, 1.0);
            GL11.glCullFace(GL11.GL_BACK);
            RenderSystem.enableCull();
            RenderSystem.enableDepthTest();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.depthMask(true);
            mv.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
        }
    }

    private static void drawArchitecture(VertexFormat fmt, Vec3 eye) {
        // 回退着色器没有 LabPlayerPos，仍由 CPU 减去相机坐标。
        if (shader == null || architecture == null) {
            Vec3 origin = shader == null ? eye : Vec3.ZERO;
            BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, fmt);
            buildCorridor(bb, origin);
            buildHall(bb, origin);
            buildJunctionPortal(bb, origin);
            if (shader == null) {
                drawMesh(bb);
                return;
            }
            architecture = new VertexBuffer(VertexBuffer.Usage.STATIC);
            architecture.bind();
            try {
                architecture.upload(bb.buildOrThrow());
            } finally {
                VertexBuffer.unbind();
            }
        }
        architecture.bind();
        try {
            architecture.drawWithShader(RenderSystem.getModelViewMatrix(), RenderSystem.getProjectionMatrix(), shader);
        } finally {
            VertexBuffer.unbind();
        }
    }

    private static void drawMesh(BufferBuilder bb) {
        MeshData mesh = bb.build();
        if (mesh == null) return;
        if (shader != null) RenderSystem.setShader(() -> shader);
        else RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferUploader.drawWithShader(mesh);
    }

    private static void buildSkyBackdrop(BufferBuilder bb) {
        float s = 24.0F;
        Vec3 zero = Vec3.ZERO;
        int col = 0xFF160206;
        quad(bb, zero, -s, -s, -s,  s, -s, -s,  s,  s, -s, -s,  s, -s, MAT_SKY, 0.5F, col, 0, 0, 1);
        quad(bb, zero,  s, -s,  s, -s, -s,  s, -s,  s,  s,  s,  s,  s, MAT_SKY, 0.5F, col, 0, 0, -1);
        quad(bb, zero, -s, -s,  s, -s, -s, -s, -s,  s, -s, -s,  s,  s, MAT_SKY, 0.5F, col, 1, 0, 0);
        quad(bb, zero,  s, -s, -s,  s, -s,  s,  s,  s,  s,  s,  s, -s, MAT_SKY, 0.5F, col, -1, 0, 0);
        quad(bb, zero, -s,  s, -s,  s,  s, -s,  s,  s,  s, -s,  s,  s, MAT_SKY, 1.0F, col, 0, -1, 0);
        quad(bb, zero, -s, -s,  s,  s, -s,  s,  s, -s, -s, -s, -s, -s, MAT_SKY, 0.0F, col, 0, 1, 0);
    }

    private static void buildCorridor(BufferBuilder bb, Vec3 eye) {
        double hw = COR_SHELL_HW;
        double h = COR_SHELL_H;
        double z0 = COR_SHELL_Z0;
        double z1 = JOIN_Z;

        // 走廊外壳（地板、天花板、左右侧墙、入口后封墙）
        quad(bb, eye, -hw, FLOOR_Y, z0, -hw, FLOOR_Y, z1, hw, FLOOR_Y, z1, hw, FLOOR_Y, z0, MAT_FLOOR, 0.5F, 0xFF3A0C12, 0, 1, 0);
        quad(bb, eye, -hw, h, z0, hw, h, z0, hw, h, z1, -hw, h, z1, MAT_CEIL, 0.5F, 0xFF140508, 0, -1, 0);
        quad(bb, eye, -hw, FLOOR_Y, z0, -hw, h, z0, -hw, h, z1, -hw, FLOOR_Y, z1, MAT_WALL, WALL_FLAT, 0xFF280B10, 1, 0, 0);
        quad(bb, eye, hw, FLOOR_Y, z1, hw, h, z1, hw, h, z0, hw, FLOOR_Y, z0, MAT_WALL, WALL_FLAT, 0xFF280B10, -1, 0, 0);
        quad(bb, eye, -hw, FLOOR_Y, z0, hw, FLOOR_Y, z0, hw, h, z0, -hw, h, z0, MAT_WALL, WALL_FLAT, 0xFF1A070A, 0, 0, 1);

        // 主结构柱位：z = 6, 18, ..., 102；次级横梁与档案柜位于柱间中点 z = 12, 24, ..., 96
        double beamBottomY = h - 0.64D; // 7.76
        double pillarBaseHalfZ = 0.44D;
        double cabHalfZ = 3.15D;
        double portalStartZ = z1 - 0.54D;

        // 受力构件接触处嵌入少量厚度，外露平面错开，消除悬空亮缝。
        addCorridorKickboardSegment(bb, eye, hw, z0, 6.0D - pillarBaseHalfZ);
        for (double z = 6.0; z <= 102.0; z += 12.0) {
            box(bb, eye, -hw, beamBottomY, z - 0.36, hw, h, z + 0.36, MAT_RACK, STEEL_MID, 0xFF160509);
            box(bb, eye, -2.85, beamBottomY - 0.28, z - 0.28, 2.85, beamBottomY + EPS, z + 0.28, MAT_RACK, STEEL_BRIGHT, 0xFF1D070C);
            box(bb, eye, -2.68, beamBottomY - 0.38, z - 0.14, 2.68, beamBottomY - 0.27, z + 0.14, MAT_LAMP, 1.0F, 0xFFFF2436);
            for (int side = -1; side <= 1; side += 2) {
                double endX = side * 2.75;
                box(bb, eye, endX - 0.09, beamBottomY - 0.40, z - 0.20, endX + 0.09, beamBottomY - 0.22, z + 0.20,
                        MAT_RACK, STEEL_DARK, 0xFF160509);
                corridorWallPillar(bb, eye, side * hw, side < 0, z, beamBottomY);
            }

            double midZ = z + 6.0D;
            box(bb, eye, -hw, h - 0.42, midZ - 0.22, hw, h, midZ + 0.22, MAT_RACK, STEEL_DARK, 0xFF120407);
            if (midZ < 102.0D) {
                // 两侧与圆厅复用柜体局部坐标，柜面朝向走廊内侧。
                for (int side = -1; side <= 1; side += 2) {
                    rackBox(bb, eye, side * (hw - 0.31), midZ, side * Math.PI * 0.5, 2.0 * cabHalfZ, 4.45, 0.62);
                }
                addCorridorKickboardSegment(bb, eye, hw, z + pillarBaseHalfZ, midZ - cabHalfZ);
                addCorridorKickboardSegment(bb, eye, hw, midZ + cabHalfZ, z + 12.0D - pillarBaseHalfZ);
            } else {
                addCorridorKickboardSegment(bb, eye, hw, z + pillarBaseHalfZ, portalStartZ);
            }
        }
    }

    private static void addCorridorKickboardSegment(BufferBuilder bb, Vec3 eye, double hw, double zStart, double zEnd) {
        if (zEnd - zStart < 0.05D) return;
        box(bb, eye, -hw, FLOOR_Y, zStart, -hw + 0.22D, 0.40D, zEnd, MAT_RACK, STEEL_DARK, 0xFF1A060A);
        box(bb, eye, hw - 0.22D, FLOOR_Y, zStart, hw, 0.40D, zEnd, MAT_RACK, STEEL_DARK, 0xFF1A060A);
    }

    private static void corridorWallPillar(BufferBuilder bb, Vec3 eye, double wallX, boolean leftWall, double z, double beamBottomY) {
        double xMinBase = leftWall ? wallX : wallX - 0.72D;
        double xMaxBase = leftWall ? wallX + 0.72D : wallX;
        double xMinShaft = leftWall ? wallX : wallX - 0.58D;
        double xMaxShaft = leftWall ? wallX + 0.58D : wallX;
        double capStartY = beamBottomY - 0.40D;
        box(bb, eye, xMinBase, FLOOR_Y, z - 0.44, xMaxBase, 0.52, z + 0.44, MAT_RACK, STEEL_DARK, 0xFF160509);
        box(bb, eye, xMinShaft, 0.52 - EPS, z - 0.34, xMaxShaft, capStartY + EPS, z + 0.34, MAT_RACK, STEEL_MID, 0xFF1D070C);
        box(bb, eye, xMinBase, capStartY, z - 0.44, xMaxBase, beamBottomY + EPS, z + 0.44, MAT_RACK, STEEL_DARK, 0xFF160509);
    }

    private static void buildHall(BufferBuilder bb, Vec3 eye) {
        double r = HALL_SHELL_R;
        double h = HALL_SHELL_H;
        double cz = CENTRE_Z;
        double aLeft = Math.PI + DOOR_HALF_ANG;  // 走廊左侧精确交点 (-COR_SHELL_HW, JOIN_Z)
        double mainSpan = (Math.PI * 2.0) - (DOOR_HALF_ANG * 2.0);

        // 1) 主圆弧（48 段，首尾严格落于 (±COR_SHELL_HW, JOIN_Z)）
        for (int i = 0; i < HALL_SEGS; i++) {
            double a0 = aLeft + mainSpan * i / HALL_SEGS;
            double a1 = aLeft + mainSpan * (i + 1) / HALL_SEGS;
            double x0 = i == 0 ? -COR_SHELL_HW : Math.sin(a0) * r;
            double z0 = i == 0 ? JOIN_Z : cz + Math.cos(a0) * r;
            double x1 = i + 1 == HALL_SEGS ? COR_SHELL_HW : Math.sin(a1) * r;
            double z1 = i + 1 == HALL_SEGS ? JOIN_Z : cz + Math.cos(a1) * r;

            // 地板扇面与天花板扇面
            quad(bb, eye, 0.0, FLOOR_Y, cz, x0, FLOOR_Y, z0, x1, FLOOR_Y, z1, 0.0, FLOOR_Y, cz,
                    MAT_FLOOR, 0.5F, 0xFF3E0A12, 0, 1, 0);
            quad(bb, eye, 0.0, h, cz, x1, h, z1, x0, h, z0, 0.0, h, cz,
                    MAT_CEIL, 0.5F, 0xFF140508, 0, -1, 0);

            // 主圆墙（相邻墙段共享场景坐标）
            double midA = (a0 + a1) * 0.5D;
            float nx = (float) (-Math.sin(midA));
            float nz = (float) (-Math.cos(midA));
            // 弧墙在门洞两侧复用走廊顶角顶点，消除长边上的 T 形接缝。
            double top0 = i == 0 ? COR_SHELL_H : h;
            double top1 = i + 1 == HALL_SEGS ? COR_SHELL_H : h;
            quad(bb, eye, x0, FLOOR_Y, z0, x1, FLOOR_Y, z1, x1, top1, z1, x0, top0, z0,
                    MAT_WALL, WALL_HALL, 0xFF280B10, nx, 0, nz);
            if (top0 != top1) {
                double sx = top0 < top1 ? x0 : x1, sz = top0 < top1 ? z0 : z1;
                quad(bb, eye, sx, COR_SHELL_H, sz, x1, h, z1, x0, h, z0, sx, COR_SHELL_H, sz,
                        MAT_WALL, WALL_HALL, 0xFF280B10, nx, 0, nz);
            }
        }

        // 2) 门洞处严格平切弦封口（z = JOIN_Z，零弧墙凸出、零门楣穿插、零天花板共面重叠！）
        double hw = COR_SHELL_HW;
        // 门洞大厅地板三角（止于 z = JOIN_Z，与走廊地板严丝合缝）
        quad(bb, eye, 0.0, FLOOR_Y, cz, hw, FLOOR_Y, JOIN_Z, -hw, FLOOR_Y, JOIN_Z, 0.0, FLOOR_Y, cz,
                MAT_FLOOR, 0.5F, 0xFF3E0A12, 0, 1, 0);
        // 门洞大厅顶棚三角（止于 z = JOIN_Z，不再悬挑压过走廊顶棚）
        quad(bb, eye, 0.0, h, cz, -hw, h, JOIN_Z, hw, h, JOIN_Z, 0.0, h, cz,
                MAT_CEIL, 0.5F, 0xFF140508, 0, -1, 0);
        // 门洞上方 y = COR_SHELL_H..HALL_SHELL_H 垂直平封墙（面朝大厅内 +Z）
        quad(bb, eye, -hw, COR_SHELL_H, JOIN_Z, hw, COR_SHELL_H, JOIN_Z, hw, h, JOIN_Z, -hw, h, JOIN_Z,
                MAT_WALL, WALL_HALL, 0xFF280B10, 0, 0, 1);

        // 3) 12 根沿圆弧切向旋转的贴墙落地钢柱（全部严格位于圆墙弦心距 30.74 内侧，绝不穿墙）
        for (int idx : HALL_PILLAR_IDX) {
            double ang = aLeft + mainSpan * idx / HALL_SEGS;
            double pr = 30.08D; // 背面四角最大半径 30.645 < 30.741，前沿 29.52 > 玩家碰撞极值 28.70
            rotatedPillar(bb, eye, Math.sin(ang) * pr, cz + Math.cos(ang) * pr, ang, 0.90D, h);
        }

        // 4) 8 座严格居中于立柱空档的 3D 档案架（背角半径 hypot(30.36, 4.20) < 30.74，前沿 29.16）
        for (double midIdx : HALL_RACK_MID) {
            double ang = aLeft + mainSpan * midIdx / HALL_SEGS;
            double rr = 29.76D;
            rackBox(bb, eye, Math.sin(ang) * rr, cz + Math.cos(ang) * rr, ang, 8.40D, 5.80D, 1.20D);
        }

        // 两道闭合弦杆和 V 形腹杆，末段复用首段节点。腹杆两端埋进弦杆内，避免斜切面外露。
        int trussSegs = 36;
        double trMid = r * 0.72D;
        for (int i = 0; i < trussSegs; i++) {
            double a0 = Math.PI * 2.0 * i / trussSegs;
            double a1 = Math.PI * 2.0 * ((i + 1) % trussSegs) / trussSegs;
            double am = Math.PI * 2.0 * (i + 0.5) / trussSegs;
            trussChord(bb, eye, cz, trMid, a0, a1, am, 10.44, 10.72);
            trussChord(bb, eye, cz, trMid, a0, a1, am, 11.72, 12.0);
            double x0 = Math.sin(a0) * trMid, z0 = cz + Math.cos(a0) * trMid;
            double x1 = Math.sin(a1) * trMid, z1 = cz + Math.cos(a1) * trMid;
            double sx = 0.15 * Math.cos(am), sz = -0.15 * Math.sin(am);
            double mx = (x0 + x1) * 0.5, mz = (z0 + z1) * 0.5;
            orientedBeam(bb, eye, x0 + sx, 11.86, z0 + sz, mx - sx, 10.58, mz - sz,
                    0.0, 0.12, 0.085, MAT_RACK, STEEL_MID, 0xFF160509);
            orientedBeam(bb, eye, mx + sx, 10.58, mz + sz, x1 - sx, 11.86, z1 - sz,
                    0.0, 0.12, 0.085, MAT_RACK, STEEL_MID, 0xFF160509);
            if (i % 6 == 0) {
                box(bb, eye, x0 - 0.14, 12.0 - EPS, z0 - 0.14, x0 + 0.14, h, z0 + 0.14, MAT_RACK, STEEL_DARK, 0xFF120407);
            }
        }

        // 6) 大厅顶部 6 盏带厚度外壳、正交横截面与天花板吊杆的 3D 悬吊荧光灯具
        for (double[] tb : HALL_TUBES_REL) {
            orientedLampFixture(bb, eye, tb[0], tb[1], cz + tb[2], tb[3], tb[4], cz + tb[5], h);
        }
    }

    private static void trussChord(BufferBuilder bb, Vec3 eye, double cz, double radius,
                                   double a0, double a1, double am, double low, double high) {
        double inner = radius - 0.38, outer = radius + 0.38;
        double ix0 = Math.sin(a0) * inner, iz0 = cz + Math.cos(a0) * inner;
        double ix1 = Math.sin(a1) * inner, iz1 = cz + Math.cos(a1) * inner;
        double ox0 = Math.sin(a0) * outer, oz0 = cz + Math.cos(a0) * outer;
        double ox1 = Math.sin(a1) * outer, oz1 = cz + Math.cos(a1) * outer;
        float nx = (float) (-Math.sin(am)), nz = (float) (-Math.cos(am));
        quad(bb, eye, ix0, low, iz0, ix1, low, iz1, ix1, high, iz1, ix0, high, iz0, MAT_RACK, STEEL_MID, 0xFF160509, nx, 0, nz);
        quad(bb, eye, ox1, low, oz1, ox0, low, oz0, ox0, high, oz0, ox1, high, oz1, MAT_RACK, STEEL_DARK, 0xFF140508, -nx, 0, -nz);
        quad(bb, eye, ix0, low, iz0, ox0, low, oz0, ox1, low, oz1, ix1, low, iz1, MAT_RACK, STEEL_BRIGHT, 0xFF18060A, 0, -1, 0);
        quad(bb, eye, ox0, high, oz0, ix0, high, iz0, ix1, high, iz1, ox1, high, oz1, MAT_RACK, STEEL_DARK, 0xFF120407, 0, 1, 0);
    }

    private static void buildJunctionPortal(BufferBuilder bb, Vec3 eye) {
        double hw = COR_SHELL_HW;
        double z = JOIN_Z;
        double lintelBottomY = COR_SHELL_H - 0.68D;

        // 门柱内收，门楣上下两层分别咬合顶棚和大厅封墙。
        box(bb, eye, -hw, FLOOR_Y, z - 0.54, -hw + 0.72, lintelBottomY, z + 0.40, MAT_RACK, STEEL_BRIGHT, 0xFF19060A);
        box(bb, eye, hw - 0.72, FLOOR_Y, z - 0.54, hw, lintelBottomY, z + 0.40, MAT_RACK, STEEL_BRIGHT, 0xFF19060A);
        box(bb, eye, -hw, lintelBottomY, z - 0.56, hw, COR_SHELL_H, z + 0.42, MAT_RACK, STEEL_MID, 0xFF160509);
        box(bb, eye, -hw + 0.04, COR_SHELL_H - EPS, z, hw - 0.04, COR_SHELL_H + 0.64, z + 0.38, MAT_RACK, STEEL_DARK, 0xFF140508);
        box(bb, eye, -hw + 0.85, lintelBottomY - 0.11, z - 0.20, hw - 0.85, lintelBottomY + EPS, z + 0.16, MAT_LAMP, 0.95F, 0xFFFF2236);
    }

    private static void orientedLampFixture(BufferBuilder bb, Vec3 eye,
                                            double x0, double y0, double z0,
                                            double x1, double y1, double z1,
                                            double ceilY) {
        // 钢槽、发光体和端盖共享一条轴线；灯管上沿嵌入灯壳。
        orientedBeam(bb, eye, x0, y0, z0, x1, y1, z1, 0.16, 0.30, 0.12, MAT_RACK, STEEL_MID, 0xFF1A060A);
        orientedBeam(bb, eye, x0, y0, z0, x1, y1, z1, -0.0125, 0.18, 0.0625, MAT_LAMP, 1.0F, 0xFFFF2436);
        double dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        double end = 0.10 / Math.hypot(dx, dz);
        for (int i = 0; i < 2; i++) {
            double a = i - end, b = i + end;
            orientedBeam(bb, eye, x0 + dx * a, y0 + dy * a, z0 + dz * a,
                    x0 + dx * b, y0 + dy * b, z0 + dz * b, 0.10, 0.32, 0.20, MAT_RACK, STEEL_DARK, 0xFF120407);
            double frac = i == 0 ? 0.16 : 0.84;
            double rx = x0 + dx * frac, ry = y0 + dy * frac, rz = z0 + dz * frac;
            box(bb, eye, rx - 0.05, ry + 0.24, rz - 0.05, rx + 0.05, ceilY, rz + 0.05, MAT_RACK, STEEL_DARK, 0xFF120407);
        }
    }

    /** 非竖直梁。以侧向 × 轴向得到朝上的单位法线，避免倾斜灯管截面剪切。 */
    private static void orientedBeam(BufferBuilder bb, Vec3 eye,
                                     double x0, double y0, double z0,
                                     double x1, double y1, double z1,
                                     double lift, double hw, double hh,
                                     int mat, float aux, int argb) {
        double dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        double horizontal = Math.hypot(dx, dz), len = Math.hypot(horizontal, dy);
        double px = -dz / horizontal, pz = dx / horizontal;
        double ux = -pz * dy / len, uy = horizontal / len, uz = px * dy / len;
        x0 += ux * lift;
        y0 += uy * lift;
        z0 += uz * lift;
        x1 += ux * lift;
        y1 += uy * lift;
        z1 += uz * lift;
        float tx = (float) (dx / len), ty = (float) (dy / len), tz = (float) (dz / len);
        float spx = (float) px, spz = (float) pz;
        float sux = (float) ux, suy = (float) uy, suz = (float) uz;

        double a0x = x0 - px * hw - ux * hh, a0y = y0 - uy * hh, a0z = z0 - pz * hw - uz * hh;
        double b0x = x0 + px * hw - ux * hh, b0y = y0 - uy * hh, b0z = z0 + pz * hw - uz * hh;
        double c0x = x0 + px * hw + ux * hh, c0y = y0 + uy * hh, c0z = z0 + pz * hw + uz * hh;
        double d0x = x0 - px * hw + ux * hh, d0y = y0 + uy * hh, d0z = z0 - pz * hw + uz * hh;

        double a1x = x1 - px * hw - ux * hh, a1y = y1 - uy * hh, a1z = z1 - pz * hw - uz * hh;
        double b1x = x1 + px * hw - ux * hh, b1y = y1 - uy * hh, b1z = z1 + pz * hw - uz * hh;
        double c1x = x1 + px * hw + ux * hh, c1y = y1 + uy * hh, c1z = z1 + pz * hw + uz * hh;
        double d1x = x1 - px * hw + ux * hh, d1y = y1 + uy * hh, d1z = z1 - pz * hw + uz * hh;

        // 底面、顶面、左侧、右侧、两端封口
        quad(bb, eye, a0x, a0y, a0z, b0x, b0y, b0z, b1x, b1y, b1z, a1x, a1y, a1z, mat, aux, argb, -sux, -suy, -suz);
        quad(bb, eye, d0x, d0y, d0z, d1x, d1y, d1z, c1x, c1y, c1z, c0x, c0y, c0z, mat, aux, argb, sux, suy, suz);
        quad(bb, eye, a0x, a0y, a0z, a1x, a1y, a1z, d1x, d1y, d1z, d0x, d0y, d0z, mat, aux, argb, -spx, 0, -spz);
        quad(bb, eye, b0x, b0y, b0z, c0x, c0y, c0z, c1x, c1y, c1z, b1x, b1y, b1z, mat, aux, argb, spx, 0, spz);
        quad(bb, eye, a0x, a0y, a0z, d0x, d0y, d0z, c0x, c0y, c0z, b0x, b0y, b0z, mat, aux, argb, -tx, -ty, -tz);
        quad(bb, eye, a1x, a1y, a1z, b1x, b1y, b1z, c1x, c1y, c1z, d1x, d1y, d1z, mat, aux, argb, tx, ty, tz);
    }

    /** 叠加柔边体积光晕（边缘权重归零 + 着色器掠角淡出，告别硬边纸片感）。 */
    private static void buildVolumetricGlow(BufferBuilder bb, Vec3 eye) {
        double h = COR_SHELL_H;
        for (double z = 6.0; z <= 102.0 + 0.1; z += 12.0) {
            lampHalo(bb, eye, -2.66, h - 0.97, z, 2.66, h - 0.97, z);
            softGlowCurtain(bb, eye, -2.5, h - 1.0, z, 2.5, h - 1.0, z, -3.6, 1.6, z, 3.6, 1.6, z, 0x1CE8142A);
        }

        lampHalo(bb, eye, -4.70, 7.66, JOIN_Z - 0.02, 4.70, 7.66, JOIN_Z - 0.02);
        double cz = CENTRE_Z;
        for (double[] tb : HALL_TUBES_REL) {
            double x0 = tb[0], y0 = tb[1], z0 = cz + tb[2];
            double x1 = tb[3], y1 = tb[4], z1 = cz + tb[5];
            double dx = x1 - x0, dz = z1 - z0;
            lampHalo(bb, eye, x0, y0, z0, x1, y1, z1);
            softGlowCurtain(bb, eye, x0, y0 - 0.06, z0, x1, y1 - 0.06, z1,
                    x0 - dx * 0.08, 2.0, z0 - dz * 0.08, x1 + dx * 0.08, 2.0, z1 + dz * 0.08, 0x18E6142A);
        }
    }

    // 光晕始终绕灯轴朝向视点，避免远处的水平光片被压成硬线。
    private static void lampHalo(BufferBuilder bb, Vec3 eye,
                                 double x0, double y0, double z0, double x1, double y1, double z1) {
        Vec3 axis = new Vec3(x1 - x0, y1 - y0, z1 - z0).normalize();
        Vec3 a = new Vec3(x0, y0, z0);
        Vec3 b = new Vec3(x1, y1, z1);
        Vec3 across = axis.cross(eye.subtract(a)).normalize();
        if (across.lengthSqr() < 0.5) return;
        Vec3 normal = across.cross(axis);
        Vec3 offset = normal.scale(0.24);
        a = a.add(offset).subtract(axis.scale(0.66));
        b = b.add(offset).add(axis.scale(0.66));
        Vec3 radius = across.scale(0.92);
        softGlowQuad(bb, eye, a.x - radius.x, a.y - radius.y, a.z - radius.z,
                b.x - radius.x, b.y - radius.y, b.z - radius.z,
                b.x + radius.x, b.y + radius.y, b.z + radius.z,
                a.x + radius.x, a.y + radius.y, a.z + radius.z,
                0x9FFF1E32, (float) normal.x, (float) normal.y, (float) normal.z);
    }

    private static void softGlowQuad(BufferBuilder bb, Vec3 eye,
                                     double x0, double y0, double z0, double x1, double y1, double z1,
                                     double x2, double y2, double z2, double x3, double y3, double z3,
                                     int argb, float nx, float ny, float nz) {
        // 沿灯管整条中心线发光，首尾收束。两片光晕共用中心顶点，不叠加。
        double ax = (x0 + x3) * 0.5, ay = (y0 + y3) * 0.5, az = (z0 + z3) * 0.5;
        double bx = (x1 + x2) * 0.5, by = (y1 + y2) * 0.5, bz = (z1 + z2) * 0.5;
        double inset = y0 < 1.0 ? 0.46 : 0.12; // 出口为竖直光幕，灯晕沿灯轴展开
        double dx = (bx - ax) * inset, dy = (by - ay) * inset, dz = (bz - az) * inset;
        glowBand(bb, eye, ax + dx, ay + dy, az + dz, bx - dx, by - dy, bz - dz,
                x0, y0, z0, x1, y1, z1, 0.95F, argb, nx, ny, nz);
        glowBand(bb, eye, ax + dx, ay + dy, az + dz, bx - dx, by - dy, bz - dz,
                x3, y3, z3, x2, y2, z2, 0.95F, argb, nx, ny, nz);
        glowEnd(bb, eye, ax + dx, ay + dy, az + dz, x0, y0, z0, x3, y3, z3, 0.95F, argb, nx, ny, nz);
        glowEnd(bb, eye, bx - dx, by - dy, bz - dz, x1, y1, z1, x2, y2, z2, 0.95F, argb, nx, ny, nz);
    }

    private static void softGlowCurtain(BufferBuilder bb, Vec3 eye,
                                        double tx0, double ty0, double tz0, double tx1, double ty1, double tz1,
                                        double bx0, double by0, double bz0, double bx1, double by1, double bz1,
                                        int argb) {
        double dx = tx1 - tx0, dy = ty1 - ty0, dz = tz1 - tz0;
        double len = Math.hypot(dx, dz);
        float nx = (float) (-dz / len), nz = (float) (dx / len);
        // 光幕顶部藏入发光体，左右边及底边均衰减到零。
        double ax = tx0 + dx * 0.12, ay = ty0 + dy * 0.12, az = tz0 + dz * 0.12;
        double bx = tx1 - dx * 0.12, by = ty1 - dy * 0.12, bz = tz1 - dz * 0.12;
        glowBand(bb, eye, ax, ay, az, bx, by, bz, bx0, by0, bz0, bx1, by1, bz1, 0.72F, argb, nx, 0, nz);
        glowEnd(bb, eye, ax, ay, az, tx0, ty0, tz0, bx0, by0, bz0, 0.72F, argb, nx, 0, nz);
        glowEnd(bb, eye, bx, by, bz, tx1, ty1, tz1, bx1, by1, bz1, 0.72F, argb, nx, 0, nz);
    }

    private static void glowBand(BufferBuilder bb, Vec3 eye,
                                 double ax, double ay, double az, double bx, double by, double bz,
                                 double cx, double cy, double cz, double dx, double dy, double dz,
                                 float intensity, int argb, float nx, float ny, float nz) {
        vtx(bb, eye, ax, ay, az, MAT_GLOW, intensity, argb, nx, ny, nz);
        vtx(bb, eye, bx, by, bz, MAT_GLOW, intensity, argb, nx, ny, nz);
        vtx(bb, eye, dx, dy, dz, MAT_GLOW, 0.0F, argb, nx, ny, nz);
        vtx(bb, eye, cx, cy, cz, MAT_GLOW, 0.0F, argb, nx, ny, nz);
    }

    private static void glowEnd(BufferBuilder bb, Vec3 eye,
                                double ax, double ay, double az, double bx, double by, double bz,
                                double cx, double cy, double cz, float intensity, int argb, float nx, float ny, float nz) {
        vtx(bb, eye, ax, ay, az, MAT_GLOW, intensity, argb, nx, ny, nz);
        vtx(bb, eye, bx, by, bz, MAT_GLOW, 0.0F, argb, nx, ny, nz);
        vtx(bb, eye, cx, cy, cz, MAT_GLOW, 0.0F, argb, nx, ny, nz);
        vtx(bb, eye, ax, ay, az, MAT_GLOW, intensity, argb, nx, ny, nz);
    }

    /** 战斗阶段大厅入口的猩红警戒封锁光幕（紧贴门柱内沿，边缘柔化）。 */
    private static void buildFightLockdownGate(BufferBuilder bb, Vec3 eye) {
        double gz = FIGHT_GATE_Z;
        double w = COR_SHELL_HW - 0.74D;
        double topY = COR_SHELL_H - 0.70D;
        quad(bb, eye, -w, FLOOR_Y + EPS, gz, w, FLOOR_Y + EPS, gz, w, topY, gz, -w, topY, gz,
                MAT_GATE, 0.90F, 0xB8E6162E, 0, 0, 1);
    }

    private static void buildExitGate(BufferBuilder bb, Vec3 eye) {
        double gz = EXIT_GATE_Z;
        quad(bb, eye, -2.2, FLOOR_Y + EPS, gz, 2.2, FLOOR_Y + EPS, gz, 2.2, 5.0, gz, -2.2, 5.0, gz,
                MAT_GATE, 1.0F, 0xE6FF3348, 0, 0, -1);
        softGlowQuad(bb, eye, -3.0, FLOOR_Y + EPS, gz - 0.14, 3.0, FLOOR_Y + EPS, gz - 0.14,
                3.0, 5.8, gz - 0.14, -3.0, 5.8, gz - 0.14, 0x55FF3A50, 0, 0, -1);
    }

    private static void box(BufferBuilder bb, Vec3 eye,
                            double x0, double y0, double z0,
                            double x1, double y1, double z1,
                            int mat, float aux, int argb) {
        quad(bb, eye, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, mat, aux, argb, 0, 0, -1);
        quad(bb, eye, x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1, mat, aux, argb, 0, 0, 1);
        quad(bb, eye, x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1, mat, aux, argb, -1, 0, 0);
        quad(bb, eye, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, mat, aux, argb, 1, 0, 0);
        quad(bb, eye, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, mat, aux, argb, 0, 1, 0);
        quad(bb, eye, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, mat, aux, argb, 0, -1, 0);
    }

    /** 沿圆厅切向旋转的 3 段式落地钢柱（底座、柱身和柱帽嵌接）。 */
    private static void rotatedPillar(BufferBuilder bb, Vec3 eye, double cx, double cz, double yaw, double size, double h) {
        double baseSize = size * 1.24D;
        rotatedBox(bb, eye, cx, cz, yaw, baseSize, FLOOR_Y, 0.55D, baseSize, STEEL_DARK, STEEL_DARK, 0xFF160509);
        rotatedBox(bb, eye, cx, cz, yaw, size, 0.55D - EPS, h - 0.55D + EPS, size, STEEL_MID, STEEL_MID, 0xFF1D070C);
        rotatedBox(bb, eye, cx, cz, yaw, baseSize, h - 0.55D, h, baseSize, STEEL_DARK, STEEL_DARK, 0xFF160509);
    }

    /** 6 面完整闭合的 3D 档案架（正面为 RACK_FRONT 柜格纹理，侧/顶/背为工业钢板）。 */
    private static void rackBox(BufferBuilder bb, Vec3 eye, double cx, double cz, double yaw, double w, double h, double depth) {
        rotatedBox(bb, eye, cx, cz, yaw, w, FLOOR_Y, h, depth, RACK_FRONT, STEEL_MID, 0xFF18060A);
    }

    private static void rotatedBox(BufferBuilder bb, Vec3 eye, double cx, double cz, double yaw,
                                   double w, double y0, double y1, double depth,
                                   float frontAux, float otherAux, int argb) {
        double cos = Math.cos(yaw), sin = Math.sin(yaw);
        double hw = w * 0.5D;
        double hd = depth * 0.5D;
        double nx = -sin, nz = -cos;
        double fx0 = cx - cos * hw + nx * hd, fz0 = cz + sin * hw + nz * hd;
        double fx1 = cx + cos * hw + nx * hd, fz1 = cz - sin * hw + nz * hd;
        double bx0 = cx - cos * hw - nx * hd, bz0 = cz + sin * hw - nz * hd;
        double bx1 = cx + cos * hw - nx * hd, bz1 = cz - sin * hw - nz * hd;
        quad(bb, eye, fx0, y0, fz0, fx1, y0, fz1, fx1, y1, fz1, fx0, y1, fz0, MAT_RACK, frontAux, argb, (float) nx, 0, (float) nz);
        quad(bb, eye, bx1, y0, bz1, bx0, y0, bz0, bx0, y1, bz0, bx1, y1, bz1, MAT_RACK, otherAux, 0xFF100407, (float) -nx, 0, (float) -nz);
        quad(bb, eye, bx0, y0, bz0, fx0, y0, fz0, fx0, y1, fz0, bx0, y1, bz0, MAT_RACK, otherAux, 0xFF120407, (float) -cos, 0, (float) sin);
        quad(bb, eye, fx1, y0, fz1, bx1, y0, bz1, bx1, y1, bz1, fx1, y1, fz1, MAT_RACK, otherAux, 0xFF120407, (float) cos, 0, (float) -sin);
        quad(bb, eye, fx0, y1, fz0, fx1, y1, fz1, bx1, y1, bz1, bx0, y1, bz0, MAT_RACK, otherAux, 0xFF140508, 0, 1, 0);
        quad(bb, eye, bx0, y0, bz0, bx1, y0, bz1, fx1, y0, fz1, fx0, y0, fz0, MAT_RACK, otherAux, 0xFF100407, 0, -1, 0);
    }

    /**
     * 自动按给定外法线校正逆时针（CCW）绕序后提交四边形，
     * 保证开启背面剔除（enableCull）后绝不出现法线翻转漏面。
     */
    private static void quad(BufferBuilder bb, Vec3 eye,
                             double x0, double y0, double z0,
                             double x1, double y1, double z1,
                             double x2, double y2, double z2,
                             double x3, double y3, double z3,
                             int mat, float aux, int argb, float nx, float ny, float nz) {
        double ux = x1 - x0, uy = y1 - y0, uz = z1 - z0;
        double vx = x2 - x0, vy = y2 - y0, vz = z2 - z0;
        double cx = uy * vz - uz * vy;
        double cy = uz * vx - ux * vz;
        double cz = ux * vy - uy * vx;
        // 局部坐标随顶点一起反向。柜面从下到上 g=0..1，b 区分两种柜体高度。
        // 钢梁也使用同一组坐标计算边缘磨损；固定色回退路径保留原材质色。
        boolean local = mat == MAT_RACK && shader != null;
        int base = 0xFF000000;
        if (local && aux == RACK_FRONT) {
            // 高位区分柜高，低位让相邻柜体的标签褪色分布各异。
            int seed = (int) Math.round(x0 * 17 + z0 * 13) & 63;
            base |= (z0 > JOIN_Z ? 192 : 0) | seed;
        }
        int c0 = local ? base : argb;
        int c1 = local ? base | 0x00FF0000 : argb;
        int c2 = local ? base | 0x00FFFF00 : argb;
        int c3 = local ? base | 0x0000FF00 : argb;
        vtx(bb, eye, x0, y0, z0, mat, aux, c0, nx, ny, nz);
        if (cx * nx + cy * ny + cz * nz < 0.0D) {
            vtx(bb, eye, x3, y3, z3, mat, aux, c3, nx, ny, nz);
            vtx(bb, eye, x2, y2, z2, mat, aux, c2, nx, ny, nz);
            vtx(bb, eye, x1, y1, z1, mat, aux, c1, nx, ny, nz);
        } else {
            vtx(bb, eye, x1, y1, z1, mat, aux, c1, nx, ny, nz);
            vtx(bb, eye, x2, y2, z2, mat, aux, c2, nx, ny, nz);
            vtx(bb, eye, x3, y3, z3, mat, aux, c3, nx, ny, nz);
        }
    }

    private static void vtx(BufferBuilder bb, Vec3 eye, double x, double y, double z,
                            int mat, float aux, int argb, float nx, float ny, float nz) {
        var v = bb.addVertex((float) (x - eye.x), (float) (y - eye.y), (float) (z - eye.z));
        if (shader != null) {
            v.setUv(mat, aux).setColor(argb).setNormal(nx, ny, nz);
        } else {
            int color = mat == MAT_GLOW ? ((int) ((argb >>> 24) * aux) << 24) | (argb & 0xFFFFFF) : argb;
            v.setColor(color);
        }
    }
}

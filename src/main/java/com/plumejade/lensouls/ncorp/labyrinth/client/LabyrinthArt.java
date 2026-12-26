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
 * 零穿模、零共面 Z-Fighting、完全兼容原版与 Iris 光影：
 * <ul>
 *   <li>Pass 1（天空虚空底幕）：半径 24 格随相机包围盒，关光影时在 {@code AFTER_SKY} 关闭深度测试绘制，开光影时在 {@code AFTER_LEVEL} 用 {@code glDepthRange(1,1)} 补全未绘制天空；</li>
 *   <li>Pass 2（不透明 3D 工业建筑）：统一外法线逆时针绕序并开启背面剔除（{@code enableCull()}），所有构件预留微间隙防共面闪烁；</li>
 *   <li>Pass 3（叠加体积光幕/灯晕/封锁闸幕/出口门）：始终在 {@code AFTER_LEVEL} 绘制，确保无论是否开光影都与实体深度正确前后遮挡。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public final class LabyrinthArt {
    private static ShaderInstance shader;
    private static final int MAT_FLOOR = 0, MAT_WALL = 1, MAT_CEIL = 2, MAT_LAMP = 3, MAT_RACK = 4, MAT_GATE = 5, MAT_GLOW = 6, MAT_SKY = 7;

    // 墙面材质子标记（vMeta.y）：0.0 = 平面直墙（X/Z 投影），1.0 = 圆厅弧墙（圆柱弧长展开）
    private static final float WALL_FLAT = 0.0F;
    private static final float WALL_CURVED = 1.0F;

    // 钢构/档案架子标记（vMeta.y）：>0.70 = 档案架正面柜格，<=0.70 = 工业钢梁/立柱/背板
    private static final float RACK_FRONT = 0.85F;
    private static final float STEEL_DARK = 0.30F;
    private static final float STEEL_MID = 0.45F;
    private static final float STEEL_BRIGHT = 0.58F;

    private static final double FLOOR_Y = -0.02D;
    private static final double EPS = 0.008D; // 构件防共面微间隙，彻底消除 Z-Fighting

    // 与 ncorp_labyrinth.fsh 中 HALL_TUBES 严格对齐的 6 盏圆厅悬吊灯具坐标
    private static final double[][] HALL_TUBES_REL = {
            {-16.5, 9.5, -12.0, -6.5, 9.1, -14.0},
            {  6.0, 9.4, -12.0, 16.5, 9.7, -10.0},
            {-18.5, 10.2,  6.0, -8.0, 10.2,  6.0},
            {  7.5, 10.3,  9.0, 18.5, 10.0,  8.0},
            { -7.0, 11.2, 16.5,  7.0, 11.2, 16.5},
            { -5.2, 11.0, -1.5,  5.2, 11.0, -1.5}
    };

    // 圆厅 48 段中对称排布的 12 根落地钢柱与 8 座居中档案架（柱距 4 段=15.2 格，档案架居中净空 4.9 格，零穿插）
    private static final int HALL_SEGS = 48;
    private static final int[] HALL_PILLAR_IDX = {3, 7, 11, 15, 19, 22, 26, 29, 33, 37, 41, 45};
    private static final double[] HALL_RACK_MID = {5.0, 9.0, 13.0, 17.0, 31.0, 35.0, 39.0, 43.0};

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
            float phaseMix = (LabyrinthClient.stage() == FIGHT) ? 1.0F : 0.0F;

            if (shader != null) {
                var uTime = shader.getUniform("LabTime");
                var uPhase = shader.getUniform("LabPhase");
                var uPos = shader.getUniform("LabPlayerPos");
                if (uTime != null) uTime.set(t);
                if (uPhase != null) uPhase.set(phaseMix);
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
                BufferBuilder solidBb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, fmt);
                buildCorridor(solidBb, eye);
                buildHall(solidBb, eye);
                buildJunctionPortal(solidBb, eye);
                drawMesh(solidBb);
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
        double cabHalfZ = 2.20D;
        double portalStartZ = z1 - 0.56D;

        // 起始段踢脚钢槽（后墙 -> 第 1 根立柱前）
        addCorridorKickboardSegment(bb, eye, hw, z0 + EPS, 6.0D - pillarBaseHalfZ - EPS);

        for (double z = 6.0; z <= 102.0 + 0.1; z += 12.0) {
            // 顶部工字钢横梁（严格收在侧墙与顶棚内侧 EPS，承托于两侧柱帽上方）
            box(bb, eye, -hw + EPS, beamBottomY, z - 0.36, hw - EPS, h - EPS, z + 0.36, MAT_RACK, STEEL_MID, 0xFF160509);
            // 吊装灯具金属外壳（紧贴横梁底下方 EPS，零共面）
            box(bb, eye, -2.85, beamBottomY - 0.28, z - 0.28, 2.85, beamBottomY - EPS, z + 0.28, MAT_RACK, STEEL_BRIGHT, 0xFF1D070C);
            // 3D 立体猩红荧光灯管
            box(bb, eye, -2.68, beamBottomY - 0.38, z - 0.14, 2.68, beamBottomY - 0.28 - EPS, z + 0.14, MAT_LAMP, 1.0F, 0xFFFF2436);

            // 左右贴墙立柱（全部严密退在 ±hw 内侧，内沿 ±4.83 > 玩家碰撞极值 ±4.55，绝不穿墙也不穿人）
            corridorWallPillar(bb, eye, -hw, true, z, beamBottomY);
            corridorWallPillar(bb, eye, hw, false, z, beamBottomY);

            double midZ = z + 6.0D;
            if (midZ < 102.0D) {
                // 柱间次级钢梁
                box(bb, eye, -hw + EPS, h - 0.42, midZ - 0.22, hw - EPS, h - EPS, midZ + 0.22, MAT_RACK, STEEL_DARK, 0xFF120407);
                // 左右贴墙立体档案柜（正面带柜格材质 RACK_FRONT，侧面/顶面为工业钢板）
                corridorCabinet(bb, eye, -hw, true, midZ, cabHalfZ);
                corridorCabinet(bb, eye, hw, false, midZ, cabHalfZ);
                // 柱与柜之间的两段踢脚钢槽（绝不贯穿柱子或档案柜）
                addCorridorKickboardSegment(bb, eye, hw, z + pillarBaseHalfZ + EPS, midZ - cabHalfZ - EPS);
                addCorridorKickboardSegment(bb, eye, hw, midZ + cabHalfZ + EPS, z + 12.0D - pillarBaseHalfZ - EPS);
            } else {
                // 末段次级钢梁（z = 108）与末段踢脚（最后一根立柱 -> 门框前）
                box(bb, eye, -hw + EPS, h - 0.42, 108.0D - 0.22, hw - EPS, h - EPS, 108.0D + 0.22, MAT_RACK, STEEL_DARK, 0xFF120407);
                addCorridorKickboardSegment(bb, eye, hw, z + pillarBaseHalfZ + EPS, portalStartZ - EPS);
            }
        }
    }

    private static void addCorridorKickboardSegment(BufferBuilder bb, Vec3 eye, double hw, double zStart, double zEnd) {
        if (zEnd - zStart < 0.05D) return;
        box(bb, eye, -hw + EPS, FLOOR_Y + EPS, zStart, -hw + 0.22D, 0.40D, zEnd, MAT_RACK, STEEL_DARK, 0xFF1A060A);
        box(bb, eye, hw - 0.22D, FLOOR_Y + EPS, zStart, hw - EPS, 0.40D, zEnd, MAT_RACK, STEEL_DARK, 0xFF1A060A);
    }

    private static void corridorWallPillar(BufferBuilder bb, Vec3 eye, double wallX, boolean leftWall, double z, double beamBottomY) {
        double xMinBase = leftWall ? wallX + EPS : wallX - 0.72D;
        double xMaxBase = leftWall ? wallX + 0.72D : wallX - EPS;
        double xMinShaft = leftWall ? wallX + EPS : wallX - 0.58D;
        double xMaxShaft = leftWall ? wallX + 0.58D : wallX - EPS;
        double capStartY = beamBottomY - 0.40D;

        // 柱座 -> 柱身 -> 柱帽，分层留 EPS 间隙，绝无内部共面闪烁
        box(bb, eye, xMinBase, FLOOR_Y + EPS, z - 0.44, xMaxBase, 0.52, z + 0.44, MAT_RACK, STEEL_DARK, 0xFF160509);
        box(bb, eye, xMinShaft, 0.52 + EPS, z - 0.34, xMaxShaft, capStartY - EPS, z + 0.34, MAT_RACK, STEEL_MID, 0xFF1D070C);
        box(bb, eye, xMinBase, capStartY, z - 0.44, xMaxBase, beamBottomY - EPS, z + 0.44, MAT_RACK, STEEL_DARK, 0xFF160509);
    }

    private static void corridorCabinet(BufferBuilder bb, Vec3 eye, double wallX, boolean leftWall, double z, double halfZ) {
        double x0 = leftWall ? wallX + EPS : wallX - 0.62D;
        double x1 = leftWall ? wallX + 0.62D : wallX - EPS;
        double y0 = FLOOR_Y + EPS;
        double y1 = 3.80D;
        double z0 = z - halfZ;
        double z1 = z + halfZ;
        // 仅走廊可见正面用 RACK_FRONT 档案格材质，侧/顶/背用钢板材质
        float leftAux = leftWall ? STEEL_DARK : RACK_FRONT;
        float rightAux = leftWall ? RACK_FRONT : STEEL_DARK;
        quad(bb, eye, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, MAT_RACK, STEEL_MID, 0xFF150508, 0, 0, -1);
        quad(bb, eye, x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1, MAT_RACK, STEEL_MID, 0xFF150508, 0, 0, 1);
        quad(bb, eye, x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1, MAT_RACK, leftAux, 0xFF18060A, -1, 0, 0);
        quad(bb, eye, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, MAT_RACK, rightAux, 0xFF18060A, 1, 0, 0);
        quad(bb, eye, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, MAT_RACK, STEEL_DARK, 0xFF140508, 0, 1, 0);
        quad(bb, eye, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, MAT_RACK, STEEL_DARK, 0xFF100407, 0, -1, 0);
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
            double x0 = Math.sin(a0) * r, z0 = cz + Math.cos(a0) * r;
            double x1 = Math.sin(a1) * r, z1 = cz + Math.cos(a1) * r;

            // 地板扇面与天花板扇面
            quad(bb, eye, 0.0, FLOOR_Y, cz, x0, FLOOR_Y, z0, x1, FLOOR_Y, z1, 0.0, FLOOR_Y, cz,
                    MAT_FLOOR, 0.5F, 0xFF3E0A12, 0, 1, 0);
            quad(bb, eye, 0.0, h, cz, x1, h, z1, x0, h, z0, 0.0, h, cz,
                    MAT_CEIL, 0.5F, 0xFF140508, 0, -1, 0);

            // 主圆墙（WALL_CURVED=1.0 触发着色器真圆柱弧长展开，彻底无撕裂无拉伸）
            double midA = (a0 + a1) * 0.5D;
            float nx = (float) (-Math.sin(midA));
            float nz = (float) (-Math.cos(midA));
            quad(bb, eye, x0, FLOOR_Y, z0, x1, FLOOR_Y, z1, x1, h, z1, x0, h, z0,
                    MAT_WALL, WALL_CURVED, 0xFF280B10, nx, 0, nz);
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
                MAT_WALL, WALL_FLAT, 0xFF280B10, 0, 0, 1);

        // 3) 12 根沿圆弧切向旋转的贴墙落地钢柱（全部严格位于圆墙弦心距 30.74 内侧，绝不穿墙）
        for (int idx : HALL_PILLAR_IDX) {
            double ang = aLeft + mainSpan * idx / HALL_SEGS;
            double pr = 30.08D; // 背面四角最大半径 30.645 < 30.741，前沿 29.52 > 玩家碰撞极值 28.70
            rotatedPillar(bb, eye, Math.sin(ang) * pr, cz + Math.cos(ang) * pr, ang, 0.90D, h);
        }

        // 4) 8 座严格居中于立柱空档的 3D 档案架（距离相邻立柱近 5 格，背面四角半径 30.632 < 30.741）
        for (double midIdx : HALL_RACK_MID) {
            double ang = aLeft + mainSpan * midIdx / HALL_SEGS;
            double rr = 29.96D; // 前沿 29.36 > 玩家碰撞极值 28.70
            rackBox(bb, eye, Math.sin(ang) * rr, cz + Math.cos(ang) * rr, (float) ang, 4.20D, 5.80D, 1.20D);
        }

        // 5) 顶部立体环形工业钢桁架（半径 r*0.70..0.74）+ 6 根承重吊杆直连天花板
        int trussSegs = 36;
        double trIn = r * 0.70D;
        double trOut = r * 0.74D;
        double trMid = (trIn + trOut) * 0.5D;
        for (int i = 0; i < trussSegs; i++) {
            double a0 = (Math.PI * 2.0 * i) / trussSegs;
            double a1 = (Math.PI * 2.0 * (i + 1)) / trussSegs;
            double am = (a0 + a1) * 0.5D;
            double ix0 = Math.sin(a0) * trIn, iz0 = cz + Math.cos(a0) * trIn;
            double ix1 = Math.sin(a1) * trIn, iz1 = cz + Math.cos(a1) * trIn;
            double ox0 = Math.sin(a0) * trOut, oz0 = cz + Math.cos(a0) * trOut;
            double ox1 = Math.sin(a1) * trOut, oz1 = cz + Math.cos(a1) * trOut;
            float nx = (float) (-Math.sin(am)), nz = (float) (-Math.cos(am));
            quad(bb, eye, ix0, 10.6, iz0, ix1, 10.6, iz1, ix1, 11.5, iz1, ix0, 11.5, iz0, MAT_RACK, STEEL_MID, 0xFF160509, nx, 0, nz);
            quad(bb, eye, ox1, 10.6, oz1, ox0, 10.6, oz0, ox0, 11.5, oz0, ox1, 11.5, oz1, MAT_RACK, STEEL_DARK, 0xFF140508, -nx, 0, -nz);
            quad(bb, eye, ix0, 10.6, iz0, ox0, 10.6, oz0, ox1, 10.6, oz1, ix1, 10.6, iz1, MAT_RACK, STEEL_BRIGHT, 0xFF18060A, 0, -1, 0);
            quad(bb, eye, ox0, 11.5, oz0, ix0, 11.5, iz0, ix1, 11.5, iz1, ox1, 11.5, oz1, MAT_RACK, STEEL_DARK, 0xFF120407, 0, 1, 0);

            if (i % 6 == 0) {
                double hx = Math.sin(a0) * trMid, hz = cz + Math.cos(a0) * trMid;
                box(bb, eye, hx - 0.14, 11.5 + EPS, hz - 0.14, hx + 0.14, h - EPS, hz + 0.14, MAT_RACK, STEEL_DARK, 0xFF120407);
            }
        }

        // 6) 大厅顶部 6 盏带厚度外壳、正交横截面与天花板吊杆的 3D 悬吊荧光灯具
        for (double[] tb : HALL_TUBES_REL) {
            orientedLampFixture(bb, eye, tb[0], tb[1], cz + tb[2], tb[3], tb[4], cz + tb[5], h);
        }
    }

    /** 走廊与圆形大厅交界处的重型工业钢制门框与顶部封口梁（严格分层、零穿墙、零共面）。 */
    private static void buildJunctionPortal(BufferBuilder bb, Vec3 eye) {
        double hw = COR_SHELL_HW;
        double z = JOIN_Z;
        double lintelBottomY = COR_SHELL_H - 0.68D; // 7.72

        // 左右重型门柱（止于门楣下方 EPS，外沿收在 ±hw 内侧 EPS，内沿 ±4.83 > 玩家极值 ±4.55）
        box(bb, eye, -hw + EPS, FLOOR_Y + EPS, z - 0.56, -hw + 0.72, lintelBottomY - EPS, z + 0.42, MAT_RACK, STEEL_BRIGHT, 0xFF19060A);
        box(bb, eye, hw - 0.72, FLOOR_Y + EPS, z - 0.56, hw - EPS, lintelBottomY - EPS, z + 0.42, MAT_RACK, STEEL_BRIGHT, 0xFF19060A);

        // 主门楣钢梁（止于走廊顶棚下 EPS，严密承托在两根门柱上）
        box(bb, eye, -hw + EPS, lintelBottomY, z - 0.56, hw - EPS, COR_SHELL_H - EPS, z + 0.42, MAT_RACK, STEEL_MID, 0xFF160509);

        // 大厅侧门楣上沿加厚钢板（严格位于 z = JOIN_Z + EPS 以北，不穿透平封墙与走廊顶棚）
        box(bb, eye, -hw + EPS, COR_SHELL_H, z + EPS, hw - EPS, COR_SHELL_H + 0.64, z + 0.42, MAT_RACK, STEEL_DARK, 0xFF140508);

        // 门框底部 3D 猩红指示灯条
        box(bb, eye, -hw + 0.85, lintelBottomY - 0.11, z - 0.20, hw - 0.85, lintelBottomY - EPS, z + 0.16, MAT_LAMP, 0.95F, 0xFFFF2236);
    }

    /** 构建正交 3D 悬吊荧光灯具（立体钢槽 + 3D 发光灯管 + 双吊杆连顶），杜绝斜向拉伸与纸片浮空。 */
    private static void orientedLampFixture(BufferBuilder bb, Vec3 eye,
                                            double x0, double y0, double z0,
                                            double x1, double y1, double z1,
                                            double ceilY) {
        double dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        double hLen = Math.max(0.001D, Math.hypot(dx, dz));
        double len = Math.max(0.001D, Math.sqrt(dx * dx + dy * dy + dz * dz));
        // 水平侧向单位向量（严格垂直于灯管走向）
        double px = -dz / hLen, pz = dx / hLen;
        // 垂直灯管的向上法向量（由 tangent × side 得到精确上法线）
        double tx = dx / len, ty = dy / len, tz = dz / len;
        double upX = -(ty * pz);
        double upY = (tz * px - tx * pz);
        double upZ = (ty * px);
        double upLen = Math.max(0.001D, Math.sqrt(upX * upX + upY * upY + upZ * upZ));
        upX /= upLen; upY /= upLen; upZ /= upLen;
        if (upY < 0.0D) { upX = -upX; upY = -upY; upZ = -upZ; }

        // 1) 金属灯壳箱体（位于中心线上方 0.04..0.28）
        orientedBeam(bb, eye,
                x0 + upX * 0.16, y0 + upY * 0.16, z0 + upZ * 0.16,
                x1 + upX * 0.16, y1 + upY * 0.16, z1 + upZ * 0.16,
                px, pz, upX, upY, upZ, 0.30D, 0.12D, MAT_RACK, STEEL_MID, 0xFF1A060A);

        // 2) 3D 猩红发光灯管（位于灯壳下方，留 EPS 间隙零共面）
        orientedBeam(bb, eye,
                x0 + upX * (-0.02), y0 + upY * (-0.02), z0 + upZ * (-0.02),
                x1 + upX * (-0.02), y1 + upY * (-0.02), z1 + upZ * (-0.02),
                px, pz, upX, upY, upZ, 0.18D, 0.055D, MAT_LAMP, 1.0F, 0xFFFF2436);

        // 3) 两根细钢吊杆从灯壳顶部直连天花板
        for (double frac : new double[] {0.16D, 0.84D}) {
            double rx = x0 + dx * frac;
            double ry = y0 + dy * frac + 0.28D + EPS;
            double rz = z0 + dz * frac;
            if (ceilY - EPS > ry) {
                box(bb, eye, rx - 0.05, ry, rz - 0.05, rx + 0.05, ceilY - EPS, rz + 0.05, MAT_RACK, STEEL_DARK, 0xFF120407);
            }
        }
    }

    private static void orientedBeam(BufferBuilder bb, Vec3 eye,
                                     double x0, double y0, double z0,
                                     double x1, double y1, double z1,
                                     double px, double pz,
                                     double ux, double uy, double uz,
                                     double hw, double hh,
                                     int mat, float aux, int argb) {
        double dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        double len = Math.max(0.001D, Math.sqrt(dx * dx + dy * dy + dz * dz));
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
            softGlowQuad(bb, eye, -3.5, h - 1.06, z - 0.76, 3.5, h - 1.06, z - 0.76,
                    3.5, h - 1.06, z + 0.76, -3.5, h - 1.06, z + 0.76, 0x42FF1E32, 0, -1, 0);
            softGlowCurtain(bb, eye, -2.5, h - 1.04, z, 2.5, h - 1.04, z, -3.6, 1.6, z, 3.6, 1.6, z, 0x1CE8142A);
        }

        double cz = CENTRE_Z;
        for (double[] tb : HALL_TUBES_REL) {
            double x0 = tb[0], y0 = tb[1], z0 = cz + tb[2];
            double x1 = tb[3], y1 = tb[4], z1 = cz + tb[5];
            double dx = x1 - x0, dz = z1 - z0;
            double len = Math.max(0.001D, Math.hypot(dx, dz));
            double px = -dz / len * 0.72D, pz = dx / len * 0.72D;
            softGlowQuad(bb, eye,
                    x0 - px, y0 - 0.10, z0 - pz,
                    x1 - px, y1 - 0.10, z1 - pz,
                    x1 + px, y1 - 0.10, z1 + pz,
                    x0 + px, y0 - 0.10, z0 + pz,
                    0x3EFF1E34, 0, -1, 0);
            softGlowCurtain(bb, eye, x0, y0 - 0.14, z0, x1, y1 - 0.14, z1,
                    x0 * 1.06, 2.0, z0, x1 * 1.06, 2.0, z1, 0x18E6142A);
        }
    }

    private static void softGlowQuad(BufferBuilder bb, Vec3 eye,
                                     double x0, double y0, double z0, double x1, double y1, double z1,
                                     double x2, double y2, double z2, double x3, double y3, double z3,
                                     int argb, float nx, float ny, float nz) {
        double cx = (x0 + x1 + x2 + x3) * 0.25D;
        double cy = (y0 + y1 + y2 + y3) * 0.25D;
        double cz = (z0 + z1 + z2 + z3) * 0.25D;
        vtx(bb, eye, cx, cy, cz, MAT_GLOW, 0.95F, argb, nx, ny, nz);
        vtx(bb, eye, x0, y0, z0, MAT_GLOW, 0.0F, argb, nx, ny, nz);
        vtx(bb, eye, x1, y1, z1, MAT_GLOW, 0.0F, argb, nx, ny, nz);
        vtx(bb, eye, cx, cy, cz, MAT_GLOW, 0.95F, argb, nx, ny, nz);

        vtx(bb, eye, cx, cy, cz, MAT_GLOW, 0.95F, argb, nx, ny, nz);
        vtx(bb, eye, x1, y1, z1, MAT_GLOW, 0.0F, argb, nx, ny, nz);
        vtx(bb, eye, x2, y2, z2, MAT_GLOW, 0.0F, argb, nx, ny, nz);
        vtx(bb, eye, cx, cy, cz, MAT_GLOW, 0.95F, argb, nx, ny, nz);

        vtx(bb, eye, cx, cy, cz, MAT_GLOW, 0.95F, argb, nx, ny, nz);
        vtx(bb, eye, x2, y2, z2, MAT_GLOW, 0.0F, argb, nx, ny, nz);
        vtx(bb, eye, x3, y3, z3, MAT_GLOW, 0.0F, argb, nx, ny, nz);
        vtx(bb, eye, cx, cy, cz, MAT_GLOW, 0.95F, argb, nx, ny, nz);

        vtx(bb, eye, cx, cy, cz, MAT_GLOW, 0.95F, argb, nx, ny, nz);
        vtx(bb, eye, x3, y3, z3, MAT_GLOW, 0.0F, argb, nx, ny, nz);
        vtx(bb, eye, x0, y0, z0, MAT_GLOW, 0.0F, argb, nx, ny, nz);
        vtx(bb, eye, cx, cy, cz, MAT_GLOW, 0.95F, argb, nx, ny, nz);
    }

    private static void softGlowCurtain(BufferBuilder bb, Vec3 eye,
                                        double tx0, double ty0, double tz0, double tx1, double ty1, double tz1,
                                        double bx0, double by0, double bz0, double bx1, double by1, double bz1,
                                        int argb) {
        double dx = tx1 - tx0, dz = tz1 - tz0;
        double len = Math.max(0.001D, Math.hypot(dx, dz));
        float nx = (float) (-dz / len), nz = (float) (dx / len);
        vtx(bb, eye, tx0, ty0, tz0, MAT_GLOW, 0.72F, argb, nx, 0, nz);
        vtx(bb, eye, tx1, ty1, tz1, MAT_GLOW, 0.72F, argb, nx, 0, nz);
        vtx(bb, eye, bx1, by1, bz1, MAT_GLOW, 0.00F, argb, nx, 0, nz);
        vtx(bb, eye, bx0, by0, bz0, MAT_GLOW, 0.00F, argb, nx, 0, nz);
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

    /** 沿圆厅切向旋转的 3 段式落地钢柱（底座/柱身/柱帽分层留 EPS 间隙，绝不穿出圆墙）。 */
    private static void rotatedPillar(BufferBuilder bb, Vec3 eye, double cx, double cz, double yaw, double size, double h) {
        double baseSize = size * 1.24D;
        rotatedBox(bb, eye, cx, cz, yaw, baseSize, FLOOR_Y + EPS, 0.55D, baseSize, STEEL_DARK, STEEL_DARK, 0xFF160509);
        rotatedBox(bb, eye, cx, cz, yaw, size, 0.55D + EPS, h - 0.55D - EPS, size, STEEL_MID, STEEL_MID, 0xFF1D070C);
        rotatedBox(bb, eye, cx, cz, yaw, baseSize, h - 0.55D, h - EPS, baseSize, STEEL_DARK, STEEL_DARK, 0xFF160509);
    }

    /** 6 面完整闭合的 3D 档案架（正面为 RACK_FRONT 柜格纹理，侧/顶/背为工业钢板）。 */
    private static void rackBox(BufferBuilder bb, Vec3 eye, double cx, double cz, float yaw, double w, double h, double depth) {
        rotatedBox(bb, eye, cx, cz, yaw, w, FLOOR_Y + EPS, h, depth, RACK_FRONT, STEEL_DARK, 0xFF18060A);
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
        if (cx * nx + cy * ny + cz * nz < 0.0D) {
            vtx(bb, eye, x0, y0, z0, mat, aux, argb, nx, ny, nz);
            vtx(bb, eye, x3, y3, z3, mat, aux, argb, nx, ny, nz);
            vtx(bb, eye, x2, y2, z2, mat, aux, argb, nx, ny, nz);
            vtx(bb, eye, x1, y1, z1, mat, aux, argb, nx, ny, nz);
        } else {
            vtx(bb, eye, x0, y0, z0, mat, aux, argb, nx, ny, nz);
            vtx(bb, eye, x1, y1, z1, mat, aux, argb, nx, ny, nz);
            vtx(bb, eye, x2, y2, z2, mat, aux, argb, nx, ny, nz);
            vtx(bb, eye, x3, y3, z3, mat, aux, argb, nx, ny, nz);
        }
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

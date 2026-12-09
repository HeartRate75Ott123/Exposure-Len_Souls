package com.plumejade.lensouls.jicanggui.client.arena;

import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.plumejade.lensouls.integration.IrisCompat;
import com.plumejade.lensouls.jicanggui.arena.ArenaEncounterManager;
import com.plumejade.lensouls.jicanggui.client.shader.JicangguiShaders;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * 五指悬庭「恶魔红 · 上升血雾」极高单向结界与因果展开过渡渲染器（100% 纯着色器，零外部贴图资产）。
 * <ul>
 *   <li>Pass 1（仅开战展开过渡期激活）：广场地表暗红余烬预兆 → 中心爆裂径向扩散血浪 → 38.2 格边界点燃火环；</li>
 *   <li>Pass 0（战斗全程及柔滑升起阶段）：360° 无缝圆柱血雾结界，自边界火环中以多级 FBM 烟舌柔滑冲天拔起。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public final class ArenaBarrierRenderer {

    private static final int SEGMENTS = 80;
    private static final float RADIUS = (float) ArenaEncounterManager.BARRIER_RADIUS;
    private static final float GROUND_WAVE_HALF = 41.0F;
    private static final float BASE_Y_OFFSET = 0.02F;
    private static final float GROUND_WAVE_Y_OFFSET = 1.07F;
    private static final float HEIGHT = 160.0F;

    private ArenaBarrierRenderer() {
    }

    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        boolean drawWall = ArenaCutsceneClient.shouldRenderBarrier();
        boolean drawWave = ArenaCutsceneClient.shouldRenderBarrierGroundWave();
        if (!drawWall && !drawWave) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (io.github.mortuusars.exposure.client.capture.task.BackgroundScreenshotCaptureTask.isCapturing()) return;

        ShaderInstance shader = JicangguiShaders.arenaBarrierShader;
        if (shader == null) return;

        BlockPos center = ArenaCutsceneClient.getArenaCenter();
        if (center.equals(BlockPos.ZERO)) return;
        double cx = center.getX() + 0.5D;
        double cy = center.getY();
        double cz = center.getZ() + 0.5D;

        Vec3 camPos = event.getCamera().getPosition();
        Vec3 playerPos = mc.player.position();
        float relPx = (float) (playerPos.x - cx);
        float relPy = (float) (playerPos.y - cy);
        float relPz = (float) (playerPos.z - cz);

        float timeSec = (float) ((System.nanoTime() % 3_600_000_000_000L) / 1.0E9);
        float progress = ArenaCutsceneClient.getBarrierProgress();
        float waveStage = ArenaCutsceneClient.getBarrierGroundWaveStage();
        float mode = ArenaCutsceneClient.isOutroBarrierDissolving() ? 1.0F : 0.0F;
        boolean shadersActive = IrisCompat.isShadersActive();

        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f(event.getProjectionMatrix()), VertexSorting.DISTANCE_TO_ORIGIN);
        var mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.set(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();

        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        try {
            float ox = (float) (cx - camPos.x);
            float oz = (float) (cz - camPos.z);

            // ---- Pass 1: 广场地表血浪扩散与边界点燃火环（因果过渡层）----
            if (drawWave) {
                set1f(shader, "BarrierTime", timeSec);
                set1f(shader, "BarrierProgress", progress);
                set1f(shader, "BarrierMode", 0.0F);
                set1f(shader, "BarrierShaders", shadersActive ? 1.0F : 0.0F);
                set3f(shader, "BarrierPlayerRel", relPx, relPy, relPz);
                set1f(shader, "BarrierPass", 1.0F);
                set1f(shader, "BarrierWave", waveStage);
                RenderSystem.setShader(() -> shader);

                float oyFloor = (float) (cy + GROUND_WAVE_Y_OFFSET - camPos.y);
                BufferBuilder floorBuf = Tesselator.getInstance()
                        .begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                floorBuf.addVertex(ox - GROUND_WAVE_HALF, oyFloor, oz - GROUND_WAVE_HALF).setUv(0.0F, 0.0F).setColor(1.0F, 1.0F, 1.0F, 1.0F);
                floorBuf.addVertex(ox + GROUND_WAVE_HALF, oyFloor, oz - GROUND_WAVE_HALF).setUv(1.0F, 0.0F).setColor(1.0F, 1.0F, 1.0F, 1.0F);
                floorBuf.addVertex(ox + GROUND_WAVE_HALF, oyFloor, oz + GROUND_WAVE_HALF).setUv(1.0F, 1.0F).setColor(1.0F, 1.0F, 1.0F, 1.0F);
                floorBuf.addVertex(ox - GROUND_WAVE_HALF, oyFloor, oz + GROUND_WAVE_HALF).setUv(0.0F, 1.0F).setColor(1.0F, 1.0F, 1.0F, 1.0F);
                MeshData floorMesh = floorBuf.build();
                if (floorMesh != null) {
                    BufferUploader.drawWithShader(floorMesh);
                }
            }

            // ---- Pass 0: 360° 恶魔红上升血雾圆柱结界 ----
            if (drawWall && progress > 0.002F) {
                set1f(shader, "BarrierTime", timeSec);
                set1f(shader, "BarrierProgress", progress);
                set1f(shader, "BarrierMode", mode);
                set1f(shader, "BarrierShaders", shadersActive ? 1.0F : 0.0F);
                set3f(shader, "BarrierPlayerRel", relPx, relPy, relPz);
                set1f(shader, "BarrierPass", 0.0F);
                set1f(shader, "BarrierWave", waveStage);
                RenderSystem.setShader(() -> shader);

                float oyBottom = (float) (cy + BASE_Y_OFFSET - camPos.y);
                float oyTop = oyBottom + HEIGHT;

                BufferBuilder buf = Tesselator.getInstance()
                        .begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);

                for (int i = 0; i < SEGMENTS; i++) {
                    float u0 = i / (float) SEGMENTS;
                    float u1 = (i + 1) / (float) SEGMENTS;
                    double a0 = u0 * Math.PI * 2.0D;
                    double a1 = u1 * Math.PI * 2.0D;

                    float x0 = ox + (float) Math.cos(a0) * RADIUS;
                    float z0 = oz + (float) Math.sin(a0) * RADIUS;
                    float x1 = ox + (float) Math.cos(a1) * RADIUS;
                    float z1 = oz + (float) Math.sin(a1) * RADIUS;

                    buf.addVertex(x0, oyBottom, z0).setUv(u0, 0.0F).setColor(1.0F, 1.0F, 1.0F, 1.0F);
                    buf.addVertex(x1, oyBottom, z1).setUv(u1, 0.0F).setColor(1.0F, 1.0F, 1.0F, 1.0F);
                    buf.addVertex(x1, oyTop, z1).setUv(u1, 1.0F).setColor(1.0F, 1.0F, 1.0F, 1.0F);
                    buf.addVertex(x0, oyTop, z0).setUv(u0, 1.0F).setColor(1.0F, 1.0F, 1.0F, 1.0F);
                }

                MeshData mesh = buf.build();
                if (mesh != null) {
                    BufferUploader.drawWithShader(mesh);
                }
            }
        } finally {
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            mv.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
        }
    }

    private static void set1f(ShaderInstance s, String name, float v) {
        Uniform u = s.getUniform(name);
        if (u != null) u.set(v);
    }

    private static void set3f(ShaderInstance s, String name, float x, float y, float z) {
        Uniform u = s.getUniform(name);
        if (u != null) u.set(x, y, z);
    }
}

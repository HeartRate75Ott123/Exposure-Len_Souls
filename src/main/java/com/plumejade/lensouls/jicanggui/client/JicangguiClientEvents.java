package com.plumejade.lensouls.jicanggui.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.plumejade.lensouls.integration.IrisCompat;
import com.plumejade.lensouls.jicanggui.arena.TwilightDawnSavedData;
import com.plumejade.lensouls.jicanggui.client.arena.ArenaActorStencilFade;
import com.plumejade.lensouls.jicanggui.client.arena.ArenaBarrierRenderer;
import com.plumejade.lensouls.jicanggui.client.arena.ArenaCutsceneClient;
import com.plumejade.lensouls.jicanggui.client.arena.DawnCoreAuraRenderer;
import com.plumejade.lensouls.jicanggui.client.arena.DawnCoreInteractHint;
import com.plumejade.lensouls.jicanggui.client.arena.FiveFingerArenaAtmosphere;
import com.plumejade.lensouls.jicanggui.client.arena.FiveFingerArenaSky;
import com.plumejade.lensouls.jicanggui.client.hud.JicangguiBossBarOverlay;
import com.plumejade.lensouls.jicanggui.client.renderer.DawnCoreRenderer;
import com.plumejade.lensouls.jicanggui.client.renderer.JicangguiAuxRenderers;
import com.plumejade.lensouls.jicanggui.client.renderer.JicangguiRenderer;
import com.plumejade.lensouls.jicanggui.client.shader.JicangguiShaders;
import com.plumejade.lensouls.jicanggui.client.sound.JicangguiBgmHandler;
import com.plumejade.lensouls.jicanggui.client.vfx.ClientVfxDispatcher;
import com.plumejade.lensouls.jicanggui.client.vfx.JicangguiWorldVfx;
import com.plumejade.lensouls.jicanggui.entity.DawnCoreEntity;
import com.plumejade.lensouls.jicanggui.entity.FireProjectileEntity;
import com.plumejade.lensouls.jicanggui.entity.JicangguiEntity;
import com.plumejade.lensouls.jicanggui.network.ArenaAnchorSyncPayload;
import com.plumejade.lensouls.jicanggui.network.ArenaEncounterSyncPayload;
import com.plumejade.lensouls.jicanggui.network.BossVfxPayload;
import com.plumejade.lensouls.jicanggui.network.GrabSyncPayload;
import com.plumejade.lensouls.jicanggui.network.TelegraphZonePayload;
import com.plumejade.lensouls.jicanggui.registry.JicangguiEntities;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.util.HashSet;
import java.util.Set;

/**
 * 季沧癸客户端总入口：渲染器、GLSL 着色器、网络回调、Iris 兼容世界特效、定制 Boss 血条、全屏斩击闪线、投技与统一 BGM。
 */
public final class JicangguiClientEvents {

    /** 仅在单帧 {@code RenderGuiEvent.Post} 派发瞬间临时隐藏第三方后置 HUD（如 Jade），绝不持久修改玩家 F1 配置。 */
    private static boolean transientPostHideGuiActive = false;
    private static boolean savedHideGuiBeforePost = false;

    private JicangguiClientEvents() {
    }

    public static void init(IEventBus modEventBus) {
        // 注入客户端网络包处理器（保持服务端代码零 client 依赖）
        BossVfxPayload.clientHandler = ClientVfxDispatcher::handleVfx;
        TelegraphZonePayload.clientHandler = ClientVfxDispatcher::handleTelegraph;
        GrabSyncPayload.clientHandler = ClientGrabState::handleSync;
        ArenaAnchorSyncPayload.clientHandler = FiveFingerArenaAtmosphere::handleAnchorSync;
        ArenaEncounterSyncPayload.clientHandler = ArenaCutsceneClient::handleSync;
        DawnCoreEntity.clientAuraTickHandler = DawnCoreAuraRenderer::onCoreClientTick;
        TwilightDawnSavedData.clientDawnRestoredSupplier = ArenaCutsceneClient::isDawnRestored;
        TwilightDawnSavedData.clientCutsceneSunriseActiveSupplier = ArenaCutsceneClient::isCutsceneSunriseActive;
        TwilightDawnSavedData.clientCutsceneSunriseTimeOfDaySupplier = ArenaCutsceneClient::getClientCutsceneSunriseTimeOfDay;
        FireProjectileEntity.clientTrailFinishHandler = JicangguiWorldVfx::finishProjectileTrail;

        modEventBus.addListener(JicangguiClientEvents::onClientSetup);
        modEventBus.addListener(JicangguiClientEvents::registerRenderers);
        modEventBus.addListener(JicangguiClientEvents::registerShaders);
        NeoForge.EVENT_BUS.register(JicangguiClientEvents.class);
    }

    private static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(ArenaActorStencilFade::enableMainStencil);
    }

    private static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(JicangguiEntities.JICANGGUI.get(), JicangguiRenderer::new);
        event.registerEntityRenderer(JicangguiEntities.ICE_SPIKE.get(), JicangguiAuxRenderers.IceSpikeRenderer::new);
        event.registerEntityRenderer(JicangguiEntities.FIRE_PROJECTILE.get(), JicangguiAuxRenderers.FireProjectileRenderer::new);
        event.registerEntityRenderer(JicangguiEntities.FAKE_DEBRIS.get(), JicangguiAuxRenderers.DebrisRenderer::new);
        event.registerEntityRenderer(JicangguiEntities.DELAYED_HAZARD.get(), JicangguiAuxRenderers.NoopRenderer::new);
        event.registerEntityRenderer(JicangguiEntities.DAWN_CORE.get(), DawnCoreRenderer::new);
    }

    private static void registerShaders(RegisterShadersEvent event) {
        JicangguiShaders.register(event);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        ClientGrabState.onClientTick();
        ArenaCutsceneClient.onClientTick();
        JicangguiBgmHandler.tick();
        FiveFingerArenaAtmosphere.onClientTick();
        DawnCoreInteractHint.tick();

        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && JicangguiWorldVfx.hasSwordTrails() && mc.level.getGameTime() % 20L == 0L) {
            Set<Integer> alive = new HashSet<>();
            for (var e : mc.level.entitiesForRendering()) {
                if (e instanceof JicangguiEntity && e.isAlive()) alive.add(e.getId());
            }
            JicangguiWorldVfx.pruneTrails(alive);
        }
    }

    @SubscribeEvent
    public static void onMovementInput(MovementInputUpdateEvent event) {
        ClientGrabState.onMovementInput(event);
        ArenaCutsceneClient.onMovementInput(event);
    }

    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        ClientGrabState.onCameraAngles(event);
        float[] shake = ClientVfxDispatcher.sampleCameraShakeOffsets();
        if (shake != null) {
            event.setYaw(event.getYaw() + shake[0]);
            event.setPitch(event.getPitch() + shake[1]);
            event.setRoll(event.getRoll() + shake[2]);
        }
    }

    @SubscribeEvent
    public static void onBossBar(CustomizeGuiOverlayEvent.BossEventProgress event) {
        JicangguiBossBarOverlay.onBossEventProgress(event);
    }

    /**
     * 光影模式下于 {@code AFTER_PARTICLES} 阶段提前将火球尾迹绘入 Iris {@code gbuffers_beaconbeam} 发光层，
     * 其余世界 GLSL 刀光、月牙波、几何预警阵与骨骼残影于 {@code AFTER_LEVEL} 绘制。
     */
    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        // 五指悬庭演出收尾主角模板点阵准备（AFTER_SKY 写入 / AFTER_LEVEL 清理，仅淡出期生效）
        ArenaActorStencilFade.onRenderLevelStage(event);
        // 五指悬庭靠近淡入动态天空（AFTER_LEVEL / Fabulous AFTER_SKY，Iris/Sodium/原版全兼容）
        FiveFingerArenaSky.onRenderLevelStage(event);
        // 五指悬庭单向极高渐隐结界 + 朝之核着色器流光环绕（AFTER_LEVEL，Iris/Sodium/原版全兼容）
        ArenaBarrierRenderer.onRenderLevelStage(event);
        DawnCoreAuraRenderer.onRenderLevelStage(event);

        RenderLevelStageEvent.Stage stage = event.getStage();
        if (stage == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            if (!IrisCompat.isShadersActive() || !JicangguiWorldVfx.wantsProjectileTrailRender()) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;
            if (io.github.mortuusars.exposure.client.capture.task.BackgroundScreenshotCaptureTask.isCapturing()) return;

            RenderSystem.backupProjectionMatrix();
            RenderSystem.setProjectionMatrix(
                    new Matrix4f(event.getProjectionMatrix()),
                    com.mojang.blaze3d.vertex.VertexSorting.DISTANCE_TO_ORIGIN);
            var mv = RenderSystem.getModelViewStack();
            mv.pushMatrix();
            mv.set(event.getModelViewMatrix());
            RenderSystem.applyModelViewMatrix();

            JicangguiWorldVfx.renderProjectileTrailsEmissive(event.getCamera().getPosition());

            mv.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
            return;
        }
        if (stage != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (!JicangguiWorldVfx.wantsRender()) return;
        if (io.github.mortuusars.exposure.client.capture.task.BackgroundScreenshotCaptureTask.isCapturing()) return;

        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(
                new Matrix4f(event.getProjectionMatrix()),
                com.mojang.blaze3d.vertex.VertexSorting.DISTANCE_TO_ORIGIN);
        var mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.set(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();

        JicangguiWorldVfx.renderAll(event.getCamera().getPosition(),
                event.getPartialTick().getGameTimeDeltaPartialTick(false));

        mv.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.restoreProjectionMatrix();
    }

    /**
     * 五指悬庭演出期间分层隐藏 HUD（白名单仅放行左下角聊天框）：
     * 取消除 {@link VanillaGuiLayers#CHAT} 外的所有原版与第三方 {@code GuiLayer}，
     * 避免血条、快捷栏、准星、小地图、状态图标、Boss 血条与动作栏遮挡电影画面，且不改动玩家真实 F1 配置。
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRenderGuiLayerPre(RenderGuiLayerEvent.Pre event) {
        if (!ArenaCutsceneClient.isCutsceneActive()) return;
        if (!VanillaGuiLayers.CHAT.equals(event.getName())) {
            event.setCanceled(true);
        }
    }

    /**
     * 演出期间在 {@code RenderGuiEvent.Post} 派发首尾瞬间临时置位 {@code options.hideGui}，
     * 统一屏蔽监听 {@code RenderGuiEvent.Post} 且不走 {@code GuiLayer} 的第三方 HUD（如 Jade 等），
     * 同帧末立即复原（并在帧结束 Mixin 兜底复原），绝不污染玩家真实的 F1 隐藏设置。
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRenderGuiPostBegin(RenderGuiEvent.Post event) {
        if (!ArenaCutsceneClient.isCutsceneActive()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.options == null || transientPostHideGuiActive) return;
        savedHideGuiBeforePost = mc.options.hideGui;
        mc.options.hideGui = true;
        transientPostHideGuiActive = true;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderGuiPostEnd(RenderGuiEvent.Post event) {
        ensureTransientHideGuiRestored();
    }

    /** 兜底复位：确保单帧临时置位的 {@code hideGui} 在任何异常或退出路径下都立即归还。 */
    public static void ensureTransientHideGuiRestored() {
        if (!transientPostHideGuiActive) return;
        transientPostHideGuiActive = false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.options != null) {
            mc.options.hideGui = savedHideGuiBeforePost;
        }
    }

    /** 《断首处决》/《终极奥义》倾斜白红高能斩击闪线（已移除黑屏压暗）。 */
    @SubscribeEvent
    public static void onRenderGuiPost(RenderGuiEvent.Post event) {
        if (ArenaCutsceneClient.isCutsceneActive()) return;
        float p = ClientVfxDispatcher.getScreenCutProgress();
        if (p < 0.0F) return;

        Minecraft mc = Minecraft.getInstance();
        GuiGraphics g = event.getGuiGraphics();
        int w = mc.getWindow().getGuiScaledWidth();
        int h = mc.getWindow().getGuiScaledHeight();

        // 斜穿全屏的双层高能斩击线（外红/橙辉光 + 内纯白锐刃）
        float lineAlpha = (1.0F - p) * 0.90F;
        float thick = Math.max(1.5F, (1.0F - p) * 18.0F);
        int c = ClientVfxDispatcher.getScreenCutColor();
        float cr = ((c >> 16) & 0xFF) / 255.0F;
        float cg = ((c >> 8) & 0xFF) / 255.0F;
        float cb = (c & 0xFF) / 255.0F;

        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Matrix4f mat = g.pose().last().pose();
        drawDiagSlash(mat, 0.0F, h * 0.78F, w, h * 0.22F, thick * 1.9F, cr, cg, cb, lineAlpha * 0.75F);
        drawDiagSlash(mat, 0.0F, h * 0.78F, w, h * 0.22F, thick * 0.55F, 1.0F, 0.98F, 0.95F, lineAlpha);

        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    private static void drawDiagSlash(Matrix4f mat, float x0, float y0, float x1, float y1,
                                      float halfW, float r, float g, float b, float a) {
        float dx = x1 - x0, dy = y1 - y0;
        float len = (float) Math.hypot(dx, dy);
        if (len < 1.0F) return;
        float nx = -dy / len * halfW;
        float ny = dx / len * halfW;
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        buf.addVertex(mat, x0 - nx, y0 - ny, 0).setColor(r, g, b, a);
        buf.addVertex(mat, x1 - nx, y1 - ny, 0).setColor(r, g, b, a);
        buf.addVertex(mat, x1 + nx, y1 + ny, 0).setColor(r, g, b, a);
        buf.addVertex(mat, x0 - nx, y0 - ny, 0).setColor(r, g, b, a);
        buf.addVertex(mat, x1 + nx, y1 + ny, 0).setColor(r, g, b, a);
        buf.addVertex(mat, x0 + nx, y0 + ny, 0).setColor(r, g, b, a);
        MeshData mesh = buf.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
    }

    public static void reset() {
        ensureTransientHideGuiRestored();
        ClientVfxDispatcher.reset();
        ClientGrabState.reset();
        JicangguiBgmHandler.stop();
        FiveFingerArenaAtmosphere.reset();
        ArenaCutsceneClient.reset();
        DawnCoreInteractHint.reset();
        JicangguiBossBarOverlay.reset();
    }
}

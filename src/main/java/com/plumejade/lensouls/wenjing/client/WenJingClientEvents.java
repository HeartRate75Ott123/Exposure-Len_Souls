package com.plumejade.lensouls.wenjing.client;

import com.plumejade.lensouls.integration.IrisCompat;
import com.mojang.blaze3d.systems.RenderSystem;
import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.wenjing.client.hud.WenJingBossBarOverlay;
import com.plumejade.lensouls.wenjing.client.renderer.WenJingDroneRenderer;
import com.plumejade.lensouls.wenjing.client.renderer.WenJingRenderer;
import com.plumejade.lensouls.wenjing.client.renderer.WenJingSubRenderers;
import com.plumejade.lensouls.wenjing.client.shader.WenJingShaders;
import com.plumejade.lensouls.wenjing.client.sound.WenJingBgmHandler;
import com.plumejade.lensouls.wenjing.client.vfx.WenJingAfterimageManager;
import com.plumejade.lensouls.wenjing.client.vfx.WenJingPhotonBridge;
import com.plumejade.lensouls.wenjing.client.vfx.WenJingWorldVfx;
import com.plumejade.lensouls.wenjing.entity.WenJingEntity;
import com.plumejade.lensouls.wenjing.network.WenJingVfxKind;
import com.plumejade.lensouls.wenjing.network.WenJingVfxPayload;
import com.plumejade.lensouls.wenjing.registry.WenJingEntities;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;

/**
 * 文镜客户端总入口：6 套 3A GLSL 着色器注册、188×32 定制 Boss 血条、渲染器注册、S2C 特效/音效回调与 Iris 兼容 AFTER_LEVEL 世界渲染。
 */
public final class WenJingClientEvents {

    private WenJingClientEvents() {
    }

    public static void init(IEventBus modEventBus) {
        WenJingVfxPayload.clientHandler = WenJingClientEvents::handleVfx;
        com.plumejade.lensouls.wenjing.mirage.client.MirageClient.init(modEventBus);
        modEventBus.addListener(WenJingClientEvents::registerRenderers);
        modEventBus.addListener(WenJingClientEvents::registerShaders);
        NeoForge.EVENT_BUS.register(WenJingClientEvents.class);
    }

    public static void reset() {
        WenJingWorldVfx.clear();
        WenJingBossBarOverlay.reset();
        WenJingBgmHandler.stop();
        com.plumejade.lensouls.wenjing.mirage.client.MirageClient.clear();
    }

    private static void registerShaders(RegisterShadersEvent event) {
        WenJingShaders.register(event);
    }

    private static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(WenJingEntities.WEN_JING.get(), WenJingRenderer::new);
        event.registerEntityRenderer(WenJingEntities.PHANTOM_WOLF.get(), WenJingSubRenderers.PhantomWolfRenderer::new);
        event.registerEntityRenderer(WenJingEntities.DRONE.get(), WenJingDroneRenderer::new);
        event.registerEntityRenderer(WenJingEntities.BOLT.get(), WenJingSubRenderers.NoopRenderer::new);
        event.registerEntityRenderer(WenJingEntities.BARRAGE.get(), WenJingSubRenderers.NoopRenderer::new);
        event.registerEntityRenderer(WenJingEntities.HAZARD.get(), WenJingSubRenderers.NoopRenderer::new);
    }

    private static void handleVfx(WenJingVfxPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;

        WenJingVfxKind kind = payload.kind();
        if (kind == WenJingVfxKind.CLIENT_SOUND) {
            String path = WenJingEntity.soundPathByIndex(payload.extraInt());
            SoundEvent se = BuiltInRegistries.SOUND_EVENT.get(ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, path));
            if (se != null) {
                float pitch = payload.scale() > 0.05F ? payload.scale() : 1.0F;
                float vol = payload.color() > 0 ? (payload.color() / 1000.0F) : 1.15F;
                level.playLocalSound(payload.pos().x, payload.pos().y, payload.pos().z,
                        se, SoundSource.HOSTILE, vol, pitch, false);
            }
            return;
        }
        if (kind == WenJingVfxKind.BONE_AFTERIMAGE) {
            WenJingAfterimageManager.queueCapture(payload.extraInt(), payload.color(), payload.durationTicks());
            return;
        }
        WenJingWorldVfx.addTransient(payload);
        WenJingPhotonBridge.play(level, payload.pos(), kind, payload.scale(), payload.color());
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (!com.plumejade.lensouls.wenjing.mirage.client.MirageClient.tick()) WenJingBgmHandler.tick();
    }

    @SubscribeEvent
    public static void onBossBarRender(CustomizeGuiOverlayEvent.BossEventProgress event) {
        WenJingBossBarOverlay.onBossEventProgress(event);
    }

    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        float[] shake = WenJingWorldVfx.sampleCameraShake();
        if (shake != null) {
            event.setYaw(event.getYaw() + shake[0]);
            event.setPitch(event.getPitch() + shake[1]);
            event.setRoll(event.getRoll() + shake[2]);
        }
    }

    /**
     * 设为 {@link EventPriority#LOW}，确保在 {@code TimeFreezeSky} / {@code FiveFingerArenaSky}（默认 NORMAL 优先级）
     * 绘制完着色器天空之后再合成世界特效与淡出无人机，彻底杜绝半透明无人机影响天空或被天空反吞。
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        if (IrisCompat.isRenderingShadowPass()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            WenJingWorldVfx.discardFrameSubmissions();
            return;
        }
        if (io.github.mortuusars.exposure.client.capture.task.BackgroundScreenshotCaptureTask.isCapturing()) {
            WenJingWorldVfx.discardFrameSubmissions();
            return;
        }
        var candidates = com.plumejade.lensouls.client.fx.FrameEntitiesIndex.world(mc.level, event).wenJing();
        if (!WenJingWorldVfx.wantsRender(candidates)) return;

        mc.getMainRenderTarget().bindWrite(true);
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(
                new Matrix4f(event.getProjectionMatrix()),
                com.mojang.blaze3d.vertex.VertexSorting.DISTANCE_TO_ORIGIN);
        var mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.set(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();

        WenJingWorldVfx.renderAll(mc.level, event.getCamera().getPosition(),
                event.getPartialTick().getGameTimeDeltaPartialTick(true), candidates);

        mv.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.restoreProjectionMatrix();
    }
}

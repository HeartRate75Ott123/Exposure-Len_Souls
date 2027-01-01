package com.plumejade.lensouls.negative.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.client.fx.FxRenderScope;
import com.plumejade.lensouls.integration.IrisCompat;
import com.plumejade.lensouls.negative.DarkforceDimension;
import com.plumejade.lensouls.negative.DarkforceScene;
import com.plumejade.lensouls.negative.entity.MisterNegativeEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.io.IOException;

/** One static batch for the entire dimension. All motion is in the vertex shader. */
public final class DarkforceRenderer {
    private static final Vec3 ORIGIN = new Vec3(.5, DarkforceDimension.FLOOR_Y, .5);
    private static final Matrix4f view = new Matrix4f();
    private static ShaderInstance shader;
    private static VertexBuffer mesh;
    private static DarkforceScene scene = DarkforceScene.EMPTY;

    private DarkforceRenderer() {}

    public static void register(RegisterShadersEvent event) {
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "darkforce_scene"),
                    DefaultVertexFormat.POSITION_TEX_COLOR), loaded -> {
                releaseMesh();
                shader = loaded;
            });
        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException("darkforce_scene / " + GL11.glGetString(GL11.GL_RENDERER), e);
        }
    }

    public static void update(DarkforceScene snapshot) {
        scene = snapshot;
    }

    public static void reset() {
        scene = DarkforceScene.EMPTY;
        releaseMesh();
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ClientLevel level && DarkforceDimension.in(level)) reset();
    }

    private static void releaseMesh() {
        if (mesh == null) return;
        VertexBuffer old = mesh;
        mesh = null;
        if (RenderSystem.isOnRenderThread()) old.close();
        else RenderSystem.recordRenderCall(old::close);
    }

    private static VertexBuffer upload() {
        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        new DarkforceMesh((x,y,z,u,v,kind,id,light,seed) -> builder.addVertex(x,y,z)
                .setUv(u,v).setColor(kind,id,light,seed)).emit();
        VertexBuffer result = new VertexBuffer(VertexBuffer.Usage.STATIC);
        result.bind();
        try {
            result.upload(builder.buildOrThrow());
            return result;
        } catch (RuntimeException e) {
            result.close();
            throw e;
        } finally {
            VertexBuffer.unbind();
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void draw(RenderLevelStageEvent event) {
        boolean late = event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL;
        if (!late && event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || !DarkforceDimension.in(level) || shader == null
                || IrisCompat.isRenderingShadowPass() || late != IrisCompat.isShadersActive()) return;

        try (FxRenderScope ignored = new FxRenderScope()) {
            if (late) mc.getMainRenderTarget().bindWrite(true);
            RenderSystem.disableCull();
            RenderSystem.disableBlend();
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.depthMask(true);
            if (mesh == null) mesh = upload();
            Vec3 eye = event.getCamera().getPosition().subtract(ORIGIN);
            float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
            long now = level.getGameTime();
            shader.safeGetUniform("DfView").set(view.set(event.getProjectionMatrix()).mul(event.getModelViewMatrix()));
            shader.safeGetUniform("DfEye").set((float) eye.x, (float) eye.y, (float) eye.z);
            shader.safeGetUniform("DfTick").set(scene.progress(now, partial));
            shader.safeGetUniform("DfTime").set((float) ((now + (double) partial) / 20.0));
            shader.safeGetUniform("DfClosed").set(scene.locked() ? 1f : 0f);
            var shadow = shader.safeGetUniform("DfShadow");
            if (scene.actor() >= 0 && level.getEntity(scene.actor()) instanceof MisterNegativeEntity boss && !boss.isInvisible()) {
                Vec3 p = boss.getPosition(partial).subtract(ORIGIN);
                shadow.set((float) p.x, (float) p.z, (float) Math.clamp(1.0 - p.y / 3.0, 0.0, 1.0));
            } else {
                shadow.set(0f,0f,0f);
            }
            RenderSystem.setShader(() -> shader);
            mesh.bind();
            try {
                mesh.drawWithShader(event.getModelViewMatrix(), event.getProjectionMatrix(), shader);
            } finally {
                VertexBuffer.unbind();
            }
        }
    }
}

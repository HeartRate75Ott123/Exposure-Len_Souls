package com.plumejade.lensouls.finale.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.plumejade.lensouls.client.fx.FxRenderScope;
import com.plumejade.lensouls.finale.FinaleScene;
import com.plumejade.lensouls.integration.IrisCompat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.io.IOException;
import java.util.Random;

import static com.plumejade.lensouls.finale.FinaleScene.*;

/** All positions relative to (0,80,0). One opaque batch plus an optional preview actor. */
public final class FinaleRenderer {
    private static final String[] NAMES = {"heart_demon_scene","elder_sanctum_scene","beast_abyss_scene","finale_actor"};
    private static final ShaderInstance[] shaders = new ShaderInstance[NAMES.length];
    private static final Matrix4f view = new Matrix4f();
    private static final float[] WALL_DEPTHS = {0f,-.24f,-.45f,-1f};
    private static final Trail player = new Trail(), actor = new Trail();
    private static VertexBuffer stage;
    private static DynamicTexture noise;
    private static FinaleScene scene;

    private FinaleRenderer() {}

    public static void init(IEventBus bus) {
        bus.addListener(FinaleRenderer::register);
        NeoForge.EVENT_BUS.register(FinaleRenderer.class);
        FinaleScene.receiver = s -> scene = s;
    }

    private static void register(RegisterShadersEvent event) {
        release();
        for (int i=0;i<NAMES.length;i++) {
            int index = i;
            try {
                event.registerShader(new ShaderInstance(event.getResourceProvider(),id(NAMES[i]),
                        DefaultVertexFormat.POSITION_TEX_COLOR), s -> shaders[index] = s);
            } catch (IOException ex) {
                throw new IllegalStateException(NAMES[i],ex);
            }
        }
    }

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ClientLevel level && matches(level)) {
            scene = null;
            if (RenderSystem.isOnRenderThread()) release();
            else RenderSystem.recordRenderCall(FinaleRenderer::release);
        }
    }

    private static void release() {
        if (stage != null) stage.close();
        if (noise != null) noise.close();
        stage = null;
        noise = null;
        player.tick = actor.tick = Long.MIN_VALUE;
        StandIn.release();
    }

    private static void vertex(BufferBuilder b, float x, float y, float z, int kind) {
        b.addVertex(x,y,z).setUv(0,0).setColor(kind,0,0,255);
    }

    private static void upload() {
        // A deterministic, bilinearly filtered value lattice. No per-frame texture generation.
        NativeImage lattice = new NativeImage(256,256,false);
        Random rng = new Random(0x34cc192);
        for (int y=0;y<256;y++) for (int x=0;x<256;x++)
            lattice.setPixelRGBA(x,y,rng.nextInt() | 0xff000000);
        noise = new DynamicTexture(lattice);
        noise.setFilter(true,false);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int i=0;i<192;i++) {
            double a = i*Math.PI/96, end = (i+1)*Math.PI/96;
            float x = (float)Math.cos(a), z = (float)Math.sin(a);
            float u = (float)Math.cos(end), v = (float)Math.sin(end);
            vertex(b,0,0,0,1);
            vertex(b,x*.975f,0,z*.975f,1);
            vertex(b,u*.975f,0,v*.975f,1);
            vertex(b,0,0,0,1);
            vertex(b,x*.975f,0,z*.975f,1);
            vertex(b,x,0,z,1);
            vertex(b,u,0,v,1);
            vertex(b,u*.975f,0,v*.975f,1);
            // The undercut and facets stay below the collision surface.
            for (int band=1;band<WALL_DEPTHS.length;band++) {
                float top = WALL_DEPTHS[band-1], bottom = WALL_DEPTHS[band];
                vertex(b,x,top,z,2);
                vertex(b,u,top,v,2);
                vertex(b,u,bottom,v,2);
                vertex(b,x,bottom,z,2);
            }
        }
        // Cube projected at far depth. The camera can never reach the background.
        int[] order = {-1,-1, 1,-1, 1,1, -1,1};
        for (int side : new int[]{-1,1}) for (int axis=0;axis<3;axis++) {
            for (int k=0;k<8;k+=2) {
                int x=order[k], y=order[k+1];
                vertex(b,axis==0 ? side : x,axis==1 ? side : axis==0 ? x : y,axis==2 ? side : y,0);
            }
        }
        stage = upload(b);
    }

    static VertexBuffer upload(BufferBuilder b) {
        VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
        buffer.bind();
        try {
            buffer.upload(b.buildOrThrow());
            return buffer;
        } catch (RuntimeException ex) {
            buffer.close();
            throw ex;
        } finally { VertexBuffer.unbind(); }
    }

    static void draw(VertexBuffer mesh, ShaderInstance shader, RenderLevelStageEvent e) {
        RenderSystem.setShader(() -> shader);
        mesh.bind();
        try { mesh.drawWithShader(e.getModelViewMatrix(),e.getProjectionMatrix(),shader); }
        finally { VertexBuffer.unbind(); }
    }

    // Four ticks of lag. Cap ghost offset and drop it on teleport or a discontinuous game clock.
    private static final class Trail {
        private final Vec3[] samples = new Vec3[8];
        private final float[] facing = new float[8];
        private long tick = Long.MIN_VALUE;
        void set(ShaderInstance shader, String key, Vec3 position, float yaw, long now, float partial, boolean visible) {
            if (tick == Long.MIN_VALUE || now < tick || now-tick > 1 ||
                    position.distanceToSqr(samples[(int)tick&7]) > 4) {
                java.util.Arrays.fill(samples,position);
                java.util.Arrays.fill(facing,yaw);
            }
            samples[(int)now&7] = position;
            facing[(int)now&7] = yaw;
            tick = now;
            Vec3 delta = samples[(int)(now-4)&7].lerp(samples[(int)(now-3)&7],partial).subtract(position);
            Vec3 lag = position.add(delta.scale(Math.min(1,.35/Math.max(.001,delta.length()))));
            float angle = net.minecraft.util.Mth.rotLerp(partial,facing[(int)(now-4)&7],facing[(int)(now-3)&7]);
            shader.safeGetUniform(key).set((float)lag.x,(float)lag.z, visible ? 1f : 0f,(float)Math.toRadians(angle));
        }
    }

    @SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.HIGH)
    public static void render(RenderLevelStageEvent e) {
        boolean late = e.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL;
        if (!late && e.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel world = mc.level;
        if (!matches(world) || mc.player == null || IrisCompat.isRenderingShadowPass()
                || late != IrisCompat.isShadersActive()) return;
        boolean heart = world.dimension() == HEART;
        FinaleScene s = scene;
        if (s == null || s.heart() != heart) s = initial(heart);
        long now = world.getGameTime();
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        float elapsed = now-s.start()+partial;
        float collapse = s.collapse(now,partial);
        int index = heart ? 0 : collapse < .5f ? 1 : 2;
        ShaderInstance shader = shaders[index];
        if (shader == null) return;
        float phase = s.previous()+(s.phase()-s.previous())*ease(0,heart ? 62 : 54,elapsed);
        if (s.collapsing()) phase = index == 1 ? 3 : 4;
        Vec3 eye = e.getCamera().getPosition().subtract(0,Y,0);
        Vec3 pos = mc.player.getPosition(partial).subtract(0,Y,0);
        float time = (float)((now+ (double)partial)/20.0);
        try (FxRenderScope scope = new FxRenderScope()) {
            if (late) mc.getMainRenderTarget().bindWrite(true);
            RenderSystem.disableCull();
            RenderSystem.disableBlend();
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.depthMask(true);
            if (stage == null) upload();
            view.set(e.getProjectionMatrix()).mul(e.getModelViewMatrix());
            shader.safeGetUniform("FsView").set(view);
            shader.safeGetUniform("FsEye").set((float)eye.x,(float)eye.y,(float)eye.z);
            shader.safeGetUniform("FsStage").set(s.radius(collapse),s.north(collapse),phase,collapse);
            shader.safeGetUniform("FsTime").set(time);
            shader.safeGetUniform("FsActor").set(s.standIn() ? 1f : 0f);
            shader.setSampler("FsNoise",noise.getId());
            if (index == 2) {
                float a = Math.max(0,elapsed/20f);
                float lift = s.phase() != 5 ? 0 : s.previous() == 5 ? a :
                        a < 2.7f ? a*a/5.4f : a-1.35f;
                shader.safeGetUniform("FsLift").set(.075f*lift);
            }
            if (heart) {
                shader.safeGetUniform("FsTint").set(s.tint(now,partial));
                player.set(shader,"FsPlayer",pos,mc.player.yBodyRot,now,partial,!mc.player.isSpectator() && pos.y < 2);
                actor.set(shader,"FsGhost",StandIn.DEMON,0,now,partial,s.standIn());
            }
            // Large opaque paws can occlude most of the expensive sky. During the
            // sacrifice the translucent model must instead blend over the lit scene.
            boolean model = s.standIn() && shaders[3] != null;
            boolean fading = s.collapsing() && collapse < 1;
            if (model && !fading)
                StandIn.render(e,shaders[3],view,eye,s,collapse,phase,noise.getId(),time);
            draw(stage,shader,e);
            if (model && fading)
                StandIn.render(e,shaders[3],view,eye,s,collapse,phase,noise.getId(),time);
        }
    }
}

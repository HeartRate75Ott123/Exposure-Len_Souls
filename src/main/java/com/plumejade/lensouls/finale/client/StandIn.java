package com.plumejade.lensouls.finale.client;

import com.mojang.blaze3d.vertex.*;
import com.mojang.blaze3d.systems.RenderSystem;
import com.plumejade.lensouls.finale.FinaleScene;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.util.RenderUtil;

import static com.plumejade.lensouls.finale.FinaleScene.*;

/** Bake the existing bind poses once. No entity, animation controller, ticking or loot. */
final class StandIn {
    static final Vec3 DEMON = new Vec3(0,0,-4);
    private static final String[] NAMES = {"inner_demon","arcane_elder_p1","arcane_elder_p2",
            "arcane_elder_p3","arcane_beast_p4","arcane_beast_p5"};
    private static final VertexBuffer[] buffers = new VertexBuffer[NAMES.length];

    static void release() {
        for (int i=0;i<buffers.length;i++) {
            if (buffers[i] != null) buffers[i].close();
            buffers[i] = null;
        }
    }

    private static void emit(PoseStack pose, GeoBone bone, BufferBuilder out) {
        pose.pushPose();
        RenderUtil.prepMatrixForBone(pose,bone);
        for (var cube : bone.getCubes()) {
            pose.pushPose();
            RenderUtil.translateToPivotPoint(pose,cube);
            RenderUtil.rotateMatrixAroundCube(pose,cube);
            RenderUtil.translateAwayFromPivotPoint(pose,cube);
            for (var quad : cube.quads()) {
                if (quad == null) continue;
                Vector3f n = pose.last().normal().transform(new Vector3f(quad.normal())).normalize();
                for (var vertex : quad.vertices()) {
                    Vector3f v = vertex.position();
                    out.addVertex(pose.last().pose(),v.x,v.y,v.z).setUv(vertex.texU(),vertex.texV())
                            .setColor(.5f-.5f*n.x,.5f+.5f*n.y,.5f-.5f*n.z,1f);
                }
            }
            pose.popPose();
        }
        for (GeoBone child : bone.getChildBones()) emit(pose,child,out);
        pose.popPose();
    }

    static void render(RenderLevelStageEvent e, ShaderInstance shader, Matrix4f view, Vec3 eye,
                       FinaleScene scene, float collapse, float phase, int noise, float time) {
        int i = scene.heart() ? 0 : Math.round(phase);
        float reveal = 1;
        if (scene.collapsing()) {
            i = collapse < .5f ? 3 : 4;
            reveal = i == 3 ? 1-ease(0,.23f,collapse) : ease(.72f,1,collapse);
            if (reveal <= 0) return;
        }
        String name = NAMES[i];
        if (buffers[i] == null) {
            var baked = GeckoLibCache.getBakedModels().get(id("geo/entity/"+name+".geo.json"));
            if (baked == null) return;
            BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
            PoseStack pose = new PoseStack();
            for (var bone : baked.topLevelBones()) emit(pose,bone,b);
            buffers[i] = FinaleRenderer.upload(b);
        }
        var textures = Minecraft.getInstance().getTextureManager();
        String path = "textures/entity/"+name;
        shader.setSampler("FaSkin",textures.getTexture(id(path+".png")).getId());
        shader.setSampler("FaLight",textures.getTexture(id(path+"_emissive.png")).getId());
        shader.setSampler("FaAir",noise);
        shader.safeGetUniform("FaClock").set(time,phase);
        shader.safeGetUniform("FaView").set(view);
        shader.safeGetUniform("FaEye").set((float)eye.x,(float)eye.y,(float)eye.z);
        // At 4x, palms at (+/-13,.25,-14.25) and P5 singularity at (0,7.5,-14.25).
        shader.safeGetUniform("FaPose").set(i==0 ? .93f : i<4 ? .95f : 4f,
                i==0 ? (float)DEMON.z : i<4 ? 0f : -19f, i, reveal);
        shader.safeGetUniform("FaRed").set(scene.red() ? 1f : 0f);
        if (reveal < 1) {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
        }
        FinaleRenderer.draw(buffers[i],shader,e);
    }
}

package com.plumejade.lensouls.training.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.client.fx.FxRenderScope;
import com.plumejade.lensouls.integration.IrisCompat;
import com.plumejade.lensouls.training.TrainingDimension;
import com.plumejade.lensouls.wenjing.mirage.client.MirageArt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;

/** 白雾测绘场。由实际相机矩阵还原视线，轨道坐标先以双精度相减。 */
@OnlyIn(Dist.CLIENT)
public final class TrainingArenaRenderer {
    private static ShaderInstance arenaShader;

    private TrainingArenaRenderer() {}

    public static void registerShaders(RegisterShadersEvent event) {
        arenaShader = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "training_arena"),
                    DefaultVertexFormat.POSITION), shader -> arenaShader = shader);
        } catch (Exception e) {
            LenSouls.LOGGER.error("[TrainingArena] 测绘场加载失败，改用简化地坪", e);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRenderLevel(RenderLevelStageEvent event) {
        boolean late = event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL;
        if (!late && event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !TrainingDimension.in(mc.level)
                || IrisCompat.isRenderingShadowPass() || late != IrisCompat.isShadersActive()) return;

        Vec3 center = new Vec3(TrainingDimension.laneCenterX(mc.player.getUUID()), TrainingDimension.FLOOR_Y, 0.5);
        Vec3 eye = event.getCamera().getPosition().subtract(center);
        try (FxRenderScope ignored = new FxRenderScope()) {
            // Iris 在主世界渲染结束才合成颜色。只填充远平面仍可见的像素。
            if (late) mc.getMainRenderTarget().bindWrite(true);
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.disableBlend();
            if (late) {
                RenderSystem.enableDepthTest();
                RenderSystem.depthFunc(GL11.GL_LEQUAL);
            } else {
                RenderSystem.disableDepthTest();
            }
            float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
            double seconds = (mc.level.getGameTime() + (double) partial) / 20.0;
            var targets = new ArrayList<LivingEntity>(1);
            for (Entity e : mc.level.entitiesForRendering()) {
                if (e instanceof LivingEntity target && isDummy(target, center.x)) targets.add(target);
            }
            if (arenaShader == null) drawFallback(event, eye);
            else drawArena(event, eye, center, targets.isEmpty() ? null : targets.getFirst(), partial, seconds);
            if (targets.isEmpty()) return;

            RenderSystem.backupProjectionMatrix();
            var mv = RenderSystem.getModelViewStack();
            mv.pushMatrix();
            try {
                mv.set(event.getModelViewMatrix());
                RenderSystem.applyModelViewMatrix();
                RenderSystem.setProjectionMatrix(new Matrix4f(event.getProjectionMatrix()), VertexSorting.DISTANCE_TO_ORIGIN);
                RenderSystem.enableDepthTest();
                RenderSystem.depthFunc(GL11.GL_LEQUAL);
                RenderSystem.depthMask(true);
                RenderSystem.enableCull();
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShaderColor(1, 1, 1, 1);
                for (LivingEntity target : targets) {
                    drawTarget(target, event.getCamera().getPosition(), partial, seconds);
                }
            } finally {
                mv.popMatrix();
                RenderSystem.applyModelViewMatrix();
                RenderSystem.restoreProjectionMatrix();
            }
        }
    }

    // 自定义名称是服务端已经同步的翻译键。持久化 NBT 不会自动同步给客户端。
    private static boolean isDummy(LivingEntity target, double centerX) {
        if (target.getType() != EntityType.ZOMBIE && target.getType() != EntityType.IRON_GOLEM) return false;
        var name = target.getCustomName();
        return name != null && name.getContents() instanceof TranslatableContents key
                && key.getKey().equals("entity.lensouls.training_dummy") && !target.isInvisible()
                && target.distanceToSqr(centerX, TrainingDimension.FLOOR_Y, 0.5) < 48.0 * 48.0;
    }

    @SubscribeEvent
    public static void hideOriginal(RenderLivingEvent.Pre<?, ?> event) {
        var target = event.getEntity();
        var mc = Minecraft.getInstance();
        if (mc.player == null || target.level() != mc.level || !TrainingDimension.in(mc.level)) return;
        if (isDummy(target, TrainingDimension.laneCenterX(mc.player.getUUID()))) event.setCanceled(true);
    }

    private static void drawTarget(LivingEntity target, Vec3 camera, float partial, double seconds) {
        float yaw = Mth.rotLerp(partial, target.yBodyRotO, target.yBodyRot);
        float head = Mth.rotLerp(partial, target.yHeadRotO, target.yHeadRot);
        float stride = Mth.cos(target.walkAnimation.position(partial) * 0.6662f)
                * Math.min(0.62f, target.walkAnimation.speed(partial));
        float swing = 1.32f * Mth.sin(target.getAttackAnim(partial) * Mth.PI);
        if (target instanceof IronGolem golem && golem.getAttackAnimationTick() > 0) {
            swing = 1.65f * Mth.sin((golem.getAttackAnimationTick() - partial) * Mth.PI / 10f);
        }
        float hit = Mth.clamp((target.hurtTime - partial) / 10f, 0f, 1f);
        Matrix4f body = new Matrix4f().rotateY(Mth.PI - yaw * Mth.DEG_TO_RAD)
                .rotateX(-0.09f * hit).scale(target.getBbHeight() * 0.5f);
        MirageArt.drawInkFigure(camera.subtract(target.getPosition(partial)), seconds, body,
                FastColor.ARGB32.lerp(hit, 0x132f53, 0x973c52), Mth.wrapDegrees(yaw - head) * Mth.DEG_TO_RAD,
                -target.getViewXRot(partial) * Mth.DEG_TO_RAD, stride, swing);
    }

    private static void drawArena(RenderLevelStageEvent event, Vec3 eye, Vec3 center,
                                  LivingEntity target, float partial, double seconds) {
        ShaderInstance shader = arenaShader;
        Matrix4f inverse = new Matrix4f(event.getProjectionMatrix()).mul(event.getModelViewMatrix()).invert();
        shader.safeGetUniform("TgInverseViewProjection").set(inverse);
        shader.safeGetUniform("TgEye").set((float) eye.x, (float) eye.y, (float) eye.z);
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            Vec3 pp = mc.player.getPosition(partial).subtract(center);
            shader.safeGetUniform("TgPlayer").set((float) pp.x, (float) pp.z);
        } else {
            shader.safeGetUniform("TgPlayer").set(0f, 0f);
        }
        shader.safeGetUniform("TgRadius").set(TrainingDimension.ARENA_RADIUS);
        shader.safeGetUniform("TgTime").set((float) seconds);
        var shadow = shader.safeGetUniform("TgShadow");
        if (target != null) {
            Vec3 p = target.getPosition(partial).subtract(center);
            shadow.set((float) p.x, (float) p.z, target.getBbWidth(), (float) Math.max(0.0, 1.0 - p.y / 3.0));
        } else {
            shadow.set(0f, 0f, 1f, 0f);
        }
        RenderSystem.setShader(() -> shader);
        BufferBuilder quad = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        quad.addVertex(-1, -1, 0);
        quad.addVertex( 1, -1, 0);
        quad.addVertex( 1,  1, 0);
        quad.addVertex(-1,  1, 0);
        BufferUploader.drawWithShader(quad.buildOrThrow());
    }

    private static void drawFallback(RenderLevelStageEvent event, Vec3 eye) {
        RenderSystem.backupProjectionMatrix();
        var mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        try {
            mv.set(event.getModelViewMatrix());
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(new Matrix4f(event.getProjectionMatrix()), VertexSorting.DISTANCE_TO_ORIGIN);
            RenderSystem.setShaderColor(1, 1, 1, 1);
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            Matrix4f pose = new Matrix4f().translation((float) -eye.x, (float) -eye.y, (float) -eye.z);
            float r = TrainingDimension.ARENA_RADIUS;
            b.addVertex(pose,-2*r,0,-2*r).setColor(0xffdbe0ea);
            b.addVertex(pose,-2*r,0, 2*r).setColor(0xffbbc6d9);
            b.addVertex(pose, 2*r,0, 2*r).setColor(0xffb4bfd2);
            b.addVertex(pose, 2*r,0,-2*r).setColor(0xffd1d9e6);
            for (float radius : new float[]{3.49f, 6.88f, r - 0.72f}) {
                for (int i = 0; i < 96; i++) {
                    double a = i * Math.PI / 48, next = (i + 1) * Math.PI / 48;
                    mark(b, pose, a, radius);
                    mark(b, pose, a, radius + 0.12f);
                    mark(b, pose, next, radius + 0.12f);
                    mark(b, pose, next, radius);
                }
            }
            BufferUploader.drawWithShader(b.buildOrThrow());
        } finally {
            mv.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
        }
    }

    private static void mark(BufferBuilder b, Matrix4f pose, double angle, float radius) {
        b.addVertex(pose,(float) Math.cos(angle)*radius,0.01f,(float) Math.sin(angle)*radius).setColor(0xff294da0);
    }
}

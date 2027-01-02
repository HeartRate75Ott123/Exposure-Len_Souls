package com.plumejade.lensouls.client.fx;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 屏幕后处理特效管理器（纯客户端）。
 * <p>
 * 持有若干条 {@link ScreenFxEffect} 实例，每帧把它们叠加成一个状态，
 * 在 {@code AFTER_LEVEL}（Iris 合成之后、原版清深度之前）跑一次全屏 pass：
 * <ol>
 *   <li>把主帧缓冲颜色 blit 到常驻 {@link TextureTarget}（避免自采样 UB）；</li>
 *   <li>绑定主帧缓冲，用 {@code screen_fx} 着色器按状态重采样（拉伸/色散/速度线/闪白/染色/涟漪）；</li>
 *   <li>没有活动特效时一次都不画（零开销）。</li>
 * </ol>
 * 同一位置也是冻结天穹用的位置，Iris 下已验证不会被 shaderpack 抢回 gbuffer。
 */
@OnlyIn(Dist.CLIENT)
public final class ScreenFxManager {

    /** 屏幕特效着色器（RegisterShadersEvent 注册）。 */
    public static ShaderInstance shader;

    private static final List<ScreenFxEffect> EFFECTS = new ArrayList<>();

    private static RenderTarget colorCopy;
    private static RenderTarget recallCopy;
    private static TemporalRecallScreenFx recallOwner;
    private static com.mojang.blaze3d.shaders.Uniform uHistory, uShutter;
    private static long lastNanos;
    private static float time;
    /** 本次会话里是否已经打过"pass 生效"的诊断日志（只打一次，避免刷屏） */
    private static boolean loggedPass;
    /** 本帧是否已经画过（同一帧只画一次；每帧由 {@link #beginFrame()} 清零） */
    private static boolean drawnThisFrame;

    private ScreenFxManager() {
    }

    public static void push(ScreenFxEffect effect) {
        if (effect != null) EFFECTS.add(effect);
    }

    private static final State FRAME_STATE = new State();
    private static ShaderInstance cachedUniformShader;
    private static com.mojang.blaze3d.shaders.Uniform uScreenSize, uTime, uWarp, uWarpCenter, uChroma, uStreak,
            uShard, uShardPhase, uShardRestore, uPrism, uRgb, uBlurH, uViewfinder, uViewfinderOpen,
            uFlash, uFlashColor, uTint, uRipple, uRippleColor, uMask, uMaskEdge, uMaskSoft,
            uMaskAlpha, uMaskRadius, uMaskCenter, uNauseaWarp, uGlitch, uFadeBlur, uPlasma, uParryDistort, uParryCenter;

    public static void clear() {
        EFFECTS.clear();
        RenderTarget previous = recallCopy;
        recallOwner = null;
        recallCopy = null;
        if (previous != null) {
            if (RenderSystem.isOnRenderThread()) previous.destroyBuffers();
            else RenderSystem.recordRenderCall(previous::destroyBuffers);
        }
        RenderTarget target = colorCopy;
        colorCopy = null;
        if (target != null) {
            if (RenderSystem.isOnRenderThread()) {
                target.destroyBuffers();
            } else {
                RenderSystem.recordRenderCall(target::destroyBuffers);
            }
        }
        cachedUniformShader = null;
        lastNanos = 0L;
        loggedPass = false;
        drawnThisFrame = false;
    }

    /**
     * 每帧开头调一次（`GameRenderer.render` 的 HEAD）。
     * <p>
     * 同一帧内 {@code GameRenderer.renderLevel} 可能被调用多次（Exposure 抓帧、其它渲染通道），
     * 后处理只能画一次。以前这里用 {@code System.nanoTime()} 的 5ms 窗口去重 ——
     * 那是<b>按墙钟猜帧</b>：帧间隔本来就短（高刷/掉帧）时，<b>真帧</b>会被误判成"同帧"
     * 而整帧跳过，实机表现就是特效"几帧消失、几帧出现"的频闪。现在改成精确的帧标志。
     */
    public static void beginFrame() {
        drawnThisFrame = false;
    }

    public static boolean isIdle() {
        return EFFECTS.isEmpty();
    }

    /**
     * 只负责"取矩阵"：{@code AFTER_LEVEL} 是唯一拿得到本帧投影/视图矩阵与相机位置的地方，
     * 世界坐标 → 屏幕坐标的投影器在这里更新（{@link SoulSeverScreenFx} 用）。
     * <p>
     * <b>绘制不在这个阶段</b>：见 {@link #renderFrame()}。
     */
    @SubscribeEvent
    public static void onCaptureProjector(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL
                || com.plumejade.lensouls.integration.IrisCompat.isRenderingShadowPass()) return;
        ScreenProjector.update(event.getProjectionMatrix(), event.getModelViewMatrix(),
                event.getCamera().getPosition());
    }

    /**
     * 每帧推进 + 绘制。<b>必须晚于第一人称手部渲染</b>。
     * <p>
     * 原来挂在 {@code RenderLevelStageEvent.AFTER_LEVEL}（{@code LevelRenderer.renderLevel} 末尾），
     * 而 {@code GameRenderer.renderLevel} 在它之后才清深度、画手持物 —— 结果就是
     * <b>镜面炸碎只盖住了世界，手里的相机/手还是完整的</b>（用户实测："没有叠加在最上层"）。
     * 现在由 {@code GameRendererFrameEndMixin} 在 {@code GameRenderer.renderLevel} 的 RETURN 调用，
     * 即"世界 + 手部都画完之后、HUD 之前"，整屏后处理才真正覆盖一切世界层内容。
     */
    public static void renderFrame() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.screen != null) return;

        // ① 拍照抓帧会**额外**调一次 renderLevel（Exposure 的 BackgroundScreenshotCaptureTask，
        //    那时绑的是抓帧 FBO 而不是主目标）——这条路上绝不能画，否则会画到屏幕上/画进照片里。
        if (!RenderSystem.isOnRenderThread()) return;
        if (io.github.mortuusars.exposure.client.capture.task.BackgroundScreenshotCaptureTask.isCapturing()) return;

        // ② 同一帧里被调用多次只画一次。判据是"帧标志"而不是墙钟（见 beginFrame 的注释）：
        //    墙钟 5ms 去重会在高刷/掉帧时把真帧当成同帧跳过 → 特效频闪。
        if (drawnThisFrame || com.plumejade.lensouls.integration.IrisCompat.isRenderingShadowPass()) return;
        drawnThisFrame = true;

        long now = System.nanoTime();

        float dt = lastNanos == 0L ? 0.0F : Math.min((now - lastNanos) / 1.0E9F, 0.1F);
        lastNanos = now;
        time += dt;

        if (EFFECTS.isEmpty()) return;

        FRAME_STATE.reset();
        State state = FRAME_STATE;
        Iterator<ScreenFxEffect> it = EFFECTS.iterator();
        while (it.hasNext()) {
            ScreenFxEffect effect = it.next();
            if (!effect.update(dt)) {
                it.remove();
                continue;
            }
            effect.apply(state);
        }
        boolean release = recallCopy != null && state.recall != recallOwner;
        boolean draw = !EFFECTS.isEmpty() && !state.isEmpty() && shader != null;
        if (!draw && !release) return;
        try (FxRenderScope scope = new FxRenderScope()) {
            if (release) {
                recallCopy.destroyBuffers();
                recallCopy = null;
                recallOwner = null;
            }
            if (draw) render(mc, state);
        }
    }

    // =====================================================================
    //  渲染
    // =====================================================================

    private static void render(Minecraft mc, State state) {
        RenderTarget main = mc.getMainRenderTarget();
        if (main.width <= 0 || main.height <= 0) return;

        RenderSystem.disableScissor();
        ensureCopy(main);
        blit(main, colorCopy);
        // Store one pre-teleport frame, never sample the active draw attachment.
        if (recallCopy != null && (recallCopy.width != main.width || recallCopy.height != main.height)) {
            recallCopy.destroyBuffers();
            recallCopy = null;
            recallOwner = null;
        }
        if (state.captureRecall) {
            if (recallCopy == null) {
                recallCopy = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
            }
            // 前摇期间每帧持续刷新旧世界快照，确保传送落点瞬间冻结的是「传送前一刹那」的真实画面
            blit(colorCopy, recallCopy);
            recallOwner = state.recall;
        }

        main.bindWrite(true);

        if (!loggedPass) {
            loggedPass = true;
            com.plumejade.lensouls.LenSouls.LOGGER.info(
                    "[ScreenFx] 后处理 pass 已生效（shard={}, flash={}, viewfinder={}）",
                    state.shard, state.flash, state.viewfinder);
        }

        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableBlend();
        RenderSystem.disableCull();
        RenderSystem.disableScissor();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShader(() -> shader);

        ensureUniforms();
        shader.setSampler("DiffuseSampler", colorCopy.getColorTextureId());
        boolean history = recallCopy != null && recallOwner == state.recall && !state.captureRecall;
        shader.setSampler("RecallSampler", (history ? recallCopy : colorCopy).getColorTextureId());
        if (uHistory != null) uHistory.set(history ? 1F : 0F);
        if (uShutter != null) uShutter.set(state.shutterX, state.shutterY, state.shutterPhase, state.shutterPower);
        if (uScreenSize != null) uScreenSize.set((float) main.width, (float) main.height);
        if (uTime != null) uTime.set(time);
        if (uWarp != null) uWarp.set(state.warp);
        if (uWarpCenter != null) uWarpCenter.set(state.warpCenterX, state.warpCenterY);
        if (uChroma != null) uChroma.set(state.chroma);
        if (uStreak != null) uStreak.set(state.streak);
        if (uShard != null) uShard.set(state.shard);
        if (uShardPhase != null) uShardPhase.set(state.shardPhase);
        if (uShardRestore != null) uShardRestore.set(state.shardRestore);
        if (uPrism != null) uPrism.set(state.prism);
        if (uRgb != null) uRgb.set(state.rgb);
        if (uBlurH != null) uBlurH.set(state.blurH);
        if (uViewfinder != null) uViewfinder.set(state.viewfinder);
        if (uViewfinderOpen != null) uViewfinderOpen.set(state.viewfinderOpen);
        if (uFlash != null) uFlash.set(state.flash);
        if (uFlashColor != null) uFlashColor.set(state.flashR, state.flashG, state.flashB);
        if (uTint != null) uTint.set(state.tintR, state.tintG, state.tintB, state.tintA);
        if (uRipple != null) uRipple.set(state.rippleX, state.rippleY, state.rippleRadius, state.rippleStrength);
        if (uRippleColor != null) uRippleColor.set(state.rippleR, state.rippleG, state.rippleB);
        if (uMask != null) uMask.set(state.mask);
        if (uMaskEdge != null) uMaskEdge.set(state.maskEdge);
        if (uMaskSoft != null) uMaskSoft.set(state.maskSoft);
        if (uMaskAlpha != null) uMaskAlpha.set(state.maskAlpha);
        if (uMaskRadius != null) uMaskRadius.set(state.maskRadiusU, state.maskRadiusV);
        if (uMaskCenter != null) uMaskCenter.set(state.maskCenterX, state.maskCenterY);
        if (uNauseaWarp != null) uNauseaWarp.set(state.nauseaWarp);
        if (uGlitch != null) uGlitch.set(state.glitch);
        if (uFadeBlur != null) uFadeBlur.set(state.fadeBlur);
        if (uPlasma != null) uPlasma.set(state.plasmaCover, state.plasmaTime);
        if (uParryDistort != null) uParryDistort.set(state.parryRadius, state.parryRefract, state.parryHaze, state.parryChroma);
        if (uParryCenter != null) uParryCenter.set(state.parryCenterX, state.parryCenterY);

        BufferBuilder buffer = Tesselator.getInstance()
                .begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        buffer.addVertex(-1.0F, -1.0F, 0.0F);
        buffer.addVertex(1.0F, -1.0F, 0.0F);
        buffer.addVertex(1.0F, 1.0F, 0.0F);
        buffer.addVertex(-1.0F, 1.0F, 0.0F);
        BufferUploader.drawWithShader(buffer.buildOrThrow());

    }

    private static void ensureCopy(RenderTarget main) {
        if (colorCopy != null && colorCopy.width == main.width && colorCopy.height == main.height) return;
        if (colorCopy != null) {
            colorCopy.destroyBuffers();
            colorCopy = null;
        }
        colorCopy = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
        colorCopy.setClearColor(0.0F, 0.0F, 0.0F, 1.0F);
    }

    /** 主帧缓冲颜色 → 常驻纹理（blit，不做自采样）。 */
    private static void blit(RenderTarget main, RenderTarget copy) {
        int prevRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int prevDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        try {
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copy.frameBufferId);
            GL30.glBlitFramebuffer(0, 0, main.width, main.height,
                    0, 0, copy.width, copy.height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        } finally {
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDraw);
        }
    }

    private static void ensureUniforms() {
        if (cachedUniformShader == shader) return;
        cachedUniformShader = shader;
        uHistory = shader.getUniform("FxHistory");
        uShutter = shader.getUniform("FxShutter");
        uScreenSize = shader.getUniform("FxScreenSize");
        uTime = shader.getUniform("FxTime");
        uWarp = shader.getUniform("FxWarp");
        uWarpCenter = shader.getUniform("FxWarpCenter");
        uChroma = shader.getUniform("FxChroma");
        uStreak = shader.getUniform("FxStreak");
        uShard = shader.getUniform("FxShard");
        uShardPhase = shader.getUniform("FxShardPhase");
        uShardRestore = shader.getUniform("FxShardRestore");
        uPrism = shader.getUniform("FxPrism");
        uRgb = shader.getUniform("FxRgb");
        uBlurH = shader.getUniform("FxBlurH");
        uViewfinder = shader.getUniform("FxViewfinder");
        uViewfinderOpen = shader.getUniform("FxViewfinderOpen");
        uFlash = shader.getUniform("FxFlash");
        uFlashColor = shader.getUniform("FxFlashColor");
        uTint = shader.getUniform("FxTint");
        uRipple = shader.getUniform("FxRipple");
        uRippleColor = shader.getUniform("FxRippleColor");
        uMask = shader.getUniform("FxMask");
        uMaskEdge = shader.getUniform("FxMaskEdge");
        uMaskSoft = shader.getUniform("FxMaskSoft");
        uMaskAlpha = shader.getUniform("FxMaskAlpha");
        uMaskRadius = shader.getUniform("FxMaskRadius");
        uMaskCenter = shader.getUniform("FxMaskCenter");
        uNauseaWarp = shader.getUniform("FxNauseaWarp");
        uGlitch = shader.getUniform("FxGlitch");
        uFadeBlur = shader.getUniform("FxFadeBlur");
        uPlasma = shader.getUniform("FxPlasma");
        uParryDistort = shader.getUniform("FxParryDistort");
        uParryCenter = shader.getUniform("FxParryCenter");
    }

    // =====================================================================
    //  叠加状态
    // =====================================================================

    /** 一帧内所有屏幕特效叠加后的参数（各特效写自己的那一部分）。 */
    public static final class State {
        TemporalRecallScreenFx recall;
        boolean captureRecall;
        float shutterX, shutterY, shutterPhase, shutterPower;
        public float warp;
        public float warpCenterX = 0.5F;
        public float warpCenterY = 0.5F;
        public float chroma;
        public float streak;
        public float shard;
        public float shardPhase;
        public float shardRestore;
        public float prism;
        /** RGB 脉冲（三通道错拍呼吸 + 色相跑马灯，见 {@code FxRgb}） */
        public float rgb;
        public float blurH;
        public float viewfinder;
        public float viewfinderOpen;
        public float flash;
        public float flashR = 1.0F, flashG = 1.0F, flashB = 1.0F;
        public float tintR, tintG, tintB, tintA;
        public float rippleX = 0.5F, rippleY = 0.5F, rippleRadius, rippleStrength;
        public float rippleR = 1.0F, rippleG = 1.0F, rippleB = 1.0F;
        public float mask;
        public float maskAlpha = 1.0F;
        public float maskEdge = 1.28F;
        public float maskSoft = 0.16F;
        public float maskRadiusU = 0.62F;
        public float maskRadiusV = 0.74F;
        public float maskCenterX = 0.5F;
        public float maskCenterY = 0.5F;
        public float nauseaWarp;
        public float glitch;
        public float fadeBlur;
        public float plasmaCover, plasmaTime;
        public float parryRadius, parryRefract, parryHaze, parryChroma;
        public float parryCenterX = 0.5F, parryCenterY = 0.5F;

        void reset() {
            recall = null;
            captureRecall = false;
            shutterPower = shutterPhase = 0F;
            warp = 0.0F;
            warpCenterX = 0.5F;
            warpCenterY = 0.5F;
            chroma = 0.0F;
            streak = 0.0F;
            shard = 0.0F;
            shardPhase = 0.0F;
            shardRestore = 0.0F;
            prism = 0.0F;
            rgb = 0.0F;
            blurH = 0.0F;
            viewfinder = 0.0F;
            viewfinderOpen = 0.0F;
            flash = 0.0F;
            flashR = 1.0F; flashG = 1.0F; flashB = 1.0F;
            tintR = 0.0F; tintG = 0.0F; tintB = 0.0F; tintA = 0.0F;
            rippleX = 0.5F; rippleY = 0.5F; rippleRadius = 0.0F; rippleStrength = 0.0F;
            rippleR = 1.0F; rippleG = 1.0F; rippleB = 1.0F;
            mask = 0.0F;
            maskAlpha = 1.0F;
            maskEdge = 1.28F;
            maskSoft = 0.16F;
            maskRadiusU = 0.62F;
            maskRadiusV = 0.74F;
            maskCenterX = 0.5F;
            maskCenterY = 0.5F;
            nauseaWarp = 0.0F;
            glitch = 0.0F;
            fadeBlur = 0.0F;
            plasmaCover = plasmaTime = 0.0F;
            parryRadius = parryRefract = parryHaze = parryChroma = 0.0F;
            parryCenterX = 0.5F; parryCenterY = 0.5F;
        }

        public boolean isEmpty() {
            return shutterPower <= 0.001F && warp <= 0.001F && chroma <= 0.001F && streak <= 0.001F && shard <= 0.001F
                    && flash <= 0.001F && tintA <= 0.001F && rippleStrength <= 0.001F
                    && blurH <= 0.001F && viewfinder <= 0.001F && rgb <= 0.001F
                    && nauseaWarp <= 0.001F && glitch <= 0.001F && fadeBlur <= 0.001F
                    && plasmaCover <= 0.001F
                    && parryRefract <= 0.001F && parryHaze <= 0.001F;
        }

        /** 多个特效同时写染色时取较大者，避免互相覆盖。 */
        public void addTint(float r, float g, float b, float a) {
            if (a > tintA) {
                tintR = r;
                tintG = g;
                tintB = b;
                tintA = a;
            }
        }
    }
}

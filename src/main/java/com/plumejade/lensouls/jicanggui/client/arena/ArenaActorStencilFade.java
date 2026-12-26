package com.plumejade.lensouls.jicanggui.client.arena;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;
import com.plumejade.lensouls.ability.client.CaptureState;
import com.plumejade.lensouls.integration.IrisCompat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForgeConfig;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * 五指悬庭演出收尾「硬件模板缓冲 8×8 Bayer 点阵溶解」淡出器（Iris / Sodium / 原版通用）。
 * <p>
 * 设计要点：
 * <ul>
 *   <li>客户端初始化阶段为主帧缓冲开启 8 位模板通道（{@link RenderTarget#enableStencil()}），
 *       Iris 光影直接复用同一张深度模板纹理，不破坏延迟渲染与阴影管线；</li>
 *   <li>仅在收尾镜头靠近主角头骨前（opacity 在 {@code (HIDDEN_THRESHOLD, 0.999)} 区间）才在
 *       {@code AFTER_SKY} 用独立轻量 GLSL 150 程序向模板平面写入 8×8 有序点阵掩码，
 *       完全绕开 {@code ShaderInstance}，避免被 Iris 抢缓冲或锁死深度/颜色状态；常态零开销；</li>
 *   <li>渲染主角时在 {@code EntityRenderDispatcher} 层包一层模板测试 {@link RenderType} 代理
 *       （Iris 批处理缓冲走 {@code OuterWrappedRenderType} 保留原透明分层，纯原版走本地代理），
 *       不改任何着色器/贴图/混合模式，让皮肤、外衣帽檐、原版与模组护甲、附魔光效、披风/鞘翅、
 *       Curios 饰品一齐同步溶解，无多层自遮挡碎线、无光照跳变、归零无 0.1 断崖。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public final class ArenaActorStencilFade {

    private static final Logger LOGGER = LogUtils.getLogger();

    /** 低于此不透明度视为完全溶解，交还非分离态（不再渲染本地玩家模型）。 */
    public static final float HIDDEN_THRESHOLD = 0.02F;

    private static final String VERT_SRC = """
            #version 150
            void main() {
                vec2 pos = vec2((gl_VertexID == 1) ? 3.0 : -1.0, (gl_VertexID == 2) ? 3.0 : -1.0);
                gl_Position = vec4(pos, 0.0, 1.0);
            }
            """;

    private static final String FRAG_SRC = """
            #version 150
            uniform float uOpacity;
            const float BAYER_8X8[64] = float[64](
                 0.5/64.0, 32.5/64.0,  8.5/64.0, 40.5/64.0,  2.5/64.0, 34.5/64.0, 10.5/64.0, 42.5/64.0,
                48.5/64.0, 16.5/64.0, 56.5/64.0, 24.5/64.0, 50.5/64.0, 18.5/64.0, 58.5/64.0, 26.5/64.0,
                12.5/64.0, 44.5/64.0,  4.5/64.0, 36.5/64.0, 14.5/64.0, 46.5/64.0,  6.5/64.0, 38.5/64.0,
                60.5/64.0, 28.5/64.0, 52.5/64.0, 20.5/64.0, 62.5/64.0, 30.5/64.0, 54.5/64.0, 22.5/64.0,
                 3.5/64.0, 35.5/64.0, 11.5/64.0, 43.5/64.0,  1.5/64.0, 33.5/64.0,  9.5/64.0, 41.5/64.0,
                51.5/64.0, 19.5/64.0, 59.5/64.0, 27.5/64.0, 49.5/64.0, 17.5/64.0, 57.5/64.0, 25.5/64.0,
                15.5/64.0, 47.5/64.0,  7.5/64.0, 39.5/64.0, 13.5/64.0, 45.5/64.0,  5.5/64.0, 37.5/64.0,
                63.5/64.0, 31.5/64.0, 55.5/64.0, 23.5/64.0, 61.5/64.0, 29.5/64.0, 53.5/64.0, 21.5/64.0
            );
            void main() {
                int x = int(gl_FragCoord.x) & 7;
                int y = int(gl_FragCoord.y) & 7;
                float threshold = BAYER_8X8[(y << 3) | x];
                if (uOpacity <= threshold) {
                    discard;
                }
            }
            """;

    private static final RenderStateShard STENCIL_TEST_SHARD = new RenderStateShard(
            "lensouls_actor_stencil_fade",
            () -> {
                GL11.glEnable(GL11.GL_STENCIL_TEST);
                GlStateManager._stencilMask(0x00);
                GlStateManager._stencilFunc(GL11.GL_EQUAL, 1, 0xFF);
                GlStateManager._stencilOp(GL11.GL_KEEP, GL11.GL_KEEP, GL11.GL_KEEP);
            },
            () -> {
                GL11.glDisable(GL11.GL_STENCIL_TEST);
                GlStateManager._stencilMask(0xFF);
                GlStateManager._stencilFunc(GL11.GL_ALWAYS, 0, 0xFF);
                GlStateManager._stencilOp(GL11.GL_KEEP, GL11.GL_KEEP, GL11.GL_KEEP);
            }
    ) {
    };

    private static float opacity = 1.0F;
    private static boolean inMainLevelPass = false;
    private static boolean stencilPreparedThisFrame = false;

    private static boolean glInitAttempted = false;
    private static boolean glReady = false;
    private static int programId = 0;
    private static int opacityUniformLoc = -1;
    private static int dummyVao = 0;
    private static int stencilWriteFbo = 0;
    private static int attachedDepthTex = -1;
    private static boolean fboComplete = false;
    private static final int[] PREV_VIEWPORT = new int[4];

    private static final Map<RenderType, RenderType> IRIS_WRAPPER_CACHE = new IdentityHashMap<>();
    private static final Map<RenderType, RenderType> VANILLA_WRAPPER_CACHE = new IdentityHashMap<>();

    private ArenaActorStencilFade() {
    }

    /** 在客户端启动阶段为主帧缓冲开启 8 位模板通道（须在渲染线程执行）。 */
    public static void enableMainStencil() {
        try {
            RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
            if (main != null && !main.isStencilEnabled()) {
                main.enableStencil();
                LOGGER.info("[ArenaStencilFade] 已为主帧缓冲开启模板通道 (stencilEnabled={})", main.isStencilEnabled());
            }
        } catch (Throwable t) {
            LOGGER.warn("[ArenaStencilFade] 开启主帧缓冲模板通道失败，将自动回退硬阈值隐藏: {}", t.toString());
        }
    }

    /** 当前是否具备硬件模板淡出条件（用于决定无模板环境下的安全回退）。 */
    public static boolean isStencilSupported() {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        return main != null && main.isStencilEnabled() && (!glInitAttempted || glReady);
    }

    /** 当前主角不透明度（1 = 实心，0 = 不可见）。 */
    public static float opacity() {
        return opacity;
    }

    /** 主角是否仍可见（不高于阈值后不再按第三人称分离态渲染）。 */
    public static boolean isVisible() {
        return opacity > HIDDEN_THRESHOLD;
    }

    public static void setOpacity(float value) {
        opacity = Mth.clamp(value, 0.0F, 1.0F);
    }

    /** 按相机距眼位距离计算平滑不透明度：farDist 以上为 1，nearDist 以内为 0。 */
    public static float distanceRamp(double distToEye, double nearDist, double farDist) {
        float x = (float) ((distToEye - nearDist) / (farDist - nearDist));
        float c = Mth.clamp(x, 0.0F, 1.0F);
        return c * c * (3.0F - 2.0F * c);
    }

    public static void reset() {
        opacity = 1.0F;
        inMainLevelPass = false;
        stencilPreparedThisFrame = false;
        IRIS_WRAPPER_CACHE.clear();
        VANILLA_WRAPPER_CACHE.clear();
    }

    /**
     * 每帧渲染阶段钩子：
     * <ul>
     *   <li>{@code AFTER_SKY}：若本帧处于淡出区间，向主深度模板纹理写入 8×8 Bayer 点阵；</li>
     *   <li>{@code AFTER_LEVEL}：复位帧标记，非淡出态顺手清缓存防旧 RenderType 滞留。</li>
     * </ul>
     */
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        RenderLevelStageEvent.Stage stage = event.getStage();
        if (stage == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            inMainLevelPass = false;
            stencilPreparedThisFrame = false;
            if (opacity >= 0.999F) {
                if (!IRIS_WRAPPER_CACHE.isEmpty()) IRIS_WRAPPER_CACHE.clear();
                if (!VANILLA_WRAPPER_CACHE.isEmpty()) VANILLA_WRAPPER_CACHE.clear();
            }
            return;
        }
        if (stage != RenderLevelStageEvent.Stage.AFTER_SKY) {
            return;
        }
        inMainLevelPass = true;
        stencilPreparedThisFrame = false;
        if (!ArenaCutsceneClient.isCutsceneActive()
                && !com.plumejade.lensouls.wenjing.mirage.client.MirageCamera.isStencilFadeActive()
                && !com.plumejade.lensouls.ncorp.labyrinth.client.LabyrinthCamera.isStencilFadeActive()) {
            return;
        }
        if (opacity >= 0.999F || opacity <= HIDDEN_THRESHOLD) {
            return;
        }
        if (io.github.mortuusars.exposure.client.capture.task.BackgroundScreenshotCaptureTask.isCapturing()) {
            return;
        }
        prepareStencilMask();
    }

    /** EntityRenderDispatcher 层判定：当前实体是否需要包上模板点阵裁剪。 */
    public static boolean shouldWrapEntity(@Nullable Entity root) {
        if (!inMainLevelPass || !stencilPreparedThisFrame) return false;
        if (opacity >= 0.999F || opacity <= HIDDEN_THRESHOLD) return false;
        if (IrisCompat.isRenderingShadowPass()) return false;
        return ArenaCutsceneClient.isCutsceneActor(root)
                || com.plumejade.lensouls.wenjing.mirage.client.MirageCamera.isCutsceneActor(root)
                || com.plumejade.lensouls.ncorp.labyrinth.client.LabyrinthCamera.isCutsceneActor(root);
    }

    /** 包装 MultiBufferSource，使实体及其全部附件层共享同一模板点阵裁剪。 */
    public static MultiBufferSource wrapBufferSource(MultiBufferSource delegate) {
        return new StencilFadeBufferSource(delegate);
    }

    private static void prepareStencilMask() {
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        if (main == null || !main.isStencilEnabled()) {
            return;
        }
        if (!ensureGlResources()) {
            return;
        }
        int depthTexId = main.getDepthTextureId();
        if (depthTexId <= 0 || main.width <= 0 || main.height <= 0) {
            return;
        }

        int prevDrawFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevReadFbo = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int prevProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        int prevVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int[] prevViewport = PREV_VIEWPORT;
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, prevViewport);
        boolean prevScissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        boolean prevStencilTest = GL11.glIsEnabled(GL11.GL_STENCIL_TEST);
        boolean prevDepthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean prevCull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        boolean prevBlend = GL11.glIsEnabled(GL11.GL_BLEND);

        try {
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, stencilWriteFbo);
            if (attachedDepthTex != depthTexId) {
                if (NeoForgeConfig.CLIENT.useCombinedDepthStencilAttachment.get()) {
                    GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_STENCIL_ATTACHMENT,
                            GL11.GL_TEXTURE_2D, depthTexId, 0);
                } else {
                    GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT,
                            GL11.GL_TEXTURE_2D, depthTexId, 0);
                    GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_STENCIL_ATTACHMENT,
                            GL11.GL_TEXTURE_2D, depthTexId, 0);
                }
                GL20.glDrawBuffers(GL11.GL_NONE);
                GL11.glReadBuffer(GL11.GL_NONE);
                attachedDepthTex = depthTexId;
                fboComplete = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) == GL30.GL_FRAMEBUFFER_COMPLETE;
                if (!fboComplete) {
                    glReady = false;
                    LOGGER.warn("[ArenaStencilFade] 模板写入 FBO 不完整，自动回退硬阈值隐藏");
                    return;
                }
            } else if (!fboComplete) {
                return;
            }

            GlStateManager._viewport(0, 0, main.width, main.height);
            if (prevScissor) {
                GL11.glDisable(GL11.GL_SCISSOR_TEST);
            }
            RenderSystem.colorMask(false, false, false, false);
            RenderSystem.depthMask(false);
            RenderSystem.disableDepthTest();
            RenderSystem.disableCull();
            RenderSystem.disableBlend();

            GlStateManager._stencilMask(0xFF);
            GlStateManager._clearStencil(0);
            GL11.glClear(GL11.GL_STENCIL_BUFFER_BIT);

            GL11.glEnable(GL11.GL_STENCIL_TEST);
            GlStateManager._stencilFunc(GL11.GL_ALWAYS, 1, 0xFF);
            GlStateManager._stencilOp(GL11.GL_KEEP, GL11.GL_KEEP, GL11.GL_REPLACE);
            GlStateManager._stencilMask(0xFF);

            GL20.glUseProgram(programId);
            GL20.glUniform1f(opacityUniformLoc, opacity);
            GL30.glBindVertexArray(dummyVao);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);

            stencilPreparedThisFrame = true;
        } finally {
            GL30.glBindVertexArray(prevVao);
            GL20.glUseProgram(prevProgram);

            GlStateManager._stencilFunc(GL11.GL_ALWAYS, 0, 0xFF);
            GlStateManager._stencilOp(GL11.GL_KEEP, GL11.GL_KEEP, GL11.GL_KEEP);
            GlStateManager._stencilMask(0xFF);
            if (!prevStencilTest) {
                GL11.glDisable(GL11.GL_STENCIL_TEST);
            }

            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.depthMask(true);
            if (prevDepthTest) {
                RenderSystem.enableDepthTest();
            } else {
                RenderSystem.disableDepthTest();
            }
            if (prevCull) {
                RenderSystem.enableCull();
            } else {
                RenderSystem.disableCull();
            }
            if (prevBlend) {
                RenderSystem.enableBlend();
            } else {
                RenderSystem.disableBlend();
            }
            if (prevScissor) {
                GL11.glEnable(GL11.GL_SCISSOR_TEST);
            }

            GlStateManager._viewport(prevViewport[0], prevViewport[1], prevViewport[2], prevViewport[3]);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDrawFbo);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevReadFbo);
        }
    }

    private static boolean ensureGlResources() {
        if (glInitAttempted) {
            return glReady;
        }
        glInitAttempted = true;
        int vs = 0;
        int fs = 0;
        try {
            vs = compileShader(GL20.GL_VERTEX_SHADER, VERT_SRC);
            fs = compileShader(GL20.GL_FRAGMENT_SHADER, FRAG_SRC);
            if (vs == 0 || fs == 0) {
                return false;
            }
            int prog = GL20.glCreateProgram();
            GL20.glAttachShader(prog, vs);
            GL20.glAttachShader(prog, fs);
            GL20.glLinkProgram(prog);
            if (GL20.glGetProgrami(prog, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
                LOGGER.warn("[ArenaStencilFade] 着色器链接失败: {}", GL20.glGetProgramInfoLog(prog));
                GL20.glDeleteProgram(prog);
                return false;
            }
            programId = prog;
            opacityUniformLoc = GL20.glGetUniformLocation(prog, "uOpacity");
            dummyVao = GL30.glGenVertexArrays();
            stencilWriteFbo = GL30.glGenFramebuffers();
            attachedDepthTex = -1;
            glReady = (programId > 0 && opacityUniformLoc >= 0 && dummyVao > 0 && stencilWriteFbo > 0);
            return glReady;
        } catch (Throwable t) {
            LOGGER.warn("[ArenaStencilFade] 初始化 GL 资源失败: {}", t.toString());
            glReady = false;
            return false;
        } finally {
            if (vs != 0) GL20.glDeleteShader(vs);
            if (fs != 0) GL20.glDeleteShader(fs);
        }
    }

    private static int compileShader(int type, String source) {
        int shader = GL20.glCreateShader(type);
        GL20.glShaderSource(shader, source);
        GL20.glCompileShader(shader);
        if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            LOGGER.warn("[ArenaStencilFade] 着色器编译失败 (type={}): {}", type, GL20.glGetShaderInfoLog(shader));
            GL20.glDeleteShader(shader);
            return 0;
        }
        return shader;
    }

    private static RenderType wrapRenderType(RenderType type, boolean useIrisOuter) {
        if (useIrisOuter) {
            return IRIS_WRAPPER_CACHE.computeIfAbsent(type, t -> {
                RenderType wrapped = IrisCompat.wrapOuterRenderType("lensouls_actor_stencil_fade", t, STENCIL_TEST_SHARD);
                return wrapped != null ? wrapped : new VanillaStencilRenderType(t);
            });
        }
        return VANILLA_WRAPPER_CACHE.computeIfAbsent(type, VanillaStencilRenderType::new);
    }

    private static final class StencilFadeBufferSource implements MultiBufferSource {

        private final MultiBufferSource delegate;
        private final boolean irisBatched;

        private StencilFadeBufferSource(MultiBufferSource delegate) {
            this.delegate = delegate;
            this.irisBatched = IrisCompat.isBatchedBufferSource(delegate);
        }

        @Override
        public VertexConsumer getBuffer(RenderType type) {
            if (type.isOutline()) {
                return delegate.getBuffer(type);
            }
            return delegate.getBuffer(wrapRenderType(type, irisBatched));
        }
    }

    /** 纯原版缓冲用的 RenderType 代理：绘制前后开关模板测试，其余属性与状态原样委托。 */
    private static final class VanillaStencilRenderType extends RenderType {

        private final RenderType wrapped;

        private VanillaStencilRenderType(RenderType wrapped) {
            super(
                    "lensouls_actor_stencil_fade:" + wrapped,
                    wrapped.format(),
                    wrapped.mode(),
                    wrapped.bufferSize(),
                    wrapped.affectsCrumbling(),
                    wrapped.sortOnUpload(),
                    () -> {
                        STENCIL_TEST_SHARD.setupRenderState();
                        wrapped.setupRenderState();
                    },
                    () -> {
                        wrapped.clearRenderState();
                        STENCIL_TEST_SHARD.clearRenderState();
                    }
            );
            this.wrapped = wrapped;
        }

        @Override
        public void draw(MeshData meshData) {
            this.setupRenderState();
            BufferUploader.drawWithShader(meshData);
            this.clearRenderState();
        }

        @Override
        public Optional<RenderType> outline() {
            return wrapped.outline();
        }

        @Override
        public boolean isOutline() {
            return wrapped.isOutline();
        }

        @Override
        public boolean equals(@Nullable Object other) {
            if (this == other) return true;
            if (!(other instanceof VanillaStencilRenderType that)) return false;
            return Objects.equals(this.wrapped, that.wrapped);
        }

        @Override
        public int hashCode() {
            return this.wrapped.hashCode() * 31 + 17;
        }
    }
}

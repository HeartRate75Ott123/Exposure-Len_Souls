package com.plumejade.lensouls.jicanggui.client.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.jicanggui.client.shader.JicangguiShaders;
import com.plumejade.lensouls.jicanggui.entity.JicangguiEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import org.joml.Matrix4f;

import javax.annotation.Nullable;
import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 季沧癸专属冰火像素风 + GLSL 动态能量流 Boss 血条！
 * <p>
 * 拦截 {@link CustomizeGuiOverlayEvent.BossEventProgress}，仅针对季沧癸替换原版干瘪血条：
 * <ol>
 *   <li>通过实体同步的专属 BossBar UUID 精确 1 对 1 绑定每只季沧癸的独立血条动画状态，多只同屏互不串扰；</li>
 *   <li>在透明血条框内槽（精确测量 UV: {@code 0.1277..0.8883 × 0.3750..0.7812}）用自定义着色器
 *       {@code jicanggui_bossbar.fsh} 绘制流动能量血槽 + 受击延迟扣血金红残影条 + 50% 转阶段刻度；</li>
 *   <li>叠加绘制 376×64（188×32 规格，对齐文镜）透明通道像素风冰火浪潮×兜帽冒险家血条边框 {@code jicanggui_bossbar.png}；</li>
 *   <li>全视距 + 死亡残留包双保险识别：无论距离远近或死亡瞬间，绝不退回显示原版红色血条。</li>
 * </ol>
 */
public final class JicangguiBossBarOverlay {

    private static final ResourceLocation FRAME_TEX =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "textures/gui/jicanggui_bossbar.png");
    private static final String JICANGGUI_TRANSLATION_KEY = "entity.lensouls.twilight_twisted_jicanggui";

    // 实测原生 246×67 零缩放像素血条框精确内槽 UV（微扩 1px 防漏缝；与文镜同 0.75× 像素缩放，内槽均精确为 121.5×15.0 GUI px）
    private static final float TROUGH_U0 = 0.1667F;
    private static final float TROUGH_V0 = 0.4328F;
    private static final float TROUGH_U1 = 0.8333F;
    private static final float TROUGH_V1 = 0.7612F;

    private static final int DRAW_W = 185;
    private static final int DRAW_H = 50;
    private static final long STATE_EXPIRE_NANOS = 5_000_000_000L;
    private static final long REAPPEAR_SNAP_NANOS = 500_000_000L;

    private static final class BarAnimState {
        float ghostHp = 1.0F;
        float lastHp = 1.0F;
        float hurtFlash = 0.0F;
        float phaseMix = 0.0F;
        int lastKnownPhase = 1;
        long lastFrameNanos;
        long lastSeenNanos;
        boolean initialized;
        boolean phaseSynced;
        @Nullable
        WeakReference<LerpingBossEvent> barRef;
    }

    /** 每条 BossBar 独立维护动画状态，彻底消灭多只季沧癸同屏时的闪白、阶段错乱与残影抖动。 */
    private static final Map<UUID, BarAnimState> BAR_STATES = new HashMap<>();
    private static long lastPruneNanos = 0L;

    private JicangguiBossBarOverlay() {
    }

    public static void onBossEventProgress(CustomizeGuiOverlayEvent.BossEventProgress event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        LerpingBossEvent bar = event.getBossEvent();
        UUID barId = bar.getId();
        long now = System.nanoTime();

        JicangguiEntity boss = findBossForBar(mc, barId);
        boolean isKnownJicanggui = boss != null || BAR_STATES.containsKey(barId) || isJicangguiBarName(bar);
        if (!isKnownJicanggui) return;

        // 只要识别为季沧癸血条，立刻取消原版血条绘制，绝不出现原版红条闪烁
        event.setCanceled(true);

        float hp = Mth.clamp(bar.getProgress(), 0.0F, 1.0F);
        // 实体已死亡（或移除后仅剩 0 血残留包）：直接吞掉不绘制，也不占垂直高度
        if ((boss != null && (!boss.isAlive() || boss.isDeadOrDying()))
                || (boss == null && hp <= 0.001F)) {
            event.setIncrement(0);
            BarAnimState dying = BAR_STATES.get(barId);
            if (dying != null) {
                dying.lastSeenNanos = now;
            }
            return;
        }

        event.setIncrement(DRAW_H + 3);

        BarAnimState state = BAR_STATES.computeIfAbsent(barId, id -> new BarAnimState());
        boolean freshBar = !state.initialized
                || state.barRef == null
                || state.barRef.get() != bar
                || (now - state.lastSeenNanos) > REAPPEAR_SNAP_NANOS;
        state.lastSeenNanos = now;

        int phase = boss != null ? boss.getPhase() : state.lastKnownPhase;
        state.lastKnownPhase = phase;
        float targetPhase = phase >= 2 ? 1.0F : 0.0F;

        if (freshBar) {
            // 新建 LerpingBossEvent（重生/传送/重新进入范围）或中断后再出现时直接对齐真实血量与阶段，不播放虚假扣血过渡
            state.initialized = true;
            if (state.barRef == null || state.barRef.get() != bar) state.barRef = new WeakReference<>(bar);
            state.lastHp = hp;
            state.ghostHp = hp;
            state.hurtFlash = 0.0F;
            state.phaseMix = targetPhase;
            state.phaseSynced = (boss != null);
            state.lastFrameNanos = now;
        } else if (!state.phaseSynced && boss != null) {
            state.phaseSynced = true;
            state.phaseMix = targetPhase;
        }

        float dt = Mth.clamp((now - state.lastFrameNanos) / 1.0E9F, 0.001F, 0.1F);
        state.lastFrameNanos = now;

        if (hp < state.lastHp - 0.002F) {
            state.hurtFlash = 1.0F;
        }
        state.lastHp = hp;

        // 受击残影血条平滑追赶（魂系延迟扣血手感）
        if (state.ghostHp > hp) {
            state.ghostHp = Math.max(hp, state.ghostHp - dt * 0.28F);
        } else {
            state.ghostHp = hp;
        }
        state.hurtFlash = Math.max(0.0F, state.hurtFlash - dt * 4.5F);
        state.phaseMix += (targetPhase - state.phaseMix) * Math.min(1.0F, dt * 2.5F);

        GuiGraphics g = event.getGuiGraphics();
        int screenW = mc.getWindow().getGuiScaledWidth();
        int x = (screenW - DRAW_W) / 2;
        int y = Math.max(4, event.getY() - 2);

        // 1. 在血条内槽绘制 GLSL 流动能量血槽！
        float fx0 = x + DRAW_W * TROUGH_U0;
        float fy0 = y + DRAW_H * TROUGH_V0;
        float fx1 = x + DRAW_W * TROUGH_U1;
        float fy1 = y + DRAW_H * TROUGH_V1;
        drawShaderFill(g, fx0, fy0, fx1, fy1, (now % 1_000_000_000_000L) / 1.0E9F,
                hp, state.ghostHp, state.phaseMix, state.hurtFlash);

        // 2. 叠加绘制原生 246×67（0.75× 精准像素绘制，与文镜完全同像素密度）像素风冰火浪潮×兜帽冒险家透明外框
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.blit(FRAME_TEX, x, y, DRAW_W, DRAW_H, 0.0F, 0.0F, 246, 67, 246, 67);
        RenderSystem.disableBlend();

        if (now - lastPruneNanos > 2_000_000_000L) {
            lastPruneNanos = now;
            BAR_STATES.values().removeIf(s -> now - s.lastSeenNanos > STATE_EXPIRE_NANOS);
        }
    }

    private static void drawShaderFill(GuiGraphics g, float x0, float y0, float x1, float y1,
                                       float timeSec, float hp, float ghost, float phase, float flash) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        Matrix4f mat = g.pose().last().pose();
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        buf.addVertex(mat, x0, y1, 0.0F).setUv(0.0F, 1.0F).setColor(1.0F, 1.0F, 1.0F, 1.0F);
        buf.addVertex(mat, x1, y1, 0.0F).setUv(1.0F, 1.0F).setColor(1.0F, 1.0F, 1.0F, 1.0F);
        buf.addVertex(mat, x1, y0, 0.0F).setUv(1.0F, 0.0F).setColor(1.0F, 1.0F, 1.0F, 1.0F);
        buf.addVertex(mat, x0, y0, 0.0F).setUv(0.0F, 0.0F).setColor(1.0F, 1.0F, 1.0F, 1.0F);

        MeshData mesh = buf.build();
        if (mesh == null) return;

        ShaderInstance shader = JicangguiShaders.bossBarShader;
        if (shader != null) {
            setU(shader, "Time", timeSec);
            setU(shader, "HpRatio", hp);
            setU(shader, "GhostRatio", ghost);
            setU(shader, "PhaseMix", phase);
            setU(shader, "HurtFlash", flash);
            RenderSystem.setShader(() -> shader);
        } else {
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        }
        BufferUploader.drawWithShader(mesh);
        RenderSystem.disableBlend();
    }

    /** 遍历全客户端已加载实体按 BossBar UUID 精确 1 对 1 匹配（无 64 格 AABB 盲区，多 Boss 绝不串位）。 */
    @Nullable
    private static JicangguiEntity findBossForBar(Minecraft mc, UUID barId) {
        if (mc.level == null) return null;
        for (Entity e : com.plumejade.lensouls.client.fx.FrameEntitiesIndex.bosses(mc.level)) {
            if (e instanceof JicangguiEntity boss && barId.equals(boss.getBossBarId())) {
                return boss;
            }
        }
        return null;
    }

    /** 兜底识别：在实体尚未同步 DATA_BOSS_BAR_ID 或远距卸载瞬间，仍按翻译键/默认名识别为季沧癸血条。 */
    private static boolean isJicangguiBarName(LerpingBossEvent bar) {
        Component name = bar.getName();
        if (name.getContents() instanceof TranslatableContents tc && JICANGGUI_TRANSLATION_KEY.equals(tc.getKey())) {
            return true;
        }
        String defaultLocalized = Component.translatable(JICANGGUI_TRANSLATION_KEY).getString();
        return !defaultLocalized.isEmpty() && defaultLocalized.equals(name.getString());
    }

    private static void setU(ShaderInstance s, String name, float v) {
        var u = s.getUniform(name);
        if (u != null) u.set(v);
    }

    public static void reset() {
        BAR_STATES.clear();
        lastPruneNanos = 0L;
    }
}

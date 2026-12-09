package com.plumejade.lensouls.jicanggui.client.arena;

import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 五指悬庭演出「镜头拉回玩家视角」时主角模型的淡出（做法照 Leawind's Third Person 的相机实体透明度）。
 *
 * <p>原版第一人称根本不渲染玩家模型（{@code LevelRenderer} 用 {@code Camera#isDetached()} 判定），
 * 所以旧实现只能在镜头贴近眼位之前硬切非分离态——模型在 6 格开外整块消失。
 * 现在改成<b>全程保持分离态，把模型不透明度按相机到眼的距离压到 0</b>，看不见之后才交还原版第一人称，
 * 于是看不到任何"模型瞬间消失"的那一帧。运镜曲线不动，终点照旧是眼位。
 *
 * <p>不透明度 = 相机到眼距离的平滑映射：{@link #SAFE_DISTANCE} 格及以上完全实体，
 * {@link #NEAR_DISTANCE} 格及以内完全透明，中间走 smoothstep。
 * <p>
 * 这里<b>不叠指数平滑</b>（Leawind 那套半衰期滞后是给会被玩家抖动/切换的相机用的）：
 * 本演出的机位由 {@code System.nanoTime()} 单调推进的曲线给出，本身已经 C1 连续，
 * 再叠一层滞后只会让模型在镜头钻进头骨之后还留着几帧半透明，反而出穿模。
 */
@OnlyIn(Dist.CLIENT)
public final class ArenaPlayerFade {

    /** 低于此不透明度即视为模型已不可见，可以交还原版第一人称。 */
    public static final float HIDDEN_THRESHOLD = 0.02F;

    /** 相机距眼小于此值时模型完全透明（镜头已进头骨范围）。 */
    public static final float NEAR_DISTANCE = 0.80F;

    /** 相机距眼大于此值时模型完全不透明（开始淡出的距离）。 */
    public static final float SAFE_DISTANCE = 14.00F;

    private static float opacity = 1.0F;

    private ArenaPlayerFade() {
    }

    /** 当前主角模型不透明度（1 = 完全不透明）。 */
    public static float opacity() {
        return opacity;
    }

    /** 模型是否还看得见（看不见就不必再按分离态渲染）。 */
    public static boolean isVisible() {
        return opacity > HIDDEN_THRESHOLD;
    }

    /** 把相机到眼距离换算成模型不透明度：{@link #SAFE_DISTANCE} 及以上为 1，{@link #NEAR_DISTANCE} 及以内为 0。 */
    public static float distanceRamp(double distanceToEye) {
        float x = (float) ((distanceToEye - NEAR_DISTANCE) / (SAFE_DISTANCE - NEAR_DISTANCE));
        float c = Mth.clamp(x, 0.0F, 1.0F);
        return c * c * (3.0F - 2.0F * c);
    }

    static void set(float target) {
        opacity = Mth.clamp(target, 0.0F, 1.0F);
    }

    /** 演出开始/结束/中断时复位：宁可让模型完整显示，也不能留下半透明的玩家。 */
    static void reset() {
        opacity = 1.0F;
    }
}

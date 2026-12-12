package com.plumejade.lensouls.integration;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;

import javax.annotation.Nullable;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.Optional;

/**
 * Iris 光影激活检测与批处理渲染兼容工具（反射，无编译依赖）。
 * <p>
 * 仅检测"光影包已激活"（enableShaders 开启且已加载 shaderpack）；
 * Iris 安装但未激活时 {@link #isShadersActive()} 返回 false（原版/Sodium 渲染路径）。
 * 不缓存激活结果，支持游戏中切换光影。
 */
public final class IrisCompat {

    private static final Method GET_CURRENT_PACK = resolveGetCurrentPack();
    private static final Object IRIS_API_INSTANCE = resolveIrisApiInstance();
    private static final Method IS_RENDERING_SHADOW_PASS = resolveShadowPassMethod();
    private static final Class<?> FULLY_BUFFERED_SOURCE_CLASS = resolveClass(
            "net.irisshaders.batchedentityrendering.impl.FullyBufferedMultiBufferSource");
    private static final Constructor<?> OUTER_WRAPPED_CTOR = resolveOuterWrappedCtor();

    private IrisCompat() {
    }

    private static Method resolveGetCurrentPack() {
        try {
            Class<?> irisClass = Class.forName("net.irisshaders.iris.Iris");
            return irisClass.getMethod("getCurrentPack");
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object resolveIrisApiInstance() {
        try {
            Class<?> apiClass = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            return apiClass.getMethod("getInstance").invoke(null);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Method resolveShadowPassMethod() {
        if (IRIS_API_INSTANCE == null) {
            return null;
        }
        try {
            return IRIS_API_INSTANCE.getClass().getMethod("isRenderingShadowPass");
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Nullable
    private static Class<?> resolveClass(String name) {
        try {
            return Class.forName(name);
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Nullable
    private static Constructor<?> resolveOuterWrappedCtor() {
        try {
            Class<?> cls = Class.forName("net.irisshaders.iris.layer.OuterWrappedRenderType");
            return cls.getConstructor(String.class, RenderType.class, RenderStateShard.class);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** 当前是否处于 Iris 光影渲染（shaderpack 已激活）。 */
    public static boolean isShadersActive() {
        Method method = GET_CURRENT_PACK;
        if (method == null) {
            return false;
        }
        try {
            Object pack = method.invoke(null);
            return pack instanceof Optional<?> opt && opt.isPresent();
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 当前是否正处于 Iris 阴影贴图渲染通道（Shadow Pass）。 */
    public static boolean isRenderingShadowPass() {
        Method method = IS_RENDERING_SHADOW_PASS;
        if (method == null || IRIS_API_INSTANCE == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(method.invoke(IRIS_API_INSTANCE));
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 目标缓冲是否为 Iris 的批处理实体缓冲（安装 Iris 时即使未开光影也可能启用）。 */
    public static boolean isBatchedBufferSource(@Nullable MultiBufferSource buffer) {
        return buffer != null && FULLY_BUFFERED_SOURCE_CLASS != null && FULLY_BUFFERED_SOURCE_CLASS.isInstance(buffer);
    }

    /**
     * 使用 Iris 内置 {@code OuterWrappedRenderType} 附加自定义 {@link RenderStateShard}，
     * 以保留原 {@link RenderType} 的 {@code TransparencyType} 批处理分层。未安装 Iris 时返回 null。
     */
    @Nullable
    public static RenderType wrapOuterRenderType(String name, RenderType wrapped, RenderStateShard extra) {
        Constructor<?> ctor = OUTER_WRAPPED_CTOR;
        if (ctor == null) {
            return null;
        }
        try {
            return (RenderType) ctor.newInstance(name, wrapped, extra);
        } catch (Throwable ignored) {
            return null;
        }
    }
}

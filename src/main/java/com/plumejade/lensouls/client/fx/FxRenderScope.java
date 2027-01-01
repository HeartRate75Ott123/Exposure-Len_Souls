package com.plumejade.lensouls.client.fx;

import com.mojang.blaze3d.systems.RenderSystem;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryStack;

/** Preserve the enclosing level or GUI pass, including split read/draw targets. */
public final class FxRenderScope implements AutoCloseable {
    private final int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
    private final int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
    private final boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
    private final boolean writeDepth = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
    private final int depthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
    private final boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
    private final boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
    private final boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
    private final boolean offset = GL11.glIsEnabled(GL11.GL_POLYGON_OFFSET_FILL);
    private final float factor = GL11.glGetFloat(GL11.GL_POLYGON_OFFSET_FACTOR);
    private final float units = GL11.glGetFloat(GL11.GL_POLYGON_OFFSET_UNITS);
    private final int src = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
    private final int dst = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
    private final int srcAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
    private final int dstAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
    private final net.minecraft.client.renderer.ShaderInstance shader = RenderSystem.getShader();
    private final float[] color = RenderSystem.getShaderColor().clone();
    private final int x, y, width, height, sx, sy, sw, sh;

    public FxRenderScope() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var values = stack.mallocInt(4);
            GL11.glGetIntegerv(GL11.GL_VIEWPORT, values);
            x = values.get(0); y = values.get(1); width = values.get(2); height = values.get(3);
            if (scissor) GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, values);
            sx = values.get(0); sy = values.get(1); sw = values.get(2); sh = values.get(3);
        }
    }

    @Override public void close() {
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
        RenderSystem.viewport(x, y, width, height);
        if (scissor) RenderSystem.enableScissor(sx, sy, sw, sh);
        else RenderSystem.disableScissor();
        RenderSystem.polygonOffset(factor, units);
        if (offset) RenderSystem.enablePolygonOffset();
        else RenderSystem.disablePolygonOffset();
        RenderSystem.depthFunc(depthFunc);
        RenderSystem.depthMask(writeDepth);
        if (depth) RenderSystem.enableDepthTest();
        else RenderSystem.disableDepthTest();
        RenderSystem.blendFuncSeparate(src, dst, srcAlpha, dstAlpha);
        if (blend) RenderSystem.enableBlend();
        else RenderSystem.disableBlend();
        if (cull) RenderSystem.enableCull();
        else RenderSystem.disableCull();
        RenderSystem.setShaderColor(color[0], color[1], color[2], color[3]);
        RenderSystem.setShader(() -> shader);
    }
}

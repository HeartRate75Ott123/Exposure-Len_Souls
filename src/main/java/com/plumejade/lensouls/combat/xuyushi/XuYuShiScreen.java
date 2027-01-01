package com.plumejade.lensouls.combat.xuyushi;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.item.ModItems;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

/**
 * 「虚与实」双武器配置界面（方案 B 暗绯 × 霜蓝圣徽 + 动态后处理着色器 +
 * 真·菱形深度裁切 3D 武器槽 + 中央无边框实时 3D 长枪）。
 */
@OnlyIn(Dist.CLIENT)
public class XuYuShiScreen extends AbstractContainerScreen<XuYuShiMenu> {

    private static final ResourceLocation PANEL_TEX =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "textures/gui/xu_yu_shi_panel.png");
    private static final int TEX_W = 1024;
    private static final int TEX_H = 578;

    private static final int ART_X = 6;
    private static final int ART_Y = 18;
    private static final int ART_W = 184;
    private static final int ART_H = 104;

    private static final int RED_CX = 53;
    private static final int BLUE_CX = 143;
    private static final int SLOT_CY = 70;
    private static final float DIAMOND_R = 20.0f;
    private static final float CLIP_R = 19.0f;

    private final long openedAtMs = Util.getMillis();
    private long lastFrameMs = 0L;
    private float hoverRed = 0f;
    private float hoverBlue = 0f;
    private float blueLerp = 0f;

    public XuYuShiScreen(XuYuShiMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = 196;
        this.imageHeight = 220;
    }

    @Override
    protected void init() {
        super.init();
        this.blueLerp = isBlueBody() ? 1.0f : 0.0f;
        this.lastFrameMs = Util.getMillis();
    }

    private boolean isBlueBody() {
        ItemStack body = this.menu.getBodyStack();
        CompoundTag root = XuYuShiData.readRoot(body);
        return root != null && root.getBoolean(XuYuShiData.KEY_BLUE_BODY);
    }

    private static boolean inDiamond(double mx, double my, double cx, double cy, float radius) {
        return Math.abs(mx - cx) + Math.abs(my - cy) <= radius;
    }

    private void updateAnimations(int mouseX, int mouseY) {
        long now = Util.getMillis();
        float dt = this.lastFrameMs == 0L ? 0.016f : Math.min(0.1f, Math.max(0.001f, (now - this.lastFrameMs) / 1000.0f));
        this.lastFrameMs = now;
        float kHover = Math.min(1f, dt * 8.0f);
        float kMode = Math.min(1f, dt * 6.0f);

        int x = this.leftPos;
        int y = this.topPos;
        float targetRed = inDiamond(mouseX, mouseY, x + RED_CX, y + SLOT_CY, DIAMOND_R) ? 1f : 0f;
        float targetBlue = inDiamond(mouseX, mouseY, x + BLUE_CX, y + SLOT_CY, DIAMOND_R) ? 1f : 0f;
        float targetMode = isBlueBody() ? 1f : 0f;

        this.hoverRed += (targetRed - this.hoverRed) * kHover;
        this.hoverBlue += (targetBlue - this.hoverBlue) * kHover;
        this.blueLerp += (targetMode - this.blueLerp) * kMode;
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        updateAnimations(mouseX, mouseY);
        int x = this.leftPos;
        int y = this.topPos;

        // 外框：黑曜暗紫面板 + 香槟金双细边 + 四角 L 型饰角
        g.fill(x, y, x + imageWidth, y + imageHeight, 0xF2131118);
        g.renderOutline(x, y, imageWidth, imageHeight, 0xFFC7B080);
        g.renderOutline(x + 2, y + 2, imageWidth - 4, imageHeight - 4, 0x78C7B080);
        drawCornerTicks(g, x, y, imageWidth, imageHeight, 8, 0xFFE0CC9E);

        // 上半区：方案 B 圣徽画板（动态 GLSL 着色器驱动，加载失败自动回退静态贴图）
        renderShowcasePlate(g, x + ART_X, y + ART_Y, ART_W, ART_H, mouseX, mouseY);
        g.renderOutline(x + ART_X, y + ART_Y, ART_W, ART_H, 0xD2C7B080);

        // 红槽菱形底托与细边（主攻，中心 53,70）
        fillDiamond(g, x + RED_CX, y + SLOT_CY, CLIP_R, 0x5A0E0A0E);
        strokeDiamond(g, x + RED_CX, y + SLOT_CY, CLIP_R, 20.4f,
                this.hoverRed > 0.2f ? 0xFFFF96A0 : 0xD8E85D68);

        // 蓝槽菱形底托与细边（主守，中心 143,70）
        fillDiamond(g, x + BLUE_CX, y + SLOT_CY, CLIP_R, 0x5A0A1018);
        strokeDiamond(g, x + BLUE_CX, y + SLOT_CY, CLIP_R, 20.4f,
                this.hoverBlue > 0.2f ? 0xFFA8EEFF : 0xD86AD3FA);

        // 底部角标暗底胶囊标签
        drawPillTag(g, Component.translatable("xuyushi.lensouls.slot.red"),
                x + 11, y + 109, 0xBEE85D68, 0xFFFFA0A8, false);
        drawPillTag(g, Component.translatable("xuyushi.lensouls.slot.blue"),
                x + 185, y + 109, 0xBE6AD3FA, 0xFF96E4FF, true);

        // 分割线
        g.fill(x + 6, y + 124, x + imageWidth - 6, y + 125, 0xAAC7B080);

        // 物品栏与快捷栏暗色凹槽
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                drawInvCell(g, x + 17 + col * 18, y + 138 + row * 18);
            }
        }
        for (int col = 0; col < 9; col++) {
            drawInvCell(g, x + 17 + col * 18, y + 196);
        }

        // 中央无边框实时 3D 长枪模型（跟随本体红/蓝态实时变色）
        renderCenter3DSpear(g, x + 98, y + 70);
    }

    @Override
    protected boolean isHovering(int x, int y, int width, int height, double mouseX, double mouseY) {
        if (width == 16 && height == 16 && ((x == 45 && y == 62) || (x == 135 && y == 62))) {
            return inDiamond(mouseX, mouseY, this.leftPos + x + 8, this.topPos + y + 8, DIAMOND_R);
        }
        return super.isHovering(x, y, width, height, mouseX, mouseY);
    }

    @Override
    protected void renderSlotHighlight(GuiGraphics g, Slot slot, int mouseX, int mouseY, float partialTick) {
        if (slot.index == 0 || slot.index == 1) {
            int color = slot.index == 0 ? 0x44FF7884 : 0x4478DCFF;
            fillDiamond(g, slot.x + 8, slot.y + 8, 18.8f, color);
            return;
        }
        super.renderSlotHighlight(g, slot, mouseX, mouseY, partialTick);
    }

    @Override
    protected void renderSlot(GuiGraphics g, Slot slot) {
        if (slot.index != 0 && slot.index != 1) {
            super.renderSlot(g, slot);
            return;
        }
        ItemStack stack = slot.getItem();
        if (stack.isEmpty()) return;

        int cxLocal = slot.x + 8;
        int cyLocal = slot.y + 8;
        int cxScreen = this.leftPos + cxLocal;
        int cyScreen = this.topPos + cyLocal;
        renderDiamondClipped3DItem(g, cxLocal, cyLocal, cxScreen, cyScreen, stack, slot.index == 0);

        if (stack.isBarVisible()) {
            int barW = Math.round(stack.getBarWidth() * 12.0f / 13.0f);
            int barCol = stack.getBarColor();
            int bx = cxLocal - 6;
            int by = cyLocal + 12;
            g.pose().pushPose();
            g.pose().translate(0, 0, 200.0f);
            g.fill(bx, by, bx + 12, by + 2, 0xFF000000);
            g.fill(bx, by, bx + barW, by + 1, 0xFF000000 | barCol);
            g.pose().popPose();
        }
    }

    /**
     * 使用「矩形 Scissor + 深度缓冲四角斜边遮罩」将 3D 武器严格裁切在菱形内部。
     * 不依赖 Stencil 模板缓冲，原版与 Iris 光影均可稳定渲染。
     */
    private void renderDiamondClipped3DItem(GuiGraphics g, float cxLocal, float cyLocal,
                                            int cxScreen, int cyScreen, ItemStack stack, boolean isRed) {
        Minecraft mc = this.minecraft;
        if (mc == null) return;

        g.flush();
        int rInt = (int) Math.ceil(CLIP_R);
        g.enableScissor(cxScreen - rInt, cyScreen - rInt, cxScreen + rInt, cyScreen + rInt);

        Matrix4f poseMat = g.pose().last().pose();

        // 1) 深度遮罩通道（不写颜色）：先在远端 z=10 铺满底，再用 z=260 的四角三角挡住菱形外区域
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.colorMask(false, false, false, false);
        RenderSystem.disableCull();
        RenderSystem.depthFunc(GL11.GL_ALWAYS);
        drawDepthQuad(poseMat, cxLocal - CLIP_R - 1f, cyLocal - CLIP_R - 1f,
                cxLocal + CLIP_R + 1f, cyLocal + CLIP_R + 1f, 10.0f);
        drawDepthCornerWedges(poseMat, cxLocal, cyLocal, CLIP_R, 260.0f);
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.depthFunc(GL11.GL_LEQUAL);

        // 2) 3D 武器渲染通道（统一用 FIXED 展示框视角 + 柔和立体微摆，避免原版剑转成薄片）
        BakedModel model = mc.getItemRenderer().getModel(stack, mc.level, mc.player, 0);
        float timeSec = (Util.getMillis() % 360000L) / 1000.0f;
        float phase = isRed ? 0.0f : 1.57f;

        Lighting.setupFor3DItems();
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(cxLocal, cyLocal, 150.0f);
        pose.scale(24.0f, -24.0f, 24.0f);
        pose.mulPose(Axis.XP.rotationDegrees(10.0f + (float) Math.cos(timeSec * 1.15f + phase) * 5.0f));
        pose.mulPose(Axis.YP.rotationDegrees((float) Math.sin(timeSec * 1.65f + phase) * 34.0f));
        mc.getItemRenderer().render(stack, ItemDisplayContext.FIXED, false, pose,
                g.bufferSource(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, model);
        g.flush();
        pose.popPose();
        Lighting.setupForFlatItems();

        // 3) 清理裁切区内的深度值回 z=0，避免遮挡后续手拿物品或 Tooltip
        RenderSystem.colorMask(false, false, false, false);
        RenderSystem.depthMask(true);
        RenderSystem.depthFunc(GL11.GL_ALWAYS);
        drawDepthQuad(g.pose().last().pose(), cxLocal - CLIP_R - 1f, cyLocal - CLIP_R - 1f,
                cxLocal + CLIP_R + 1f, cyLocal + CLIP_R + 1f, 0.0f);
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.enableCull();

        g.disableScissor();
    }

    private void renderShowcasePlate(GuiGraphics g, int px, int py, int pw, int ph, int mouseX, int mouseY) {
        ShaderInstance shader = XuYuShiShaders.panel();
        if (shader == null) {
            g.blit(PANEL_TEX, px, py, pw, ph, 0f, 0f, TEX_W, TEX_H, TEX_W, TEX_H);
            return;
        }
        float timeSec = (Util.getMillis() - this.openedAtMs) / 1000.0f;
        float normX = Math.max(0f, Math.min(1f, (mouseX - px) / (float) pw));
        float normY = Math.max(0f, Math.min(1f, (mouseY - py) / (float) ph));

        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderTexture(0, PANEL_TEX);
        RenderSystem.setShader(() -> shader);

        var uTime = shader.getUniform("XysTime");
        if (uTime != null) uTime.set(timeSec);
        var uMouse = shader.getUniform("XysMouse");
        if (uMouse != null) uMouse.set(normX, normY);
        var uBlue = shader.getUniform("XysBlueMode");
        if (uBlue != null) uBlue.set(this.blueLerp);
        var uHover = shader.getUniform("XysHover");
        if (uHover != null) uHover.set(this.hoverRed, this.hoverBlue);

        Matrix4f pose = g.pose().last().pose();
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        buf.addVertex(pose, px, py + ph, 0f).setUv(0f, 1f);
        buf.addVertex(pose, px + pw, py + ph, 0f).setUv(1f, 1f);
        buf.addVertex(pose, px + pw, py, 0f).setUv(1f, 0f);
        buf.addVertex(pose, px, py, 0f).setUv(0f, 0f);
        BufferUploader.drawWithShader(buf.buildOrThrow());
        RenderSystem.disableBlend();
    }

    private void renderCenter3DSpear(GuiGraphics g, float cx, float cy) {
        Minecraft mc = this.minecraft;
        if (mc == null) return;
        ItemStack body = this.menu.getBodyStack();
        if (body == null || body.isEmpty()) {
            body = new ItemStack(ModItems.XU_YU_SHI.get());
        }
        // 使用 NONE 上下文跳过 xu_yu_shi.json 的 gui 2D 图标覆盖，直接取 base 的真实 3D 长枪模型
        BakedModel model = mc.getItemRenderer().getModel(body, mc.level, mc.player, 0);
        float timeSec = (Util.getMillis() % 360000L) / 1000.0f;

        g.flush();
        Lighting.setupFor3DItems();
        RenderSystem.enableDepthTest();
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(cx, cy, 180.0f);
        pose.scale(36.0f, -36.0f, 36.0f);
        // 倾角与方案 B 的斜切裂纹（atan(0.27) ≈ 15.1°）呼应，再绕长枪自身中轴缓慢旋转
        pose.mulPose(Axis.ZP.rotationDegrees(-16.0f));
        pose.mulPose(Axis.YP.rotationDegrees(timeSec * 34.0f));
        mc.getItemRenderer().render(body, ItemDisplayContext.NONE, false, pose,
                g.bufferSource(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, model);
        g.flush();
        pose.popPose();
        Lighting.setupForFlatItems();
    }

    private static void fillDiamond(GuiGraphics g, float cx, float cy, float r, int argb) {
        float a = ((argb >>> 24) & 0xFF) / 255f;
        float red = ((argb >>> 16) & 0xFF) / 255f;
        float grn = ((argb >>> 8) & 0xFF) / 255f;
        float blu = (argb & 0xFF) / 255f;

        g.flush();
        Matrix4f pose = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
        buf.addVertex(pose, cx, cy, 0f).setColor(red, grn, blu, a);
        buf.addVertex(pose, cx, cy - r, 0f).setColor(red, grn, blu, a);
        buf.addVertex(pose, cx - r, cy, 0f).setColor(red, grn, blu, a);
        buf.addVertex(pose, cx, cy + r, 0f).setColor(red, grn, blu, a);
        buf.addVertex(pose, cx + r, cy, 0f).setColor(red, grn, blu, a);
        buf.addVertex(pose, cx, cy - r, 0f).setColor(red, grn, blu, a);
        BufferUploader.drawWithShader(buf.buildOrThrow());
        RenderSystem.disableBlend();
    }

    private static void strokeDiamond(GuiGraphics g, float cx, float cy, float rIn, float rOut, int argb) {
        float a = ((argb >>> 24) & 0xFF) / 255f;
        float red = ((argb >>> 16) & 0xFF) / 255f;
        float grn = ((argb >>> 8) & 0xFF) / 255f;
        float blu = (argb & 0xFF) / 255f;

        float[][] dirs = {{0f, -1f}, {1f, 0f}, {0f, 1f}, {-1f, 0f}, {0f, -1f}};
        g.flush();
        Matrix4f pose = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        for (float[] d : dirs) {
            buf.addVertex(pose, cx + d[0] * rOut, cy + d[1] * rOut, 0f).setColor(red, grn, blu, a);
            buf.addVertex(pose, cx + d[0] * rIn, cy + d[1] * rIn, 0f).setColor(red, grn, blu, a);
        }
        BufferUploader.drawWithShader(buf.buildOrThrow());
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static void drawDepthQuad(Matrix4f pose, float x0, float y0, float x1, float y1, float z) {
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        buf.addVertex(pose, x0, y1, z).setColor(0f, 0f, 0f, 1f);
        buf.addVertex(pose, x1, y1, z).setColor(0f, 0f, 0f, 1f);
        buf.addVertex(pose, x1, y0, z).setColor(0f, 0f, 0f, 1f);
        buf.addVertex(pose, x0, y0, z).setColor(0f, 0f, 0f, 1f);
        BufferUploader.drawWithShader(buf.buildOrThrow());
    }

    private static void drawDepthCornerWedges(Matrix4f pose, float cx, float cy, float r, float z) {
        float outer = r + 1.5f;
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        // 左上角三角形
        buf.addVertex(pose, cx - outer, cy - outer, z).setColor(0f, 0f, 0f, 1f);
        buf.addVertex(pose, cx, cy - r, z).setColor(0f, 0f, 0f, 1f);
        buf.addVertex(pose, cx - r, cy, z).setColor(0f, 0f, 0f, 1f);
        // 左上外延补缝
        buf.addVertex(pose, cx - outer, cy - outer, z).setColor(0f, 0f, 0f, 1f);
        buf.addVertex(pose, cx, cy - outer, z).setColor(0f, 0f, 0f, 1f);
        buf.addVertex(pose, cx, cy - r, z).setColor(0f, 0f, 0f, 1f);
        buf.addVertex(pose, cx - outer, cy - outer, z).setColor(0f, 0f, 0f, 1f);
        buf.addVertex(pose, cx - r, cy, z).setColor(0f, 0f, 0f, 1f);
        buf.addVertex(pose, cx - outer, cy, z).setColor(0f, 0f, 0f, 1f);

        // 右上角三角形
        buf.addVertex(pose, cx + outer, cy - outer, z).setColor(0f, 0f, 0f, 1f);
        buf.addVertex(pose, cx + r, cy, z).setColor(0f, 0f, 0f, 1f);
        buf.addVertex(pose, cx, cy - r, z).setColor(0f, 0f, 0f, 1f);
        buf.addVertex(pose, cx + outer, cy - outer, z).setColor(0f, 0f, 0f, 1f);
        buf.addVertex(pose, cx, cy - r, z).setColor(0f, 0f, 0f, 1f);
        buf.addVertex(pose, cx, cy - outer, z).setColor(0f, 0f, 0f, 1f);
        buf.addVertex(pose, cx + outer, cy - outer, z).setColor(0f, 0f, 0f, 1f);
        buf.addVertex(pose, cx + outer, cy, z).setColor(0f, 0f, 0f, 1f);
        buf.addVertex(pose, cx + r, cy, z).setColor(0f, 0f, 0f, 1f);

        // 右下角三角形
        buf.addVertex(pose, cx + outer, cy + outer, z).setColor(0f, 0f, 0f, 1f);
        buf.addVertex(pose, cx, cy + r, z).setColor(0f, 0f, 0f, 1f);
        buf.addVertex(pose, cx + r, cy, z).setColor(0f, 0f, 0f, 1f);
        buf.addVertex(pose, cx + outer, cy + outer, z).setColor(0f, 0f, 0f, 1f);
        buf.addVertex(pose, cx + r, cy, z).setColor(0f, 0f, 0f, 1f);
        buf.addVertex(pose, cx + outer, cy, z).setColor(0f, 0f, 0f, 1f);
        buf.addVertex(pose, cx + outer, cy + outer, z).setColor(0f, 0f, 0f, 1f);
        buf.addVertex(pose, cx, cy + outer, z).setColor(0f, 0f, 0f, 1f);
        buf.addVertex(pose, cx, cy + r, z).setColor(0f, 0f, 0f, 1f);

        // 左下角三角形
        buf.addVertex(pose, cx - outer, cy + outer, z).setColor(0f, 0f, 0f, 1f);
        buf.addVertex(pose, cx - r, cy, z).setColor(0f, 0f, 0f, 1f);
        buf.addVertex(pose, cx, cy + r, z).setColor(0f, 0f, 0f, 1f);
        buf.addVertex(pose, cx - outer, cy + outer, z).setColor(0f, 0f, 0f, 1f);
        buf.addVertex(pose, cx, cy + r, z).setColor(0f, 0f, 0f, 1f);
        buf.addVertex(pose, cx, cy + outer, z).setColor(0f, 0f, 0f, 1f);
        buf.addVertex(pose, cx - outer, cy + outer, z).setColor(0f, 0f, 0f, 1f);
        buf.addVertex(pose, cx - outer, cy, z).setColor(0f, 0f, 0f, 1f);
        buf.addVertex(pose, cx - r, cy, z).setColor(0f, 0f, 0f, 1f);

        BufferUploader.drawWithShader(buf.buildOrThrow());
    }

    private void drawCornerTicks(GuiGraphics g, int x, int y, int w, int h, int len, int color) {
        g.fill(x, y, x + len, y + 1, color);
        g.fill(x, y, x + 1, y + len, color);
        g.fill(x + w - len, y, x + w, y + 1, color);
        g.fill(x + w - 1, y, x + w, y + len, color);
        g.fill(x, y + h - 1, x + len, y + h, color);
        g.fill(x, y + h - len, x + 1, y + h, color);
        g.fill(x + w - len, y + h - 1, x + w, y + h, color);
        g.fill(x + w - 1, y + h - len, x + w, y + h, color);
    }

    private void drawPillTag(GuiGraphics g, Component text, int anchorX, int topY, int border, int color, boolean alignRight) {
        int tw = this.font.width(text);
        int pw = tw + 8;
        int ph = 11;
        int x0 = alignRight ? anchorX - pw : anchorX;
        g.fill(x0, topY, x0 + pw, topY + ph, 0xD80E0C12);
        g.renderOutline(x0, topY, pw, ph, border);
        g.drawString(this.font, text, x0 + 4, topY + 2, color, false);
    }

    private void drawInvCell(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 18, y + 18, 0xFF1A1922);
        g.renderOutline(x, y, 18, 18, 0xFF3A3540);
        g.fill(x + 1, y + 1, x + 17, y + 2, 0xB40A090E);
        g.fill(x + 1, y + 1, x + 2, y + 17, 0xB40A090E);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(this.font, this.title, 8, 5, 0xFFF0E2BF, false);
        Component sub = Component.translatable("screen.lensouls.xuyushi.subtitle");
        g.drawString(this.font, sub, this.imageWidth - 8 - this.font.width(sub), 6, 0xFFB5AB99, false);
        g.drawString(this.font, this.playerInventoryTitle, 17, 127, 0xFFACA59B, false);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        this.renderTooltip(g, mouseX, mouseY);
    }
}

package com.plumejade.lensouls.combat.xuyushi;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.plumejade.lensouls.combat.ronin.RoninActionPacket;
import com.plumejade.lensouls.combat.ronin.RoninSwordArtsHandler;
import com.plumejade.lensouls.combat.ronin.client.RoninClientHud;
import com.plumejade.lensouls.item.ModItems;
import com.plumejade.lensouls.combat.vfx.CombatMotion;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * 「虚与实」Tab 整合轮盘（视觉与缓动与 {@code AbilityRadialScreen} 保持同一暗色圆环风格）。
 * 静默切换武器：不触发切换技、不进入冷却。
 */
@OnlyIn(Dist.CLIENT)
public class XuYuShiRadialScreen extends Screen {

    private static final double BASE_OUTER = 76.0;
    private static final double OUTER_PER_ITEM = 3.0;
    private static final int SCALE_START = 4;
    private static final double RING_THICKNESS = 30.0;
    private static final double DEADZONE = 22.0;
    private static final double SLICE_GAP_DEG = 2.0;
    private static final double HOVER_GROW = 0.08;
    private static final long OPEN_MS = 190L;
    private static final float GROW_MS = 100f;
    private static final float SWEEP_MS = 180f;

    private static final int RING_COLOR = 0xAA000000;
    private static final int BORDER_COLOR = 0x33FFFFFF;
    private static final int HOVER_FILL = 0x55FFFFFF;
    private static final int ACTIVE_COLOR = 0xFF54FC54;
    private static final double BORDER_W = 1.5;

    private record Entry(Component label, Component subLabel, ItemStack icon, boolean active,
                         boolean emptySlot, int accentColor, Runnable action) {}

    private final List<Entry> entries = new ArrayList<>();
    private final Component hintText = Component.translatable("screen.lensouls.xuyushi.wheel_hint");
    private final Component emptyText = Component.translatable("screen.lensouls.xuyushi.wheel_empty");
    private static XuYuShiRadialScreen closing;
    private long closedAtMs;
    private float visibility;
    private final long openedAtMs;
    private final SliceAnim anim = new SliceAnim();

    private int hovered = -1;

    public XuYuShiRadialScreen() {
        super(Component.translatable("screen.lensouls.xuyushi_wheel"));
        long now = Util.getMillis();
        openedAtMs = now - (closing == null ? 0 : Math.round(OPEN_MS * closing.fadeAt(now)));
        clearFade();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;

        ItemStack held = mc.player.getMainHandItem();
        RegistryAccess access = mc.level.registryAccess();
        String activeSlot = XuYuShiData.getActiveSlot(held);

        ItemStack bodyStack = XuYuShiData.getDisplaySlotStack(held, XuYuShiData.SLOT_BODY, access);
        if (bodyStack.isEmpty()) bodyStack = new ItemStack(ModItems.XU_YU_SHI.get());
        CompoundTag heldRoot = XuYuShiData.readRoot(held);
        boolean blueBody = XuYuShiData.SLOT_RED.equals(activeSlot)
                || (XuYuShiData.SLOT_BODY.equals(activeSlot) && heldRoot != null && heldRoot.getBoolean(XuYuShiData.KEY_BLUE_BODY));
        if (blueBody && bodyStack.getItem() instanceof XuYuShiItem) {
            CompoundTag visualRoot = new CompoundTag();
            visualRoot.putBoolean(XuYuShiData.KEY_BLUE_BODY, true);
            XuYuShiData.writeRoot(bodyStack, visualRoot);
        }
        entries.add(new Entry(
                Component.translatable("xuyushi.lensouls.slot.body"),
                bodyStack.getHoverName(),
                bodyStack,
                XuYuShiData.SLOT_BODY.equals(activeSlot),
                false,
                0xFFE6C88A,
                () -> PacketDistributor.sendToServer(
                        new XuYuShiActionPacket(XuYuShiActionPacket.ACTION_SELECT_SLOT, XuYuShiData.SLOT_BODY))));

        ItemStack redStack = XuYuShiData.getDisplaySlotStack(held, XuYuShiData.SLOT_RED, access);
        entries.add(new Entry(
                Component.translatable("xuyushi.lensouls.slot.red"),
                redStack.isEmpty() ? emptyText : redStack.getHoverName(),
                redStack,
                XuYuShiData.SLOT_RED.equals(activeSlot),
                redStack.isEmpty(),
                0xFFE55353,
                () -> PacketDistributor.sendToServer(
                        new XuYuShiActionPacket(XuYuShiActionPacket.ACTION_SELECT_SLOT, XuYuShiData.SLOT_RED))));

        ItemStack blueStack = XuYuShiData.getDisplaySlotStack(held, XuYuShiData.SLOT_BLUE, access);
        entries.add(new Entry(
                Component.translatable("xuyushi.lensouls.slot.blue"),
                blueStack.isEmpty() ? emptyText : blueStack.getHoverName(),
                blueStack,
                XuYuShiData.SLOT_BLUE.equals(activeSlot),
                blueStack.isEmpty(),
                0xFF56C2F5,
                () -> PacketDistributor.sendToServer(
                        new XuYuShiActionPacket(XuYuShiActionPacket.ACTION_SELECT_SLOT, XuYuShiData.SLOT_BLUE))));

        if (RoninSwordArtsHandler.hasRoninPermission(mc.player)) {
            boolean toSwift = RoninClientHud.currentMode().index() == 0;
            entries.add(new Entry(
                    Component.translatable(toSwift ? "hud.lensouls.ronin.to_swift" : "hud.lensouls.ronin.to_power"),
                    Component.translatable("screen.lensouls.xuyushi.wheel_ronin_hint"),
                    new ItemStack(toSwift ? Items.IRON_SWORD : Items.NETHERITE_SWORD),
                    false,
                    false,
                    0xFF9AF2B2,
                    () -> PacketDistributor.sendToServer(
                            new RoninActionPacket(RoninActionPacket.ACTION_TOGGLE_MODE, 0))));
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // 背景和扇区在同一处绘制，松开按键后只保留画面，不占用输入。
    }

    public static void clearFade() {
        closing = null;
    }

    private float fadeAt(long now) {
        return Math.max(0, visibility - (now - closedAtMs) / 175f);
    }

    public static void drawFade(GuiGraphics g, Minecraft mc) {
        if (closing == null) return;
        float amount = closing.fadeAt(Util.getMillis());
        if (mc.screen != null || amount <= 0) {
            clearFade();
            return;
        }
        closing.drawWheel(g, amount);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        long now = Util.getMillis();
        visibility = Math.min(1f, (now - openedAtMs) / (float) OPEN_MS);
        if (entries.isEmpty()) return;
        hovered = pickSector(mouseX, mouseY, width / 2, height / 2, entries.size());
        anim.tick(now, hovered, entries.size());
        drawWheel(g, visibility);
    }

    private void drawWheel(GuiGraphics g, float amount) {
        int cx = g.guiWidth() / 2;
        int cy = g.guiHeight() / 2;
        int count = entries.size();
        if (count == 0) return;
        float fade = CombatMotion.ease(amount);
        if (fade < 0.002f) return;
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), scaleAlpha(0x40000000, fade));
        g.flush();
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        float scale = 0.90f + 0.10f * fade;
        g.pose().scale(scale, scale, 1f);
        g.pose().translate(-cx, -cy, 0);
        double outer = BASE_OUTER + Math.max(0, count - SCALE_START) * OUTER_PER_ITEM;
        double inner = Math.max(10.0, outer - RING_THICKNESS);

        double step = Math.PI * 2.0 / count;

        for (int i = 0; i < count; i++) {
            double a0 = -Math.PI / 2.0 + i * step;
            double a1 = a0 + step;
            double localGap = Math.min(Math.toRadians(SLICE_GAP_DEG), (a1 - a0) * 0.5);
            a0 += localGap * 0.5;
            a1 -= localGap * 0.5;
            if (a1 <= a0) continue;

            Entry e = entries.get(i);
            double rOuter = outer * (1.0 + HOVER_GROW * anim.growOf(i));

            fillRingSector(g, cx, cy, inner, rOuter, a0, a1, scaleAlpha(RING_COLOR, fade));
            fillRingSector(g, cx, cy, rOuter - BORDER_W, rOuter, a0, a1, scaleAlpha(BORDER_COLOR, fade));
            if (e.active()) {
                fillRingSector(g, cx, cy, rOuter - BORDER_W - 0.5, rOuter, a0, a1, scaleAlpha(ACTIVE_COLOR, fade));
            }
            if (!e.emptySlot()) {
                float sweep = anim.sweepOf(i);
                if (sweep > 0f) {
                    double fillOuter = e.active() ? rOuter - BORDER_W : rOuter;
                    double filledOuter = inner + (fillOuter - inner) * sweep;
                    fillRingSector(g, cx, cy, inner, filledOuter, a0, a1, scaleAlpha(HOVER_FILL, fade));
                }
            }
        }

        double rMidBase = (inner + outer) * 0.5;
        for (int i = 0; i < count; i++) {
            Entry e = entries.get(i);
            double ang = -Math.PI / 2.0 + (i + 0.5) * step;
            double rMid = rMidBase * (1.0 + HOVER_GROW * 0.5 * anim.growOf(i));
            int ix = cx + (int) Math.round(Math.cos(ang) * rMid);
            int iy = cy + (int) Math.round(Math.sin(ang) * rMid);
            if (!e.emptySlot() && !e.icon().isEmpty()) {
                g.pose().pushPose();
                g.pose().translate(ix, iy, 0);
                float iconScale = (float)Math.sqrt(fade);
                g.pose().scale(iconScale, iconScale, 1f);
                g.setColor(1f, 1f, 1f, fade);
                g.renderItem(e.icon(), -8, -8);
                g.pose().popPose();
                g.setColor(1f, 1f, 1f, 1f);
            } else {
                // 使用 MC 原版像素下划线 "_" 几何字形（避开 ModernUI 将破折号渲染成圆角横杠）
                int alpha = (int) (Math.min(1f, fade) * 200f);
                int shadowA = (int) (Math.min(1f, fade) * 140f);
                int rgb = e.accentColor() & 0x00FFFFFF;
                int x0 = ix - 3;
                int y0 = iy + 2;
                g.fill(x0 + 1, y0 + 1, x0 + 7, y0 + 2, (shadowA << 24));
                g.fill(x0, y0, x0 + 6, y0 + 1, (alpha << 24) | rgb);
            }
        }

        if (fade > 0.025f) renderCenterLabel(g, cx, cy, fade);
        g.pose().popPose();
    }

    private void renderCenterLabel(GuiGraphics g, int cx, int cy, float fade) {
        int alpha = (int) (Math.min(1f, fade) * 255f);
        int subAlpha = (int) (Math.min(1f, fade) * 185f);
        if (hovered >= 0 && hovered < entries.size()) {
            Entry e = entries.get(hovered);
            g.drawCenteredString(this.font, e.label(), cx, cy - 6, (alpha << 24) | 0x00FFFFFF);
            int subColor = e.emptySlot() ? 0x00888888 : (e.accentColor() & 0x00FFFFFF);
            g.drawCenteredString(this.font, e.subLabel(), cx, cy + 5, (subAlpha << 24) | subColor);
        } else {
            g.drawCenteredString(this.font, this.title, cx, cy - 6, (alpha << 24) | 0x00DDDDDD);
            g.drawCenteredString(this.font, hintText, cx, cy + 5, (subAlpha << 24) | 0x00AAAAAA);
        }
    }

    public void onWheelKeyReleased() {
        if (hovered >= 0 && hovered < entries.size()) {
            Entry e = entries.get(hovered);
            if (!e.emptySlot() && !e.active()) {
                if (hovered < 3) com.plumejade.lensouls.combat.vfx.CombatHandAnimator.prepareSwitch();
                e.action().run();
            }
        }
        onClose();
    }

    @Override
    public void onClose() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen == this) {
            closedAtMs = Util.getMillis();
            closing = this;
            mc.setScreen(null);
        }
    }

    private int pickSector(int mouseX, int mouseY, int cx, int cy, int count) {
        double dx = mouseX - cx;
        double dy = mouseY - cy;
        if (dx * dx + dy * dy < DEADZONE * DEADZONE) return -1;
        double ang = Math.atan2(dy, dx) + Math.PI / 2.0;
        double full = Math.PI * 2.0;
        while (ang < 0) ang += full;
        while (ang >= full) ang -= full;
        int idx = (int) Math.floor(ang / (full / count));
        return (idx < 0 || idx >= count) ? -1 : idx;
    }

    private static final class SliceAnim {
        private long lastMs = 0L;
        private int count = 0;
        private float[] grow = new float[0];
        private float[] sweep = new float[0];

        void tick(long nowMs, int hovered, int n) {
            if (n != count) {
                count = Math.max(0, n);
                grow = new float[count];
                sweep = new float[count];
            }
            long dt = lastMs == 0L ? 16L : Math.max(1L, nowMs - lastMs);
            lastMs = nowMs;
            float kGrow = 1f - (float)Math.exp(-2.5f * dt / GROW_MS);
            float kSweep = 1f - (float)Math.exp(-2.5f * dt / SWEEP_MS);
            for (int i = 0; i < count; i++) {
                float target = i == hovered ? 1f : 0f;
                grow[i] += (target - grow[i]) * kGrow;
                sweep[i] += (target - sweep[i]) * kSweep;
                if (Math.abs(grow[i] - target) < 0.001f) grow[i] = target;
                if (Math.abs(sweep[i] - target) < 0.001f) sweep[i] = target;
            }
        }

        float growOf(int i) {
            return i >= 0 && i < grow.length ? grow[i] : 0f;
        }

        float sweepOf(int i) {
            return i >= 0 && i < sweep.length ? sweep[i] : 0f;
        }
    }

    private static int scaleAlpha(int argb, float scale) {
        int a = (argb >>> 24) & 0xFF;
        int na = Math.max(0, Math.min(255, Math.round(a * Math.max(0f, Math.min(1f, scale)))));
        return (argb & 0x00FFFFFF) | (na << 24);
    }

    private static void fillRingSector(GuiGraphics g, int cx, int cy, double rInner, double rOuter,
                                       double a0, double a1, int argb) {
        if (a1 <= a0 || rOuter <= rInner) return;
        int segs = Math.max(12, (int) Math.ceil((a1 - a0) * 48));

        float a = ((argb >>> 24) & 0xFF) / 255f;
        float r = ((argb >>> 16) & 0xFF) / 255f;
        float gn = ((argb >>> 8) & 0xFF) / 255f;
        float b = (argb & 0xFF) / 255f;

        Matrix4f pose = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionColorShader);

        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i <= segs; i++) {
            double t = (double) i / (double) segs;
            double ang = a0 + (a1 - a0) * t;
            float cos = (float) Math.cos(ang);
            float sin = (float) Math.sin(ang);
            buf.addVertex(pose, (float) (cx + cos * rOuter), (float) (cy + sin * rOuter), 0).setColor(r, gn, b, a);
            buf.addVertex(pose, (float) (cx + cos * rInner), (float) (cy + sin * rInner), 0).setColor(r, gn, b, a);
        }
        BufferUploader.drawWithShader(buf.buildOrThrow());
        RenderSystem.disableBlend();
    }
}

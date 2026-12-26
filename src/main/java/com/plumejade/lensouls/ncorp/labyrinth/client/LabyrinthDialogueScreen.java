package com.plumejade.lensouls.ncorp.labyrinth.client;

import com.plumejade.lensouls.ncorp.labyrinth.LabyrinthWire;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.lwjgl.glfw.GLFW;

import static com.plumejade.lensouls.ncorp.labyrinth.Labyrinth.TALK;

/**
 * N公司暗房血色对话框（固定呈现「....这不是我的经验....」）。
 * 确认后进入抽搐过场，面板向右下方柔和滑出淡隐。
 */
@OnlyIn(Dist.CLIENT)
public final class LabyrinthDialogueScreen extends Screen {

    private final String fullText;
    private final String speakerText;
    private final double openedAt;
    private final double[] reveal;
    private boolean skipped;
    private double dismissAt = -1.0D;
    private boolean confirmed;
    private boolean closed;

    public LabyrinthDialogueScreen() {
        super(Component.translatable("entity.lensouls.level2_staff_boss"));
        this.fullText = Component.translatable("labyrinth.lensouls.dialogue_line").getString();
        this.speakerText = Component.translatable("entity.lensouls.level2_staff_boss").getString();
        this.openedAt = LabyrinthClient.session;
        reveal = new double[fullText.length() + 1];
        for (int i = 0; i < fullText.length(); i++) {
            char c = fullText.charAt(i);
            reveal[i + 1] = reveal[i] + (".,!?\u3002\uff0c\u2026".indexOf(c) >= 0 ? 0.085 : 0.055);
        }
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int mx, int my, float pt) {}

    void beginDismiss() {
        if (dismissAt < 0.0D) dismissAt = LabyrinthClient.session;
    }

    void forceClose() {
        closed = true;
        LabyrinthClient.mc().setScreen(null);
    }

    @Override
    public void onClose() {
        if (!confirmed && !closed && LabyrinthClient.stage() == TALK) {
            closed = true;
            LabyrinthClient.sendInput(LabyrinthWire.Input.CLOSE);
        }
        super.onClose();
    }

    private void confirm() {
        if (confirmed || closed) return;
        double age = LabyrinthClient.session - openedAt;
        if (!skipped && age < reveal[fullText.length()]) {
            skipped = true;
            return;
        }
        confirmed = true;
        beginDismiss();
        LabyrinthClient.sendInput(LabyrinthWire.Input.CONFIRM);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button == 0) {
            confirm();
            return true;
        }
        return false;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_ENTER) {
            confirm();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        double now = LabyrinthClient.session;
        double age = now - openedAt;
        float enter = smooth(age / 0.32);
        float exit = dismissAt < 0 ? 0 : smooth((now - dismissAt) / 0.35);
        if (exit >= 1) {
            if (!closed) forceClose();
            return;
        }
        float a = enter * (1 - exit);
        if (a < 0.022F) return;
        int w = Math.min(380, width - 32);
        int h = 68;
        int shown = skipped ? fullText.length() : 0;
        while (shown < fullText.length() && age >= reveal[shown + 1]) shown++;
        float pulse = 0.5F + 0.5F * (float) Math.sin(now * 4.2);
        g.pose().pushPose();
        g.pose().translate((width - w) / 2, height - 22 - h + 10 * (1 - enter) + 14 * exit, 0);
        panel(g, w, h, a, smooth(age / 0.55));
        enamel(g, a);
        g.drawString(font, speakerText, 21, 10, tint(a, 245, 0xF08478), false);
        String label = "REC // N-CORP 02";
        int rec = w - 12 - font.width(label);
        if (rec > 38 + font.width(speakerText)) {
            g.fill(rec - 11, 11, rec - 4, 18, tint(a, 22 + 30 * pulse, 0xF83832));
            g.fill(rec - 9, 13, rec - 6, 16, tint(a, 145 + 110 * pulse, 0xFF5142));
            g.fill(rec - 9, 13, rec - 8, 14, tint(a, 210, 0xFFC2A3));
            g.drawString(font, label, rec, 10, tint(a, 190, 0xC69D95), false);
        }
        if (shown > 0) {
            float size = Math.min(1.18F, (w - 40F) / Math.max(1, font.width(fullText)));
            g.pose().pushPose();
            g.pose().translate(15, 33, 0);
            g.pose().scale(size, size, 1);
            String line = fullText.substring(0, shown);
            if (exit > 0.12F && exit < 0.35F) {
                g.drawString(font, line, 2, 0, tint(a, 105, 0xF52D3C), false);
            }
            g.drawString(font, line, 0, 0, tint(a, 252, 0xFFF0DB), false);
            g.pose().popPose();
        }
        if (shown == fullText.length()) {
            g.pose().pushPose();
            g.pose().translate(w - 15, h - 12 - pulse * 1.5F, 0);
            float scale = 1 - exit * 0.55F;
            g.pose().scale(scale, scale, 1);
            g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(45));
            g.fill(-3, -3, 3, 3, tint(a, 15 + 45 * pulse + exit * 190, 0xFF3324));
            g.renderOutline(-3, -3, 6, 6, tint(a, 155 + 100 * pulse, exit > 0 ? 0xFFE1CD : 0xED6554));
            g.pose().popPose();
        }
        g.pose().popPose();
    }

    private static float smooth(double x) {
        float u = (float) Mth.clamp(x, 0, 1);
        return u * u * (3 - 2 * u);
    }

    private static int tint(float a, float strength, int rgb) {
        return (Math.round(a * strength) << 24) | rgb;
    }

    private static void panel(GuiGraphics g, int w, int h, float a, float sweep) {
        g.fillGradient(-2, h, w + 2, h + 6, tint(a, 105, 0), 0);
        g.fillGradient(0, 0, w, h, tint(a, 230, 0x24191C), tint(a, 239, 0x0E0A0F));
        g.fillGradient(1, 1, w - 1, 23, tint(a, 28, 0xAB5452), 0x00AB5452);
        // Fixed grain coordinates leave the text band clean, even while sliding.
        for (int i = 1; i <= 84; i++) {
            int x = 3 + (i * 7919 % 997) * (w - 10) / 997;
            int y = 2 + i * 43 % (h - 5);
            if (y >= 30 && y <= 46) continue;
            g.fill(x, y, x + (i % 11 == 0 ? 6 : 1), y + 1, tint(a, 9 + i % 8, 0xEACDBA));
        }
        g.renderOutline(0, 0, w, h, tint(a, 155, 0x723C40));
        g.fill(1, 0, w - 1, 1, tint(a, 122, 0xD29887));
        g.fill(10, 24, w - 10, 25, tint(a, 48, 0xAC6964));
        for (int i = 0; i < 12; i++) {
            int x = 2 + (i * 37 % 101) * (w - 8) / 101;
            g.fill(x, 0, x + 2 + i % 4, 1, tint(a, 106, i % 3 == 0 ? 0xE3C2A8 : 0x301E21));
        }
        int center = Math.round((w + 48) * sweep) - 24;
        for (int x = Math.max(1, center - 24); x < Math.min(w, center + 24); x++) {
            g.fill(x, 0, x + 1, 1, tint(a, 205 * (1 - Math.abs(x - center) / 24F), 0xFFF1CC));
        }
    }

    private static void enamel(GuiGraphics g, float a) {
        // Recessed steel backing, chipped lacquer and exposed bevel.
        g.fill(9, 7, 16, 21, tint(a, 195, 0x090708));
        g.fillGradient(10, 8, 15, 20, tint(a, 255, 0xBBACA0), tint(a, 255, 0x635959));
        g.fillGradient(11, 8, 15, 19, tint(a, 255, 0xF06450), tint(a, 255, 0x8F2223));
        g.fill(14, 10, 15, 19, tint(a, 146, 0x4F131A));
        g.fill(10, 11, 11, 18, tint(a, 229, 0xB8302C));
        g.fill(13, 8, 15, 9, tint(a, 255, 0x817773));
        g.fill(12, 13, 14, 14, tint(a, 198, 0xCCB6A5));
        g.fill(11, 14, 12, 15, tint(a, 220, 0x452225));
        g.fill(10, 18, 12, 20, tint(a, 216, 0x30272B));
    }
}

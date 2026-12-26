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
    private double openedAt;
    private double dismissAt = -1.0D;
    private boolean confirmed;
    private boolean closed;

    public LabyrinthDialogueScreen() {
        super(Component.translatable("entity.lensouls.level2_staff_boss"));
        this.fullText = Component.translatable("labyrinth.lensouls.dialogue_line").getString();
        this.speakerText = Component.translatable("entity.lensouls.level2_staff_boss").getString();
        this.openedAt = LabyrinthClient.session;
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
        if (age < fullText.length() * 0.055D) {
            // 先跳过打字机直接显示全文
            openedAt = LabyrinthClient.session - 5.0D;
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
        float alpha = Mth.clamp((float) ((now - openedAt) / 0.25D), 0.0F, 1.0F);
        float slideY = (1.0F - alpha) * 14.0F;

        if (dismissAt >= 0.0D) {
            float d = Mth.clamp((float) ((now - dismissAt) / 0.38D), 0.0F, 1.0F);
            alpha *= (1.0F - d);
            slideY += d * 24.0F;
            if (d >= 1.0F && !closed) {
                forceClose();
                return;
            }
        }

        int boxW = Math.min(380, width - 48);
        int boxH = 74;
        int x1 = (width - boxW) / 2;
        int y1 = height - 22 - boxH + Math.round(slideY);
        int x2 = x1 + boxW;
        int y2 = y1 + boxH;

        int bgA = Mth.clamp(Math.round(alpha * 218), 0, 255);
        int borderA = Mth.clamp(Math.round(alpha * 195), 0, 255);
        int barA = Mth.clamp(Math.round(alpha * 255), 0, 255);
        int txtA = Mth.clamp(Math.round(alpha * 245), 0, 255);
        int spkA = Mth.clamp(Math.round(alpha * 235), 0, 255);
        int recA = Mth.clamp(Math.round(alpha * 115), 0, 255);
        int hintA = Mth.clamp(Math.round(alpha * (110 + 90 * (0.5F + 0.5F * (float) Math.sin(now * 5.0D)))), 0, 255);

        int bgCol = (bgA << 24) | 0x0C0608;
        int borderCol = (borderA << 24) | 0x8F1020;
        int barCol = (barA << 24) | 0xE61C2E;
        int txtCol = (txtA << 24) | 0xF2E8EA;
        int spkCol = (spkA << 24) | 0xFF5C6C;
        int recCol = (recA << 24) | 0xAA666E;
        int hintCol = (hintA << 24) | 0xE61C2E;

        g.fill(x1, y1, x2, y2, bgCol);
        // 上下细边框 + 左侧猩红竖条
        g.fill(x1, y1, x2, y1 + 1, borderCol);
        g.fill(x1, y2 - 1, x2, y2, borderCol);
        g.fill(x1, y1, x1 + 3, y2, barCol);

        // Minecraft Font.adjustColor() 将 alphaByte <= 3 强制视为 0xFF 满不透明，逐项守卫 >= 4
        if (spkA >= 4) {
            g.drawString(font, speakerText, x1 + 12, y1 + 10, spkCol, false);
        }
        if (recA >= 4) {
            g.drawString(font, "REC // N-CORP 02", x2 - 96, y1 + 10, recCol, false);
        }

        int shownChars = Mth.clamp((int) Math.floor((now - openedAt) / 0.055D), 0, fullText.length());
        if (txtA >= 4 && shownChars > 0) {
            String shown = fullText.substring(0, shownChars);
            float jitterX = (float) Math.sin(now * 41.0D) * 0.45F;
            g.pose().pushPose();
            g.pose().translate(x1 + 14 + jitterX, y1 + 34, 0.0F);
            g.drawString(font, shown, 0, 0, txtCol, false);
            g.pose().popPose();
        }

        if (shownChars >= fullText.length() && dismissAt < 0.0D && hintA >= 4) {
            g.drawString(font, "▶", x2 - 18, y2 - 16, hintCol, false);
        }
    }
}

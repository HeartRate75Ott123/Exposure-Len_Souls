package com.plumejade.lensouls.mixin.client;

import com.plumejade.lensouls.client.menu.MenuArt;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * Re-layouts JoinMultiplayerScreen into the same Skyrim-inspired split view as Singleplayer:
 * Left (~62%): header + full-height server list.
 * Right (~34%): hairline divider + vertical frameless action column.
 */
@Mixin(value = JoinMultiplayerScreen.class, priority = 1200)
public abstract class WandererMultiplayerMixin extends Screen {

    @Shadow protected ServerSelectionList serverSelectionList;
    @Shadow private Button editButton;
    @Shadow private Button selectButton;
    @Shadow private Button deleteButton;

    @Unique private int lensouls$divY1;
    @Unique private int lensouls$divY2;
    @Unique private int lensouls$rightX;
    @Unique private int lensouls$rightW;

    protected WandererMultiplayerMixin(Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void lensouls$applySkyrimLayout(CallbackInfo ci) {
        int margin = MenuArt.archiveMarginX(this.width);
        int split = MenuArt.archiveSplitX(this.width);
        int leftW = Math.max(180, split - margin - 14);

        if (this.serverSelectionList != null) {
            this.serverSelectionList.setRectangle(leftW, Math.max(80, this.height - 64), margin, 46);
        }

        int rx = split + 20;
        int rw = Math.min(188, Math.max(108, this.width - rx - margin));
        this.lensouls$rightX = rx;
        this.lensouls$rightW = rw;

        Button directBtn = null;
        Button addBtn = null;
        Button refreshBtn = null;
        Button backBtn = null;
        List<Button> extraButtons = new ArrayList<>();
        Component directLabel = Component.translatable("selectServer.direct");
        Component addLabel = Component.translatable("selectServer.add");
        Component refreshLabel = Component.translatable("selectServer.refresh");

        for (var child : this.children()) {
            if (child instanceof Button btn) {
                if (btn == this.selectButton || btn == this.editButton || btn == this.deleteButton) continue;
                if (btn.getMessage().equals(CommonComponents.GUI_BACK)) backBtn = btn;
                else if (directBtn == null && btn.getMessage().equals(directLabel)) directBtn = btn;
                else if (addBtn == null && btn.getMessage().equals(addLabel)) addBtn = btn;
                else if (refreshBtn == null && btn.getMessage().equals(refreshLabel)) refreshBtn = btn;
                else extraButtons.add(btn);
            }
        }

        int y = Math.max(66, Math.round(this.height * 0.22f));
        if (this.selectButton != null) { this.selectButton.setRectangle(rw, 24, rx, y); y += 27; }
        if (directBtn != null) { directBtn.setRectangle(rw, 22, rx, y); y += 25; }
        if (addBtn != null) { addBtn.setRectangle(rw, 22, rx, y); y += 28; }
        this.lensouls$divY1 = y;
        y += 10;

        for (Button sub : new Button[]{this.editButton, this.deleteButton, refreshBtn}) {
            if (sub != null) { sub.setRectangle(rw, 20, rx, y); y += 23; }
        }
        for (Button extra : extraButtons) {
            extra.setRectangle(rw, 20, rx, y);
            y += 23;
        }
        this.lensouls$divY2 = y + 4;
        y += 14;

        if (backBtn != null) {
            int backY = Math.min(this.height - 32, Math.max(y, this.height - 44));
            backBtn.setRectangle(rw, 22, rx, backY);
        }
    }

    @Redirect(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;drawCenteredString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"
            )
    )
    private void lensouls$drawLeftHeader(GuiGraphics g, Font font, Component text, int centerX, int y, int color) {
        int margin = MenuArt.archiveMarginX(this.width);
        int split = MenuArt.archiveSplitX(this.width);
        int leftW = Math.max(180, split - margin - 14);
        MenuArt.leftText(g, text, margin + 4, 18, 1.35f, leftW - 10, MenuArt.IVORY);
        MenuArt.leftText(g, Component.literal("联机清单"), this.lensouls$rightX + 8, 48, 0.95f, this.lensouls$rightW, 0xff8cb0c7);
        MenuArt.horizontalHairline(g, this.lensouls$rightX + 4, this.lensouls$rightX + this.lensouls$rightW - 12, this.lensouls$divY1, MenuArt.ICE, 0.25f, true);
        MenuArt.horizontalHairline(g, this.lensouls$rightX + 4, this.lensouls$rightX + this.lensouls$rightW - 12, this.lensouls$divY2, MenuArt.ICE, 0.25f, true);
    }
}

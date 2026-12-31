package com.plumejade.lensouls.mixin.client;

import com.plumejade.lensouls.client.menu.MenuArt;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldSelectionList;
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
 * Re-layouts SelectWorldScreen into a Skyrim-inspired split view:
 * Left (~62%): clean header, borderless underline search, full-height world archive list.
 * Right (~34%): vertical hairline divider + vertical frameless action column.
 * Reuses the real vanilla/modded widget instances so pinning, playtime, and mod hooks keep working.
 */
@Mixin(value = SelectWorldScreen.class, priority = 1200)
public abstract class WandererSelectWorldMixin extends Screen {

    @Shadow private Button deleteButton;
    @Shadow private Button selectButton;
    @Shadow private Button renameButton;
    @Shadow private Button copyButton;
    @Shadow protected EditBox searchBox;
    @Shadow private WorldSelectionList list;

    @Unique private int lensouls$divY1;
    @Unique private int lensouls$divY2;
    @Unique private int lensouls$rightX;
    @Unique private int lensouls$rightW;

    protected WandererSelectWorldMixin(Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void lensouls$applySkyrimLayout(CallbackInfo ci) {
        int margin = MenuArt.archiveMarginX(this.width);
        int split = MenuArt.archiveSplitX(this.width);
        int leftW = Math.max(180, split - margin - 14);

        if (this.searchBox != null) {
            this.searchBox.setBordered(false);
            this.searchBox.setRectangle(leftW - 14, 16, margin + 6, 44);
            this.searchBox.setHint(Component.literal("搜索世界...").withStyle(s -> s.withColor(0x7c95ab)));
        }
        if (this.list != null) {
            this.list.setRectangle(leftW, Math.max(80, this.height - 84), margin, 66);
        }

        int rx = split + 20;
        int rw = Math.min(188, Math.max(108, this.width - rx - margin));
        this.lensouls$rightX = rx;
        this.lensouls$rightW = rw;

        Button createBtn = null;
        Button backBtn = null;
        List<Button> extraButtons = new ArrayList<>();
        for (var child : this.children()) {
            if (child instanceof Button btn) {
                if (btn == this.selectButton || btn == this.renameButton || btn == this.copyButton || btn == this.deleteButton) {
                    continue;
                }
                if (btn.getMessage().equals(CommonComponents.GUI_BACK)) {
                    backBtn = btn;
                } else if (createBtn == null && btn.getMessage().equals(Component.translatable("selectWorld.create"))) {
                    createBtn = btn;
                } else {
                    extraButtons.add(btn);
                }
            }
        }

        int y = Math.max(76, Math.round(this.height * 0.28f));
        if (this.selectButton != null) {
            this.selectButton.setRectangle(rw, 24, rx, y);
            y += 28;
        }
        if (createBtn != null) {
            createBtn.setRectangle(rw, 24, rx, y);
            y += 30;
        }
        this.lensouls$divY1 = y;
        y += 10;

        for (Button sub : new Button[]{this.renameButton, this.copyButton, this.deleteButton}) {
            if (sub != null) {
                sub.setRectangle(rw, 20, rx, y);
                y += 23;
            }
        }
        for (Button extra : extraButtons) {
            if (extra instanceof AbstractWidget w) {
                w.setRectangle(rw, 20, rx, y);
                y += 23;
            }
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
        MenuArt.leftText(g, text, margin + 4, 17, 1.35f, leftW - 10, MenuArt.IVORY);
        // Subtle underline for borderless search input
        MenuArt.horizontalHairline(g, margin + 4, margin + leftW - 6, 59, MenuArt.ICE, 0.42f, true);
        // Right column quiet header & section rules
        MenuArt.leftText(g, Component.literal("旅途档案"), this.lensouls$rightX + 8, 48, 0.95f, this.lensouls$rightW, 0xff8cb0c7);
        MenuArt.horizontalHairline(g, this.lensouls$rightX + 4, this.lensouls$rightX + this.lensouls$rightW - 12, this.lensouls$divY1, MenuArt.ICE, 0.25f, true);
        MenuArt.horizontalHairline(g, this.lensouls$rightX + 4, this.lensouls$rightX + this.lensouls$rightW - 12, this.lensouls$divY2, MenuArt.ICE, 0.25f, true);
    }
}

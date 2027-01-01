package com.plumejade.lensouls.gui;

import com.plumejade.lensouls.client.render.ReinforceBackground;
import com.plumejade.lensouls.combat.ElementFusionHelper;
import com.plumejade.lensouls.config.ItemElementActivityLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * 元素融合选物页：复用 {@link ReinforceSelectScreen} 的 9×5 网格与背景，
 * 按基底/副武器模式实时标绿可用武器、标红不可融物品并在悬停提示里说明原因。
 */
public class ElementFusionSelectScreen extends Screen {

    private static final int SLOT = 20;
    private static final int PAD_TOP = 16;
    private static final int PAGE_BG = 0xFF1E1E1E;
    private static final int CELL_BG = 0xD80F0F0F;
    private static final int CELL_HOVER = 0xE62A2A2A;
    private static final int BORDER_VALID = 0xFF55FF55;
    private static final int BORDER_HOVER = 0xFF6A6A6A;
    private static final int TEXT = 0xFFFDFEFD;
    private static final int TEXT_DIM = 0xFFB0B0B0;
    private static final int INVALID_TINT = 0x88FF3030;

    private final ElementFusionScreen parent;
    private final ReinforceMenu menu;
    private final boolean selectingBase;
    private final int baseSlot;
    private final int donorSlot;

    public ElementFusionSelectScreen(ElementFusionScreen parent, ReinforceMenu menu,
                                     boolean selectingBase, int baseSlot, int donorSlot) {
        super(Component.translatable(selectingBase
                ? "screen.lensouls.fusion.select_base" : "screen.lensouls.fusion.select_donor"));
        this.parent = parent;
        this.menu = menu;
        this.selectingBase = selectingBase;
        this.baseSlot = baseSlot;
        this.donorSlot = donorSlot;
    }

    private int gridX() {
        return (this.width - SLOT * 9) / 2;
    }

    private int gridY() {
        return (this.height - SLOT * 5) / 2 + 4;
    }

    private int[] cellPos(int inventoryIndex) {
        int x = gridX();
        int y = gridY();
        if (inventoryIndex >= 9 && inventoryIndex <= 35) {
            return new int[]{x + (inventoryIndex - 9) % 9 * SLOT, y + (inventoryIndex - 9) / 9 * SLOT};
        }
        if (inventoryIndex >= 0 && inventoryIndex <= 8) {
            return new int[]{x + inventoryIndex * SLOT, y + 3 * SLOT};
        }
        if (inventoryIndex >= 36 && inventoryIndex <= 40) {
            return new int[]{x + (inventoryIndex - 36) * SLOT, y + 4 * SLOT + 8};
        }
        return null;
    }

    private int cellAt(double mouseX, double mouseY) {
        for (int i = 0; i < ReinforceMenu.PLAYER_SLOTS; i++) {
            int[] pos = cellPos(i);
            if (pos == null) continue;
            if (mouseX >= pos[0] && mouseX < pos[0] + SLOT && mouseY >= pos[1] && mouseY < pos[1] + SLOT) {
                return i;
            }
        }
        return -1;
    }

    private ItemStack stackAt(int index) {
        if (index < 0 || index >= this.menu.slots.size()) return ItemStack.EMPTY;
        return this.menu.slots.get(index).getItem();
    }

    private ElementFusionHelper.CheckResult checkSlot(int slot, ItemStack stack) {
        if (stack.isEmpty()) return new ElementFusionHelper.CheckResult(false, "");
        if (this.selectingBase) {
            if (ElementFusionHelper.weaponKindOf(stack) == ElementFusionHelper.WeaponKind.NONE) {
                return new ElementFusionHelper.CheckResult(false, "message.lensouls.fusion.not_weapon");
            }
            if (ItemElementActivityLoader.getFusionCount(stack) >= ElementFusionHelper.MAX_FUSIONS) {
                return new ElementFusionHelper.CheckResult(false, "message.lensouls.fusion.max_reached");
            }
            return ElementFusionHelper.CheckResult.OK;
        } else {
            if (slot == this.baseSlot) {
                return new ElementFusionHelper.CheckResult(false, "message.lensouls.fusion.same_slot");
            }
            ItemStack base = stackAt(this.baseSlot);
            if (!base.isEmpty()) {
                return ElementFusionHelper.canFuse(base, stack);
            }
            if (ElementFusionHelper.weaponKindOf(stack) == ElementFusionHelper.WeaponKind.NONE) {
                return new ElementFusionHelper.CheckResult(false, "message.lensouls.fusion.not_weapon");
            }
            if (ItemElementActivityLoader.isElementDrained(stack) || ItemElementActivityLoader.getLevels(stack).isEmpty()) {
                return new ElementFusionHelper.CheckResult(false, "message.lensouls.fusion.donor_empty");
            }
            return ElementFusionHelper.CheckResult.OK;
        }
    }

    @Override
    public void render(@NotNull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (!ReinforceBackground.render(g, this.minecraft, partialTick, this.width, this.height)) {
            renderTransparentBackground(g);
            g.fill(0, 0, this.width, this.height, PAGE_BG);
        }

        g.drawCenteredString(this.font, this.title, this.width / 2, PAD_TOP, TEXT);
        g.drawCenteredString(this.font, Component.translatable("screen.lensouls.fusion.select_hint"),
                this.width / 2, PAD_TOP + 12, TEXT_DIM);

        int hovered = cellAt(mouseX, mouseY);
        int selectedSlot = this.selectingBase ? this.baseSlot : this.donorSlot;
        ItemStack base = stackAt(this.baseSlot);

        for (int i = 0; i < ReinforceMenu.PLAYER_SLOTS; i++) {
            int[] pos = cellPos(i);
            if (pos == null) continue;
            int x = pos[0];
            int y = pos[1];
            boolean isHovered = i == hovered;
            ItemStack stack = stackAt(i);
            ElementFusionHelper.CheckResult res = checkSlot(i, stack);

            g.fill(x, y, x + SLOT, y + SLOT, isHovered ? CELL_HOVER : CELL_BG);

            if (!stack.isEmpty()) {
                g.renderItem(stack, x + 2, y + 2);
                g.renderItemDecorations(this.font, stack, x + 2, y + 2);
                if (!res.ok()) {
                    g.fill(x + 1, y + 1, x + SLOT - 1, y + SLOT - 1, INVALID_TINT);
                } else if (!this.selectingBase && !base.isEmpty()) {
                    outline(g, x, y, SLOT, BORDER_VALID);
                }
            }

            if (i == selectedSlot) {
                outline(g, x, y, SLOT, BORDER_VALID);
            } else if (isHovered && (stack.isEmpty() || res.ok())) {
                outline(g, x, y, SLOT, BORDER_HOVER);
            }
        }

        int[] firstArmor = cellPos(36);
        if (firstArmor != null) {
            g.fill(gridX(), firstArmor[1] - 5, gridX() + SLOT * 9, firstArmor[1] - 4, 0xFF3C3C3C);
        }

        if (hovered >= 0) {
            ItemStack hoveredStack = stackAt(hovered);
            if (!hoveredStack.isEmpty()) {
                List<Component> lines = new ArrayList<>(hoveredStack.getTooltipLines(
                        this.minecraft != null && this.minecraft.level != null
                                ? Item.TooltipContext.of(this.minecraft.level) : Item.TooltipContext.EMPTY,
                        this.minecraft != null ? this.minecraft.player : null,
                        TooltipFlag.Default.NORMAL));
                ElementFusionHelper.CheckResult res = checkSlot(hovered, hoveredStack);
                if (!res.ok() && !res.reasonKey().isEmpty()) {
                    lines.add(Component.translatable(res.reasonKey()).withStyle(ChatFormatting.RED));
                } else if (res.ok()) {
                    lines.add(ElementFusionScreen.formatWeaponMeta(hoveredStack).copy().withStyle(ChatFormatting.AQUA));
                }
                g.renderComponentTooltip(this.font, lines, mouseX, mouseY);
            } else {
                g.renderTooltip(this.font, Component.translatable("screen.lensouls.reinforce.empty_slot"), mouseX, mouseY);
            }
        }
    }

    private void outline(GuiGraphics g, int x, int y, int size, int color) {
        g.fill(x, y, x + size, y + 1, color);
        g.fill(x, y + size - 1, x + size, y + size, color);
        g.fill(x, y, x + 1, y + size, color);
        g.fill(x + size - 1, y, x + size, y + size, color);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int slot = cellAt(mouseX, mouseY);
            if (slot >= 0) {
                ItemStack stack = stackAt(slot);
                if (!stack.isEmpty()) {
                    if (!checkSlot(slot, stack).ok()) {
                        return true;
                    }
                    this.parent.setSlot(this.selectingBase, slot);
                }
            }
        }
        back();
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256 || keyCode == 69) {
            back();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void onClose() {
        back();
    }

    @Override
    public void tick() {
        super.tick();
        if (this.minecraft != null && this.minecraft.player != null
                && this.minecraft.player.containerMenu != this.menu) {
            this.minecraft.setScreen(null);
        }
    }

    private void back() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}

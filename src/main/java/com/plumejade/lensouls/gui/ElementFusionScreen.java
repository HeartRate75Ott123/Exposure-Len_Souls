package com.plumejade.lensouls.gui;

import com.plumejade.lensouls.client.render.ReinforceBackground;
import com.plumejade.lensouls.combat.ElementFusionHelper;
import com.plumejade.lensouls.config.ItemElementActivityLoader;
import com.plumejade.lensouls.damage.ElementDamage;
import com.plumejade.lensouls.network.ElementFusionPacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;

import java.util.Map;

/**
 * 季沧癸次元锤「元素融合」主界面（方案 1：复用 {@link ReinforceMenu} 与银白液态玻璃背景）。
 * 左槽基底武器，右槽融合武器，底部实时预览融合后的元素变化；副武器保留但元素抽干为白板。
 */
public class ElementFusionScreen extends Screen implements MenuAccess<ReinforceMenu> {

    private static final int PAGE_BG = 0xFF1E1E1E;
    private static final int MODULE_BG = 0xD80F0F0F;
    private static final int MODULE_BG_HOVER = 0xE62A2A2A;
    private static final int BORDER = 0xFF3C3C3C;
    private static final int BORDER_HOVER = 0xFF9A9A9A;
    private static final int TEXT = 0xFFFDFEFD;
    private static final int TEXT_DIM = 0xFFB0B0B0;
    private static final int GREEN = 0xFF55FF55;
    private static final int RED = 0xFFFF5555;
    private static final int GOLD = 0xFFFFD86B;

    private final ReinforceScreen reinforceParent;
    private final ReinforceMenu menu;
    private int baseSlot = ReinforceMenu.NO_SELECTION;
    private int donorSlot = ReinforceMenu.NO_SELECTION;

    public ElementFusionScreen(ReinforceScreen reinforceParent, ReinforceMenu menu) {
        super(Component.translatable("screen.lensouls.fusion.title"));
        this.reinforceParent = reinforceParent;
        this.menu = menu;
    }

    @Override
    public ReinforceMenu getMenu() {
        return this.menu;
    }

    void setSlot(boolean isBase, int slot) {
        if (isBase) {
            this.baseSlot = slot;
            if (slot == this.donorSlot) this.donorSlot = ReinforceMenu.NO_SELECTION;
        } else {
            this.donorSlot = slot;
            if (slot == this.baseSlot) this.baseSlot = ReinforceMenu.NO_SELECTION;
        }
    }

    private ItemStack stackAt(int slot) {
        if (slot < 0 || slot >= ReinforceMenu.PLAYER_SLOTS || slot >= this.menu.slots.size()) {
            return ItemStack.EMPTY;
        }
        return this.menu.slots.get(slot).getItem();
    }

    private int panelW() {
        return Math.min(this.width - 20, 380);
    }

    private int panelH() {
        return Math.min(this.height - 44, 224);
    }

    private int panelX() {
        return (this.width - panelW()) / 2;
    }

    private int tabY() {
        int totalH = ReinforceScreen.TAB_H + ReinforceScreen.TAB_GAP + panelH();
        return Math.max(6, (this.height - totalH) / 2);
    }

    private int panelY() {
        return tabY() + ReinforceScreen.TAB_H + ReinforceScreen.TAB_GAP;
    }

    private int cardW() {
        return (panelW() - 56) / 2;
    }

    private int cardY() {
        return panelY() + 24;
    }

    private int cardH() {
        return Math.max(106, panelH() - 96);
    }

    private int baseCardX() {
        return panelX() + 10;
    }

    private int donorCardX() {
        return panelX() + panelW() - 10 - cardW();
    }

    private int slotBoxSize() {
        return 46;
    }

    private int[] baseBoxBounds() {
        int s = slotBoxSize();
        return new int[]{baseCardX() + (cardW() - s) / 2, cardY() + 18, s, s};
    }

    private int[] donorBoxBounds() {
        int s = slotBoxSize();
        return new int[]{donorCardX() + (cardW() - s) / 2, cardY() + 18, s, s};
    }

    private int[] confirmBtnBounds() {
        int bw = 112;
        int bh = 20;
        return new int[]{panelX() + (panelW() - bw) / 2, panelY() + panelH() - bh - 10, bw, bh};
    }

    private static boolean inside(double mx, double my, int[] b) {
        return mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + b[3];
    }

    @Override
    public void render(@NotNull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (!ReinforceBackground.render(g, this.minecraft, partialTick, this.width, this.height)) {
            renderTransparentBackground(g);
            g.fill(0, 0, this.width, this.height, PAGE_BG);
        }

        int px = panelX();
        int py = panelY();
        int pw = panelW();
        int ph = panelH();

        ReinforceScreen.drawModeTabs(g, this.font, px, tabY(), mouseX, mouseY, true);

        // 主面板容器
        g.fill(px, py, px + pw, py + ph, MODULE_BG);
        g.renderOutline(px, py, pw, ph, BORDER);
        g.drawString(this.font, this.title, px + 10, py + 8, TEXT, false);
        Component sub = Component.translatable("screen.lensouls.fusion.subtitle");
        g.drawString(this.font, sub, px + pw - 10 - this.font.width(sub), py + 8, TEXT_DIM, false);

        ItemStack base = stackAt(this.baseSlot);
        ItemStack donor = stackAt(this.donorSlot);
        if (base.isEmpty()) this.baseSlot = ReinforceMenu.NO_SELECTION;
        if (donor.isEmpty()) this.donorSlot = ReinforceMenu.NO_SELECTION;

        int[] bBox = baseBoxBounds();
        int[] dBox = donorBoxBounds();
        boolean hBase = inside(mouseX, mouseY, bBox);
        boolean hDonor = inside(mouseX, mouseY, dBox);

        // 左卡：基底武器
        renderWeaponCard(g, baseCardX(), cardY(), cardW(), cardH(), bBox, base, true, hBase);
        // 右卡：融合武器
        renderWeaponCard(g, donorCardX(), cardY(), cardW(), cardH(), dBox, donor, false, hDonor);

        // 中间流向指示
        boolean bothPresent = !base.isEmpty() && !donor.isEmpty();
        ElementFusionHelper.CheckResult check = bothPresent
                ? (this.baseSlot == this.donorSlot
                ? new ElementFusionHelper.CheckResult(false, "message.lensouls.fusion.invalid_stack")
                : ElementFusionHelper.canFuse(base, donor))
                : null;
        int midX = px + pw / 2;
        int midY = bBox[1] + bBox[3] / 2;
        int arrowColor = check == null ? TEXT_DIM : (check.ok() ? GREEN : RED);
        g.drawCenteredString(this.font, Component.literal("←"), midX, midY - 8, arrowColor);
        g.drawCenteredString(this.font, Component.translatable("gui.lensouls.fusion.extract"), midX, midY + 2, arrowColor);

        // 底部预览与按钮
        renderPreviewArea(g, base, donor, check, mouseX, mouseY);

        // 悬停物品原生 Tooltip
        if (hBase && !base.isEmpty()) {
            g.renderTooltip(this.font, base, mouseX, mouseY);
        } else if (hDonor && !donor.isEmpty()) {
            g.renderTooltip(this.font, donor, mouseX, mouseY);
        }
    }

    private void renderWeaponCard(GuiGraphics g, int x, int y, int w, int h, int[] box,
                                  ItemStack stack, boolean isBase, boolean hovered) {
        g.fill(x, y, x + w, y + h, 0x9916161C);
        g.renderOutline(x, y, w, h, BORDER);

        Component header = Component.translatable(isBase ? "gui.lensouls.fusion.base" : "gui.lensouls.fusion.donor");
        g.drawCenteredString(this.font, header, x + w / 2, y + 5, isBase ? GOLD : 0xFF96E4FF);

        // 大槽位
        g.fill(box[0], box[1], box[0] + box[2], box[1] + box[3], hovered ? MODULE_BG_HOVER : 0xEE0B0B0E);
        g.renderOutline(box[0], box[1], box[2], box[3], hovered ? BORDER_HOVER : (isBase ? 0xFF6E5C32 : 0xFF325B6E));

        if (stack.isEmpty()) {
            g.drawCenteredString(this.font, Component.translatable("gui.lensouls.fusion.click_select"),
                    box[0] + box[2] / 2, box[1] + box[3] / 2 - 4, TEXT_DIM);
            if (!isBase) {
                g.drawCenteredString(this.font, Component.translatable("gui.lensouls.fusion.donor_note"),
                        x + w / 2, y + h - 14, 0xFFD9A648);
            }
            return;
        }

        float scale = 2.0f;
        g.pose().pushPose();
        g.pose().translate(box[0] + box[2] / 2f, box[1] + box[3] / 2f, 0);
        g.pose().scale(scale, scale, 1.0f);
        g.renderItem(stack, -8, -8);
        g.pose().popPose();
        g.renderItemDecorations(this.font, stack, box[0] + box[2] - 18, box[1] + box[3] - 18);

        int infoY = box[1] + box[3] + 5;
        String name = this.font.plainSubstrByWidth(stack.getHoverName().getString(), w - 10);
        g.drawCenteredString(this.font, Component.literal(name), x + w / 2, infoY, TEXT);
        infoY += 11;

        Component meta = formatWeaponMeta(stack);
        g.drawCenteredString(this.font, meta, x + w / 2, infoY, TEXT_DIM);
        infoY += 11;

        if (isBase) {
            int cnt = ItemElementActivityLoader.getFusionCount(stack);
            g.drawCenteredString(this.font,
                    Component.translatable("gui.lensouls.fusion.count", cnt, ElementFusionHelper.MAX_FUSIONS),
                    x + w / 2, infoY, cnt >= ElementFusionHelper.MAX_FUSIONS ? RED : GOLD);
            infoY += 11;
        }

        Component elems = formatElementsCompact(stack);
        g.drawCenteredString(this.font, elems, x + w / 2, infoY,
                ItemElementActivityLoader.isElementDrained(stack) ? TEXT_DIM : GREEN);

        if (!isBase) {
            g.drawCenteredString(this.font, Component.translatable("gui.lensouls.fusion.donor_note"),
                    x + w / 2, y + h - 12, 0xFFD9A648);
        }
    }

    private void renderPreviewArea(GuiGraphics g, ItemStack base, ItemStack donor,
                                   ElementFusionHelper.CheckResult check, int mouseX, int mouseY) {
        int px = panelX();
        int py = cardY() + cardH() + 8;
        int pw = panelW();

        boolean unlocked = this.menu.isFusionUnlocked();
        int[] btn = confirmBtnBounds();
        boolean hoverBtn = inside(mouseX, mouseY, btn);
        boolean canApply = unlocked && check != null && check.ok();

        if (!unlocked) {
            g.drawCenteredString(this.font, Component.translatable("gui.lensouls.fusion.locked_hint"),
                    px + pw / 2, py + 10, RED);
        } else if (check == null) {
            g.drawCenteredString(this.font, Component.translatable("gui.lensouls.fusion.hint_empty"),
                    px + pw / 2, py + 6, TEXT_DIM);
        } else {
            // 预览元素变化行
            Map<ElementDamage, Integer> merged = ElementFusionHelper.previewMergedLevels(base, donor);
            StringBuilder sb = new StringBuilder();
            for (var e : merged.entrySet()) {
                ElementDamage elem = e.getKey();
                int before = ItemElementActivityLoader.getLevel(base, elem);
                int after = e.getValue();
                if (sb.length() > 0) sb.append("  ");
                String label = Component.translatable("element.lensouls." + elem.getSerializedName() + ".short").getString();
                sb.append(label).append(" ").append(after);
                if (before == 0 && after > 0) {
                    sb.append("§a(+新)§r");
                } else if (after > before) {
                    sb.append("§e(↑").append(after - before).append(")§r");
                }
            }
            if (sb.length() > 0) {
                g.drawCenteredString(this.font,
                        Component.translatable("gui.lensouls.fusion.preview", sb.toString()),
                        px + pw / 2, py + 2, TEXT);
            }
            if (!check.ok()) {
                g.drawCenteredString(this.font, Component.translatable(check.reasonKey()),
                        px + pw / 2, py + 15, RED);
            } else {
                g.drawCenteredString(this.font, Component.translatable("gui.lensouls.fusion.ready_free"),
                        px + pw / 2, py + 15, GREEN);
            }
        }

        // 确认按钮
        int bg = canApply ? (hoverBtn ? 0xE61F3520 : 0xD8142615) : 0xCC121216;
        int rim = canApply ? (hoverBtn ? 0xFF88FF88 : GREEN) : BORDER;
        g.fill(btn[0], btn[1], btn[0] + btn[2], btn[1] + btn[3], bg);
        g.renderOutline(btn[0], btn[1], btn[2], btn[3], rim);
        g.drawCenteredString(this.font, Component.translatable(unlocked ? "gui.lensouls.fusion.confirm" : "gui.lensouls.fusion.locked_btn"),
                btn[0] + btn[2] / 2, btn[1] + (btn[3] - 8) / 2, canApply ? TEXT : (unlocked ? TEXT_DIM : RED));
    }

    static Component formatWeaponMeta(ItemStack stack) {
        var lineage = ElementFusionHelper.lineageOf(stack);
        var kind = ElementFusionHelper.weaponKindOf(stack);
        String lKey = lineage == ElementFusionHelper.Lineage.MECHA ? "gui.lensouls.fusion.lineage.mecha" : "gui.lensouls.fusion.lineage.ronin";
        String kKey = switch (kind) {
            case MELEE -> "gui.lensouls.fusion.kind.melee";
            case BOW -> "gui.lensouls.fusion.kind.bow";
            case GUN -> "gui.lensouls.fusion.kind.gun";
            default -> "gui.lensouls.fusion.kind.none";
        };
        return Component.literal(Component.translatable(lKey).getString() + " · " + Component.translatable(kKey).getString());
    }

    static Component formatElementsCompact(ItemStack stack) {
        if (ItemElementActivityLoader.isElementDrained(stack)) {
            return Component.translatable("item.lensouls.element_drained_tooltip");
        }
        Map<ElementDamage, Integer> levels = ItemElementActivityLoader.getLevels(stack);
        if (levels.isEmpty()) {
            return Component.translatable("gui.lensouls.fusion.no_element");
        }
        StringBuilder sb = new StringBuilder();
        for (ElementDamage elem : ElementDamage.values()) {
            if (elem == ElementDamage.PROJECTILE) continue;
            int lvl = levels.getOrDefault(elem, 0);
            if (lvl <= 0) continue;
            if (sb.length() > 0) sb.append(" ");
            sb.append(Component.translatable("element.lensouls." + elem.getSerializedName() + ".short").getString())
                    .append(lvl);
        }
        return sb.length() == 0 ? Component.translatable("gui.lensouls.fusion.no_element") : Component.literal(sb.toString());
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int px = panelX();
        int ty = tabY();
        // 点击「次元强化」页签返回强化主界面
        if (button == 0 && mouseX >= px && mouseX < px + ReinforceScreen.TAB_W
                && mouseY >= ty && mouseY < ty + ReinforceScreen.TAB_H) {
            if (this.minecraft != null) this.minecraft.setScreen(this.reinforceParent);
            return true;
        }

        // 左槽（基底）
        if (inside(mouseX, mouseY, baseBoxBounds())) {
            if (button == 1) {
                this.baseSlot = ReinforceMenu.NO_SELECTION;
            } else if (button == 0 && this.minecraft != null) {
                this.minecraft.setScreen(new ElementFusionSelectScreen(this, this.menu, true, this.baseSlot, this.donorSlot));
            }
            return true;
        }

        // 右槽（融合武器）
        if (inside(mouseX, mouseY, donorBoxBounds())) {
            if (button == 1) {
                this.donorSlot = ReinforceMenu.NO_SELECTION;
            } else if (button == 0 && this.minecraft != null) {
                this.minecraft.setScreen(new ElementFusionSelectScreen(this, this.menu, false, this.baseSlot, this.donorSlot));
            }
            return true;
        }

        // 确认融合按钮
        if (button == 0 && inside(mouseX, mouseY, confirmBtnBounds())) {
            if (!this.menu.isFusionUnlocked()) {
                return true;
            }
            ItemStack base = stackAt(this.baseSlot);
            ItemStack donor = stackAt(this.donorSlot);
            if (!base.isEmpty() && !donor.isEmpty() && this.baseSlot != this.donorSlot
                    && ElementFusionHelper.canFuse(base, donor).ok()) {
                PacketDistributor.sendToServer(new ElementFusionPacket(this.baseSlot, this.donorSlot));
                if (this.minecraft != null) {
                    this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, 1.35f, 0.85f));
                    this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ANVIL_USE, 1.2f, 0.4f));
                }
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (this.minecraft != null && this.minecraft.options.keyInventory.matches(keyCode, scanCode)) {
            this.onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null && this.minecraft.player != null) {
            this.minecraft.player.closeContainer();
        }
        super.onClose();
    }

    @Override
    public void tick() {
        super.tick();
        if (this.minecraft != null && this.minecraft.player != null
                && this.minecraft.player.containerMenu != this.menu) {
            this.minecraft.setScreen(null);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}

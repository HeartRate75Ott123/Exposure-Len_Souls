package com.plumejade.lensouls.combat.xuyushi;

import com.plumejade.lensouls.gui.ModMenus;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * 「虚与实」2 槽容器菜单（红槽：主攻；蓝槽：主守）。
 * 仅允许在原装本体态打开；禁止嵌套虚与实本体或已携带虚与实数据的物品。
 * 槽位坐标与 {@link XuYuShiScreen} 的方案 B 底图（196×220，红/蓝菱形中心 53,70 与 143,70）严格对齐。
 */
public class XuYuShiMenu extends AbstractContainerMenu {

    private final ItemStack bodyStack;
    private final SimpleContainer slots2;
    private final Player player;

    public XuYuShiMenu(int containerId, Inventory inv, ItemStack bodyStack) {
        super(ModMenus.XU_YU_SHI.get(), containerId);
        this.player = inv.player;
        this.bodyStack = bodyStack;
        this.slots2 = new SimpleContainer(2) {
            @Override
            public void setChanged() {
                super.setChanged();
                saveToBody();
            }
        };

        if (!bodyStack.isEmpty()) {
            CompoundTag root = XuYuShiData.readRoot(bodyStack);
            if (root != null) {
                slots2.setItem(0, XuYuShiData.loadSlot(root, XuYuShiData.KEY_RED, player.registryAccess()));
                slots2.setItem(1, XuYuShiData.loadSlot(root, XuYuShiData.KEY_BLUE, player.registryAccess()));
            }
        }

        // 槽 0 = 红槽（主攻，菱形中心 53,70），槽 1 = 蓝槽（主守，菱形中心 143,70）
        this.addSlot(new WeaponSlot(slots2, 0, 45, 62));
        this.addSlot(new WeaponSlot(slots2, 1, 135, 62));

        // 玩家背包（3×9，起点 18,139，托盘底格从 17,138 起）
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(inv, col + row * 9 + 9, 18 + col * 18, 139 + row * 18));
            }
        }
        // 快捷栏（1×9，起点 18,197）
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(inv, col, 18 + col * 18, 197));
        }
    }

    public ItemStack getBodyStack() {
        return this.bodyStack;
    }

    private void saveToBody() {
        if (player.level().isClientSide() || bodyStack.isEmpty()) return;
        CompoundTag root = XuYuShiData.readOrInitRoot(bodyStack);
        root.putString(XuYuShiData.KEY_ACTIVE, XuYuShiData.SLOT_BODY);
        XuYuShiData.saveSlot(root, XuYuShiData.KEY_RED, slots2.getItem(0), player.registryAccess());
        XuYuShiData.saveSlot(root, XuYuShiData.KEY_BLUE, slots2.getItem(1), player.registryAccess());
        XuYuShiData.writeRoot(bodyStack, root);
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        saveToBody();
    }

    @Override
    public boolean stillValid(Player player) {
        return !bodyStack.isEmpty() && player.getMainHandItem() == bodyStack;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack raw = slot.getItem();
        ItemStack copy = raw.copy();

        if (index < 2) {
            if (!this.moveItemStackTo(raw, 2, this.slots.size(), true)) return ItemStack.EMPTY;
        } else {
            if (XuYuShiData.hasBundle(raw)) return ItemStack.EMPTY;
            if (!this.moveItemStackTo(raw, 0, 2, false)) return ItemStack.EMPTY;
        }
        if (raw.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return copy;
    }

    private static final class WeaponSlot extends Slot {
        WeaponSlot(Container container, int slot, int x, int y) {
            super(container, slot, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return !stack.isEmpty() && !XuYuShiData.hasBundle(stack);
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }
    }
}

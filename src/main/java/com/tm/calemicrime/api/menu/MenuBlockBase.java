package com.tm.calemicrime.api.menu;

import com.tm.calemicrime.api.blockentity.BlockEntityContainerBase;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

public abstract class MenuBlockBase extends AbstractContainerMenu {

    private final BlockEntityContainerBase blockEntity;

    protected MenuBlockBase(MenuType<?> type, int containerId, BlockEntityContainerBase blockEntity) {
        super(type, containerId);
        this.blockEntity = blockEntity;
    }

    public BlockEntityContainerBase getBlockEntity() {
        return blockEntity;
    }

    public abstract int getContainerSize();

    public void addPlayerInventory(Inventory inventory, int yOffset) {
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, column + row * 9 + 9, 8 + column * 18, yOffset + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, 8 + column * 18, yOffset + 58));
        }
    }

    @Override
    public boolean stillValid(Player player) {
        return blockEntity.stillValid(player);
    }

    @Override
    public ItemStack quickMoveStack(@NotNull Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stack = slot.getItem();
            result = stack.copy();
            int containerSize = getContainerSize();
            if (index < containerSize) {
                if (!moveItemStackTo(stack, containerSize, slots.size(), true)) {
                    return ItemStack.EMPTY;
                }
            } else if (!moveItemStackTo(stack, 0, containerSize, false)) {
                return ItemStack.EMPTY;
            }
            if (stack.isEmpty()) {
                slot.set(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
        }
        return result;
    }
}

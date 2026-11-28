package com.tm.calemicrime.api.blockentity;

import com.tm.calemicrime.api.Location;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Local replacement for CalemiCore's inventory block entity base. */
public abstract class BlockEntityContainerBase extends BaseContainerBlockEntity {

    public NonNullList<ItemStack> items;

    protected BlockEntityContainerBase(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        items = NonNullList.withSize(getContainerSize(), ItemStack.EMPTY);
    }

    public Location getLocation() {
        return new Location(getLevel(), getBlockPos());
    }

    public void markUpdated() {
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    protected NonNullList<ItemStack> getItems() {
        return items;
    }

    @Override
    protected void setItems(NonNullList<ItemStack> stacks) {
        items = stacks;
    }

    @Override
    public boolean stillValid(Player player) {
        return Container.stillValidBlockEntity(this, player);
    }

    @Override
    protected final AbstractContainerMenu createMenu(int containerId, Inventory inventory) {
        return createMenu(containerId, inventory, inventory.player);
    }

    public abstract AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player);

    public void load(CompoundTag tag) {
    }

    protected void saveAdditional(CompoundTag tag) {
    }

    @Override
    protected final void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        items = NonNullList.withSize(getContainerSize(), ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items, registries);
        load(tag);
    }

    @Override
    protected final void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        saveAdditional(tag);
        ContainerHelper.saveAllItems(tag, items, registries);
    }
}

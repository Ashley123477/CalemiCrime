package com.tm.calemicrime.api.blockentity;

import com.tm.calemicrime.api.Location;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Base block entity with the update and location helpers formerly supplied by CalemiCore. */
public abstract class BlockEntityBase extends BlockEntity {

    protected BlockEntityBase(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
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

    /** Compatibility hook used by the original 1.18 source while it is migrated. */
    public void load(CompoundTag tag) {
    }

    /** Compatibility hook used by the original 1.18 source while it is migrated. */
    protected void saveAdditional(CompoundTag tag) {
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    protected void loadWithRegistries(CompoundTag tag, HolderLookup.Provider registries) {
        load(tag);
    }

    protected void saveWithRegistries(CompoundTag tag, HolderLookup.Provider registries) {
        saveAdditional(tag);
    }

    @Override
    protected final void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        loadWithRegistries(tag, registries);
    }

    @Override
    protected final void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        saveWithRegistries(tag, registries);
    }
}

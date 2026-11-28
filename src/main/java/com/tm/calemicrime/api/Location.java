package com.tm.calemicrime.api;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.Objects;

/**
 * Small, mod-local level position value object replacing the old CalemiCore API.
 */
public class Location {

    private final Level level;
    public final int x;
    public final int y;
    public final int z;

    public Location(Level level, int x, int y, int z) {
        this.level = level;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public Location(Level level, BlockPos pos) {
        this(level, pos.getX(), pos.getY(), pos.getZ());
    }

    public Location(BlockEntity blockEntity) {
        this(blockEntity.getLevel(), blockEntity.getBlockPos());
    }

    public Location(Entity entity) {
        this(entity.level(), entity.blockPosition());
    }

    public Location(Location origin, Direction direction) {
        this(origin, direction, 1);
    }

    public Location(Location origin, Direction direction, int distance) {
        this(origin.level, origin.getBlockPos().relative(direction, distance));
    }

    public Level getLevel() {
        return level;
    }

    public int getX() {
        return x;
    }

    public int getY() {
        return y;
    }

    public int getZ() {
        return z;
    }

    public BlockPos getBlockPos() {
        return new BlockPos(x, y, z);
    }

    public Vec3 getVector() {
        return Vec3.atCenterOf(getBlockPos());
    }

    public BlockState getBlockState() {
        return level.getBlockState(getBlockPos());
    }

    public Block getBlock() {
        return getBlockState().getBlock();
    }

    public BlockEntity getBlockEntity() {
        return level.getBlockEntity(getBlockPos());
    }

    public boolean isAirBlock() {
        return getBlockState().isAir();
    }

    public void setBlockWithUpdate(BlockState state) {
        level.setBlockAndUpdate(getBlockPos(), state);
    }

    public void setBlockWithUpdate(Block block) {
        setBlockWithUpdate(block.defaultBlockState());
    }

    public void setBlockToAir() {
        setBlockWithUpdate(Blocks.AIR);
    }

    public static Location readFromNBT(Level level, CompoundTag tag) {
        if (!tag.contains("locX") || !tag.contains("locY") || !tag.contains("locZ")) {
            return null;
        }
        return new Location(level, tag.getInt("locX"), tag.getInt("locY"), tag.getInt("locZ"));
    }

    public void writeToNBT(CompoundTag tag) {
        tag.putInt("locX", x);
        tag.putInt("locY", y);
        tag.putInt("locZ", z);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Location location
                && level == location.level
                && x == location.x
                && y == location.y
                && z == location.z;
    }

    @Override
    public int hashCode() {
        return Objects.hash(System.identityHashCode(level), x, y, z);
    }

    @Override
    public String toString() {
        return "[" + x + ", " + y + ", " + z + "]";
    }
}

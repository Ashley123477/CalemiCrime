package com.tm.calemicrime.api.helper;

import com.tm.calemicrime.api.Location;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class ItemHelper {

    private ItemHelper() {
    }

    public static void spawnStackAtEntity(Level level, Entity entity, ItemStack stack) {
        if (!level.isClientSide && !stack.isEmpty()) {
            level.addFreshEntity(new ItemEntity(level, entity.getX(), entity.getY(), entity.getZ(), stack.copy()));
        }
    }

    public static void spawnStackAtLocation(Level level, Location location, ItemStack stack) {
        if (!level.isClientSide && !stack.isEmpty()) {
            level.addFreshEntity(new ItemEntity(level, location.x + 0.5, location.y + 0.5, location.z + 0.5, stack.copy()));
        }
    }
}

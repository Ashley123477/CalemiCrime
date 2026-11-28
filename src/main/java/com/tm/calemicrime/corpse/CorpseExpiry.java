package com.tm.calemicrime.corpse;

import de.maxhenkel.corpse.entities.CorpseEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

public final class CorpseExpiry {
    private CorpseExpiry() {}

    /** Transfer real inventory slots, not the separate equipment snapshot used to render the body. */
    public static boolean expireWithDrops(CorpseEntity corpse) {
        if (corpse.isRemoved() || !(corpse.level() instanceof ServerLevel level)) return false;
        // Entity join can run before the chunk is FULL. Never request or force-load a chunk here.
        var chunk = corpse.chunkPosition();
        if (level.getChunkSource().getChunkNow(chunk.x, chunk.z) == null) return false;
        var death = corpse.getDeath();
        boolean complete = true;
        for (var inventory : java.util.List.of(death.getMainInventory(), death.getArmorInventory(),
                death.getOffHandInventory(), death.getAdditionalItems())) {
            for (int slot = 0; slot < inventory.size(); slot++) {
                var stack = inventory.get(slot);
                if (stack.isEmpty()) continue;
                var drop = new ItemEntity(level, corpse.getX(), corpse.getY() + .25, corpse.getZ(), stack.copy());
                drop.setDefaultPickUpDelay();
                // If another mod rejects a spawn, keep that exact slot for a later retry.
                if (level.addFreshEntity(drop)) inventory.set(slot, ItemStack.EMPTY);
                else complete = false;
            }
        }
        if (!complete) return false;
        // Upstream removal also drops inventory: all actual slots must be empty first.
        corpse.discard();
        return true;
    }
}

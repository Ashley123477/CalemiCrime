package com.tm.calemicrime.item.drug;

import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.List;

public interface IItemDrug {

    int getDuration();
    List<MobEffectInstance> getEffects(DrugUseContext context);
    void onExpired(Player player);

    default DataComponentPatch snapshotSourceComponents(ItemStack sourceStack) {
        return DataComponentPatch.EMPTY;
    }

    default void validateSourceComponents(DataComponentPatch sourceComponents) {
        if (!sourceComponents.isEmpty()) {
            throw new IllegalArgumentException("This drug does not support stack-specific source components");
        }
    }

    /**
     * Returns a stable ordering key for supported snapshots. Distinct snapshots for one drug must return
     * distinct keys so crafted product identity cannot depend on crafting-slot order.
     */
    default String sourceSnapshotKey(DataComponentPatch sourceComponents) {
        if (!sourceComponents.isEmpty()) {
            throw new IllegalArgumentException(
                    "Drugs with stack-specific source components must define a stable snapshot key");
        }
        return "";
    }

    default void onConsumed(DrugUseContext context) {
        if (!context.isAuthoritative()) return;
        ItemStack sourceStack = context.sourceStack();
        if (sourceStack.getItem() != this) {
            throw new IllegalArgumentException("Drug use context source does not match the consuming drug");
        }
        for (MobEffectInstance effectInstance : getEffects(context)) {
            context.consumer().addEffect(effectInstance);
        }
    }
}

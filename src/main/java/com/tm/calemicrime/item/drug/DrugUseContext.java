package com.tm.calemicrime.item.drug;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.Objects;

/** Immutable inputs used to calculate and, when authoritative, apply one drug dose. */
public record DrugUseContext(ItemStack sourceStack, ItemStack productStack, @Nullable Player consumer,
                             @Nullable Level level, DrugDeliveryMethod deliveryMethod, int doseCount,
                             int additiveDuration) {

    public static final int MAX_DOSE_COUNT = 9;
    public static final int MAX_ADDITIVE_DURATION = 20 * 60 * 10;

    public DrugUseContext {
        Objects.requireNonNull(sourceStack, "sourceStack");
        Objects.requireNonNull(productStack, "productStack");
        Objects.requireNonNull(deliveryMethod, "deliveryMethod");
        if (sourceStack.isEmpty() || !(sourceStack.getItem() instanceof IItemDrug)) {
            throw new IllegalArgumentException("Drug source stack must contain a drug item");
        }
        if (productStack.isEmpty()) {
            throw new IllegalArgumentException("Consumed product stack cannot be empty");
        }
        if ((consumer == null) != (level == null)) {
            throw new IllegalArgumentException("Drug use must specify both consumer and level, or neither for preview");
        }
        if (consumer != null && consumer.level() != level) {
            throw new IllegalArgumentException("Drug consumer and level do not match");
        }
        if (doseCount < 1 || doseCount > MAX_DOSE_COUNT) {
            throw new IllegalArgumentException("Drug dose count must be within 1–" + MAX_DOSE_COUNT);
        }
        if (additiveDuration < 0 || additiveDuration > MAX_ADDITIVE_DURATION) {
            throw new IllegalArgumentException("Drug additive duration must be within 0–" + MAX_ADDITIVE_DURATION);
        }
        sourceStack = sourceStack.copyWithCount(1);
        productStack = productStack.copyWithCount(1);
    }

    public static DrugUseContext direct(ItemStack sourceStack, Player consumer) {
        return new DrugUseContext(sourceStack, sourceStack, consumer, consumer.level(),
                DrugDeliveryMethod.DIRECT, 1, 0);
    }

    public static DrugUseContext food(ItemStack sourceStack, ItemStack productStack, Player consumer,
                                      int doseCount, int additiveDuration) {
        return new DrugUseContext(sourceStack, productStack, consumer, consumer.level(),
                DrugDeliveryMethod.FOOD, doseCount, additiveDuration);
    }

    public static DrugUseContext preview(ItemStack sourceStack) {
        return new DrugUseContext(sourceStack, sourceStack, null, null,
                DrugDeliveryMethod.DIRECT, 1, 0);
    }

    public static DrugUseContext previewFood(ItemStack sourceStack, ItemStack productStack,
                                             int doseCount, int additiveDuration) {
        return new DrugUseContext(sourceStack, productStack, null, null,
                DrugDeliveryMethod.FOOD, doseCount, additiveDuration);
    }

    @Override
    public ItemStack sourceStack() {
        return sourceStack.copy();
    }

    @Override
    public ItemStack productStack() {
        return productStack.copy();
    }

    public boolean isAuthoritative() {
        return consumer != null && level != null && !level.isClientSide();
    }
}

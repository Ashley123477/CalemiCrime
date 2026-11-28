package com.tm.calemicrime.recipe;

import com.tm.calemicrime.init.InitRecipes;
import com.mojang.logging.LogUtils;
import com.tm.calemicrime.item.drug.DrugDose;
import com.tm.calemicrime.item.drug.DruggedContents;
import com.tm.calemicrime.item.drug.IItemDrug;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class DruggedFoodRecipe extends CustomRecipe {

    private static final Logger LOGGER = LogUtils.getLogger();

    public DruggedFoodRecipe(CraftingBookCategory category) {
        super(category);
    }

    @Override
    public boolean matches(CraftingInput inv, Level world) {

        int foodCount = 0;
        int drugCount = 0;

        for (int i = 0; i < inv.size(); i++) {

            ItemStack stackInSlot = inv.getItem(i);

            if (stackInSlot.has(DataComponents.FOOD) && !stackInSlot.hasCraftingRemainingItem()) {
                foodCount++;
            }

            else if (stackInSlot.getItem() instanceof IItemDrug) {
                drugCount++;
            }

            else if (!stackInSlot.isEmpty()) {
                return false;
            }
        }

        return foodCount == 1 && drugCount >= 1;
    }

    @Override
    public ItemStack assemble(CraftingInput inv, HolderLookup.Provider registries) {

        ItemStack food = ItemStack.EMPTY;

        for (int i = 0; i < inv.size(); i++) {

            ItemStack stackInSlot = inv.getItem(i);

            if (stackInSlot.has(DataComponents.FOOD)) {
                food = stackInSlot.copy();
                food.setCount(1);
            }
        }

        if (!food.isEmpty()) {
            List<DrugDose> doses = new ArrayList<>();
            Optional<Optional<DruggedContents>> existing = DruggedContents.read(food)
                    .resultOrPartial(error -> LOGGER.warn("Cannot craft with malformed drugged food: {}", error));
            if (existing.isEmpty()) return ItemStack.EMPTY;
            existing.get().ifPresent(contents -> doses.addAll(contents.doses()));
            for (int i = 0; i < inv.size(); i++) {
                ItemStack stackInSlot = inv.getItem(i);
                if (stackInSlot.getItem() instanceof IItemDrug) {
                    doses.add(DrugDose.capture(stackInSlot));
                }
            }
            try {
                DruggedContents.set(food, DruggedContents.of(doses));
            }
            catch (IllegalArgumentException exception) {
                LOGGER.warn("Cannot craft drugged food: {}", exception.getMessage());
                return ItemStack.EMPTY;
            }
        }

        return food;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return InitRecipes.DRUGGED_FOOD.get();
    }
}

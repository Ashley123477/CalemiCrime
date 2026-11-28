package com.tm.calemicrime.init;

import com.tm.calemicrime.main.CCReference;
import com.tm.calemicrime.recipe.DryingRecipe;
import com.tm.calemicrime.recipe.DruggedFoodRecipe;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class InitRecipes {

    public static final DeferredRegister<RecipeSerializer<?>> RECIPES = DeferredRegister.create(Registries.RECIPE_SERIALIZER, CCReference.MOD_ID);
    public static final DeferredRegister<RecipeType<?>> RECIPE_TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, CCReference.MOD_ID);

    public static final java.util.Map<com.tm.calemicrime.recipe.CannabisProcessingRecipe.Kind,
            DeferredHolder<RecipeSerializer<?>,RecipeSerializer<com.tm.calemicrime.recipe.CannabisProcessingRecipe>>> CANNABIS_PROCESSING=new java.util.EnumMap<>(com.tm.calemicrime.recipe.CannabisProcessingRecipe.Kind.class);
    static {
        for(var kind:com.tm.calemicrime.recipe.CannabisProcessingRecipe.Kind.values())
            CANNABIS_PROCESSING.put(kind,RECIPES.register("cannabis_"+kind.name().toLowerCase(java.util.Locale.ROOT),
                    ()->new SimpleCraftingRecipeSerializer<>(category->new com.tm.calemicrime.recipe.CannabisProcessingRecipe(category,kind))));
    }

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<DruggedFoodRecipe>> DRUGGED_FOOD = RECIPES.register("drugged_food", () -> new SimpleCraftingRecipeSerializer<>(DruggedFoodRecipe::new));

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<DryingRecipe>> DRYING_SERIALIZER =
            RECIPES.register("drying", DryingRecipe.Serializer::new);
    public static final DeferredHolder<RecipeType<?>, RecipeType<DryingRecipe>> DRYING_TYPE =
            RECIPE_TYPES.register("drying", () -> RecipeType.simple(
                    ResourceLocation.fromNamespaceAndPath(CCReference.MOD_ID, "drying")));

}

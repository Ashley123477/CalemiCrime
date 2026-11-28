package com.tm.calemicrime.mixin;

import com.tm.calemicrime.init.InitItems;
import com.tm.calemicrime.recipe.CannabisProcessingRecipe;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.crafting.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Static pack bag recipes lose strain/grade. Filter them on reload and network replacement,
 * so crafting, automation, recipe viewers and Polymorph share the same safe recipe list. */
@Mixin(RecipeManager.class)
public abstract class CannabisBagRecipeMixin {
    @Shadow @Final private HolderLookup.Provider registries;
    @Inject(method={"apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V","replaceRecipes"},at=@At("RETURN"))
    private void cannabis$removeStaticBagRecipes(CallbackInfo ci){
        var manager=(RecipeManager)(Object)this;
        var recipes=manager.getRecipes();
        var safe=recipes.stream().filter(holder->{
            var recipe=holder.value();
            return recipe.getType()!=RecipeType.CRAFTING || recipe instanceof CannabisProcessingRecipe
                || !recipe.getResultItem(registries).is(InitItems.TEENTH_OF_KUSH.get());
        }).toList();
        if(safe.size()!=recipes.size()){
            com.mojang.logging.LogUtils.getLogger().info("Removed {} static cannabis bag recipes that discard strain/quality",recipes.size()-safe.size());
            manager.replaceRecipes(safe); // Reentry contains only safe recipes, so terminates here.
        }
    }
}

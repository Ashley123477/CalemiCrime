package com.tm.calemicrime.integration.jei;

import com.tm.calemicrime.cannabis.CannabisCatalog;
import com.tm.calemicrime.cannabis.CannabisCatalogClientChangedEvent;
import com.tm.calemicrime.cannabis.CannabisJeiIdentity;
import com.tm.calemicrime.cannabis.CannabisMutation;
import com.tm.calemicrime.cannabis.CannabisStacks;
import com.tm.calemicrime.init.InitItems;
import com.tm.calemicrime.init.InitRecipes;
import com.tm.calemicrime.main.CCReference;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.ingredients.subtypes.IIngredientSubtypeInterpreter;
import mezz.jei.api.registration.*;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@JeiPlugin
public final class CannabisJeiPlugin implements IModPlugin {

    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(CCReference.MOD_ID, "cannabis_genetics");

    // JEI registration cache only. The UUID ledger is the sole authority for learned routes.
    private final java.util.Map<String,CannabisMutation> registrationCache = new java.util.HashMap<>();
    private com.tm.calemicrime.cannabis.knowledge.CannabisKnowledgeView activeView;
    private List<CannabisMutation> activeMutations = List.of();
    private List<ItemStack> activeSeeds = List.of();
    private String activeFingerprint = "";
    private IJeiRuntime runtime;
    private boolean listening;

    @Override
    public ResourceLocation getPluginUid() {
        return ID;
    }

    @Override
    public void registerItemSubtypes(ISubtypeRegistration registration) {
        // Catalogue breeding identity is the recognized named strain, not the full genetics:
        // any data-rich seed of a named cultivar (breeding attempts, drifted genome, lineage,
        // Quality) must stay the same breeding ingredient for recipe/uses lookup.
        registration.registerSubtypeInterpreter(InitItems.CANNABIS_SEEDS.get(),
                (IIngredientSubtypeInterpreter<ItemStack>) (stack, context) ->
                        CannabisJeiIdentity.breedingIdentity(stack, CannabisCatalog.client()));
    }

    @Override
    public void registerExtraIngredients(IExtraIngredientRegistration registration) {
        activeSeeds = seeds(CannabisCatalog.client());
        registration.addExtraItemStacks(activeSeeds);
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        var guiHelper = registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(new CannabisGeneticsCategory(guiHelper), new DryingRecipeCategory(guiHelper),new CannabisProcessingCategory(guiHelper));
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        CannabisCatalog catalogue = CannabisCatalog.client();
        activeMutations = learned(catalogue);
        activeMutations.forEach(m->registrationCache.put(routeKey(m),m));
        activeFingerprint = catalogue.fingerprint();
        registration.addRecipes(CannabisGeneticsCategory.TYPE, activeMutations);
        var level = Minecraft.getInstance().level;
        if (level != null) {
            registration.addRecipes(CannabisProcessingCategory.TYPE,level.getRecipeManager().getRecipes().stream()
                    .map(net.minecraft.world.item.crafting.RecipeHolder::value)
                    .filter(com.tm.calemicrime.recipe.CannabisProcessingRecipe.class::isInstance)
                    .map(com.tm.calemicrime.recipe.CannabisProcessingRecipe.class::cast)
                    .filter(com.tm.calemicrime.recipe.CannabisProcessingRecipe::displayAvailable).toList());
            registration.addRecipes(DryingRecipeCategory.TYPE.get(), level.getRecipeManager()
                    .getAllRecipesFor(InitRecipes.DRYING_TYPE.get()));
        }
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(InitItems.CANNABIS_FIELD_GUIDE.get(), CannabisGeneticsCategory.TYPE);
        registration.addRecipeCatalyst(InitItems.DRYING_RACK.get(), DryingRecipeCategory.TYPE.get());
        registration.addRecipeCatalyst(net.minecraft.world.level.block.Blocks.CRAFTING_TABLE,CannabisProcessingCategory.TYPE);
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        runtime = jeiRuntime;
        if (!listening) {
            NeoForge.EVENT_BUS.register(this);
            listening = true;
        }
        activeFingerprint="";
        refresh(CannabisCatalog.client());
    }

    @Override
    public void onRuntimeUnavailable() {
        if (listening) {
            NeoForge.EVENT_BUS.unregister(this);
            listening = false;
        }
        runtime = null;
        registrationCache.clear();activeView=null;
        activeMutations = List.of();
        activeSeeds = List.of();
        activeFingerprint = "";
    }

    @SubscribeEvent
    public void onCatalogueChanged(CannabisCatalogClientChangedEvent event) {
        refresh(event.catalogue());
    }

    @SubscribeEvent public void onKnowledgeChanged(com.tm.calemicrime.cannabis.knowledge.CannabisKnowledgeClientChangedEvent event){refresh(CannabisCatalog.client());}

    private static List<CannabisMutation> learned(CannabisCatalog catalog){return catalog.mutations().stream().filter(com.tm.calemicrime.client.ClientCannabisKnowledge.view()::knows).toList();}
    private static String routeKey(CannabisMutation route){return com.tm.calemicrime.cannabis.knowledge.CannabisAttempt.routeKey(route.parentA(),route.parentB(),route.result());}

    private void refresh(CannabisCatalog catalogue) {
        var view=com.tm.calemicrime.client.ClientCannabisKnowledge.view();
        if (runtime == null || activeFingerprint.equals(catalogue.fingerprint())&&view.equals(activeView)) return;

        List<CannabisMutation> additions=learned(catalogue).stream().filter(m->!registrationCache.containsKey(routeKey(m))).toList();
        additions.forEach(m->registrationCache.put(routeKey(m),m));
        // Reuse the originally registered recipe object for a surviving route. JEI's recipe
        // identity is that route, while names, references and recorded chance are live views.
        List<CannabisMutation> replacementMutations = learned(catalogue).stream().map(m->registrationCache.get(routeKey(m))).toList();
        var recipeManager = runtime.getRecipeManager();
        if (!activeMutations.isEmpty()) recipeManager.hideRecipes(CannabisGeneticsCategory.TYPE, activeMutations);
        if (!additions.isEmpty()) recipeManager.addRecipes(CannabisGeneticsCategory.TYPE, additions);
        recipeManager.unhideRecipes(CannabisGeneticsCategory.TYPE, replacementMutations);

        var ingredientManager = runtime.getIngredientManager();
        var exposed=ingredientManager.getAllIngredients(VanillaTypes.ITEM_STACK).stream().filter(s->s.is(InitItems.CANNABIS_SEEDS.get())).toList();
        if(!exposed.isEmpty())ingredientManager.removeIngredientsAtRuntime(VanillaTypes.ITEM_STACK,exposed);
        if (!activeSeeds.isEmpty()) {
            ingredientManager.removeIngredientsAtRuntime(VanillaTypes.ITEM_STACK, activeSeeds);
        }
        activeSeeds = seeds(catalogue);
        if(!activeSeeds.isEmpty())ingredientManager.addIngredientsAtRuntime(VanillaTypes.ITEM_STACK, activeSeeds);

        activeMutations = replacementMutations;
        activeFingerprint = catalogue.fingerprint();
        activeView=view;
    }

    private static List<ItemStack> seeds(CannabisCatalog catalogue) {
        return catalogue.strains().stream().filter(s->com.tm.calemicrime.client.ClientCannabisKnowledge.view().acquired().contains(s.id())).map(strain -> CannabisStacks.seed(strain.id())).toList();
    }
}

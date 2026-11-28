package com.tm.calemicrime.recipe;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.tm.calemicrime.blockentity.BlockEntityDryingRack;
import com.tm.calemicrime.cannabis.CannabisCatalog;
import com.tm.calemicrime.cannabis.CannabisGenetics;
import com.tm.calemicrime.cannabis.CannabisPotency;
import com.tm.calemicrime.cannabis.CannabisProductData;
import com.tm.calemicrime.cannabis.CannabisQuality;
import com.tm.calemicrime.cannabis.CannabisStacks;
import com.tm.calemicrime.init.InitDataComponents;
import com.tm.calemicrime.init.InitItems;
import com.tm.calemicrime.init.InitRecipes;
import com.tm.calemicrime.main.CCReference;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

@GameTestHolder(CCReference.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DryingRecipeGameTests {

    private static final BlockPos RACK_POS = new BlockPos(2, 1, 2);
    private static final ResourceLocation BUD_RECIPE =
            ResourceLocation.fromNamespaceAndPath(CCReference.MOD_ID, "drying/fresh_cannabis_bud");

    private DryingRecipeGameTests() {
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void builtInRecipesAreNativeAndMatchThroughRecipeManager(GameTestHelper helper) {
        List<RecipeHolder<DryingRecipe>> recipes = helper.getLevel().getRecipeManager()
                .getAllRecipesFor(InitRecipes.DRYING_TYPE.get());
        helper.assertTrue(recipes.stream().anyMatch(holder -> holder.id().equals(BUD_RECIPE)),
                "The built-in fresh-bud recipe was not loaded by RecipeManager");
        helper.assertTrue(recipes.stream().anyMatch(holder -> holder.id().getPath().equals("drying/cannabis_leaf")),
                "The built-in leaf recipe was not loaded by RecipeManager");
        helper.assertTrue(recipes.stream().anyMatch(holder -> holder.id().getPath().equals("drying/rotten_flesh")),
                "The built-in rotten-flesh recipe was not loaded by RecipeManager");

        ItemStack input = freshBuds();
        RecipeHolder<DryingRecipe> match = DryingRecipe.findUnique(helper.getLevel(), input).orElseThrow();
        helper.assertValueEqual(match.id(), BUD_RECIPE, "RecipeManager selected the wrong drying recipe");
        helper.assertValueEqual(match.value().duration(), 1200, "Native recipe duration was decoded incorrectly");
        helper.assertTrue(match.value().matches(new SingleRecipeInput(input), helper.getLevel()),
                "The native recipe did not match its declared ingredient");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void invalidItemsAreRejectedWithoutOccupyingTheRack(GameTestHelper helper) {
        BlockEntityDryingRack rack = placeRack(helper);
        helper.assertFalse(rack.insert(new ItemStack(Items.COBBLESTONE)),
                "An item with no drying recipe was accepted");
        helper.assertTrue(rack.isEmpty(), "A rejected item occupied the rack");
        helper.assertFalse(rack.isDrying(), "A rejected item created an active process");
        helper.assertTrue(rack.getActiveRecipeId() == null, "A rejected item retained a recipe identity");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void ingredientTagsMatchWithoutExactItemLookup(GameTestHelper helper) {
        DryingRecipe taggedRecipe = new DryingRecipe(Ingredient.of(ItemTags.LOGS), new ItemStack(Items.CHARCOAL),
                40, DryingRecipe.ComponentTransfer.FIXED);
        helper.assertTrue(taggedRecipe.matches(new SingleRecipeInput(new ItemStack(Items.OAK_LOG)), helper.getLevel()),
                "A vanilla item tag did not match a member item");
        helper.assertFalse(taggedRecipe.matches(new SingleRecipeInput(new ItemStack(Items.COBBLESTONE)), helper.getLevel()),
                "A tag ingredient matched an unrelated item");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void activeProcessIgnoresRecipeManagerChanges(GameTestHelper helper) {
        BlockEntityDryingRack activeRack = placeRack(helper);
        ItemStack input = freshBuds();
        helper.assertTrue(activeRack.insert(input), "The native cannabis recipe was not insertable");
        helper.assertValueEqual(activeRack.getRequiredDryingTicks(), 1200, "The initial duration was not captured");

        RecipeManager manager = helper.getLevel().getRecipeManager();
        List<RecipeHolder<?>> originals = List.copyOf(manager.getRecipes());
        try {
            List<RecipeHolder<?>> replacements = new ArrayList<>(originals);
            replacements.removeIf(holder -> holder.id().equals(BUD_RECIPE));
            replacements.add(new RecipeHolder<>(BUD_RECIPE, new DryingRecipe(
                    Ingredient.of(InitItems.FRESH_CANNABIS_BUD.get()), new ItemStack(Items.DIAMOND, 2), 1,
                    DryingRecipe.ComponentTransfer.FIXED)));
            manager.replaceRecipes(replacements);

            helper.assertValueEqual(activeRack.getRequiredDryingTicks(), 1200,
                    "A recipe-manager change mutated an active duration");
            tick(helper, activeRack, 1200);
            helper.assertTrue(activeRack.getDryingStack().is(InitItems.KUSH.get()),
                    "A recipe-manager change mutated an active output");

            BlockEntityDryingRack newRack = detachedRack(helper, RACK_POS.above());
            helper.assertTrue(newRack.insert(input), "A new rack did not see the replacement recipe");
            helper.assertValueEqual(newRack.getRequiredDryingTicks(), 1,
                    "A new operation did not capture the replacement duration");
            tick(helper, newRack, 1);
            helper.assertTrue(newRack.getDryingStack().is(Items.DIAMOND),
                    "A new operation did not capture the replacement output");
            helper.assertValueEqual(newRack.getDryingStack().getCount(), 2,
                    "A native recipe output stack lost its declared count");
        }
        finally {
            manager.replaceRecipes(originals);
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void cannabisTransferPreservesOnlyTheRequiredMetadata(GameTestHelper helper) {
        ItemStack input = freshBuds();
        input.set(DataComponents.CUSTOM_NAME, Component.literal("not transferred"));
        DryingRecipe recipe = DryingRecipe.findUnique(helper.getLevel(), input).orElseThrow().value();
        ItemStack output = recipe.assemble(new SingleRecipeInput(input), helper.getLevel().registryAccess());

        helper.assertTrue(output.is(InitItems.KUSH.get()), "Cannabis drying produced the wrong output");
        helper.assertValueEqual(output.get(InitDataComponents.CANNABIS_PRODUCT.get()),
                input.get(InitDataComponents.CANNABIS_PRODUCT.get()),
                "Cannabis drying did not preserve the commercial product identity exactly");
        helper.assertFalse(output.has(InitDataComponents.CANNABIS_GENETICS.get()),
                "Cannabis transfer restored full genetics onto the processed product");
        helper.assertFalse(output.has(InitDataComponents.CANNABIS_THC.get()),
                "Cannabis transfer restored an exact THC draw onto the processed product");
        helper.assertFalse(output.has(DataComponents.CUSTOM_NAME),
                "Cannabis transfer copied a component outside its allowlist");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void fixedOutputDoesNotInheritArbitraryComponents(GameTestHelper helper) {
        ItemStack input = new ItemStack(Items.ROTTEN_FLESH);
        input.set(DataComponents.CUSTOM_NAME, Component.literal("unsafe metadata"));
        input.set(InitDataComponents.CANNABIS_GENETICS.get(), CannabisGenetics.pure("blueberry"));
        input.set(InitDataComponents.CANNABIS_THC.get(), CannabisPotency.of(42.0F));
        input.set(InitDataComponents.CANNABIS_PRODUCT.get(),
                new CannabisProductData("blueberry", CannabisQuality.Grade.SELECTED));

        BlockEntityDryingRack rack = placeRack(helper);
        helper.assertTrue(rack.insert(input), "The fixed-output recipe was rejected");
        tick(helper, rack, rack.getRequiredDryingTicks());
        ItemStack output = rack.getDryingStack();
        helper.assertTrue(output.is(Items.LEATHER), "The fixed-output recipe produced the wrong item");
        helper.assertFalse(output.has(DataComponents.CUSTOM_NAME), "A fixed output inherited a custom name");
        helper.assertFalse(output.has(InitDataComponents.CANNABIS_GENETICS.get()),
                "A fixed output inherited cannabis genetics");
        helper.assertFalse(output.has(InitDataComponents.CANNABIS_THC.get()),
                "A fixed output inherited cannabis potency");
        helper.assertFalse(output.has(InitDataComponents.CANNABIS_PRODUCT.get()),
                "A fixed output inherited the cannabis product identity");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void codecRejectsInvalidDurationsAndResults(GameTestHelper helper) {
        assertCodecRejected(helper, recipeJson("minecraft:leather", 0), "A zero duration was accepted");
        assertCodecRejected(helper, recipeJson("minecraft:leather", -1), "A negative duration was accepted");
        assertCodecRejected(helper, recipeJson("minecraft:air", 20), "An empty result was accepted");
        assertCodecRejected(helper, recipeJson("calemicrime:not_a_real_item", 20),
                "An unknown result item was accepted");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void ambiguousNativeRecipesRejectInsertion(GameTestHelper helper) {
        RecipeManager manager = helper.getLevel().getRecipeManager();
        List<RecipeHolder<?>> originals = List.copyOf(manager.getRecipes());
        try {
            List<RecipeHolder<?>> ambiguous = new ArrayList<>(originals);
            ambiguous.add(new RecipeHolder<>(
                    ResourceLocation.fromNamespaceAndPath(CCReference.MOD_ID, "test/ambiguous_drying"),
                    new DryingRecipe(Ingredient.of(InitItems.FRESH_CANNABIS_BUD.get()),
                            new ItemStack(Items.LEATHER), 20, DryingRecipe.ComponentTransfer.FIXED)));
            manager.replaceRecipes(ambiguous);

            BlockEntityDryingRack rack = detachedRack(helper, RACK_POS);
            helper.assertFalse(rack.insert(freshBuds()),
                    "Ambiguous recipes silently selected one RecipeManager entry");
            helper.assertTrue(rack.isEmpty(), "An ambiguous insertion occupied the rack");
        }
        finally {
            manager.replaceRecipes(originals);
        }
        helper.succeed();
    }

    private static BlockEntityDryingRack placeRack(GameTestHelper helper) {
        helper.setBlock(RACK_POS, InitItems.DRYING_RACK.get());
        return helper.getBlockEntity(RACK_POS);
    }

    private static BlockEntityDryingRack detachedRack(GameTestHelper helper, BlockPos relativePos) {
        BlockEntityDryingRack rack = new BlockEntityDryingRack(
                helper.absolutePos(relativePos), InitItems.DRYING_RACK.get().defaultBlockState());
        rack.setLevel(helper.getLevel());
        return rack;
    }

    private static ItemStack freshBuds() {
        return CannabisStacks.product(InitItems.FRESH_CANNABIS_BUD.get(),
                CannabisProductData.of(CannabisGenetics.pure("blueberry"), CannabisCatalog.server()), 1);
    }

    private static void tick(GameTestHelper helper, BlockEntityDryingRack rack, int ticks) {
        for (int i = 0; i < ticks; i++) {
            BlockEntityDryingRack.tick(helper.getLevel(), rack.getBlockPos(), rack.getBlockState(), rack);
        }
    }

    private static void assertCodecRejected(GameTestHelper helper, String json, String message) {
        var ops = helper.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE);
        var result = DryingRecipe.Serializer.CODEC.codec().parse(ops, JsonParser.parseString(json));
        helper.assertTrue(result.error().isPresent(), message);
    }

    private static String recipeJson(String result, int duration) {
        return """
                {
                  "ingredient": {"item": "minecraft:rotten_flesh"},
                  "result": {"id": "%s"},
                  "duration": %d,
                  "component_transfer": "fixed"
                }
                """.formatted(result, duration);
    }
}

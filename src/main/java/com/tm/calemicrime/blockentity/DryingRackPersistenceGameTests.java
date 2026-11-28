package com.tm.calemicrime.blockentity;

import com.tm.calemicrime.cannabis.CannabisCatalog;
import com.tm.calemicrime.cannabis.CannabisGenetics;
import com.tm.calemicrime.cannabis.CannabisProductData;
import com.tm.calemicrime.cannabis.CannabisStacks;
import com.tm.calemicrime.init.InitDataComponents;
import com.tm.calemicrime.init.InitItems;
import com.tm.calemicrime.main.CCReference;
import com.tm.calemicrime.recipe.DryingRecipe;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CCReference.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DryingRackPersistenceGameTests {

    private static final BlockPos RACK_POS = new BlockPos(2, 1, 2);

    private DryingRackPersistenceGameTests() {
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void partialProgressRoundTripsAndCompletesExactlyOnce(GameTestHelper helper) {
        BlockEntityDryingRack rack = placeRack(helper);
        ItemStack input = freshBuds();
        RecipeHolder<DryingRecipe> recipe = findRecipe(helper, input);
        ItemStack expectedResult = recipe.value().assemble(new SingleRecipeInput(input), helper.getLevel().registryAccess());

        helper.assertTrue(rack.insert(input), "The empty rack rejected a drying input");
        tick(helper, rack, 37);

        LevelChunk chunk = helper.getLevel().getChunkAt(rack.getBlockPos());
        chunk.setUnsaved(false);
        tick(helper, rack, 1);
        helper.assertTrue(chunk.isUnsaved(), "A progress-only tick did not dirty the containing chunk");

        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        CompoundTag saved = rack.saveWithoutMetadata(registries);
        BlockEntityDryingRack restored = restore(helper, saved);

        assertStackEquals(helper, rack.getDryingStack(), restored.getDryingStack(),
                "The in-progress input changed during an NBT round trip");
        helper.assertValueEqual(restored.getDryingTicks(), 38, "Drying progress did not persist");
        helper.assertValueEqual(restored.getRequiredDryingTicks(), recipe.value().duration(),
                "The snapshotted drying duration did not persist");
        helper.assertValueEqual(restored.getActiveRecipeId(), recipe.id(),
                "The selected native recipe identity did not persist");
        helper.assertTrue(restored.isDrying(), "The restored operation was not resumable");

        tick(helper, restored, restored.getRequiredDryingTicks() - restored.getDryingTicks());
        assertStackEquals(helper, expectedResult, restored.getDryingStack(),
                "The restored operation produced the wrong result");
        helper.assertFalse(restored.isDrying(), "A completed operation remained active");
        helper.assertValueEqual(restored.getDryingTicks(), 0, "Completion did not clear progress");
        helper.assertValueEqual(restored.getRequiredDryingTicks(), 0, "Completion did not clear its duration");

        CompoundTag completedSave = restored.saveWithoutMetadata(registries);
        BlockEntityDryingRack completedReload = restore(helper, completedSave);
        tick(helper, completedReload, recipe.value().duration() + 1);
        assertStackEquals(helper, expectedResult, completedReload.getDryingStack(),
                "A completed output was processed again after reload");
        helper.assertFalse(completedReload.isDrying(), "A completed output restarted after reload");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void extractionAndReplacementResetTheWholeOperation(GameTestHelper helper) {
        BlockEntityDryingRack rack = placeRack(helper);
        ItemStack firstInput = freshBuds();
        helper.assertTrue(rack.insert(firstInput), "The empty rack rejected its first input");
        tick(helper, rack, 23);

        int progressBeforeRejectedInsert = rack.getDryingTicks();
        helper.assertFalse(rack.insert(new ItemStack(Items.ROTTEN_FLESH)),
                "A second input replaced an active drying operation");
        helper.assertValueEqual(rack.getDryingTicks(), progressBeforeRejectedInsert,
                "A rejected insertion changed drying progress");

        ItemStack extracted = rack.extract();
        helper.assertTrue(extracted.is(InitItems.FRESH_CANNABIS_BUD.get()),
                "Extraction returned the wrong item");
        helper.assertValueEqual(extracted.get(InitDataComponents.CANNABIS_PRODUCT.get()),
                freshBuds().get(InitDataComponents.CANNABIS_PRODUCT.get()),
                "Extraction lost the input product identity");
        helper.assertFalse(extracted.has(InitDataComponents.CANNABIS_GENETICS.get()),
                "Extraction restored full genetics onto the extracted product");
        helper.assertFalse(extracted.has(InitDataComponents.CANNABIS_THC.get()),
                "Extraction restored an exact THC draw onto the extracted product");
        helper.assertTrue(rack.isEmpty(), "Extraction did not empty the rack");
        helper.assertFalse(rack.isDrying(), "Extraction left an active operation behind");
        helper.assertValueEqual(rack.getDryingTicks(), 0, "Extraction left stale progress behind");
        helper.assertValueEqual(rack.getRequiredDryingTicks(), 0, "Extraction left a stale duration behind");
        helper.assertTrue(rack.extract().isEmpty(), "The same rack contents could be extracted twice");

        helper.assertTrue(rack.insert(new ItemStack(Items.ROTTEN_FLESH)),
                "The cleared rack rejected a replacement input");
        helper.assertValueEqual(rack.getDryingTicks(), 0, "A replacement inherited stale progress");
        helper.assertTrue(rack.isDrying(), "A valid replacement did not start a new operation");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void invalidSavedStateIsClampedOrResetSafely(GameTestHelper helper) {
        BlockEntityDryingRack rack = placeRack(helper);
        ItemStack input = freshBuds();
        RecipeHolder<DryingRecipe> recipe = findRecipe(helper, input);
        helper.assertTrue(rack.insert(input), "The empty rack rejected a drying input");
        tick(helper, rack, 10);
        CompoundTag validSave = rack.saveWithoutMetadata(helper.getLevel().registryAccess());

        CompoundTag negativeProgress = validSave.copy();
        negativeProgress.getCompound("DryingProcess").putInt("Progress", -50);
        BlockEntityDryingRack negativeReload = restore(helper, negativeProgress);
        helper.assertTrue(negativeReload.isDrying(), "Negative progress discarded an otherwise valid process");
        helper.assertValueEqual(negativeReload.getDryingTicks(), 0, "Negative progress was not clamped to zero");

        CompoundTag excessiveProgress = validSave.copy();
        excessiveProgress.getCompound("DryingProcess").putInt("Progress", Integer.MAX_VALUE);
        BlockEntityDryingRack excessiveReload = restore(helper, excessiveProgress);
        helper.assertValueEqual(excessiveReload.getDryingTicks(), recipe.value().duration() - 1,
                "Excessive progress was not clamped below completion");
        tick(helper, excessiveReload, 1);
        helper.assertFalse(excessiveReload.isDrying(), "Clamped progress did not complete exactly once");

        CompoundTag missingResult = validSave.copy();
        missingResult.getCompound("DryingProcess").remove("Result");
        BlockEntityDryingRack missingResultReload = restore(helper, missingResult);
        helper.assertFalse(missingResultReload.isDrying(), "A process with no result remained active");
        helper.assertTrue(missingResultReload.getDryingStack().is(InitItems.FRESH_CANNABIS_BUD.get()),
                "An invalid process destroyed its recoverable input");
        helper.assertValueEqual(missingResultReload.getDryingTicks(), 0,
                "An invalid process retained progress");

        CompoundTag emptyInput = validSave.copy();
        emptyInput.remove("DryingStack");
        BlockEntityDryingRack emptyInputReload = restore(helper, emptyInput);
        helper.assertTrue(emptyInputReload.isEmpty(), "A missing input reconstructed an item");
        helper.assertFalse(emptyInputReload.isDrying(), "A process with no input remained active");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void legacyProgressMigratesToASnapshottedOperation(GameTestHelper helper) {
        ItemStack input = freshBuds();
        RecipeHolder<DryingRecipe> recipe = findRecipe(helper, input);

        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        CompoundTag legacySave = new CompoundTag();
        legacySave.put("DryingStack", input.copyWithCount(1).saveOptional(registries));
        legacySave.putInt("DryingTicks", 41);

        BlockEntityDryingRack restored = restore(helper, legacySave);
        helper.assertTrue(restored.isDrying(), "A valid legacy operation was not migrated");
        helper.assertValueEqual(restored.getDryingTicks(), 41, "Legacy progress did not migrate");
        helper.assertValueEqual(restored.getRequiredDryingTicks(), recipe.value().duration(),
                "Legacy migration did not snapshot the current duration");

        CompoundTag migratedSave = restored.saveWithoutMetadata(registries);
        helper.assertValueEqual(migratedSave.getInt("DryingStateVersion"), 1,
                "The migrated operation was not written in the current format");
        helper.assertFalse(migratedSave.contains("DryingTicks"), "The obsolete progress field was written again");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void legacyProgressSurvivesLoadingBeforeLevelAttachment(GameTestHelper helper) {
        ItemStack input = freshBuds();
        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        CompoundTag legacySave = new CompoundTag();
        legacySave.put("DryingStack", input.copyWithCount(1).saveOptional(registries));
        legacySave.putInt("DryingTicks", 29);

        BlockEntityDryingRack restored = new BlockEntityDryingRack(
                helper.absolutePos(RACK_POS), InitItems.DRYING_RACK.get().defaultBlockState());
        restored.loadWithComponents(legacySave, registries);

        CompoundTag savedBeforeAttachment = restored.saveWithoutMetadata(registries);
        helper.assertFalse(savedBeforeAttachment.contains("DryingStateVersion"),
                "A legacy operation was prematurely rewritten before RecipeManager was available");
        helper.assertValueEqual(savedBeforeAttachment.getInt("DryingTicks"), 29,
                "Legacy progress was lost before level attachment");

        restored.setLevel(helper.getLevel());
        restored.onLoad();
        helper.assertTrue(restored.isDrying(), "Delayed legacy migration did not start after level attachment");
        helper.assertValueEqual(restored.getDryingTicks(), 29, "Delayed legacy migration lost progress");

        CompoundTag migratedSave = restored.saveWithoutMetadata(registries);
        helper.assertValueEqual(migratedSave.getInt("DryingStateVersion"), 1,
                "Delayed legacy migration did not write the current snapshot format");
        helper.assertFalse(migratedSave.contains("DryingTicks"),
                "Delayed legacy migration retained the obsolete progress field");
        helper.succeed();
    }

    private static BlockEntityDryingRack placeRack(GameTestHelper helper) {
        helper.setBlock(RACK_POS, InitItems.DRYING_RACK.get());
        return helper.getBlockEntity(RACK_POS);
    }

    private static BlockEntityDryingRack restore(GameTestHelper helper, CompoundTag tag) {
        BlockEntityDryingRack restored = new BlockEntityDryingRack(
                helper.absolutePos(RACK_POS), InitItems.DRYING_RACK.get().defaultBlockState());
        restored.setLevel(helper.getLevel());
        restored.loadWithComponents(tag, helper.getLevel().registryAccess());
        return restored;
    }

    private static RecipeHolder<DryingRecipe> findRecipe(GameTestHelper helper, ItemStack input) {
        return DryingRecipe.findUnique(helper.getLevel(), input).orElseThrow();
    }

    private static ItemStack freshBuds() {
        return CannabisStacks.product(InitItems.FRESH_CANNABIS_BUD.get(),
                CannabisProductData.of(CannabisGenetics.pure("blueberry"), CannabisCatalog.server()), 3);
    }

    private static void tick(GameTestHelper helper, BlockEntityDryingRack rack, int count) {
        for (int i = 0; i < count; i++) {
            BlockEntityDryingRack.tick(helper.getLevel(), rack.getBlockPos(), rack.getBlockState(), rack);
        }
    }

    private static void assertStackEquals(GameTestHelper helper, ItemStack expected, ItemStack actual, String message) {
        helper.assertTrue(ItemStack.isSameItemSameComponents(expected, actual)
                        && expected.getCount() == actual.getCount(), message);
    }
}

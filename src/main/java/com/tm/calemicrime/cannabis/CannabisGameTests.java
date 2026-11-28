package com.tm.calemicrime.cannabis;

import com.tm.calemicrime.block.BlockCannabis;
import com.tm.calemicrime.blockentity.BlockEntityCannabis;
import com.tm.calemicrime.init.InitItems;
import com.tm.calemicrime.main.CCReference;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Set;
import java.util.UUID;

@GameTestHolder(CCReference.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CannabisGameTests {

    private static final BlockPos SOIL = new BlockPos(2, 1, 2);
    private static final BlockPos ROOT = SOIL.above();

    private CannabisGameTests() {
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void completeCatalogueIsReachableAndOrderIndependent(GameTestHelper helper) {
        CannabisCatalog catalog = CannabisCatalog.server();
        CannabisValidationReport report = catalog.validation();
        helper.assertTrue(report.valid(), "Bundled genetics catalogue was invalid: " + report.errors());
        helper.assertValueEqual(report.strainCount(), 110, "Unexpected strain count");
        helper.assertValueEqual(report.mutationCount(), 80, "Unexpected mutation count");
        helper.assertValueEqual(report.reachable().size(), report.strainCount(), "Not every strain is reachable");

        CannabisGenetics blueberry = CannabisGenetics.pure("blueberry");
        CannabisGenetics haze = CannabisGenetics.pure("haze");
        var forward = catalog.findMutation(blueberry, haze);
        var reverse = catalog.findMutation(haze, blueberry);
        helper.assertTrue(forward.isPresent(), "Blueberry × Haze mutation was missing");
        helper.assertValueEqual(forward, reverse, "Parent order changed the genetics result");
        helper.assertValueEqual(forward.orElseThrow().result(), "blue_dream", "Blue Dream lineage did not use the shared catalogue");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void plantStagesAreRootAuthoritativeAndBonemealProof(GameTestHelper helper) {
        BlockEntityCannabis plant = placePlant(helper, "haze");
        plant.forceStage(helper.getLevel(), CannabisStage.READY);

        for (int section = 0; section < plant.currentHeight(); section++) {
            var state = helper.getBlockState(ROOT.above(section));
            helper.assertTrue(state.is(InitItems.CANNABIS.get()), "A forced full-height section was missing");
            helper.assertValueEqual(state.getValue(BlockCannabis.STAGE), CannabisStage.READY,
                    "A section diverged from the root stage");
            helper.assertValueEqual(state.getValue(BlockCannabis.ROOT), section == 0,
                    "Only section zero may be authoritative");
        }
        helper.assertFalse(InitItems.CANNABIS.get() instanceof BonemealableBlock,
                "Cannabis still implements BonemealableBlock");

        plant.forceStage(helper.getLevel(), CannabisStage.GROWING);
        int progressBefore = plant.progress();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BONE_MEAL));
        helper.useBlock(ROOT, player);
        helper.assertValueEqual(plant.progress(), progressBefore, "Bonemeal advanced cannabis growth");
        helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "Bonemeal was consumed by cannabis");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void normalHarvestRemovesWholePlantAndReturnsOneSeed(GameTestHelper helper) {
        BlockEntityCannabis plant = placePlant(helper, "northern_lights_5");
        plant.forceStage(helper.getLevel(), CannabisStage.READY);
        int height = plant.currentHeight();

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHEARS));
        Set<UUID> before = CannabisGeneticsTestUtil.trackedItemUuids(helper);
        helper.useBlock(ROOT, player);

        assertNoPlantSections(helper);
        helper.assertFalse(plant.harvest(helper.getLevel(), player, player.getMainHandItem(), InteractionHand.MAIN_HAND),
                "A removed plant accepted a second harvest operation");
        List<ItemEntity> drops = CannabisGeneticsTestUtil.newTrackedItems(helper, before);
        int seedCount = drops.stream().filter(drop -> drop.getItem().is(InitItems.CANNABIS_SEEDS.get()))
                .mapToInt(drop -> drop.getItem().getCount()).sum();
        helper.assertValueEqual(seedCount, 1, "Normal harvest did not conserve exactly one seed");
        ItemStack seed = drops.stream().map(ItemEntity::getItem).filter(stack -> stack.is(InitItems.CANNABIS_SEEDS.get()))
                .findFirst().orElseThrow();
        helper.assertValueEqual(CannabisStacks.genetics(seed), CannabisGenetics.pure("northern_lights_5"),
                "Normal harvest changed the genetic line");
        helper.assertTrue(drops.stream().anyMatch(drop -> drop.getItem().is(InitItems.FRESH_CANNABIS_BUD.get())),
                "Ready harvest produced no fresh buds");
        helper.assertTrue(height >= 2 && height <= 4, "Harvested height escaped the strain limits");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void heldSeedsNoLongTriggerManualPollination(GameTestHelper helper) {
        BlockEntityCannabis plant = placePlant(helper, "blueberry");
        CannabisGeneticsTestUtil.isolateCluster(helper, List.of(ROOT));
        plant.forceStage(helper.getLevel(), CannabisStage.FLOWERING);

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, CannabisStacks.seed("haze"));
        helper.useBlock(ROOT, player);

        helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "A held seed was consumed by a removed interaction");
        helper.assertFalse(plant.hasPair(), "Holding seeds next to a plant still creates breeding state");
        helper.assertValueEqual(plant.stage(), CannabisStage.FLOWERING, "The removed interaction disturbed the plant");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void plantAndDryingMetadataRoundTrip(GameTestHelper helper) {
        BlockEntityCannabis original = placePlant(helper, "blueberry");
        CannabisGeneticsTestUtil.isolateCluster(helper, List.of(ROOT));
        original.forceStage(helper.getLevel(), CannabisStage.FLOWERING);
        CompoundTag saved = original.saveWithoutMetadata(helper.getLevel().registryAccess());

        BlockEntityCannabis restored = new BlockEntityCannabis(helper.absolutePos(ROOT), helper.getBlockState(ROOT));
        restored.loadWithComponents(saved, helper.getLevel().registryAccess());
        helper.assertValueEqual(restored.genetics(), original.genetics(), "Plant genetics did not persist");
        helper.assertValueEqual(restored.stage(), original.stage(), "Plant lifecycle stage did not persist");
        helper.assertValueEqual(restored.progress(), original.progress(), "Plant progress did not persist");
        helper.assertValueEqual(restored.selectedHeight(), original.selectedHeight(), "Selected height did not persist");
        helper.assertValueEqual(restored.currentHeight(), original.currentHeight(), "Current height did not persist");
        helper.assertFalse(restored.hasPair(), "An unpaired plant gained a pair through save/load");
        helper.assertValueEqual(restored.committedSeed(), original.committedSeed(), "Committed seed identity did not persist");

        CannabisProductData product = CannabisProductData.of(original.genetics(), CannabisCatalog.server());
        ItemStack fresh = CannabisStacks.product(InitItems.FRESH_CANNABIS_BUD.get(), product, 3);
        var recipe = com.tm.calemicrime.recipe.DryingRecipe.findUnique(helper.getLevel(), fresh).orElseThrow().value();
        ItemStack dried = recipe.assemble(new SingleRecipeInput(fresh), helper.getLevel().registryAccess());
        helper.assertTrue(dried.is(InitItems.KUSH.get()), "Fresh buds did not dry into usable cannabis");
        helper.assertValueEqual(dried.get(com.tm.calemicrime.init.InitDataComponents.CANNABIS_PRODUCT.get()), product,
                "Drying lost the commercial product identity");
        helper.assertFalse(dried.has(com.tm.calemicrime.init.InitDataComponents.CANNABIS_GENETICS.get()),
                "Drying restored full genetics onto the commercial product");
        helper.assertFalse(dried.has(com.tm.calemicrime.init.InitDataComponents.CANNABIS_THC.get()),
                "Drying restored an exact THC draw onto the commercial product");
        helper.succeed();
    }

    private static BlockEntityCannabis placePlant(GameTestHelper helper, String strainId) {
        helper.setBlock(SOIL, Blocks.FARMLAND);
        helper.setBlock(ROOT, InitItems.CANNABIS.get());
        BlockEntityCannabis plant = helper.getBlockEntity(ROOT);
        plant.initialize(CannabisGenetics.pure(strainId), helper.getLevel().getRandom());
        plant.syncSections(helper.getLevel());
        return plant;
    }

    private static void assertNoPlantSections(GameTestHelper helper) {
        for (int section = 0; section < 4; section++) {
            helper.assertFalse(helper.getBlockState(ROOT.above(section)).is(InitItems.CANNABIS.get()),
                    "Harvest left cannabis section " + section + " behind");
        }
    }
}

package com.tm.calemicrime.cannabis;

import com.tm.calemicrime.block.BlockCannabis;
import com.tm.calemicrime.blockentity.BlockEntityCannabis;
import com.tm.calemicrime.init.InitItems;
import com.tm.calemicrime.main.CCReference;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Set;
import java.util.UUID;

@GameTestHolder(CCReference.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CannabisOrganismGameTests {

    private static final BlockPos SOIL = new BlockPos(2, 1, 2);
    private static final BlockPos ROOT = SOIL.above();

    private CannabisOrganismGameTests() {
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void normalGrowthProducesAContiguousCanonicalOrganism(GameTestHelper helper) {
        BlockEntityCannabis plant = fullHeightPlant(helper);
        helper.assertTrue(plant.forceStage(helper.getLevel(), CannabisStage.GROWING),
                "Could not reset an unobstructed plant to growing");
        CannabisStrain strain = CannabisCatalog.server().find("northern_lights_5").orElseThrow();
        for (int step = 0; step < strain.growTime(); step++) plant.advance(helper.getLevel());

        helper.assertValueEqual(plant.stage(), CannabisStage.MATURE,
                "Completed unobstructed growth did not enter the mature stage");
        helper.assertValueEqual(plant.currentHeight(), plant.selectedHeight(),
                "Completed growth did not reach its selected height");
        assertCanonicalStructure(helper, plant);
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void breakingTheRootRemovesTheOrganismAndReturnsOneSeed(GameTestHelper helper) {
        BlockEntityCannabis plant = fullHeightPlant(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Set<UUID> before = CannabisGeneticsTestUtil.trackedItemUuids(helper);
        destroyAsPlayer(helper, ROOT, player);

        assertNoPlant(helper);
        helper.assertValueEqual(CannabisGeneticsTestUtil.countTrackedItem(helper, InitItems.CANNABIS_SEEDS.get(), before), 1,
                "Root destruction did not return exactly one seed");
        helper.assertFalse(plant.destroyByPlayer(helper.getLevel(), player),
                "A removed root accepted a second destruction operation");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void breakingAMiddleSectionUsesTheSameWholeOrganismPath(GameTestHelper helper) {
        fullHeightPlant(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Set<UUID> before = CannabisGeneticsTestUtil.trackedItemUuids(helper);
        destroyAsPlayer(helper, ROOT.above(1), player);

        assertNoPlant(helper);
        helper.assertValueEqual(CannabisGeneticsTestUtil.countTrackedItem(helper, InitItems.CANNABIS_SEEDS.get(), before), 1,
                "Middle-section destruction duplicated or lost the recovery seed");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void creativeDestructionRemovesEverythingWithoutRewards(GameTestHelper helper) {
        fullHeightPlant(helper);
        Set<UUID> before = CannabisGeneticsTestUtil.trackedItemUuids(helper);
        destroyAsPlayer(helper, ROOT.above(2), helper.makeMockPlayer(GameType.CREATIVE));

        assertNoPlant(helper);
        helper.assertValueEqual(CannabisGeneticsTestUtil.countTrackedItem(helper, InitItems.CANNABIS_SEEDS.get(), before), 0,
                "Creative destruction generated a recovery seed");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void externalMiddleRemovalImmediatelyReconcilesStoredHeight(GameTestHelper helper) {
        BlockEntityCannabis plant = fullHeightPlant(helper);
        Set<UUID> before = CannabisGeneticsTestUtil.trackedItemUuids(helper);
        helper.setBlock(ROOT.above(1), Blocks.AIR);

        helper.assertValueEqual(plant.currentHeight(), 1,
                "External middle removal left stale root height");
        helper.assertValueEqual(plant.stage(), CannabisStage.GROWING,
                "A physically shortened ready plant retained an impossible ready stage");
        helper.assertFalse(helper.getBlockState(ROOT.above(2)).is(InitItems.CANNABIS.get()),
                "A section above the external gap survived reconciliation");
        helper.assertValueEqual(CannabisGeneticsTestUtil.countTrackedItem(helper, InitItems.CANNABIS_SEEDS.get(), before), 0,
                "World editing a section created an unsolicited reward");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void externalUpperStateEditIsImmediatelyCanonicalized(GameTestHelper helper) {
        BlockEntityCannabis plant = fullHeightPlant(helper);
        BlockState edited = helper.getBlockState(ROOT.above(1))
                .setValue(BlockCannabis.SECTION, 0)
                .setValue(BlockCannabis.STAGE, CannabisStage.SEEDLING)
                .setValue(BlockCannabis.SHAPE, (plant.visualVariant() + 1) % 3);
        Set<UUID> before = CannabisGeneticsTestUtil.trackedItemUuids(helper);
        helper.setBlock(ROOT.above(1), edited);

        assertCanonicalStructure(helper, plant);
        helper.assertValueEqual(CannabisGeneticsTestUtil.countTrackedItem(helper, InitItems.CANNABIS_SEEDS.get(), before), 0,
                "Editing section metadata generated an unsolicited reward");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void obstructionPreservesReadyProgressAndGrowthResumes(GameTestHelper helper) {
        BlockEntityCannabis plant = fullHeightPlant(helper);
        plant.forceStage(helper.getLevel(), CannabisStage.GROWING);
        helper.setBlock(ROOT.above(), Blocks.STONE);
        CannabisStrain strain = CannabisCatalog.server().find("northern_lights_5").orElseThrow();
        for (int step = 0; step < strain.growTime(); step++) plant.advance(helper.getLevel());

        helper.assertValueEqual(plant.currentHeight(), 1, "Obstruction was overwritten by growth");
        helper.assertValueEqual(plant.progress(), strain.growTime(),
                "Obstructed growth did not remain ready to continue");
        helper.assertTrue(plant.isGrowthObstructed(helper.getLevel()),
                "Completed blocked growth was not reported as obstructed");

        helper.setBlock(ROOT.above(), Blocks.AIR);
        plant.advance(helper.getLevel());
        helper.assertValueEqual(plant.stage(), CannabisStage.MATURE,
                "Removing the obstruction did not resume the completed growth transition");
        assertCanonicalStructure(helper, plant);
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void staleLoadedHeightAndReadyStageReduceToTheRealStructure(GameTestHelper helper) {
        BlockEntityCannabis plant = fullHeightPlant(helper);
        CompoundTag staleSave = plant.saveWithoutMetadata(helper.getLevel().registryAccess());
        helper.setBlock(ROOT.above(1), Blocks.AIR);
        plant.loadWithComponents(staleSave, helper.getLevel().registryAccess());

        helper.assertTrue(plant.reconcile(helper.getLevel()), "Loaded root could not be reconciled");
        helper.assertValueEqual(plant.currentHeight(), 1,
                "Loaded height was trusted despite a missing middle section");
        helper.assertValueEqual(plant.stage(), CannabisStage.GROWING,
                "Loaded ready stage survived without its required structure");
        helper.assertFalse(helper.getBlockState(ROOT.above(2)).is(InitItems.CANNABIS.get()),
                "Loaded reconciliation retained an orphan above a gap");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void contiguousExtraSectionsAreAdoptedAndCanonicalized(GameTestHelper helper) {
        BlockEntityCannabis plant = plant(helper);
        setSelectedHeight(helper, plant, 4);
        plant.forceStage(helper.getLevel(), CannabisStage.GROWING);
        BlockState malformedUpper = InitItems.CANNABIS.get().defaultBlockState()
                .setValue(BlockCannabis.ROOT, false)
                .setValue(BlockCannabis.SECTION, 0)
                .setValue(BlockCannabis.STAGE, CannabisStage.READY)
                .setValue(BlockCannabis.SHAPE, 2);
        helper.setBlock(ROOT.above(1), malformedUpper);
        helper.setBlock(ROOT.above(2), malformedUpper);

        plant.reconcile(helper.getLevel());
        helper.assertValueEqual(plant.currentHeight(), 3,
                "Contiguous real sections were ignored in favour of stale stored height");
        assertCanonicalStructure(helper, plant);
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void orphanSectionsAboveAGapAreCleanedWithoutDrops(GameTestHelper helper) {
        BlockEntityCannabis plant = plant(helper);
        BlockState orphan = InitItems.CANNABIS.get().defaultBlockState()
                .setValue(BlockCannabis.ROOT, false)
                .setValue(BlockCannabis.SECTION, 2);
        helper.setBlock(ROOT.above(2), orphan);
        Set<UUID> before = CannabisGeneticsTestUtil.trackedItemUuids(helper);

        plant.reconcile(helper.getLevel());
        helper.assertFalse(helper.getBlockState(ROOT.above(2)).is(InitItems.CANNABIS.get()),
                "Orphan upper section survived root reconciliation");
        helper.assertValueEqual(plant.currentHeight(), 1, "Orphan section inflated stored height");
        helper.assertValueEqual(CannabisGeneticsTestUtil.countTrackedItem(helper, InitItems.CANNABIS_SEEDS.get(), before), 0,
                "Orphan cleanup generated a seed");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void explosionRemovalIsIdempotentAndDropsOneSeed(GameTestHelper helper) {
        BlockEntityCannabis plant = fullHeightPlant(helper);
        Set<UUID> before = CannabisGeneticsTestUtil.trackedItemUuids(helper);
        helper.assertTrue(plant.destroyFromExplosion(helper.getLevel()),
                "First explosion removal did not remove the organism");
        helper.assertFalse(plant.destroyFromExplosion(helper.getLevel()),
                "Removed organism accepted a second explosion callback");

        assertNoPlant(helper);
        helper.assertValueEqual(CannabisGeneticsTestUtil.countTrackedItem(helper, InitItems.CANNABIS_SEEDS.get(), before), 1,
                "Explosion callbacks duplicated or lost the recovery seed");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void forcedLateStageCannotBypassAnObstruction(GameTestHelper helper) {
        BlockEntityCannabis plant = plant(helper);
        setSelectedHeight(helper, plant, 4);
        helper.setBlock(ROOT.above(), Blocks.STONE);

        helper.assertFalse(plant.forceStage(helper.getLevel(), CannabisStage.READY),
                "Debug forcing created a ready plant through an obstruction");
        helper.assertValueEqual(plant.stage(), CannabisStage.GROWING,
                "Failed debug forcing left an impossible late stage");
        helper.assertValueEqual(plant.currentHeight(), 1,
                "Failed debug forcing corrupted stored height");
        helper.assertTrue(plant.isGrowthObstructed(helper.getLevel()),
                "Failed debug forcing did not expose the obstruction");

        helper.setBlock(ROOT.above(), Blocks.AIR);
        helper.assertTrue(plant.forceStage(helper.getLevel(), CannabisStage.READY),
                "Debug forcing did not recover after obstruction removal");
        assertCanonicalStructure(helper, plant);
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void replacingTheRootCleansOwnedSectionsWithoutRewards(GameTestHelper helper) {
        fullHeightPlant(helper);
        Set<UUID> before = CannabisGeneticsTestUtil.trackedItemUuids(helper);
        helper.setBlock(ROOT, Blocks.STONE);

        assertNoPlant(helper);
        helper.assertValueEqual(CannabisGeneticsTestUtil.countTrackedItem(helper, InitItems.CANNABIS_SEEDS.get(), before), 0,
                "Command-style root replacement generated a recovery seed");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void malformedSavedHeightIsClampedThenReconciledToTheWorld(GameTestHelper helper) {
        BlockEntityCannabis plant = plant(helper);
        CompoundTag malformed = plant.saveWithoutMetadata(helper.getLevel().registryAccess());
        malformed.putInt("SelectedHeight", Integer.MAX_VALUE);
        malformed.putInt("CurrentHeight", Integer.MAX_VALUE);
        malformed.putInt("Progress", Integer.MAX_VALUE);
        malformed.putString("Stage", CannabisStage.READY.getSerializedName());
        plant.loadWithComponents(malformed, helper.getLevel().registryAccess());

        plant.reconcile(helper.getLevel());
        helper.assertValueEqual(plant.selectedHeight(), BlockEntityCannabis.MAX_HEIGHT,
                "Malformed selected height escaped the organism bound");
        helper.assertValueEqual(plant.currentHeight(), 1,
                "Malformed saved height overrode the one real section");
        helper.assertValueEqual(plant.stage(), CannabisStage.GROWING,
                "Malformed ready state survived without its required structure");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void supportLossPreservesTheWholeOrganismWithoutDrops(GameTestHelper helper) {
        BlockEntityCannabis plant = fullHeightPlant(helper);
        Set<UUID> before = CannabisGeneticsTestUtil.trackedItemUuids(helper);
        helper.setBlock(SOIL, Blocks.AIR);
        helper.runAfterDelay(3, () -> {
            helper.assertTrue(helper.getBlockEntity(ROOT) == plant, "Support loss removed or replaced the plant");
            helper.assertValueEqual(plant.stage(), CannabisStage.READY, "Support loss changed readiness");
            assertCanonicalStructure(helper, plant);
            long seeds = CannabisGeneticsTestUtil.newTrackedItems(helper, before).stream()
                    .filter(drop -> drop.position().distanceToSqr(helper.absolutePos(ROOT).getCenter()) < 4)
                    .filter(drop -> drop.getItem().is(InitItems.CANNABIS_SEEDS.get())).count();
            helper.assertValueEqual(seeds, 0L,
                    "Support loss emitted a recovery seed");
            helper.succeed();
        });
    }

    private static BlockEntityCannabis plant(GameTestHelper helper) {
        helper.setBlock(SOIL, Blocks.FARMLAND);
        helper.setBlock(ROOT, InitItems.CANNABIS.get());
        BlockEntityCannabis plant = helper.getBlockEntity(ROOT);
        plant.initialize(CannabisGenetics.pure("northern_lights_5"), helper.getLevel().getRandom());
        plant.syncSections(helper.getLevel());
        return plant;
    }

    private static BlockEntityCannabis fullHeightPlant(GameTestHelper helper) {
        BlockEntityCannabis plant = plant(helper);
        setSelectedHeight(helper, plant, 4);
        helper.assertTrue(plant.forceStage(helper.getLevel(), CannabisStage.READY),
                "Could not create an unobstructed full-height test organism");
        return plant;
    }

    private static void setSelectedHeight(GameTestHelper helper, BlockEntityCannabis plant, int height) {
        CompoundTag tag = plant.saveWithoutMetadata(helper.getLevel().registryAccess());
        tag.putInt("SelectedHeight", height);
        tag.putInt("CurrentHeight", 1);
        tag.putString("Stage", CannabisStage.SEEDLING.getSerializedName());
        tag.putInt("Progress", 0);
        plant.loadWithComponents(tag, helper.getLevel().registryAccess());
        plant.reconcile(helper.getLevel());
    }

    private static void destroyAsPlayer(GameTestHelper helper, BlockPos relativePos, Player player) {
        BlockState state = helper.getBlockState(relativePos);
        BlockCannabis block = (BlockCannabis) state.getBlock();
        block.onDestroyedByPlayer(state, helper.getLevel(), helper.absolutePos(relativePos), player,
                true, state.getFluidState());
    }

    private static void assertCanonicalStructure(GameTestHelper helper, BlockEntityCannabis plant) {
        for (int section = 0; section < plant.currentHeight(); section++) {
            BlockState state = helper.getBlockState(ROOT.above(section));
            helper.assertTrue(state.is(InitItems.CANNABIS.get()), "Missing contiguous section " + section);
            helper.assertValueEqual(state.getValue(BlockCannabis.ROOT), section == 0,
                    "Section root ownership was not canonical");
            helper.assertValueEqual(state.getValue(BlockCannabis.SECTION), section,
                    "Section index was not canonical");
            helper.assertValueEqual(state.getValue(BlockCannabis.STAGE), plant.stage(),
                    "Section stage diverged from the root");
            helper.assertValueEqual(state.getValue(BlockCannabis.SHAPE), plant.visualVariant(),
                    "Section shape diverged from the root");
        }
    }

    private static void assertNoPlant(GameTestHelper helper) {
        for (int section = 0; section < BlockEntityCannabis.MAX_HEIGHT; section++) {
            helper.assertFalse(helper.getBlockState(ROOT.above(section)).is(InitItems.CANNABIS.get()),
                    "Removal left cannabis section " + section);
        }
    }

}

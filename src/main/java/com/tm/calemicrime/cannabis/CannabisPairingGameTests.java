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
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * World-level tests for the automatic adjacency pairing model: pairing rules, persistence and
 * anti-reroll guarantees, one-outcome-per-pair, committed-offspring drops, and seed conservation.
 */
@GameTestHolder(CCReference.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CannabisPairingGameTests {

    private static final BlockPos SOIL_A = new BlockPos(2, 1, 2);
    private static final BlockPos ROOT_A = SOIL_A.above();
    private static final BlockPos SOIL_B = new BlockPos(3, 1, 2);
    private static final BlockPos ROOT_B = SOIL_B.above();
    private static final BlockPos SOIL_C = new BlockPos(4, 1, 2);
    private static final BlockPos ROOT_C = SOIL_C.above();
    private static final BlockPos SOIL_D = new BlockPos(2, 1, 3);
    private static final BlockPos ROOT_D = SOIL_D.above();
    private static final BlockPos SOIL_E = new BlockPos(3, 1, 3);
    private static final BlockPos ROOT_E = SOIL_E.above();

    private CannabisPairingGameTests() {
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void adjacentFloweringPlantsLockAPair(GameTestHelper helper) {
        BlockEntityCannabis a = placePlant(helper, SOIL_A, ROOT_A, "blueberry");
        BlockEntityCannabis b = placePlant(helper, SOIL_B, ROOT_B, "haze");

        a.forceStage(helper.getLevel(), CannabisStage.FLOWERING);
        b.forceStage(helper.getLevel(), CannabisStage.FLOWERING);

        helper.assertTrue(a.hasPair(), "A flowering plant beside a flowering partner did not pair");
        helper.assertTrue(b.hasPair(), "The partner side did not record the pair");
        helper.assertValueEqual(a.pairPartner(), helper.absolutePos(ROOT_B), "The partner position was recorded incorrectly");
        helper.assertValueEqual(b.pairPartner(), helper.absolutePos(ROOT_A), "The reverse partner position was recorded incorrectly");
        helper.assertValueEqual(a.pairOutcome(), b.pairOutcome(),
                "Both plants must persist the identical shared pair outcome");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void verticalNeighborsNeverPair(GameTestHelper helper) {
        helper.setBlock(ROOT_A.below(), Blocks.FARMLAND);
        helper.setBlock(ROOT_A, InitItems.CANNABIS.get());
        helper.setBlock(ROOT_A.above(), InitItems.CANNABIS.get());
        BlockEntityCannabis lower = helper.getBlockEntity(ROOT_A);
        BlockEntityCannabis upper = helper.getBlockEntity(ROOT_A.above());
        lower.initialize(CannabisGenetics.pure("blueberry"), helper.getLevel().getRandom());
        lower.syncSections(helper.getLevel());
        upper.initialize(CannabisGenetics.pure("haze"), helper.getLevel().getRandom());
        upper.syncSections(helper.getLevel());
        CannabisGeneticsTestUtil.isolateCluster(helper, List.of(ROOT_A, ROOT_A.above()));

        lower.forceStage(helper.getLevel(), CannabisStage.FLOWERING);
        upper.forceStage(helper.getLevel(), CannabisStage.FLOWERING);

        helper.assertFalse(lower.hasPair(), "A plant paired with a vertically adjacent plant");
        helper.assertFalse(upper.hasPair(), "A vertically adjacent plant paired");
        helper.assertFalse(lower.attemptPairing(helper.getLevel()), "The pairing scan accepted vertical neighbours");
        helper.assertFalse(upper.attemptPairing(helper.getLevel()), "The pairing scan accepted vertical neighbours");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void aPlantLocksAtMostOnePartner(GameTestHelper helper) {
        BlockEntityCannabis west = placePlant(helper, new BlockPos(1, 1, 2), ROOT_A.west(), "blueberry");
        BlockEntityCannabis middle = placePlant(helper, SOIL_A, ROOT_A, "haze");
        BlockEntityCannabis east = placePlant(helper, SOIL_B, ROOT_B, "og_kush");
        CannabisGeneticsTestUtil.isolateCluster(helper, List.of(ROOT_A.west(), ROOT_A, ROOT_B));

        west.forceStage(helper.getLevel(), CannabisStage.FLOWERING);
        middle.forceStage(helper.getLevel(), CannabisStage.FLOWERING);
        east.forceStage(helper.getLevel(), CannabisStage.FLOWERING);

        helper.assertTrue(middle.hasPair(), "The middle plant did not pair");
        helper.assertValueEqual(middle.pairPartner(), helper.absolutePos(ROOT_A.west()),
                "The fixed scan order must lock the western neighbour first");
        helper.assertValueEqual(west.pairPartner(), helper.absolutePos(ROOT_A), "The western partner recorded the wrong partner");
        helper.assertFalse(east.hasPair(), "A plant with two flowering neighbours took a second partner");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void aDenseClusterPairsEveryPlantExactlyOnce(GameTestHelper helper) {
        BlockEntityCannabis a = placePlant(helper, SOIL_A, ROOT_A, "blueberry");
        BlockEntityCannabis b = placePlant(helper, SOIL_B, ROOT_B, "haze");
        BlockEntityCannabis c = placePlant(helper, SOIL_D, ROOT_D, "og_kush");
        BlockEntityCannabis d = placePlant(helper, SOIL_E, ROOT_E, "skunk_1");
        CannabisGeneticsTestUtil.isolateCluster(helper, List.of(ROOT_A, ROOT_B, ROOT_D, ROOT_E));

        a.forceStage(helper.getLevel(), CannabisStage.FLOWERING);
        b.forceStage(helper.getLevel(), CannabisStage.FLOWERING);
        c.forceStage(helper.getLevel(), CannabisStage.FLOWERING);
        d.forceStage(helper.getLevel(), CannabisStage.FLOWERING);

        helper.assertTrue(a.hasPair() && b.hasPair() && c.hasPair() && d.hasPair(),
                "Every plant in a flowering 2x2 cluster must end up paired");
        helper.assertValueEqual(a.pairPartner(), helper.absolutePos(ROOT_B), "The scan order paired A with the wrong cluster plant");
        helper.assertValueEqual(b.pairPartner(), helper.absolutePos(ROOT_A), "The reverse cluster partner record diverged");
        helper.assertValueEqual(c.pairPartner(), helper.absolutePos(ROOT_E), "The scan order paired C with the wrong cluster plant");
        helper.assertValueEqual(d.pairPartner(), helper.absolutePos(ROOT_D), "The reverse cluster partner record diverged");
        helper.assertValueEqual(a.pairOutcome(), b.pairOutcome(), "Cluster pair A/B outcomes diverged");
        helper.assertValueEqual(c.pairOutcome(), d.pairOutcome(), "Cluster pair C/D outcomes diverged");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void aPairSurvivesSaveLoadWithoutReroll(GameTestHelper helper) {
        BlockEntityCannabis a = placePlant(helper, SOIL_A, ROOT_A, "blueberry");
        BlockEntityCannabis b = placePlant(helper, SOIL_B, ROOT_B, "haze");
        CannabisGeneticsTestUtil.isolateCluster(helper, List.of(ROOT_A, ROOT_B));
        a.forceStage(helper.getLevel(), CannabisStage.FLOWERING);
        b.forceStage(helper.getLevel(), CannabisStage.FLOWERING);
        helper.assertTrue(a.hasPair(), "Test setup: the pair did not lock");

        CompoundTag saved = a.saveWithoutMetadata(helper.getLevel().registryAccess());
        helper.assertTrue(saved.contains("PairPartner", net.minecraft.nbt.Tag.TAG_STRING)
                        && saved.contains("PairOutcome", net.minecraft.nbt.Tag.TAG_COMPOUND),
                "The pair state was not persisted to NBT");

        BlockEntityCannabis restored = new BlockEntityCannabis(helper.absolutePos(ROOT_A), helper.getBlockState(ROOT_A));
        restored.loadWithComponents(saved, helper.getLevel().registryAccess());
        helper.assertTrue(restored.hasPair(), "A locked pair was lost through save/load");
        helper.assertValueEqual(restored.pairPartner(), helper.absolutePos(ROOT_B), "The partner position did not survive save/load");
        helper.assertValueEqual(restored.pairOutcome(), a.pairOutcome(),
                "The pair outcome was rerolled or altered through save/load");
        helper.assertValueEqual(restored.committedSeed(), a.committedSeed(),
                "The committed offspring did not survive save/load");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void aPairedPlantCannotPairWithANewNeighbor(GameTestHelper helper) {
        BlockEntityCannabis a = placePlant(helper, SOIL_A, ROOT_A, "blueberry");
        BlockEntityCannabis b = placePlant(helper, SOIL_B, ROOT_B, "haze");
        CannabisGeneticsTestUtil.isolateCluster(helper, List.of(ROOT_A, ROOT_B));
        a.forceStage(helper.getLevel(), CannabisStage.FLOWERING);
        b.forceStage(helper.getLevel(), CannabisStage.FLOWERING);
        helper.assertTrue(a.hasPair(), "Test setup: the pair did not lock");
        var originalOutcome = a.pairOutcome();

        b.destroyFromExplosion(helper.getLevel());
        BlockEntityCannabis newcomer = placePlant(helper, SOIL_B, ROOT_B, "og_kush");
        newcomer.forceStage(helper.getLevel(), CannabisStage.FLOWERING);
        a.forceStage(helper.getLevel(), CannabisStage.FLOWERING);

        helper.assertValueEqual(a.pairPartner(), helper.absolutePos(ROOT_B),
                "A paired plant changed its committed partner after the partner was removed");
        helper.assertValueEqual(a.pairOutcome(), originalOutcome,
                "A paired plant rerolled its committed outcome after a neighbour change");
        helper.assertFalse(newcomer.hasPair(), "A new neighbour stole a committed plant's pair");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void thePairOutcomeIsGeneratedExactlyOnce(GameTestHelper helper) {
        BlockEntityCannabis a = placePlant(helper, SOIL_A, ROOT_A, "blueberry");
        BlockEntityCannabis b = placePlant(helper, SOIL_B, ROOT_B, "haze");
        CannabisGeneticsTestUtil.isolateCluster(helper, List.of(ROOT_A, ROOT_B));
        a.forceStage(helper.getLevel(), CannabisStage.FLOWERING);
        b.forceStage(helper.getLevel(), CannabisStage.FLOWERING);
        helper.assertTrue(a.hasPair(), "Test setup: the pair did not lock");
        var original = a.pairOutcome();

        a.forceStage(helper.getLevel(), CannabisStage.READY);
        harvest(helper, ROOT_A);
        helper.assertValueEqual(b.pairOutcome(), original,
                "Harvesting one parent rerolled the shared outcome for the other");

        b.forceStage(helper.getLevel(), CannabisStage.READY);
        harvest(helper, ROOT_B);
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void harvestingOneParentDoesNotChangeTheOthersAssignment(GameTestHelper helper) {
        BlockEntityCannabis a = placePlant(helper, SOIL_A, ROOT_A, "blueberry");
        BlockEntityCannabis b = placePlant(helper, SOIL_B, ROOT_B, "haze");
        CannabisGeneticsTestUtil.isolateCluster(helper, List.of(ROOT_A, ROOT_B));
        a.forceStage(helper.getLevel(), CannabisStage.FLOWERING);
        b.forceStage(helper.getLevel(), CannabisStage.FLOWERING);
        helper.assertTrue(a.hasPair(), "Test setup: the pair did not lock");

        a.forceStage(helper.getLevel(), CannabisStage.READY);
        harvest(helper, ROOT_A);

        helper.assertTrue(b.hasPair(), "The surviving parent lost its pair after the partner was harvested");
        helper.assertValueEqual(b.committedSeed(), b.pairOutcome().sibling1(),
                "The surviving parent's assigned sibling changed after partial harvest");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void destroyingAPairedPlantReturnsItsAssignedOffspring(GameTestHelper helper) {
        BlockEntityCannabis a = placePlant(helper, SOIL_A, ROOT_A, "blueberry");
        BlockEntityCannabis b = placePlant(helper, SOIL_B, ROOT_B, "haze");
        CannabisGeneticsTestUtil.isolateCluster(helper, List.of(ROOT_A, ROOT_B));
        a.forceStage(helper.getLevel(), CannabisStage.FLOWERING);
        b.forceStage(helper.getLevel(), CannabisStage.FLOWERING);
        helper.assertTrue(a.hasPair(), "Test setup: the pair did not lock");
        CannabisGenetics assigned = a.committedSeed();
        helper.assertFalse(assigned.equals(a.genetics()),
                "Test setup: the assigned sibling happened to equal the parent line");

        Set<UUID> before = CannabisGeneticsTestUtil.trackedItemUuids(helper);
        destroyAsPlayer(helper, ROOT_A, helper.makeMockPlayer(GameType.SURVIVAL));
        List<ItemEntity> drops = CannabisGeneticsTestUtil.newTrackedItems(helper, before);

        helper.assertValueEqual(CannabisGeneticsTestUtil.countTrackedItem(helper, InitItems.CANNABIS_SEEDS.get(), before), 1,
                "Destroying a paired plant did not return exactly one seed");
        ItemStack seed = drops.stream().map(ItemEntity::getItem)
                .filter(stack -> stack.is(InitItems.CANNABIS_SEEDS.get())).findFirst().orElseThrow();
        helper.assertValueEqual(CannabisStacks.genetics(seed), a.genetics(),"Immature recovery must keep the parent identity");
        helper.assertValueEqual(seed.get(com.tm.calemicrime.init.InitDataComponents.CANNABIS_RECOVERY.get()).offspring(),assigned,
                "Destruction lost the locked offspring commitment");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void supportLossKeepsTheAssignedOffspringOnThePlant(GameTestHelper helper) {
        BlockEntityCannabis a = placePlant(helper, SOIL_A, ROOT_A, "blueberry");
        BlockEntityCannabis b = placePlant(helper, SOIL_B, ROOT_B, "haze");
        CannabisGeneticsTestUtil.isolateCluster(helper, List.of(ROOT_A, ROOT_B));
        a.forceStage(helper.getLevel(), CannabisStage.FLOWERING);
        b.forceStage(helper.getLevel(), CannabisStage.FLOWERING);
        helper.assertTrue(a.hasPair(), "Test setup: the pair did not lock");
        CannabisGenetics assigned = a.committedSeed();

        Set<UUID> before = CannabisGeneticsTestUtil.trackedItemUuids(helper);
        helper.setBlock(ROOT_A.below(), Blocks.AIR);
        helper.runAfterDelay(3, () -> {
            helper.assertTrue(helper.getBlockEntity(ROOT_A) == a, "Support loss removed the paired plant");
            helper.assertValueEqual(a.committedSeed(), assigned, "Support loss changed the assigned offspring");
            helper.assertTrue(a.hasPair() && b.hasPair(), "Support loss cancelled a pair commitment");
            long seeds = CannabisGeneticsTestUtil.newTrackedItems(helper, before).stream()
                    .filter(drop -> drop.position().distanceToSqr(helper.absolutePos(ROOT_A).getCenter()) < 4)
                    .filter(drop -> drop.getItem().is(InitItems.CANNABIS_SEEDS.get())).count();
            helper.assertValueEqual(seeds, 0L,
                    "Support loss emitted a recovery seed");
            helper.succeed();
        });
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void anUnpairedPlantReturnsAnIdenticalReplacementSeed(GameTestHelper helper) {
        BlockEntityCannabis a = placePlant(helper, SOIL_A, ROOT_A, "northern_lights_5");
        CannabisGeneticsTestUtil.isolateCluster(helper, List.of(ROOT_A));
        a.forceStage(helper.getLevel(), CannabisStage.READY);

        Set<UUID> before = CannabisGeneticsTestUtil.trackedItemUuids(helper);
        harvest(helper, ROOT_A);

        helper.assertValueEqual(CannabisGeneticsTestUtil.countTrackedItem(helper, InitItems.CANNABIS_SEEDS.get(), before), 1,
                "An unpaired harvest did not conserve exactly one seed");
        List<ItemEntity> drops = CannabisGeneticsTestUtil.newTrackedItems(helper, before);
        ItemStack seed = drops.stream().map(ItemEntity::getItem)
                .filter(stack -> stack.is(InitItems.CANNABIS_SEEDS.get())).findFirst().orElseThrow();
        helper.assertValueEqual(CannabisStacks.genetics(seed), a.genetics(),
                "An unpaired plant returned a different line instead of an identical replacement");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void aPairedHarvestConservesExactlyTwoSeedsTotal(GameTestHelper helper) {
        BlockEntityCannabis a = placePlant(helper, SOIL_A, ROOT_A, "blueberry");
        BlockEntityCannabis b = placePlant(helper, SOIL_B, ROOT_B, "haze");
        CannabisGeneticsTestUtil.isolateCluster(helper, List.of(ROOT_A, ROOT_B));
        a.forceStage(helper.getLevel(), CannabisStage.FLOWERING);
        b.forceStage(helper.getLevel(), CannabisStage.FLOWERING);
        helper.assertTrue(a.hasPair(), "Test setup: the pair did not lock");
        helper.assertValueEqual(a.pairPartner(), helper.absolutePos(ROOT_B),
                "Test setup: the pair locked with an unexpected neighbour instead of the intended partner");
        var outcome = a.pairOutcome();

        Set<UUID> before = CannabisGeneticsTestUtil.trackedItemUuids(helper);
        a.forceStage(helper.getLevel(), CannabisStage.READY);
        b.forceStage(helper.getLevel(), CannabisStage.READY);
        harvest(helper, ROOT_A);
        harvest(helper, ROOT_B);

        List<ItemStack> seeds = CannabisGeneticsTestUtil.newTrackedItems(helper, before).stream()
                .map(ItemEntity::getItem).filter(stack -> stack.is(InitItems.CANNABIS_SEEDS.get())).toList();
        helper.assertValueEqual(seeds.stream().mapToInt(ItemStack::getCount).sum(), 2,
                "A paired harvest did not conserve exactly two seeds total");
        List<String> expectedKeys = List.of(outcome.sibling0().componentKey(), outcome.sibling1().componentKey());
        List<String> droppedKeys = seeds.stream()
                .map(seed -> CannabisStacks.genetics(seed).componentKey())
                .sorted()
                .toList();
        helper.assertValueEqual(droppedKeys, expectedKeys.stream().sorted().toList(),
                "The harvested seeds did not match the multiset of the two committed offspring");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void harvestYieldDoesNotChangeTheSeedCount(GameTestHelper helper) {
        BlockEntityCannabis a = placePlant(helper, SOIL_A, ROOT_A, "shiva_skunk");
        BlockEntityCannabis b = placePlant(helper, SOIL_B, ROOT_B, "shiva_skunk");
        CannabisGeneticsTestUtil.isolateCluster(helper, List.of(ROOT_A, ROOT_B));
        a.forceStage(helper.getLevel(), CannabisStage.FLOWERING);
        b.forceStage(helper.getLevel(), CannabisStage.FLOWERING);
        helper.assertTrue(a.hasPair(), "Test setup: the pair did not lock");

        Set<UUID> before = CannabisGeneticsTestUtil.trackedItemUuids(helper);
        a.forceStage(helper.getLevel(), CannabisStage.READY);
        b.forceStage(helper.getLevel(), CannabisStage.READY);
        harvest(helper, ROOT_A);
        harvest(helper, ROOT_B);

        List<ItemEntity> drops = CannabisGeneticsTestUtil.newTrackedItems(helper, before);
        int buds = drops.stream().filter(drop -> drop.getItem().is(InitItems.FRESH_CANNABIS_BUD.get()))
                .mapToInt(drop -> drop.getItem().getCount()).sum();
        helper.assertTrue(buds >= 4, "The high-yield pair produced no meaningful harvest: " + buds);
        helper.assertValueEqual(CannabisGeneticsTestUtil.countTrackedItem(helper, InitItems.CANNABIS_SEEDS.get(), before), 2,
                "The harvest yield changed the conserved seed count");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void aHarvestedPairCannotBeHarvestedTwice(GameTestHelper helper) {
        BlockEntityCannabis a = placePlant(helper, SOIL_A, ROOT_A, "blueberry");
        BlockEntityCannabis b = placePlant(helper, SOIL_B, ROOT_B, "haze");
        CannabisGeneticsTestUtil.isolateCluster(helper, List.of(ROOT_A, ROOT_B));
        a.forceStage(helper.getLevel(), CannabisStage.FLOWERING);
        b.forceStage(helper.getLevel(), CannabisStage.FLOWERING);
        helper.assertTrue(a.hasPair(), "Test setup: the pair did not lock");

        Set<UUID> before = CannabisGeneticsTestUtil.trackedItemUuids(helper);
        a.forceStage(helper.getLevel(), CannabisStage.READY);
        b.forceStage(helper.getLevel(), CannabisStage.READY);
        harvest(helper, ROOT_A);
        harvest(helper, ROOT_A);
        harvest(helper, ROOT_B);

        int seeds = CannabisGeneticsTestUtil.countTrackedItem(helper, InitItems.CANNABIS_SEEDS.get(), before);
        helper.assertValueEqual(seeds, 2, "A harvested pair emitted more than two seeds total");
        for (BlockPos root : List.of(ROOT_A, ROOT_B)) {
            helper.assertFalse(helper.getBlockState(root).is(InitItems.CANNABIS.get()),
                    "A harvested plant still occupies its root position " + root);
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void readyPlantWaitsForSlowerNeighborToFlower(GameTestHelper helper) {
        CannabisGeneticsTestUtil.isolateCluster(helper, List.of(ROOT_A, ROOT_B));
        BlockEntityCannabis a = placePlant(helper, SOIL_A, ROOT_A, "blueberry");
        BlockEntityCannabis b = placePlant(helper, SOIL_B, ROOT_B, "haze");
        a.forceStage(helper.getLevel(), CannabisStage.READY);
        helper.assertFalse(a.hasPair(), "A ready plant paired with a seedling");
        b.forceStage(helper.getLevel(), CannabisStage.MATURE);
        helper.assertFalse(a.attemptPairing(helper.getLevel()), "A ready plant paired before its neighbour flowered");
        b.advance(helper.getLevel());
        helper.assertFalse(a.hasPair(), "A mature neighbour became eligible too soon");
        b.advance(helper.getLevel());
        helper.assertTrue(a.hasPair() && b.hasPair(), "A slower flowering plant missed its ready neighbour");
        helper.assertValueEqual(a.stage(), CannabisStage.READY, "Pairing restarted the ready parent's growth");
        helper.assertValueEqual(a.pairOutcome(), b.pairOutcome(), "Late pairing did not share one outcome");
        helper.assertFalse(a.recoverySeed().has(com.tm.calemicrime.init.InitDataComponents.CANNABIS_RECOVERY.get()),
                "A ready parent's assigned seed was locked as unfinished");
        helper.assertTrue(b.recoverySeed().has(com.tm.calemicrime.init.InitDataComponents.CANNABIS_RECOVERY.get()),
                "A flowering parent's offspring was released before maturity");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void readyPlantCanInitiatePairingWithFloweringNeighbor(GameTestHelper helper) {
        CannabisGeneticsTestUtil.isolateCluster(helper, List.of(ROOT_A, ROOT_B));
        BlockEntityCannabis a = placePlant(helper, SOIL_A, ROOT_A, "blueberry");
        BlockEntityCannabis b = placePlant(helper, SOIL_B, ROOT_B, "haze");
        b.forceStage(helper.getLevel(), CannabisStage.FLOWERING);
        a.forceStage(helper.getLevel(), CannabisStage.READY);
        helper.assertTrue(a.hasPair() && b.hasPair(), "The ready parent could not initiate a mixed-stage pair");
        helper.assertValueEqual(a.pairPartner(), helper.absolutePos(ROOT_B), "The ready initiator recorded the wrong partner");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void twoReadyPlantsRetryAfterConditionsReturnAndConserveSeeds(GameTestHelper helper) {
        CannabisGeneticsTestUtil.isolateCluster(helper, List.of(ROOT_A, ROOT_B));
        BlockEntityCannabis a = placePlant(helper, SOIL_A, ROOT_A, "blueberry");
        BlockEntityCannabis b = placePlant(helper, SOIL_B, ROOT_B, "haze");
        helper.setBlock(SOIL_A, Blocks.DIRT);
        helper.setBlock(SOIL_B, Blocks.DIRT);
        a.forceStage(helper.getLevel(), CannabisStage.READY);
        b.forceStage(helper.getLevel(), CannabisStage.READY);
        helper.assertFalse(a.attemptPairing(helper.getLevel()), "Unhealthy ready plants paired");
        helper.setBlock(SOIL_A, Blocks.FARMLAND);
        helper.assertFalse(a.attemptPairing(helper.getLevel()), "A ready initiator ignored its candidate's poor conditions");
        helper.assertFalse(b.attemptPairing(helper.getLevel()), "An unhealthy ready initiator paired");
        a.loadWithComponents(a.saveWithoutMetadata(helper.getLevel().registryAccess()), helper.getLevel().registryAccess());
        helper.setBlock(SOIL_B, Blocks.FARMLAND);
        for (int i = 0; i < 20; i++) {
            BlockEntityCannabis.tick(helper.getLevel(), a.getBlockPos(), a.getBlockState(), a);
        }
        helper.assertTrue(a.hasPair() && b.hasPair(), "Ready plants never retried pairing after load/condition recovery");
        helper.assertValueEqual(a.stage(), CannabisStage.READY, "The ready retry changed growth stage");
        Set<UUID> before = CannabisGeneticsTestUtil.trackedItemUuids(helper);
        harvest(helper, ROOT_A);
        harvest(helper, ROOT_B);
        helper.assertValueEqual(CannabisGeneticsTestUtil.countTrackedItem(helper, InitItems.CANNABIS_SEEDS.get(), before), 2,
                "A ready/ready pair did not return exactly two seeds");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void readyPairedPlantRejectsReplacementAfterSaveLoad(GameTestHelper helper) {
        CannabisGeneticsTestUtil.isolateCluster(helper, List.of(ROOT_A, ROOT_B));
        BlockEntityCannabis a = placePlant(helper, SOIL_A, ROOT_A, "blueberry");
        BlockEntityCannabis b = placePlant(helper, SOIL_B, ROOT_B, "haze");
        a.forceStage(helper.getLevel(), CannabisStage.READY);
        b.forceStage(helper.getLevel(), CannabisStage.READY);
        var original = a.pairOutcome();
        helper.assertTrue(original != null, "Test setup: ready parents never paired");
        b.destroyFromExplosion(helper.getLevel());
        a.loadWithComponents(a.saveWithoutMetadata(helper.getLevel().registryAccess()), helper.getLevel().registryAccess());
        BlockEntityCannabis newcomer = placePlant(helper, SOIL_B, ROOT_B, "og_kush");
        newcomer.forceStage(helper.getLevel(), CannabisStage.FLOWERING);
        helper.assertFalse(a.attemptPairing(helper.getLevel()), "A used ready plant initiated a second pair");
        helper.assertFalse(newcomer.attemptPairing(helper.getLevel()), "A newcomer paired with a used ready plant");
        for (int i = 0; i < 40; i++) {
            BlockEntityCannabis.tick(helper.getLevel(), a.getBlockPos(), a.getBlockState(), a);
        }
        helper.assertFalse(newcomer.hasPair(), "Ready ticking bypassed the saved commitment");
        helper.assertValueEqual(a.pairOutcome(), original, "Neighbour replacement or reload rerolled the outcome");
        helper.succeed();
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private static BlockEntityCannabis placePlant(GameTestHelper helper, BlockPos soil, BlockPos root, String strainId) {
        helper.setBlock(soil, Blocks.FARMLAND);
        helper.setBlock(root, InitItems.CANNABIS.get());
        BlockEntityCannabis plant = helper.getBlockEntity(root);
        plant.initialize(CannabisGenetics.pure(strainId), helper.getLevel().getRandom());
        plant.syncSections(helper.getLevel());
        return plant;
    }

    private static void harvest(GameTestHelper helper, BlockPos root) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHEARS));
        helper.useBlock(root, player);
    }

    private static void destroyAsPlayer(GameTestHelper helper, BlockPos pos, Player player) {
        var state = helper.getBlockState(pos);
        BlockCannabis block = (BlockCannabis) state.getBlock();
        block.onDestroyedByPlayer(state, helper.getLevel(), helper.absolutePos(pos), player,
                true, state.getFluidState());
    }
}

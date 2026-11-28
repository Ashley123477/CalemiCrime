package com.tm.calemicrime.cannabis;

import com.tm.calemicrime.blockentity.BlockEntityCannabis;
import com.tm.calemicrime.init.InitItems;
import com.tm.calemicrime.main.CCReference;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * GameTests for the genotype → phenotype inheritance model: Mendelian segregation of the
 * two-allele genome, deterministic recombination, and the gameplay integration of THC,
 * height, growth, flowering and yield.
 */
@GameTestHolder(CCReference.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CannabisInheritanceGameTests {

    private static final BlockPos SOIL = new BlockPos(2, 1, 2);
    private static final BlockPos ROOT = SOIL.above();
    /** Deterministic seed base for controlled recombination draws. */
    private static final long SEED_BASE = 0xC0FFEE01L;

    private CannabisInheritanceGameTests() {
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void offspringInheritBoundedAllelesFromBothParents(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        CannabisGenetics acdc = CannabisGenetics.pure("acdc");
        CannabisGenetics gmo = CannabisGenetics.pure("gmo");

        Set<CannabisGenome> distinct = new HashSet<>();
        Set<Integer> observedThcAlleles = new HashSet<>();
        for (int sibling = 0; sibling < 16; sibling++) {
            CannabisGenetics offspring = offspring(catalogue, acdc, gmo, SEED_BASE + sibling);
            helper.assertTrue(CannabisGeneticsTestUtil.genomeWithinBounds(offspring.genome()),
                    "Sibling " + sibling + " carried an allele outside its trait bounds");
            helper.assertTrue(CannabisGeneticsTestUtil.genomeWithinParentBounds(offspring, acdc, gmo),
                    "Sibling " + sibling + " carried an allele outside the parental ranges");
            helper.assertFalse(offspring.genome().equals(acdc.genome()),
                    "Sibling " + sibling + " was a full clone of the first parent");
            helper.assertFalse(offspring.genome().equals(gmo.genome()),
                    "Sibling " + sibling + " was a full clone of the second parent");
            distinct.add(offspring.genome());
            for (int allele : offspring.genome().alleles(CannabisTrait.THC)) {
                observedThcAlleles.add(allele);
            }
        }
        helper.assertTrue(distinct.size() >= 2,
                "Sixteen siblings from the same parents never segregated a different combination");
        boolean sawLowPotencyLineage = observedThcAlleles.contains(1) || observedThcAlleles.contains(6);
        int ceiling=catalogue.envelopeOf("acdc").orElseThrow().thcHi();
        boolean sawHighPotencyLineage = observedThcAlleles.contains(ceiling);
        helper.assertTrue(sawLowPotencyLineage && sawHighPotencyLineage,
                "Offspring THC alleles never expressed material from both parents: " + observedThcAlleles);
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void identicalRandomInputReproducesTheIdenticalOffspring(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        CannabisGenetics acdc = CannabisGenetics.pure("acdc");
        CannabisGenetics gmo = CannabisGenetics.pure("gmo");

        CannabisGenetics first = offspring(catalogue, acdc, gmo, SEED_BASE + 100);
        CannabisGenetics replay = offspring(catalogue, acdc, gmo, SEED_BASE + 100);
        helper.assertValueEqual(first, replay,
                "The same controlled recombination input produced different offspring");

        var encoded = CannabisGenetics.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, first).result().orElseThrow();
        CannabisGenetics persisted = CannabisGenetics.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, encoded)
                .result().orElseThrow();
        helper.assertValueEqual(persisted, first,
                "An offspring genome changed after serialization");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void recombinationSegregatesBothParentalLineages(GameTestHelper helper) {
        CannabisGenetics acdc = CannabisGenetics.pure("acdc");
        CannabisGenetics gmo = CannabisGenetics.pure("gmo");
        int[] acdcThc = acdc.genome().alleles(CannabisTrait.THC);
        int[] gmoThc = gmo.genome().alleles(CannabisTrait.THC);

        Set<Integer> observed = new HashSet<>();
        for (int sample = 0; sample < 64; sample++) {
            CannabisGenome offspring = CannabisBreeding.recombine(
                    CannabisGeneticsTestUtil.recombinationRandom(SEED_BASE + 200L + sample),
                    acdc.genome(), gmo.genome(), false);
            for (int allele : offspring.alleles(CannabisTrait.THC)) {
                observed.add(allele);
            }
        }
        // Every drawn allele must trace back to one of the four parental alleles.
        helper.assertTrue(observed.stream().allMatch(allele ->
                        allele == acdcThc[0] || allele == acdcThc[1] || allele == gmoThc[0] || allele == gmoThc[1]),
                "Recombination produced a THC allele from neither parent: " + observed);
        helper.assertTrue(observed.size() >= 2,
                "Recombination never segregated: every sample carried the same THC pair");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void selectiveBreedingMovesPotencyPotentialOverGenerations(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        // A forced-failure first cross: sibling 0 keeps the first parent's named identity.
        CannabisGenetics line = CannabisBreedingGameTests.forcedFailureOutcome(
                CannabisGenetics.pure("acdc"), CannabisGenetics.pure("gmo"), SEED_BASE + 300).sibling0();
        helper.assertValueEqual(line.strainId(), "acdc",
                "A failed/no-recipe cross must keep the first parent's named identity");

        // The first selective selfing establishes the potency baseline (selfing clips to the
        // line's own cultivar envelope); later generations must maintain or improve it.
        float startCentral = -1.0F;
        for (int generation = 1; generation <= 3; generation++) {
            CannabisGenetics best = null;
            for (int candidate = 0; candidate < 8; candidate++) {
                CannabisGenetics candidateLine = offspring(catalogue, line, line,
                        SEED_BASE + 400L + generation * 100L + candidate);
                if (best == null || betterThan(candidateLine, best)) best = candidateLine;
            }
            helper.assertValueEqual(best.strainId(), "acdc",
                    "Selfing a named line must keep its named identity");
            helper.assertTrue(CannabisGeneticsTestUtil.genomeWithinBounds(best.genome()),
                    "A selected line escaped its trait bounds in generation " + generation);
            float central = best.phenotype().thcCentral();
            if (generation == 1) {
                helper.assertTrue(central >= 1.0F && central <= 32.0F,
                        "A first-selfing potency potential escaped the parental THC bounds");
                startCentral = central;
            }
            else {
                helper.assertTrue(central >= startCentral,
                        "Generation " + generation + " selection did not maintain or improve potency: "
                                + startCentral + " -> " + central);
            }
            line = best;
        }
        helper.assertTrue(line.phenotype().thcMax() <= CannabisTrait.THC.max(),
                "Selected potency potential exceeded the trait maximum");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void harvestedThcDrawsStayWithinInheritedPotential(GameTestHelper helper) {
        CannabisPhenotype low = CannabisGenetics.pure("acdc").phenotype();
        CannabisPhenotype high = CannabisGenetics.pure("gmo").phenotype();

        for (int draw = 0; draw < 64; draw++) {
            RandomSource lowRandom = CannabisGeneticsTestUtil.recombinationRandom(SEED_BASE + 500L + draw);
            float rolledLow = CannabisStacks.rollThc(lowRandom, low);
            RandomSource highRandom = CannabisGeneticsTestUtil.recombinationRandom(SEED_BASE + 500L + draw);
            float rolledHigh = CannabisStacks.rollThc(highRandom, high);
            helper.assertTrue(rolledLow >= low.thcMin() && rolledLow <= low.thcMax(),
                    "A harvested THC draw escaped its phenotype potential: " + rolledLow);
            helper.assertTrue(rolledHigh >= high.thcMin() && rolledHigh <= high.thcMax(),
                    "A harvested THC draw escaped its phenotype potential: " + rolledHigh);
            helper.assertTrue(rolledHigh > rolledLow,
                    "The high-potency line did not out-test the low-potency line on the same draw: "
                            + rolledHigh + " vs " + rolledLow);
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void geneticHeightTendencyStaysWithinPhysicalSections(GameTestHelper helper) {
        assertHeightDraws(helper, CannabisGenetics.pure("acdc").phenotype(), 600,
                2, 3, 2, 3);
        assertHeightDraws(helper, CannabisGenetics.pure("gmo").phenotype(), 600,
                2, 4, 2, 4);
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void inheritedGrowthTendencyChangesMaturityWithinSafeLimits(GameTestHelper helper) {
        int pureDuration = countGrowthTicks(helper, CannabisGenetics.pure("afghani"));
        CannabisGenetics hybrid = proceduralLine("afghani", "haze");
        int hybridDuration = countGrowthTicks(helper, hybrid);
        int pureGrowTime = CannabisGenetics.pure("afghani").phenotype().growTime();
        int hybridGrowTime = hybrid.phenotype().growTime();

        helper.assertValueEqual(pureDuration, pureGrowTime,
                "A pure line did not mature in its inherited growth duration");
        helper.assertValueEqual(hybridDuration, hybridGrowTime,
                "A procedural line did not mature in its inherited growth duration");
        helper.assertTrue(pureGrowTime < hybridGrowTime && hybridGrowTime < 13,
                "The hybrid growth tendency was not between its parents: " + pureGrowTime + " / " + hybridGrowTime);
        helper.assertTrue(hybridGrowTime >= CannabisTrait.GROWTH.min()
                        && hybridGrowTime <= CannabisTrait.GROWTH.max(),
                "An inherited growth tendency escaped the safe gameplay limits");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void inheritedFloweringTendencyChangesFloweringDuration(GameTestHelper helper) {
        int pureDuration = countFloweringTicks(helper, CannabisGenetics.pure("northern_lights_5"));
        CannabisGenetics hybrid = proceduralLine("afghani", "haze");
        int hybridDuration = countFloweringTicks(helper, hybrid);
        int pureFlowerTime = CannabisGenetics.pure("northern_lights_5").phenotype().flowerTime();
        int hybridFlowerTime = hybrid.phenotype().flowerTime();

        helper.assertValueEqual(pureDuration, pureFlowerTime,
                "A pure line did not finish flowering in its inherited duration");
        helper.assertValueEqual(hybridDuration, hybridFlowerTime,
                "A procedural line did not finish flowering in its inherited duration");
        helper.assertTrue(pureFlowerTime < hybridFlowerTime && hybridFlowerTime < 12,
                "The hybrid flowering tendency was not between its parents: "
                        + pureFlowerTime + " / " + hybridFlowerTime);
        helper.assertTrue(hybridFlowerTime >= CannabisTrait.FLOWERING.min()
                        && hybridFlowerTime <= CannabisTrait.FLOWERING.max(),
                "An inherited flowering tendency escaped the safe gameplay limits");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void inheritedYieldTendencyAffectsBudOutputWithinBounds(GameTestHelper helper) {
        int highYieldBuds = harvestBudCount(helper, "shiva_skunk");
        int lowYieldBuds = harvestBudCount(helper, "thai");

        helper.assertTrue(highYieldBuds >= 2 && highYieldBuds <= 11,
                "A harvested bud count escaped its safe bounds: " + highYieldBuds);
        helper.assertTrue(lowYieldBuds >= 2 && lowYieldBuds <= 11,
                "A harvested bud count escaped its safe bounds: " + lowYieldBuds);
        helper.assertTrue(highYieldBuds > lowYieldBuds,
                "The high-yield line did not out-yield the low-yield line: "
                        + highYieldBuds + " vs " + lowYieldBuds);
        helper.succeed();
    }

    private static CannabisGenetics offspring(CannabisCatalog catalogue, CannabisGenetics first,
                                               CannabisGenetics second, long seed) {
        return CannabisBreeding.generatePairOutcome(
                CannabisGeneticsTestUtil.recombinationRandom(seed), catalogue, first, second).sibling0();
    }

    private static boolean betterThan(CannabisGenetics first, CannabisGenetics second) {
        float firstCentral = first.phenotype().thcCentral();
        float secondCentral = second.phenotype().thcCentral();
        if (firstCentral != secondCentral) return firstCentral > secondCentral;
        return first.phenotype().thcMax() > second.phenotype().thcMax();
    }

    /** A fresh procedural line from the two anchor cultivars' canonical midparent blend. */
    private static CannabisGenetics proceduralLine(String firstAnchor, String secondAnchor) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        List<String> anchors = List.of(firstAnchor, secondAnchor).stream().sorted().toList();
        CannabisGenome blended = CannabisGenome.blendAnchors(
                CannabisGenome.of(catalogue.find(anchors.getFirst()).orElseThrow()),
                CannabisGenome.of(catalogue.find(anchors.getLast()).orElseThrow()));
        return new CannabisGenetics("", anchors.getFirst(), anchors.getLast(),
                CannabisGenetics.FRESH_CROSS_CONSISTENCY, List.copyOf(anchors), blended);
    }

    private static void assertHeightDraws(GameTestHelper helper, CannabisPhenotype phenotype, int drawCount,
                                          int physicalMin, int physicalMax, int expectedMin, int expectedMax) {
        RandomSource random = CannabisGeneticsTestUtil.recombinationRandom(SEED_BASE + 700L);
        Set<Integer> observed = new HashSet<>();
        for (int draw = 0; draw < drawCount; draw++) {
            int chosen = CannabisStacks.chooseHeight(random, phenotype);
            helper.assertTrue(chosen >= physicalMin && chosen <= physicalMax,
                    "A chosen plant height escaped the physical 2–4 section limit: " + chosen);
            helper.assertTrue(chosen >= expectedMin && chosen <= expectedMax,
                    "A chosen plant height escaped the inherited tendency range: " + chosen);
            observed.add(chosen);
        }
        helper.assertTrue(observed.contains(expectedMin) && observed.contains(expectedMax),
                "Height draws did not span the inherited tendency range: " + observed);
    }

    private static int countGrowthTicks(GameTestHelper helper, CannabisGenetics genetics) {
        BlockEntityCannabis plant = placePlant(helper, genetics);
        plant.forceStage(helper.getLevel(), CannabisStage.GROWING);
        int ticks = 0;
        while (plant.stage() != CannabisStage.MATURE && ticks < CannabisTrait.GROWTH.max() + 1) {
            plant.advance(helper.getLevel());
            ticks++;
        }
        helper.assertValueEqual(plant.stage(), CannabisStage.MATURE,
                "The plant never reached maturity within the safe growth bound");
        return ticks;
    }

    private static int countFloweringTicks(GameTestHelper helper, CannabisGenetics genetics) {
        BlockEntityCannabis plant = placePlant(helper, genetics);
        plant.forceStage(helper.getLevel(), CannabisStage.FLOWERING);
        int ticks = 0;
        while (plant.stage() != CannabisStage.READY && ticks < CannabisTrait.FLOWERING.max() + 1) {
            plant.advance(helper.getLevel());
            ticks++;
        }
        helper.assertValueEqual(plant.stage(), CannabisStage.READY,
                "The plant never reached harvest readiness within the safe flowering bound");
        return ticks;
    }

    private static int harvestBudCount(GameTestHelper helper, String strainId) {
        BlockEntityCannabis plant = placePlant(helper, strainId);
        plant.forceStage(helper.getLevel(), CannabisStage.READY);
        // Other game tests in the same batch leave item entities behind; count only the drops
        // this harvest spawns by diffing entity uuids before and after, using the tracked
        // entity query (see CannabisGeneticsTestUtil#trackedItemUuids for why the AABB path is unsafe).
        Set<java.util.UUID> existingItems = CannabisGeneticsTestUtil.trackedItemUuids(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHEARS));
        helper.useBlock(ROOT, player);
        return CannabisGeneticsTestUtil.newTrackedItems(helper, existingItems).stream()
                .map(ItemEntity::getItem)
                .filter(stack -> stack.is(InitItems.FRESH_CANNABIS_BUD.get()))
                .mapToInt(ItemStack::getCount).sum();
    }

    private static BlockEntityCannabis placePlant(GameTestHelper helper, CannabisGenetics genetics) {
        helper.setBlock(SOIL, Blocks.FARMLAND);
        helper.setBlock(ROOT, InitItems.CANNABIS.get());
        BlockEntityCannabis plant = helper.getBlockEntity(ROOT);
        plant.initialize(genetics, helper.getLevel().getRandom());
        plant.syncSections(helper.getLevel());
        return plant;
    }

    private static BlockEntityCannabis placePlant(GameTestHelper helper, String strainId) {
        return placePlant(helper, CannabisGenetics.pure(strainId));
    }
}

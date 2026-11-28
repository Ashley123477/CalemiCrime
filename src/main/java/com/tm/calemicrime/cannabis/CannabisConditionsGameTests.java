package com.tm.calemicrime.cannabis;

import com.tm.calemicrime.blockentity.BlockEntityCannabis;
import com.tm.calemicrime.init.InitDataComponents;
import com.tm.calemicrime.init.InitItems;
import com.tm.calemicrime.main.CCConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("calemicrime")
@PrefixGameTestTemplate(false)
public final class CannabisConditionsGameTests {
    private static final BlockPos ROOT = new BlockPos(2, 2, 2);
    private static final BlockPos PARTNER = ROOT.east();

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void missingSoilPausesAndRestorationResumesTheSameGrowthClock(GameTestHelper helper) {
        var plant = plant(helper, ROOT, "blueberry");
        helper.setBlock(ROOT.above(5), Blocks.GLOWSTONE);
        var saved = plant.saveWithoutMetadata(helper.getLevel().registryAccess());
        int ticks = CCConfig.cannabis.growthStepSeconds.get() * 20 - 1;
        saved.putInt("StepTicks", ticks);
        plant.loadWithComponents(saved, helper.getLevel().registryAccess());
        helper.setBlock(ROOT.below(), Blocks.DIRT);
        tick(helper, plant);
        helper.assertValueEqual(plant.stage(), CannabisStage.SEEDLING, "Bad soil advanced the stage");
        helper.assertValueEqual(plant.saveWithoutMetadata(helper.getLevel().registryAccess()).getInt("StepTicks"), ticks,
                "Bad conditions consumed partial growth time");
        helper.setBlock(ROOT.below(), Blocks.FARMLAND);
        helper.assertTrue(plant.goodGrowingConditions(helper.getLevel()), "Fixture is not suitable for resumed growth");
        tick(helper, plant);
        helper.assertValueEqual(plant.stage(), CannabisStage.GROWING, "Restored soil did not resume the original clock");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void headroomAssessmentDetectsAndClearsObstructions(GameTestHelper helper) {
        var plant = plant(helper, ROOT, "blueberry");
        helper.setBlock(ROOT.above(), Blocks.STONE);
        helper.assertTrue((plant.growingConditionProblems(helper.getLevel()) & BlockEntityCannabis.BLOCKED_HEADROOM) != 0,
                "Blocked required headroom was not reported");
        helper.setBlock(ROOT.above(), Blocks.AIR);
        helper.assertTrue((plant.growingConditionProblems(helper.getLevel()) & BlockEntityCannabis.BLOCKED_HEADROOM) == 0,
                "Cleared required headroom still pauses growth");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void bothParentsNeedGoodConditionsAndLockedOutcomesSurviveStress(GameTestHelper helper) {
        var a = plant(helper, ROOT, "blueberry");
        var b = plant(helper, PARTNER, "haze");
        helper.setBlock(ROOT.above(5), Blocks.GLOWSTONE);
        helper.setBlock(ROOT.below(), Blocks.DIRT);
        a.forceStage(helper.getLevel(), CannabisStage.FLOWERING);
        b.forceStage(helper.getLevel(), CannabisStage.FLOWERING);
        helper.assertTrue(!a.hasPair() && !b.attemptPairing(helper.getLevel()), "A healthy initiator paired with an unhealthy candidate");
        helper.setBlock(ROOT.below(), Blocks.FARMLAND);
        helper.setBlock(PARTNER.below(), Blocks.DIRT);
        helper.assertTrue(!a.attemptPairing(helper.getLevel()), "An unhealthy candidate was paired");
        helper.assertTrue(!b.attemptPairing(helper.getLevel()), "An unhealthy initiator paired");
        helper.setBlock(PARTNER.below(), Blocks.FARMLAND);
        helper.assertTrue(a.attemptPairing(helper.getLevel()), "Restored parents did not pair");
        var outcome = a.pairOutcome();
        helper.setBlock(PARTNER.below(), Blocks.DIRT);
        tick(helper, b);
        helper.assertValueEqual(a.pairOutcome(), outcome, "Stress rerolled an existing outcome");
        helper.assertValueEqual(b.pairOutcome(), outcome, "Stress cancelled the partner's commitment");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void stressCrossesGradeBoundaryAndSurvivesPlantAndRecoverySerialization(GameTestHelper helper) {
        helper.assertTrue(CCConfig.cannabis.poorConditionsQualityLoss.get(), "Run with harvest stress enabled");
        var a = plant(helper, ROOT, "blueberry");
        var b = plant(helper, PARTNER, "haze");
        helper.setBlock(ROOT.above(5), Blocks.GLOWSTONE);
        a.forceStage(helper.getLevel(), CannabisStage.FLOWERING);
        b.forceStage(helper.getLevel(), CannabisStage.FLOWERING);
        helper.assertTrue(a.hasPair(), "Test pair did not lock");
        long threshold = a.stressGraceTicks() + a.stressTicksPerGrade();
        var saved = a.saveWithoutMetadata(helper.getLevel().registryAccess());
        saved.putLong("PoorConditionTicks", threshold - 1);
        a.loadWithComponents(saved, helper.getLevel().registryAccess());
        helper.assertValueEqual(a.harvestGradePenalty(), 0, "Penalty applied before the boundary");
        helper.setBlock(ROOT.below(), Blocks.DIRT);
        tick(helper, a);
        helper.assertValueEqual(a.harvestGradePenalty(), 1, "Penalty missing at the boundary");
        var snapshot = a.saveWithoutMetadata(helper.getLevel().registryAccess());
        var restored = new BlockEntityCannabis(a.getBlockPos(), a.getBlockState());
        restored.loadWithComponents(snapshot, helper.getLevel().registryAccess());
        helper.assertValueEqual(restored.poorConditionTicks(), threshold, "Plant serialization lost stress");
        helper.assertValueEqual(restored.ticksUntilNextHarvestPenalty(), a.ticksUntilNextHarvestPenalty(), "Reload changed the plant-specific countdown");
        helper.assertValueEqual(restored.committedSeed(), a.committedSeed(), "Plant serialization changed offspring");
        ItemStack recovery = a.recoverySeed();
        var parsed = ItemStack.parseOptional(helper.getLevel().registryAccess(), (net.minecraft.nbt.CompoundTag) recovery.saveOptional(helper.getLevel().registryAccess()));
        var data = parsed.get(InitDataComponents.CANNABIS_RECOVERY.get());
        helper.assertTrue(data != null && data.poorConditionTicks() == threshold, "Recovery item serialization lost stress");
        var replanted = plant(helper, ROOT.south(2), "blueberry");
        replanted.restoreRecovery(helper.getLevel(), data);
        helper.assertValueEqual(replanted.ticksUntilNextHarvestPenalty(), a.ticksUntilNextHarvestPenalty(), "Recovery reset the plant-specific stress countdown");
        helper.setBlock(ROOT.below(), Blocks.FARMLAND);
        tick(helper, a);
        helper.assertValueEqual(a.poorConditionTicks(), threshold, "Healthy conditions erased or increased stress");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void stressToleranceUsesIndividualGrowthAndFloweringGenes(GameTestHelper helper) {
        var fast = plant(helper, ROOT, "blueberry");
        var slow = plant(helper, PARTNER, "blueberry");
        timedGenome(helper, fast, 3, 3);
        timedGenome(helper, slow, 12, 21);
        // Same named strain, but inherited lifecycle durations of 9 and 36 steps.
        long step = CCConfig.cannabis.growthStepSeconds.get() * 20L;
        helper.assertValueEqual(fast.fullGrowthTicks(), 9 * step, "Fast lifecycle omitted fixed stages or used catalogue timing");
        helper.assertValueEqual(slow.fullGrowthTicks(), 36 * step, "Slow lifecycle ignored growth or flowering genes");
        helper.assertValueEqual(slow.stressGraceTicks(), fast.stressGraceTicks() * 4, "Grace is not proportional to this plant's genes");
        helper.assertValueEqual(slow.stressTicksPerGrade(), fast.stressTicksPerGrade() * 4, "Grade interval is not proportional to this plant's genes");
        long exposure = fast.stressGraceTicks() + fast.stressTicksPerGrade();
        exposure(helper, fast, exposure);
        exposure(helper, slow, exposure);
        helper.assertValueEqual(fast.harvestGradePenalty(), 1, "Fast plant did not cross its own threshold");
        helper.assertValueEqual(slow.harvestGradePenalty(), 0, "Slow plant used the fast plant's threshold");
        helper.assertValueEqual(fast.ticksUntilNextHarvestPenalty(), fast.stressTicksPerGrade(), "HUD countdown disagrees with the next grade threshold");
        helper.assertTrue(slow.ticksUntilNextHarvestPenalty() > fast.ticksUntilNextHarvestPenalty(), "Different plants received the same HUD countdown");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void stressTimingScalesWithGrowthSpeedAndDoesNotShrinkWithAge(GameTestHelper helper) {
        var plant = plant(helper, ROOT, "blueberry");
        timedGenome(helper, plant, 3, 3);
        int original = CCConfig.cannabis.growthStepSeconds.get();
        try {
            CCConfig.cannabis.growthStepSeconds.set(1);
            long grace = plant.stressGraceTicks(), interval = plant.stressTicksPerGrade();
            CCConfig.cannabis.growthStepSeconds.set(2);
            helper.assertValueEqual(plant.stressGraceTicks(), grace * 2, "Grace ignored configured growth speed");
            helper.assertValueEqual(plant.stressTicksPerGrade(), interval * 2, "Grade interval ignored configured growth speed");
            long countdown = plant.ticksUntilNextHarvestPenalty();
            helper.assertTrue(plant.forceStage(helper.getLevel(), CannabisStage.READY), "Fixture could not reach ready");
            helper.assertValueEqual(plant.ticksUntilNextHarvestPenalty(), countdown, "Aging shrank the stress tolerance");
        } finally { CCConfig.cannabis.growthStepSeconds.set(original); }
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void slowestPlantCanReachEveryPenaltyWithinThePersistenceBound(GameTestHelper helper) {
        var plant = plant(helper, ROOT, "blueberry");
        timedGenome(helper, plant, CannabisCatalog.MAX_GROWTH_TIME, CannabisCatalog.MAX_GROWTH_TIME);
        int speed = CCConfig.cannabis.growthStepSeconds.get();
        int grace = CCConfig.cannabis.poorConditionsGracePercent.get();
        int interval = CCConfig.cannabis.poorConditionsPercentPerGrade.get();
        try {
            CCConfig.cannabis.growthStepSeconds.set(3600);
            CCConfig.cannabis.poorConditionsGracePercent.set(100);
            CCConfig.cannabis.poorConditionsPercentPerGrade.set(100);
            helper.assertValueEqual(plant.stressGraceTicks() + 4 * plant.stressTicksPerGrade(), CannabisRecovery.MAX_POOR_CONDITION_TICKS,
                    "Persistence bound truncates valid plant-specific stress");
            for (int grade = 1; grade <= 4; grade++) {
                long threshold = plant.stressGraceTicks() + grade * plant.stressTicksPerGrade();
                exposure(helper, plant, threshold - 1);
                helper.assertValueEqual(plant.harvestGradePenalty(), grade - 1, "Penalty applied before its scaled boundary");
                helper.assertValueEqual(plant.ticksUntilNextHarvestPenalty(), 1L, "Countdown missed the boundary tick");
                exposure(helper, plant, threshold);
                helper.assertValueEqual(plant.harvestGradePenalty(), grade, "Penalty missing at its scaled boundary");
            }
            helper.assertValueEqual(plant.ticksUntilNextHarvestPenalty(), -1L, "Capped stress still has a countdown");
            var restored = new BlockEntityCannabis(plant.getBlockPos(), plant.getBlockState());
            restored.loadWithComponents(plant.saveWithoutMetadata(helper.getLevel().registryAccess()), helper.getLevel().registryAccess());
            helper.assertValueEqual(restored.poorConditionTicks(), CannabisRecovery.MAX_POOR_CONDITION_TICKS, "Long-cycle exposure was truncated on load");
            var recovery = new CannabisRecovery(plant.genetics(), 1, 2, 0,
                    java.util.Optional.empty(), java.util.Optional.empty(), CannabisRecovery.MAX_POOR_CONDITION_TICKS);
            var seed = CannabisStacks.seed(plant.genetics());
            seed.set(InitDataComponents.CANNABIS_RECOVERY.get(), recovery);
            var parsed = ItemStack.parseOptional(helper.getLevel().registryAccess(),
                    (net.minecraft.nbt.CompoundTag) seed.saveOptional(helper.getLevel().registryAccess()));
            helper.assertValueEqual(parsed.get(InitDataComponents.CANNABIS_RECOVERY.get()), recovery, "Recovery item cannot persist long-cycle stress");
            var buffer = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), helper.getLevel().registryAccess());
            try {
                CannabisRecovery.STREAM_CODEC.encode(buffer, recovery);
                helper.assertValueEqual(CannabisRecovery.STREAM_CODEC.decode(buffer), recovery, "Recovery network codec truncated long-cycle stress");
            } finally { buffer.release(); }
        } finally {
            CCConfig.cannabis.growthStepSeconds.set(speed);
            CCConfig.cannabis.poorConditionsGracePercent.set(grace);
            CCConfig.cannabis.poorConditionsPercentPerGrade.set(interval);
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void zeroGraceAndDisabledStressRespectPlantSpecificThresholds(GameTestHelper helper) {
        var plant = plant(helper, ROOT, "blueberry");
        int originalGrace = CCConfig.cannabis.poorConditionsGracePercent.get();
        boolean originalEnabled = CCConfig.cannabis.poorConditionsQualityLoss.get();
        try {
            CCConfig.cannabis.poorConditionsGracePercent.set(0);
            helper.assertValueEqual(plant.ticksUntilNextHarvestPenalty(), plant.stressTicksPerGrade(), "Zero grace changed the grade interval");
            exposure(helper, plant, plant.stressTicksPerGrade());
            CCConfig.cannabis.poorConditionsQualityLoss.set(false);
            helper.assertValueEqual(plant.harvestGradePenalty(), 0, "Disabled stress applied a penalty");
            helper.assertValueEqual(plant.ticksUntilNextHarvestPenalty(), -1L, "Disabled stress has a countdown");
            helper.setBlock(ROOT.below(), Blocks.DIRT);
            long before = plant.poorConditionTicks();
            tick(helper, plant);
            helper.assertValueEqual(plant.poorConditionTicks(), before, "Disabled stress accumulated exposure");
        } finally {
            CCConfig.cannabis.poorConditionsGracePercent.set(originalGrace);
            CCConfig.cannabis.poorConditionsQualityLoss.set(originalEnabled);
        }
        helper.succeed();
    }

    private static void timedGenome(GameTestHelper helper, BlockEntityCannabis plant, int growth, int flowering) {
        var genome = CannabisGenome.with(plant.genetics().genome(), CannabisTrait.GROWTH, growth, growth);
        genome = CannabisGenome.with(genome, CannabisTrait.FLOWERING, flowering, flowering);
        plant.initialize(new CannabisGenetics("blueberry", "blueberry", "", CannabisGenetics.MAX_STABILITY, null, genome), helper.getLevel().getRandom());
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void everyStressTickDirtiesSavedChunksForPausedAndReadyPlants(GameTestHelper helper) {
        var paused = plant(helper, ROOT, "blueberry");
        var ready = plant(helper, PARTNER, "blueberry");
        helper.assertTrue(ready.forceStage(helper.getLevel(), CannabisStage.READY), "Ready fixture could not mature");
        helper.setBlock(ROOT.below(), Blocks.DIRT);
        helper.setBlock(PARTNER.below(), Blocks.DIRT);
        exposure(helper, paused, 1_000);
        exposure(helper, ready, 2_000);
        for (int elapsed = 1; elapsed < 20; elapsed++) {
            for (var plant : new BlockEntityCannabis[]{paused, ready}) {
                var chunk = helper.getLevel().getChunkAt(plant.getBlockPos());
                // Model a chunk which a previous save has made clean.
                chunk.setUnsaved(false);
                long before = plant.poorConditionTicks();
                tick(helper, plant);
                helper.assertValueEqual(plant.poorConditionTicks(), before + 1, "Poor conditions did not accumulate a loaded tick");
                helper.assertTrue(chunk.isUnsaved(), "Stress tick " + elapsed + " was invisible to chunk saving for " + plant.stage());
            }
        }
        helper.succeed();
    }

    private static void exposure(GameTestHelper helper, BlockEntityCannabis plant, long ticks) {
        var tag = plant.saveWithoutMetadata(helper.getLevel().registryAccess());
        tag.putLong("PoorConditionTicks", ticks);
        plant.loadWithComponents(tag, helper.getLevel().registryAccess());
    }

    private static BlockEntityCannabis plant(GameTestHelper helper, BlockPos pos, String strain) {
        helper.setBlock(pos.below(), Blocks.FARMLAND);
        helper.setBlock(pos, InitItems.CANNABIS.get());
        BlockEntityCannabis plant = helper.getBlockEntity(pos);
        plant.initialize(CannabisGenetics.pure(strain), helper.getLevel().getRandom());
        return plant;
    }

    private static void tick(GameTestHelper helper, BlockEntityCannabis plant) {
        helper.assertTrue(helper.getLevel().isAreaLoaded(plant.getBlockPos(), 4), "Test's surrounding chunks must be loaded");
        BlockEntityCannabis.tick(helper.getLevel(), plant.getBlockPos(), plant.getBlockState(), plant);
    }
}

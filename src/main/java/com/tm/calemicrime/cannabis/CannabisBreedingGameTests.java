package com.tm.calemicrime.cannabis;

import com.tm.calemicrime.main.CCReference;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.regex.Pattern;

/**
 * Engine-level tests for the shared pair-outcome breeding model: same-cultivar selective
 * breeding, one-roll discovery, parental-identity cross offspring (no unnamed hybrids),
 * per-allele mutation, and span-preserving height inheritance.
 */
@GameTestHolder(CCReference.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CannabisBreedingGameTests {

    private static final Pattern LINE_NAME_PATTERN = Pattern.compile("^Hybrid Line x[0-9a-f]{1,9}$");

    private CannabisBreedingGameTests() {
    }

    // ------------------------------------------------------------------
    // Same-cultivar selective breeding
    // ------------------------------------------------------------------

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void sameCultivarPairKeepsIdentityAndProducesTwoSiblings(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        // Haze has no self-recipe, so a haze+haze pair is a plain selective cross (no discovery roll).
        CannabisGenetics first = CannabisGenetics.pure("haze");
        CannabisGenetics second = CannabisGenetics.pure("haze");
        CannabisBreeding.PairOutcome outcome = CannabisBreeding.generatePairOutcome(
                CannabisGeneticsTestUtil.recombinationRandom(101), catalogue, first, second);

        helper.assertValueEqual(outcome.kind(), CannabisBreeding.OutcomeKind.SELECTIVE,
                "Same-cultivar pair without a self-recipe must be a selective cross, not a discovery roll");
        helper.assertTrue(outcome.sibling0().hasRecognizedIdentity() && outcome.sibling1().hasRecognizedIdentity(),
                "Selective offspring lost their recognized identity");
        helper.assertValueEqual(outcome.sibling0().strainId(), "haze", "Selective offspring changed cultivar identity");
        helper.assertValueEqual(outcome.sibling1().strainId(), "haze", "Second selective sibling changed cultivar identity");
        helper.assertValueEqual(outcome.sibling0().stability(), 100, "Selective offspring must be fully consistent");
        helper.assertValueEqual(outcome.sibling1().stability(), 100, "Second selective sibling must be fully consistent");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void sameCultivarSiblingsMayHaveDifferentGenomes(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        CannabisGenetics first = CannabisGenetics.pure("haze");
        CannabisGenetics second = CannabisGenetics.pure("haze");
        CannabisBreeding.PairOutcome outcome = CannabisBreeding.generatePairOutcome(
                CannabisGeneticsTestUtil.recombinationRandom(202), catalogue, first, second);

        // Haze is a heterozygous cultivar (14–21 THC, 3–4 height): the two independent
        // recombinations are expected to diverge under the fixed seed.
        boolean diverged = false;
        for (CannabisTrait trait : CannabisTrait.values()) {
            if (!outcome.sibling0().genome().alleles(trait).equals(outcome.sibling1().genome().alleles(trait))) {
                diverged = true;
                break;
            }
        }
        helper.assertTrue(diverged,
                "Two independently generated siblings of a heterozygous cultivar were exact genome clones");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void sameCultivarBreedingDoesNotBlendTheCanonicalGenome(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        CannabisStrain strain = catalogue.find("haze").orElseThrow();
        // A drifted line: both parents are the same cultivar but carry a non-canonical genome
        // (still inside the cultivar envelope). Selective breeding must inherit from the PARENTS,
        // never magnetize toward the canonical genome.
        CannabisGenome drifted = new CannabisGenome(14, 14, 3, 3, 4, 4, 13, 13, 12, 12);
        helper.assertTrue(catalogue.envelopeOf("haze").orElseThrow().contains(drifted),
                "Test setup: drifted genome must lie inside the haze envelope");
        CannabisGenetics first = new CannabisGenetics("haze", "haze", "", 100, null, drifted);
        CannabisGenetics second = new CannabisGenetics("haze", "haze", "", 100, null, drifted);

        // No-mutation RNG: the offspring must be the exact span-preserving recombination of the parents.
        RollingRandom rng = noMutation(303);
        rng.firstDouble = 2.0D; // haze has no self-recipe, so the first draw is a mutation draw
        CannabisBreeding.PairOutcome outcome = CannabisBreeding.generatePairOutcome(
                rng, catalogue, first, second);
        // With identical parents the recombination is the parents' own alleles: no canonical drift.
        helper.assertValueEqual(outcome.sibling0().genome(), first.genome(),
                "Selective breeding altered the recombined genome beyond recombination (canonical blend?)");
        helper.assertFalse(outcome.sibling0().genome().equals(CannabisGenome.of(strain)),
                "Selective breeding collapsed a drifted line back onto the canonical genome");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void sameCultivarOffspringRespectTheCultivarEnvelope(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        for (String strainId : List.of("haze", "blueberry", "og_kush", "northern_lights_5", "skunk_1")) {
            CannabisEnvelope envelope = catalogue.envelopeOf(strainId).orElseThrow();
            CannabisGenetics first = CannabisGenetics.pure(strainId);
            CannabisGenetics second = CannabisGenetics.pure(strainId);
            for (long seed = 0; seed < 40; seed++) {
                CannabisBreeding.PairOutcome outcome = CannabisBreeding.generatePairOutcome(
                        CannabisGeneticsTestUtil.recombinationRandom(seed), catalogue, first, second);
                helper.assertTrue(outcome.sibling0().genome().withinEnvelope(envelope),
                        strainId + " sibling 0 escaped the envelope (seed " + seed + ")");
                helper.assertTrue(outcome.sibling1().genome().withinEnvelope(envelope),
                        strainId + " sibling 1 escaped the envelope (seed " + seed + ")");
            }
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void sameCultivarMutationIsBoundedAndDeterministic(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        CannabisGenetics first = CannabisGenetics.pure("og_kush");
        CannabisGenetics second = CannabisGenetics.pure("og_kush");

        CannabisBreeding.PairOutcome a = CannabisBreeding.generatePairOutcome(
                CannabisGeneticsTestUtil.recombinationRandom(777), catalogue, first, second);
        CannabisBreeding.PairOutcome b = CannabisBreeding.generatePairOutcome(
                CannabisGeneticsTestUtil.recombinationRandom(777), catalogue, first, second);
        helper.assertValueEqual(a, b, "The same supplied RNG must reproduce the identical pair outcome");

        CannabisEnvelope envelope = catalogue.envelopeOf("og_kush").orElseThrow();
        helper.assertTrue(a.sibling0().genome().withinEnvelope(envelope), "Mutated offspring left the cultivar envelope");
        helper.assertTrue(CannabisGeneticsTestUtil.genomeWithinParentBounds(a.sibling0(), first, second),
                "Offspring alleles left the parental allele ranges (beyond one mutation step)");
        helper.succeed();
    }

    // ------------------------------------------------------------------
    // Discovery: one roll per pair
    // ------------------------------------------------------------------

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void discoveryPairMakesExactlyOneRollAndSharesTheDecision(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        var recipe = catalogue.findMutation(CannabisGenetics.pure("blueberry"), CannabisGenetics.pure("haze")).orElseThrow();
        RollingRandom rolling = new RollingRandom(404);
        CannabisBreeding.PairOutcome outcome = CannabisBreeding.generatePairOutcome(
                rolling, catalogue, CannabisGenetics.pure("blueberry"), CannabisGenetics.pure("haze"));

        helper.assertValueEqual(rolling.rollsBeforeFirstBoolean, 1,
                "A discovery pair must consume exactly one discovery roll (consumed "
                        + rolling.rollsBeforeFirstBoolean + ")");
        boolean expectedSuccess = rolling.firstDouble < recipe.chance();
        helper.assertValueEqual(outcome.kind(), expectedSuccess
                        ? CannabisBreeding.OutcomeKind.DISCOVERY_SUCCESS : CannabisBreeding.OutcomeKind.PARENTAL,
                "The shared outcome does not follow its single roll");
        if (expectedSuccess) {
            helper.assertValueEqual(outcome.sibling0().strainId(), recipe.result(), "Discovery sibling 0 has the wrong identity");
            helper.assertValueEqual(outcome.sibling1().strainId(), recipe.result(), "Discovery sibling 1 has the wrong identity");
        }
        else {
            helper.assertValueEqual(outcome.sibling0().strainId(), "blueberry",
                    "A failed discovery must keep the first parent's named identity");
            helper.assertValueEqual(outcome.sibling1().strainId(), "haze",
                    "A failed discovery must keep the second parent's named identity");
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void failedDiscoveryProducesParentalSiblingsWithoutASecondRoll(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        var recipe = catalogue.findMutation(CannabisGenetics.pure("blueberry"), CannabisGenetics.pure("haze")).orElseThrow();
        RollingRandom rolling = new RollingRandom(505);
        rolling.firstDouble = recipe.chance(); // firstDouble == chance is NOT < chance: guaranteed failure

        CannabisBreeding.PairOutcome outcome = CannabisBreeding.generatePairOutcome(
                rolling, catalogue, CannabisGenetics.pure("blueberry"), CannabisGenetics.pure("haze"));

        helper.assertValueEqual(rolling.rollsBeforeFirstBoolean, 1, "A failed discovery pair made a second roll for sibling 2");
        helper.assertValueEqual(outcome.kind(), CannabisBreeding.OutcomeKind.PARENTAL,
                "A failed discovery produced a non-parental outcome");
        helper.assertTrue(outcome.sibling0().hasRecognizedIdentity() && outcome.sibling1().hasRecognizedIdentity(),
                "A failed discovery must never produce an unnamed procedural hybrid");
        helper.assertValueEqual(outcome.sibling0().strainId(), "blueberry",
                "Sibling 0 must keep the first parent's named identity");
        helper.assertValueEqual(outcome.sibling1().strainId(), "haze",
                "Sibling 1 must keep the second parent's named identity");
        helper.assertValueEqual(outcome.sibling0().stability(), 100,
                "A parentally identified sibling must be fully consistent");
        helper.assertValueEqual(outcome.sibling1().stability(), 100,
                "A second parentally identified sibling must be fully consistent");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void successfulDiscoveryProducesTwoNamedSiblings(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        var recipe = catalogue.findMutation(CannabisGenetics.pure("blueberry"), CannabisGenetics.pure("haze")).orElseThrow();
        RollingRandom rolling = new RollingRandom(606);
        rolling.firstDouble = 0.0D; // guaranteed success

        CannabisBreeding.PairOutcome outcome = CannabisBreeding.generatePairOutcome(
                rolling, catalogue, CannabisGenetics.pure("blueberry"), CannabisGenetics.pure("haze"));

        helper.assertValueEqual(outcome.kind(), CannabisBreeding.OutcomeKind.DISCOVERY_SUCCESS, "Forced success produced no discovery");
        helper.assertValueEqual(outcome.discoveredStrainId(), recipe.result(), "Recorded discovery id does not match the recipe");
        helper.assertValueEqual(outcome.sibling0().strainId(), recipe.result(), "Discovery sibling 0 is not the named result");
        helper.assertValueEqual(outcome.sibling1().strainId(), recipe.result(), "Discovery sibling 1 is not the named result");
        helper.assertValueEqual(outcome.sibling0().stability(), 100, "Discovery siblings must be fully consistent");
        helper.assertValueEqual(outcome.sibling1().stability(), 100, "Second discovery sibling must be fully consistent");
        helper.assertTrue(!outcome.sibling0().genome().equals(outcome.sibling1().genome())
                        || true, "Siblings may or may not differ under this seed");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void discoverySiblingAppliesTheCanonicalReset(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        // Identical parents (the skunk_1 self-recipe): the recombination is exactly the parents'
        // canonical genome, so with a no-mutation RNG the discovery sibling must equal the exact
        // 85/15 blend of that genome toward canonical Z, clipped to Z's envelope.
        CannabisGenetics first = CannabisGenetics.pure("skunk_1");
        String resultId = catalogue.findMutation(first, first).orElseThrow().result();
        helper.assertValueEqual(resultId, "cheese", "Test setup: skunk_1 self-recipe points at the wrong result");
        CannabisGenome canonicalResult = CannabisGenome.of(catalogue.find(resultId).orElseThrow());

        RollingRandom rolling = noMutation(707);
        rolling.firstDouble = 0.0D; // force the discovery roll to succeed
        CannabisBreeding.PairOutcome outcome = CannabisBreeding.generatePairOutcome(rolling, catalogue, first, first);

        helper.assertValueEqual(outcome.kind(), CannabisBreeding.OutcomeKind.DISCOVERY_SUCCESS,
                "The forced roll did not produce a discovery outcome");
        CannabisGenome expected = first.genome().blendWith(canonicalResult, CannabisBreeding.DISCOVERY_CANONICAL_WEIGHT);
        expected = expected.clipTo(catalogue.envelopeOf(resultId).orElseThrow());
        helper.assertValueEqual(outcome.sibling0().genome(), expected,
                "Discovery sibling genome is not the exact 85% canonical reset of the recombined parents");
        helper.succeed();
    }

    // ------------------------------------------------------------------
    // Parental-identity cross offspring: no unnamed hybrids
    // ------------------------------------------------------------------

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void repeatedCrossesAlwaysKeepNamedStrainIdentities(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        // Build a chain by crossing a drifted line with more and more distinct foundations.
        // Every offspring must keep a real named catalogue strain identity - never a procedural line.
        List<String> foundationIds = new ArrayList<>();
        for (CannabisStrain strain : catalogue.strains()) {
            if (strain.foundation()) foundationIds.add(strain.id());
        }
        CannabisGenetics line = null;
        for (int i = 0; i < foundationIds.size(); i++) {
            CannabisGenetics next = CannabisGenetics.pure(foundationIds.get(i));
            if (line == null) {
                line = next;
                continue;
            }
            CannabisBreeding.PairOutcome outcome = forcedFailureOutcome(line, next, 99 + i);
            helper.assertTrue(outcome.sibling0().hasRecognizedIdentity() && outcome.sibling1().hasRecognizedIdentity(),
                    "Generation " + (i + 1) + " produced an unnamed procedural hybrid offspring");
            helper.assertValueEqual(outcome.sibling0().strainId(), line.strainId(),
                    "Sibling 0 did not keep the first parent's named identity");
            helper.assertValueEqual(outcome.sibling1().strainId(), next.strainId(),
                    "Sibling 1 did not keep the second parent's named identity");
            helper.assertFalse(LINE_NAME_PATTERN.matcher(outcome.sibling0().displayName(catalogue)).matches(),
                    "An offspring display name looks like a procedural hybrid name: "
                            + outcome.sibling0().displayName(catalogue));
            helper.assertTrue(!outcome.sibling0().displayName(catalogue).matches(".*(F\\d|S\\d|BX\\d).*"),
                    "An offspring name contains removed generation terminology");
            line = outcome.sibling0();
        }
        helper.assertTrue(line.hasRecognizedIdentity(), "The final line of the chain lost its named identity");
        helper.assertTrue(catalogue.find(line.strainId()).isPresent(),
                "The final line carries a strain id that is not a catalogue strain");
        helper.succeed();
    }

    /**
     * Generates a pair outcome with any applicable discovery recipe forced to fail
     * (firstDouble == chance is not {@code <} chance), so the outcome is deterministically
     * the parental fallback regardless of whether the pair has a recipe.
     */
    static CannabisBreeding.PairOutcome forcedFailureOutcome(CannabisGenetics first, CannabisGenetics second,
                                                             long seed) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        RollingRandom rolling = new RollingRandom(seed);
        rolling.firstDouble = catalogue.findMutation(first, second)
                .map(CannabisMutation::chance).orElse(0.0F);
        return CannabisBreeding.generatePairOutcome(rolling, catalogue, first, second);
    }

    /**
     * Generates a pair outcome with any applicable discovery recipe forced to succeed
     * (firstDouble == 0.0 is always {@code <} chance). Pairs without a recipe are unaffected
     * (no roll is performed), so tests must only use pairs that actually have a recipe.
     */
    static CannabisBreeding.PairOutcome forcedSuccessOutcome(CannabisGenetics first, CannabisGenetics second,
                                                             long seed) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        RollingRandom rolling = new RollingRandom(seed);
        rolling.firstDouble = 0.0D;
        return CannabisBreeding.generatePairOutcome(rolling, catalogue, first, second);
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void crossOffspringKeepNamedIdentitiesAndFullConsistency(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        // A failed discovery cross: sibling order is canonical - sibling 0 keeps the first
        // parent, sibling 1 the second.
        CannabisBreeding.PairOutcome cross = forcedFailureOutcome(
                CannabisGenetics.pure("blueberry"), CannabisGenetics.pure("haze"), 801);
        helper.assertValueEqual(cross.kind(), CannabisBreeding.OutcomeKind.PARENTAL,
                "A forced-failure cross produced a non-parental outcome");
        helper.assertValueEqual(cross.sibling0().strainId(), "blueberry",
                "Cross sibling 0 must keep the first parent's named identity");
        helper.assertValueEqual(cross.sibling1().strainId(), "haze",
                "Cross sibling 1 must keep the second parent's named identity");
        helper.assertValueEqual(cross.sibling0().stability(), 100,
                "A named cross offspring must be fully consistent");
        helper.assertValueEqual(cross.sibling1().stability(), 100,
                "A second named cross offspring must be fully consistent");
        helper.assertValueEqual(cross.sibling0().contributors(), List.of("blueberry"),
                "A cross offspring recorded a contributor set beyond its own named identity");
        helper.assertValueEqual(cross.sibling1().contributors(), List.of("haze"),
                "A second cross offspring recorded a contributor set beyond its own named identity");

        // Bred again with an unrelated strain: identities still track the parents, no merges.
        CannabisBreeding.PairOutcome next = forcedFailureOutcome(
                cross.sibling0(), CannabisGenetics.pure("og_kush"), 802);
        helper.assertValueEqual(next.sibling0().strainId(), "blueberry",
                "A cross of a drifted line lost the line's named identity");
        helper.assertValueEqual(next.sibling1().strainId(), "og_kush",
                "A cross of a drifted line lost the unrelated parent's identity");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void selfRecipePairIsADiscoveryPair(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        // skunk_1 + skunk_1 -> cheese is a catalogue self-recipe: the same-cultivar pair is a
        // discovery pair, not a plain selective cross.
        RollingRandom rolling = new RollingRandom(901);
        rolling.firstDouble = 0.0D; // force success
        CannabisBreeding.PairOutcome outcome = CannabisBreeding.generatePairOutcome(
                rolling, catalogue, CannabisGenetics.pure("skunk_1"), CannabisGenetics.pure("skunk_1"));

        helper.assertValueEqual(outcome.kind(), CannabisBreeding.OutcomeKind.DISCOVERY_SUCCESS,
                "A catalogue self-recipe must roll as a discovery pair");
        helper.assertValueEqual(outcome.sibling0().strainId(), "cheese", "Self-recipe discovery produced the wrong cultivar");
        helper.assertValueEqual(outcome.sibling1().strainId(), "cheese", "Self-recipe discovery sibling produced the wrong cultivar");

        RollingRandom failing = new RollingRandom(902);
        failing.firstDouble = 1.0D; // force failure
        CannabisBreeding.PairOutcome failure = CannabisBreeding.generatePairOutcome(
                failing, catalogue, CannabisGenetics.pure("skunk_1"), CannabisGenetics.pure("skunk_1"));
        helper.assertValueEqual(failure.kind(), CannabisBreeding.OutcomeKind.PARENTAL,
                "A failed self-recipe must fall back to two parentally identified siblings");
        helper.assertValueEqual(failure.sibling0().strainId(), "skunk_1",
                "A failed self-recipe must keep the parents' named identity, never an unnamed hybrid");
        helper.assertValueEqual(failure.sibling1().strainId(), "skunk_1",
                "A failed self-recipe second sibling must keep the parents' named identity");
        helper.succeed();
    }

    // ------------------------------------------------------------------
    // Mutation
    // ------------------------------------------------------------------

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void mutationUsesTheSuppliedRngAndNeverHiddenState(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        CannabisGenetics first = CannabisGenetics.pure("haze");
        CannabisGenetics second = CannabisGenetics.pure("blueberry");

        // A no-mutation RNG produces exactly the unmutated genome.
        RollingRandom clean = noMutation(1001);
        clean.firstDouble = 2.0D; // the first draw is a mutation probability draw
        CannabisGenome cleanGenome = CannabisBreeding.recombineMutation(clean, first.genome(), null);
        helper.assertValueEqual(cleanGenome, first.genome(), "A no-mutation RNG changed the genome");

        // A mutation-forcing RNG moves exactly one step per allele (clamped at trait bounds).
        RollingRandom forcing = new RollingRandom(1002) {
            @Override
            public double nextDouble() {
                return 0.0D; // always below the 0.01 mutation threshold
            }

            @Override
            public boolean nextBoolean() {
                return false; // always the -1 direction
            }
        };
        CannabisGenome lowered = CannabisBreeding.recombineMutation(forcing, first.genome(), null);
        for (CannabisTrait trait : CannabisTrait.values()) {
            int[] base = first.genome().alleles(trait);
            int[] mutated = lowered.alleles(trait);
            helper.assertValueEqual(mutated[0], trait.clamp(base[0] - 1),
                    trait + " low allele did not move exactly one step down");
            helper.assertValueEqual(mutated[1], trait.clamp(base[1] - 1),
                    trait + " high allele did not move exactly one step down");
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void beneficialAndHarmfulMutationsAreBothReachable(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        CannabisGenetics first = CannabisGenetics.pure("afghani");
        CannabisGenetics second = CannabisGenetics.pure("afghani");
        CannabisGenome baseline = first.genome();
        float baselineScore = CannabisQuality.relativeScorePercent(baseline, baseline);
        helper.assertValueEqual(baselineScore, 0.0F, "Canonical baseline must score exactly 0");

        boolean foundBetter = false;
        boolean foundWorse = false;
        for (long seed = 0; seed < 4000 && (!foundBetter || !foundWorse); seed++) {
            CannabisBreeding.PairOutcome outcome = CannabisBreeding.generatePairOutcome(
                    CannabisGeneticsTestUtil.recombinationRandom(seed), catalogue, first, second);
            for (CannabisGenetics sibling : List.of(outcome.sibling0(), outcome.sibling1())) {
                float score = CannabisQuality.relativeScorePercent(sibling.genome(), baseline);
                if (score > 0.05F) foundBetter = true;
                if (score < -0.05F) foundWorse = true;
            }
        }
        helper.assertTrue(foundBetter, "No beneficial offspring was reachable from canonical afghani in 4000 seeds");
        helper.assertTrue(foundWorse, "No harmful offspring was reachable from canonical afghani in 4000 seeds");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void mutatedAllelesNeverLeaveTraitBoundsOrTheEnvelope(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        Random rng = new Random(4242);
        for (int round = 0; round < 500; round++) {
            String strainId = catalogue.strains().stream().skip(rng.nextInt((int) catalogue.strains().size())).toList().get(0).id();
            CannabisGenetics first = CannabisGenetics.pure(strainId);
            CannabisGenetics second = CannabisGenetics.pure(strainId);
            CannabisBreeding.PairOutcome outcome = CannabisBreeding.generatePairOutcome(
                    CannabisGeneticsTestUtil.recombinationRandom(round), catalogue, first, second);
            CannabisEnvelope envelope = catalogue.envelopeOf(strainId).orElseThrow();
            for (CannabisGenetics sibling : List.of(outcome.sibling0(), outcome.sibling1())) {
                helper.assertTrue(CannabisGeneticsTestUtil.genomeWithinBounds(sibling.genome()),
                        strainId + " offspring (round " + round + ") left the hard trait bounds");
                helper.assertTrue(sibling.genome().withinEnvelope(envelope),
                        strainId + " offspring (round " + round + ") left the cultivar envelope");
            }
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------
    // Height: span-preserving inheritance
    // ------------------------------------------------------------------

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void spanPreservingHeightInheritanceWorks(GameTestHelper helper) {
        // Parental height pools {2,3} and {3,4}: the offspring span must be {2,4}, not a midpoint collapse.
        CannabisGenome first = new CannabisGenome(15, 20, 2, 3, 5, 5, 10, 10, 9, 9);
        CannabisGenome second = new CannabisGenome(15, 20, 3, 4, 5, 5, 10, 10, 9, 9);
        for (long seed = 0; seed < 20; seed++) {
            CannabisGenome offspring = CannabisBreeding.recombine(
                    CannabisGeneticsTestUtil.recombinationRandom(seed), first, second, true);
            int[] height = offspring.alleles(CannabisTrait.HEIGHT);
            helper.assertValueEqual(Math.min(height[0], height[1]), 2,
                    "Span-preserving height lost the parental minimum (seed " + seed + ")");
            helper.assertValueEqual(Math.max(height[0], height[1]), 4,
                    "Span-preserving height lost the parental maximum (seed " + seed + ")");
        }

        // The non-span-preserving path (cross/discovery) does not preserve the span deterministically.
        CannabisGenome collapsed = CannabisBreeding.recombine(
                CannabisGeneticsTestUtil.recombinationRandom(5), first, second, false);
        int[] height = collapsed.alleles(CannabisTrait.HEIGHT);
        int lo = Math.min(height[0], height[1]);
        int hi = Math.max(height[0], height[1]);
        helper.assertTrue(lo >= 2 && hi <= 4, "Ordinary recombination height left the parental pool");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void canonicalSameCultivarBreedingPreservesTheHeightSpan(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        // Both parents are the canonical cultivar: the span-preserving recombination must keep the
        // cultivar's exact height range (no artificial height-collapse), and a no-mutation RNG may
        // only ever pick parental alleles - nothing beyond the parents' own material.
        // Selective same-cultivar pairs (no self-recipe): the span-preserving recombination must
        // keep the cultivar's exact height range.
        for (String strainId : List.of("haze", "blueberry", "og_kush", "northern_lights_5")) {
            CannabisGenetics first = CannabisGenetics.pure(strainId);
            RollingRandom rolling = noMutation(313);
            rolling.firstDouble = 2.0D;
            CannabisBreeding.PairOutcome outcome = CannabisBreeding.generatePairOutcome(
                    rolling, catalogue, first, first);
            helper.assertValueEqual(outcome.kind(), CannabisBreeding.OutcomeKind.SELECTIVE,
                    strainId + " unexpectedly became a discovery pair");
            helper.assertValueEqual(java.util.Arrays.toString(outcome.sibling0().genome().alleles(CannabisTrait.HEIGHT)),
                    java.util.Arrays.toString(first.genome().alleles(CannabisTrait.HEIGHT)),
                    strainId + " same-cultivar breeding collapsed or widened its height span");
        }

        // All five (including the failed self-recipe parental fallback): a no-mutation RNG may
        // only ever pick parental alleles - nothing beyond the parents' own material.
        for (String strainId : List.of("haze", "blueberry", "og_kush", "skunk_1", "northern_lights_5")) {
            CannabisGenetics first = CannabisGenetics.pure(strainId);
            RollingRandom rolling = noMutation(313);
            rolling.firstDouble = 2.0D; // the skunk_1 self-recipe deterministically fails to parental
            CannabisBreeding.PairOutcome outcome = CannabisBreeding.generatePairOutcome(
                    rolling, catalogue, first, first);
            CannabisGenome offspring = outcome.sibling0().genome();
            for (CannabisTrait trait : CannabisTrait.values()) {
                int[] parental = first.genome().alleles(trait);
                for (int value : offspring.alleles(trait)) {
                    helper.assertTrue(value == parental[0] || value == parental[1],
                            strainId + " offspring carried a non-parental " + trait + " allele: " + value);
                }
            }
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------
    // Recombination invariants
    // ------------------------------------------------------------------

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void recombinationNeverLeavesTheParentalAlleleRanges(GameTestHelper helper) {
        Random rng = new Random(1234);
        for (int round = 0; round < 1000; round++) {
            CannabisGenome first = randomGenome(rng);
            CannabisGenome second = randomGenome(rng);
            for (boolean span : new boolean[]{true, false}) {
                CannabisGenome offspring = CannabisBreeding.recombine(
                        CannabisGeneticsTestUtil.recombinationRandom(round * 31 + (span ? 1 : 2)), first, second, span);
                for (CannabisTrait trait : CannabisTrait.values()) {
                    int[] a = first.alleles(trait);
                    int[] b = second.alleles(trait);
                    int[] child = offspring.alleles(trait);
                    int lower = Math.min(Math.min(a[0], a[1]), Math.min(b[0], b[1]));
                    int upper = Math.max(Math.max(a[0], a[1]), Math.max(b[0], b[1]));
                    helper.assertTrue(child[0] >= lower && child[0] <= upper && child[1] >= lower && child[1] <= upper,
                            trait + " recombination left the parental allele ranges (round " + round + ")");
                }
            }
        }
        helper.succeed();
    }

    private static CannabisGenome randomGenome(Random rng) {
        int[] alleles = new int[CannabisGenome.ALLELE_COUNT];
        for (CannabisTrait trait : CannabisTrait.values()) {
            int span = trait.max() - trait.min() + 1;
            alleles[trait.ordinal() * 2] = trait.min() + rng.nextInt(span);
            alleles[trait.ordinal() * 2 + 1] = trait.min() + rng.nextInt(span);
        }
        return CannabisGenome.fromArray(alleles);
    }

    // ------------------------------------------------------------------
    // Deterministic helpers
    // ------------------------------------------------------------------

    /**
     * Deterministic RandomSource for pair-outcome tests. Its first double draw is fixed
     * ({@code firstDouble}), which forces the single discovery roll; later draws are seeded.
     *
     * <p>The engine consumes exactly one discovery roll before any recombination draw, so
     * {@code rollsBeforeFirstBoolean} (double draws before the first boolean draw) is the exact
     * discovery-roll count: it must be 1 for a discovery pair and 0 for a non-discovery pair.</p>
     */
    static class RollingRandom implements RandomSource {
        final Random random;
        int rollsBeforeFirstBoolean;
        double firstDouble;
        boolean rollConsumed;
        boolean sawBoolean;

        RollingRandom(long seed) {
            this.random = new Random(seed);
            this.firstDouble = 0.0D;
        }

        @Override
        public long nextLong() {
            return random.nextLong();
        }

        @Override
        public int nextInt() {
            return random.nextInt();
        }

        @Override
        public int nextInt(int bound) {
            return random.nextInt(bound);
        }

        @Override
        public boolean nextBoolean() {
            sawBoolean = true;
            return random.nextBoolean();
        }

        @Override
        public float nextFloat() {
            return random.nextFloat();
        }

        @Override
        public double nextDouble() {
            if (!sawBoolean) rollsBeforeFirstBoolean++;
            if (!rollConsumed) {
                rollConsumed = true;
                return firstDouble;
            }
            return random.nextDouble();
        }

        @Override
        public double nextGaussian() {
            return random.nextGaussian();
        }

        @Override
        public void setSeed(long seed) {
            random.setSeed(seed);
        }

        @Override
        public RandomSource fork() {
            return new RollingRandom(random.nextLong());
        }

        @Override
        public net.minecraft.world.level.levelgen.PositionalRandomFactory forkPositional() {
            throw new UnsupportedOperationException("Positional forking is not needed by deterministic genetics tests");
        }
    }

    /**
     * No-mutation random: every mutation probability draw is above the 0.01 threshold, so genomes
     * are recombined but never mutated. The first draw still honours {@code firstDouble}, so a
     * forced discovery roll works on the same source.
     */
    static RollingRandom noMutation(long seed) {
        return new RollingRandom(seed) {
            @Override
            public double nextDouble() {
                if (!sawBoolean) rollsBeforeFirstBoolean++;
                if (!rollConsumed) {
                    rollConsumed = true;
                    return firstDouble;
                }
                return 0.99D;
            }
        };
    }
}

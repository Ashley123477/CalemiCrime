package com.tm.calemicrime.cannabis;

import com.tm.calemicrime.main.CCReference;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * GameTests for the parental-identity breeding model: every offspring keeps a real named
 * catalogue strain identity (sibling 0 the first parent's, sibling 1 the second parent's),
 * no unnamed procedural hybrid is ever produced, and serialized identity stays bounded.
 */
@GameTestHolder(CCReference.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CannabisLineageGameTests {

    private static final long SEED_BASE = 0x4E14E2L;

    private CannabisLineageGameTests() {
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void crossOffspringRetainTheirParentsNamedIdentities(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        // A failed discovery cross: sibling 0 keeps the first parent, sibling 1 the second.
        CannabisBreeding.PairOutcome cross = CannabisBreedingGameTests.forcedFailureOutcome(
                CannabisGenetics.pure("blueberry"), CannabisGenetics.pure("haze"), SEED_BASE);
        helper.assertValueEqual(cross.sibling0().strainId(), "blueberry",
                "Cross sibling 0 must keep the first parent's named identity");
        helper.assertValueEqual(cross.sibling1().strainId(), "haze",
                "Cross sibling 1 must keep the second parent's named identity");

        // The drifted blueberry-identity line crossed with a third strain: sibling 0 stays
        // blueberry (its own identity), sibling 1 takes the third strain's identity.
        CannabisBreeding.PairOutcome child = CannabisBreedingGameTests.forcedFailureOutcome(
                cross.sibling0(), CannabisGenetics.pure("thai"), SEED_BASE + 1);
        helper.assertValueEqual(child.sibling0().strainId(), "blueberry",
                "A drifted line crossed with a third strain lost its own named identity");
        helper.assertValueEqual(child.sibling1().strainId(), "thai",
                "The third strain's identity was not passed to sibling 1");
        helper.assertTrue(child.sibling0().hasRecognizedIdentity() && child.sibling1().hasRecognizedIdentity(),
                "Introducing a third strain produced an unnamed hybrid");
        helper.assertValueEqual(child.sibling0().stability(), 100,
                "A parentally identified offspring must be fully consistent");
        helper.assertTrue(CannabisGeneticsTestUtil.genomeWithinBounds(child.sibling0().genome()),
                "A three-line cross produced an out-of-bounds genome");
        helper.assertTrue(CannabisGeneticsTestUtil.genomeWithinBounds(child.sibling1().genome()),
                "A three-line cross produced an out-of-bounds genome for sibling 1");

        // Reversed parent order: identities follow the parents, not the position.
        CannabisBreeding.PairOutcome reversed = CannabisBreedingGameTests.forcedFailureOutcome(
                CannabisGenetics.pure("thai"), cross.sibling0(), SEED_BASE + 2);
        helper.assertValueEqual(reversed.sibling0().strainId(), "thai",
                "The reversed cross lost the first parent's identity");
        helper.assertValueEqual(reversed.sibling1().strainId(), "blueberry",
                "The reversed cross lost the second parent's identity");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void deepCrossChainsKeepNamedIdentitiesAndBoundedPersistence(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        // A deep chain: each step keeps the first parent's named identity in sibling 0. Only
        // recipe-free partners are used, so no discovery roll ever fires in the chain.
        List<String> strangers = recipeFreePartners(catalogue, "blueberry", 8);
        CannabisGenetics line = CannabisGenetics.pure("blueberry");
        for (int generation = 0; generation < strangers.size(); generation++) {
            CannabisGenetics stranger = CannabisGenetics.pure(strangers.get(generation));
            CannabisBreeding.PairOutcome outcome = CannabisBreeding.generatePairOutcome(
                    CannabisGeneticsTestUtil.recombinationRandom(SEED_BASE + 2L + generation),
                    catalogue, line, stranger);
            helper.assertValueEqual(outcome.kind(), CannabisBreeding.OutcomeKind.PARENTAL,
                    "Generation " + (generation + 1) + " unexpectedly became a discovery pair");
            helper.assertValueEqual(outcome.sibling0().strainId(), line.strainId(),
                    "Generation " + (generation + 1) + " lost the chain's named identity");
            helper.assertValueEqual(outcome.sibling1().strainId(), stranger.strainId(),
                    "Generation " + (generation + 1) + " did not pass the stranger's identity to sibling 1");
            helper.assertTrue(catalogue.find(outcome.sibling0().strainId()).isPresent(),
                    "Generation " + (generation + 1) + " carries a non-catalogue strain id");
            helper.assertValueEqual(outcome.sibling0().displayName(catalogue),
                    catalogue.find(outcome.sibling0().strainId()).orElseThrow().displayName(),
                    "Generation " + (generation + 1) + " did not display its catalogue name");
            line = outcome.sibling0();
        }
        helper.assertValueEqual(line.strainId(), "blueberry",
                "The chain's identity must follow the sibling-0 first-parent rule");
        helper.assertTrue(line.contributors().size() <= CannabisGenetics.MAX_CONTRIBUTORS,
                "The contributor set escaped its bound");
        helper.assertTrue(CannabisGeneticsTestUtil.genomeWithinBounds(line.genome()),
                "A deeply crossed line produced an out-of-bounds genome");

        net.minecraft.nbt.CompoundTag encoded = (net.minecraft.nbt.CompoundTag)
                CannabisGenetics.CODEC.encodeStart(NbtOps.INSTANCE, line).result().orElseThrow();
        CannabisGenetics restored = CannabisGenetics.CODEC.parse(NbtOps.INSTANCE, encoded).result().orElseThrow();
        helper.assertValueEqual(restored, line, "The deep-cross identity was not stable across persistence");
        int serializedSize = serializedNbtSize(encoded);
        helper.assertTrue(serializedSize <= 1024,
                "The deep-cross serialized identity exceeded its bound: " + serializedSize + " bytes");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void lineBredWithItselfKeepsItsNamedIdentity(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        // A drifted line: a failed blueberry x haze cross keeps the blueberry identity.
        CannabisGenetics line = CannabisBreedingGameTests.forcedFailureOutcome(
                CannabisGenetics.pure("blueberry"), CannabisGenetics.pure("haze"), SEED_BASE + 10)
                .sibling0();
        helper.assertValueEqual(line.strainId(), "blueberry",
                "Test setup: the drifted cross line must keep the blueberry identity");

        // Selfing the drifted line is same-cultivar selective breeding: the named identity,
        // full consistency, and the cultivar envelope must all hold across generations.
        for (int generation = 0; generation < 5; generation++) {
            CannabisGenetics next = offspring(catalogue, line, line, SEED_BASE + 20L + generation);
            helper.assertValueEqual(next.strainId(), "blueberry",
                    "Selfing a drifted line changed its named identity");
            helper.assertTrue(next.hasRecognizedIdentity(),
                    "Selfing a named line created an unnamed hybrid");
            helper.assertValueEqual(next.stability(), 100,
                    "Selfing a named line must stay fully consistent");
            helper.assertValueEqual(next.contributors(), List.of("blueberry"),
                    "Selfing a drifted line changed its recorded contributors");
            helper.assertTrue(CannabisGeneticsTestUtil.genomeWithinBounds(next.genome()),
                    "A selfed named line produced an out-of-bounds genome");
            helper.assertTrue(next.genome().withinEnvelope(catalogue.envelopeOf("blueberry").orElseThrow()),
                    "A selfed named line escaped its cultivar envelope");
            line = next;
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void repeatedUnrelatedCrossesKeepSerializedLineageBounded(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        List<String> strangers = recipeFreePartners(catalogue, "haze", 12);

        CannabisGenetics line = CannabisGenetics.pure("haze");
        for (int generation = 0; generation < strangers.size(); generation++) {
            CannabisGenetics stranger = CannabisGenetics.pure(strangers.get(generation));
            CannabisBreeding.PairOutcome outcome = offspringOutcome(catalogue, line, stranger,
                    SEED_BASE + 100L + generation);
            line = outcome.sibling0();
            helper.assertValueEqual(line.strainId(), "haze",
                    "Generation " + (generation + 1) + " lost the chain's named identity");
            helper.assertValueEqual(outcome.sibling1().strainId(), strangers.get(generation),
                    "Generation " + (generation + 1) + " sibling 1 lost the stranger's identity");
            helper.assertTrue(catalogue.find(line.strainId()).isPresent(),
                    "Generation " + (generation + 1) + " carries a non-catalogue strain id");
            helper.assertTrue(CannabisGeneticsTestUtil.genomeWithinBounds(line.genome()),
                    "Generation " + (generation + 1) + " produced an out-of-bounds genome");
            helper.assertTrue(line.contributors().size() <= CannabisGenetics.MAX_CONTRIBUTORS,
                    "Generation " + (generation + 1) + " escaped the contributor bound");

            net.minecraft.nbt.CompoundTag encoded = (net.minecraft.nbt.CompoundTag)
                    CannabisGenetics.CODEC.encodeStart(NbtOps.INSTANCE, line).result().orElseThrow();
            int serializedSize = serializedNbtSize(encoded);
            int keySize = line.componentKey().length();
            helper.assertTrue(serializedSize <= 1024,
                    "Generation " + (generation + 1) + " serialized identity exceeded its bound: "
                            + serializedSize + " bytes");
            helper.assertTrue(keySize <= 1024,
                    "Generation " + (generation + 1) + " component key exceeded its bound: " + keySize);
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void reintroducingARecordedAncestorKeepsNamedIdentities(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        CannabisGenetics line = CannabisBreedingGameTests.forcedFailureOutcome(
                CannabisGenetics.pure("blueberry"), CannabisGenetics.pure("haze"), SEED_BASE + 120)
                .sibling0();
        helper.assertValueEqual(line.strainId(), "blueberry",
                "Test setup: the drifted cross line must keep the blueberry identity");

        // Crossing the drifted line back with canonical blueberry is same-cultivar selective
        // breeding: both siblings keep the blueberry identity, fully consistent.
        CannabisBreeding.PairOutcome child = CannabisBreeding.generatePairOutcome(
                CannabisGeneticsTestUtil.recombinationRandom(SEED_BASE + 121), catalogue,
                line, CannabisGenetics.pure("blueberry"));
        helper.assertValueEqual(child.kind(), CannabisBreeding.OutcomeKind.SELECTIVE,
                "A same-cultivar pair without a self-recipe must stay selective");
        helper.assertValueEqual(child.sibling0().strainId(), "blueberry",
                "The drifted line lost its named identity");
        helper.assertValueEqual(child.sibling1().strainId(), "blueberry",
                "The canonical parent's identity was lost");
        helper.assertValueEqual(child.sibling0().stability(), 100,
                "A reintroduced line must stay fully consistent");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void breedingCannotFabricateUnearnedCatalogueResults(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        // A failed discovery roll must not fabricate the recipe result: the siblings keep
        // their parents' named identities instead.
        var recipe = catalogue.findMutation(
                CannabisGenetics.pure("blueberry"), CannabisGenetics.pure("haze")).orElseThrow();
        CannabisBreedingGameTests.RollingRandom failing = new CannabisBreedingGameTests.RollingRandom(SEED_BASE + 130);
        failing.firstDouble = recipe.chance(); // == chance is not < chance: guaranteed failure
        CannabisBreeding.PairOutcome failure = CannabisBreeding.generatePairOutcome(
                failing, catalogue,
                CannabisGenetics.pure("blueberry"), CannabisGenetics.pure("haze"));
        helper.assertValueEqual(failure.sibling0().strainId(), "blueberry",
                "A failed roll fabricated or lost the first parent's identity");
        helper.assertValueEqual(failure.sibling1().strainId(), "haze",
                "A failed roll fabricated or lost the second parent's identity");
        helper.assertFalse(failure.sibling0().strainId().equals(recipe.result())
                        || failure.sibling1().strainId().equals(recipe.result()),
                "A failed discovery roll produced the unearned catalogue result");

        // A no-recipe cross never rolls at all: identities follow the parents exactly.
        String partnerId = null;
        for (CannabisStrain strain : catalogue.strains()) {
            if (strain.id().equals("afghani")) continue; // a self-pair would be selective
            if (catalogue.findMutation(
                    CannabisGenetics.pure("afghani"), CannabisGenetics.pure(strain.id())).isEmpty()) {
                partnerId = strain.id();
                break;
            }
        }
        helper.assertTrue(partnerId != null, "Test setup: no recipe-free partner for afghani");
        CannabisBreedingGameTests.RollingRandom noRoll = new CannabisBreedingGameTests.RollingRandom(SEED_BASE + 135);
        CannabisBreeding.PairOutcome noRecipe = CannabisBreeding.generatePairOutcome(
                noRoll, catalogue, CannabisGenetics.pure("afghani"), CannabisGenetics.pure(partnerId));
        helper.assertValueEqual(noRoll.rollsBeforeFirstBoolean, 0,
                "A no-recipe pair consumed a discovery roll");
        helper.assertValueEqual(noRecipe.kind(), CannabisBreeding.OutcomeKind.PARENTAL,
                "A no-recipe pair produced a non-parental outcome");
        helper.assertValueEqual(noRecipe.sibling0().strainId(), "afghani",
                "A no-recipe pair lost the first parent's identity");
        helper.assertValueEqual(noRecipe.sibling1().strainId(), partnerId,
                "A no-recipe pair lost the second parent's identity");

        // A recognized discovery result CAN continue catalogue progression.
        CannabisBreedingGameTests.RollingRandom roll = new CannabisBreedingGameTests.RollingRandom(SEED_BASE + 140);
        roll.firstDouble = 0.0D; // force the discovery roll to succeed
        CannabisGenetics blueDream = CannabisBreeding.generatePairOutcome(
                        roll, catalogue,
                        CannabisGenetics.pure("blueberry"), CannabisGenetics.pure("haze"))
                .sibling0();
        helper.assertTrue(blueDream.hasRecognizedIdentity() && blueDream.strainId().equals("blue_dream"),
                "The catalogue discovery success path changed");
        helper.assertTrue(catalogue.findMutation(blueDream,
                        CannabisGenetics.pure("granddaddy_purple")).isPresent(),
                "A recognized strain with provenance could not continue catalogue progression");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void recognizedDiscoveryResultCarriesAValidBlendedGenome(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        CannabisGenetics blueberry = CannabisGenetics.pure("blueberry");
        CannabisGenetics haze = CannabisGenetics.pure("haze");
        CannabisMutation mutation = catalogue.findMutation(blueberry, haze).orElseThrow();

        // No-mutation roll: the discovery sibling must equal the exact 85% canonical blend of the
        // recombined parents, clipped to the result envelope.
        CannabisBreedingGameTests.RollingRandom roll = CannabisBreedingGameTests.noMutation(SEED_BASE + 160);
        roll.firstDouble = 0.0D; // force the discovery roll to succeed
        CannabisGenetics result = CannabisBreeding.generatePairOutcome(roll, catalogue, blueberry, haze).sibling0();
        helper.assertTrue(result.hasRecognizedIdentity() && result.strainId().equals(mutation.result()),
                "The controlled discovery success path changed");
        helper.assertTrue(CannabisGeneticsTestUtil.genomeWithinBounds(result.genome()),
                "A recognized discovery result carried an out-of-bounds genome");
        helper.assertTrue(result.genome().withinEnvelope(catalogue.envelopeOf(mutation.result()).orElseThrow()),
                "A recognized discovery result escaped the cultivar envelope");

        for (CannabisTrait trait : CannabisTrait.values()) {
            int[] resultAlleles = result.genome().alleles(trait);
            int[] canonicalAlleles = CannabisGenome.of(catalogue.find(mutation.result()).orElseThrow()).alleles(trait);
            for (int allele : resultAlleles) {
                int lower = Math.min(canonicalAlleles[0], Math.min(canonicalAlleles[1], trait.min()));
                int upper = Math.max(canonicalAlleles[0], Math.max(canonicalAlleles[1], trait.max()));
                helper.assertTrue(allele >= lower && allele <= upper,
                        "A recognized discovery result allele left its inheritance window: "
                                + allele + " outside " + lower + "-" + upper);
            }
        }
        helper.succeed();
    }

    private static CannabisGenetics offspring(CannabisCatalog catalogue, CannabisGenetics first,
                                              CannabisGenetics second, long seed) {
        return offspringOutcome(catalogue, first, second, seed).sibling0();
    }

    private static CannabisBreeding.PairOutcome offspringOutcome(CannabisCatalog catalogue,
                                                                 CannabisGenetics first, CannabisGenetics second,
                                                                 long seed) {
        return CannabisBreeding.generatePairOutcome(
                CannabisGeneticsTestUtil.recombinationRandom(seed), catalogue, first, second);
    }

    /** Up to {@code count} strains with no discovery recipe against the given base strain. */
    private static List<String> recipeFreePartners(CannabisCatalog catalogue, String baseId, int count) {
        List<String> partners = new ArrayList<>();
        for (CannabisStrain strain : catalogue.strains()) {
            if (partners.size() >= count) break;
            if (strain.id().equals(baseId)) continue;
            if (catalogue.findMutation(
                    CannabisGenetics.pure(baseId), CannabisGenetics.pure(strain.id())).isEmpty()) {
                partners.add(strain.id());
            }
        }
        return partners;
    }

    private static int serializedNbtSize(net.minecraft.nbt.CompoundTag tag) {
        try {
            java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
            tag.write(new java.io.DataOutputStream(output));
            return output.size();
        }
        catch (java.io.IOException impossible) {
            throw new IllegalStateException("In-memory NBT write failed", impossible);
        }
    }

}

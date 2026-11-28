package com.tm.calemicrime.cannabis;

import com.tm.calemicrime.init.InitItems;
import com.tm.calemicrime.main.CCReference;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Tests for the JEI catalogue-breeding identity and the discovery display wording.
 *
 * <p>Identity rules under test: the JEI breeding identity of a recognized cannabis seed is its
 * NAMED strain id only — Breeding Attempts, genome/Quality, Consistency, lineage and other
 * provenance data never change it; distinct named strains stay distinct; seeds without a
 * recognized named strain id keep their full component key and never match a catalogue recipe;
 * a component-less legacy seed keeps resolving to the default legacy strain. The JEI recipe
 * inputs are canonical seeds, so "canonical input key == data-rich seed key" is exactly the
 * condition under which JEI shows the same recipes/uses for both.</p>
 *
 * <p>Display rules under test: every discovery recipe (including A + A -> Z self-recipes) is
 * presented as a catalogue discovery with its chance and the two-sibling-seed success outcome,
 * and no removed hybrid-line terminology (selected hybrid, hybrid line, procedural hybrid,
 * F1/F2/S1/BX, manual pollination, stabilising) appears anywhere in the display.</p>
 */
@GameTestHolder(CCReference.MOD_ID)
@PrefixGameTestTemplate(false)
public class CannabisJeiDisplayGameTests {

    /** Removed-concept sweep for player-facing JEI discovery text. */
    private static final Pattern STALE_TERMS = Pattern.compile(
            "(?i)selected hybrid|hybrid line|procedural hybrid|\\bF1\\b|\\bF2\\b|\\bS1\\b|\\bBX\\b"
                    + "|backcross|pollinat|stabilis");

    private CannabisJeiDisplayGameTests() {
    }

    private static ItemStack seed(CannabisGenetics genetics) {
        return CannabisStacks.seed(genetics);
    }

    private static String identity(CannabisGenetics genetics, CannabisCatalog catalog) {
        return CannabisJeiIdentity.breedingIdentity(seed(genetics), catalog);
    }

    private static CannabisMutation mutationFor(CannabisCatalog catalog, String resultId) {
        return catalog.mutations().stream()
                .filter(mutation -> mutation.result().equals(resultId))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Catalogue is missing a recipe for " + resultId));
    }

    // ------------------------------------------------------------------
    // JEI breeding identity (strainId-based matching)
    // ------------------------------------------------------------------

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void canonicalSeedsResolveToTheirNamedStrainIdentity(GameTestHelper helper) {
        CannabisCatalog catalog = CannabisCatalog.server();
        helper.assertValueEqual(identity(CannabisGenetics.pure("blue_cheese"), catalog),
                CannabisJeiIdentity.strainKey("blue_cheese"),
                "A canonical named seed must resolve to its strain identity");
        helper.assertValueEqual(CannabisJeiIdentity.breedingIdentity(CannabisStacks.seed("haze"), catalog),
                "strain:haze",
                "The seed(String) constructor must produce the same strain identity");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void breedingAttemptsNeverChangeTheJeIBreedingIdentity(GameTestHelper helper) {
        CannabisCatalog catalog = CannabisCatalog.server();
        String base = identity(CannabisGenetics.pure("blue_cheese"), catalog);
        for (int attempts : List.of(0, 1, 5, 50)) {
            helper.assertValueEqual(identity(CannabisGenetics.pure("blue_cheese").withBreedingAttempts(attempts), catalog),
                    base,
                    "Breeding Attempts = " + attempts + " must not change the JEI breeding identity");
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void genomeQualityLineageAndProvenanceNeverChangeTheJeIBreedingIdentity(GameTestHelper helper) {
        CannabisCatalog catalog = CannabisCatalog.server();
        CannabisGenetics base = CannabisGenetics.pure("blue_cheese");
        String baseIdentity = identity(base, catalog);

        // A drifted genome of the same cultivar (different inherited trait values, and
        // therefore a different Quality than the canonical line).
        CannabisGenome drifted = CannabisGenome.with(base.genome(), CannabisTrait.YIELD,
                base.genome().yieldA() + 1, base.genome().yieldB() + 1);
        CannabisGenetics driftedLine = new CannabisGenetics("blue_cheese", "blue_cheese", "",
                CannabisGenetics.MAX_STABILITY, 12, null, drifted,
                List.of(new CannabisLineageStep("blueberry", "cheese", "blue_cheese"),
                        new CannabisLineageStep("blue_cheese", "blue_cheese", "blue_cheese")));
        helper.assertFalse(CannabisQuality.assess(base, catalog).equals(CannabisQuality.assess(driftedLine, catalog)),
                "Test setup: the drifted line must actually score a different Quality");

        helper.assertValueEqual(identity(driftedLine, catalog), baseIdentity,
                "A data-rich seed (drifted genome, Quality, attempts, stored lineage) of the same "
                        + "cultivar must keep the identical JEI breeding identity");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void distinctNamedStrainsKeepDistinctJeIBreedingIdentities(GameTestHelper helper) {
        CannabisCatalog catalog = CannabisCatalog.server();
        String cheese = identity(CannabisGenetics.pure("blue_cheese"), catalog);
        for (String other : List.of("haze", "runtz")) {
            helper.assertFalse(cheese.equals(identity(CannabisGenetics.pure(other), catalog)),
                    "Blue Cheese must not share its JEI identity with " + other);
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void recipeInputsAndDataRichSeedsShareOneJeIBreedingIdentity(GameTestHelper helper) {
        // The JEI recipe inputs are canonical seeds; the lookup works exactly when the
        // canonical input and a player's data-rich seed of the same cultivar share a key.
        CannabisCatalog catalog = CannabisCatalog.server();
        CannabisMutation recipe = mutationFor(catalog, "blue_cheese");
        helper.assertValueEqual(recipe.result(), "blue_cheese", "Test setup: recipe result");
        for (String parent : List.of(recipe.parentA(), recipe.parentB())) {
            ItemStack canonicalInput = CannabisStacks.seed(parent);
            String dataRich = identity(CannabisGenetics.pure(parent).withBreedingAttempts(50), catalog);
            helper.assertValueEqual(CannabisJeiIdentity.breedingIdentity(canonicalInput, catalog), dataRich,
                    "The canonical recipe input of " + parent + " must match a data-rich seed of the same strain");
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void unrecognizedStrainIdsGetNoFabricatedCatalogueIdentity(GameTestHelper helper) {
        CannabisCatalog catalog = CannabisCatalog.server();
        CannabisGenetics unknown = CannabisGenetics.pure("not_a_catalogue_strain");
        helper.assertFalse(catalog.find(unknown.strainId()).isPresent(), "Test setup: id must be unknown");
        String unknownIdentity = identity(unknown, catalog);
        helper.assertValueEqual(unknownIdentity, unknown.componentKey(),
                "An unrecognized strain id must keep its full component key");
        helper.assertFalse(unknownIdentity.equals(CannabisJeiIdentity.strainKey("not_a_catalogue_strain")),
                "No catalogue identity may be fabricated for an unrecognized strain id");
        helper.assertFalse(unknownIdentity.equals(identity(CannabisGenetics.pure("blue_cheese"), catalog)),
                "An unrecognized seed must not inherit another strain's recipes");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void unnamedAndLegacySeedsStayUniqueAndUnmatched(GameTestHelper helper) {
        CannabisCatalog catalog = CannabisCatalog.server();
        // Two unnamed procedural lines (no recognized strain id) stay individually unique and
        // never match a catalogue recipe.
        CannabisStrain blueberry = catalog.find("blueberry").orElseThrow();
        CannabisStrain haze = catalog.find("haze").orElseThrow();
        CannabisGenetics lineA = new CannabisGenetics("", "blueberry", "haze", 20, 0,
                List.of("blueberry", "haze"), CannabisGenome.of(blueberry), List.of());
        CannabisGenetics lineB = new CannabisGenetics("", "blueberry", "haze", 40, 1,
                List.of("blueberry", "haze"), CannabisGenome.of(haze), List.of());
        String identityA = identity(lineA, catalog);
        String identityB = identity(lineB, catalog);
        helper.assertFalse(identityA.equals(identityB),
                "Two unnamed lines with different data must stay distinct JEI ingredients");
        for (String strainId : List.of("blueberry", "haze", "blue_cheese")) {
            helper.assertFalse(identityA.equals(CannabisJeiIdentity.strainKey(strainId)),
                    "An unnamed line must not match the catalogue identity of " + strainId);
        }
        // A component-less legacy seed keeps resolving to the default legacy strain, exactly
        // as the previous full-component matching did.
        ItemStack plain = new ItemStack(InitItems.CANNABIS_SEEDS.get());
        helper.assertValueEqual(CannabisJeiIdentity.breedingIdentity(plain, catalog),
                CannabisJeiIdentity.strainKey(CannabisGenetics.DEFAULT_STRAIN),
                "A legacy seed without genetics must keep matching the default legacy strain");
        helper.succeed();
    }

    // ------------------------------------------------------------------
    // Discovery display wording (current model only)
    // ------------------------------------------------------------------

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void crossRecipeDisplaysAsNamedCultivarCatalogueDiscovery(GameTestHelper helper) {
        CannabisCatalog catalog = CannabisCatalog.server();
        CannabisMutation recipe = mutationFor(catalog, "blue_cheese");
        helper.assertValueEqual(recipe.parentA(), "blueberry", "Test setup: parent A");
        helper.assertValueEqual(recipe.parentB(), "cheese", "Test setup: parent B");
        helper.assertValueEqual(recipe.chance(), 0.29F, "Test setup: discovery chance");

        String header = CannabisDiscoveryText.header();
        String chance = CannabisDiscoveryText.chance(recipe);
        String success = CannabisDiscoveryText.success();
        helper.assertValueEqual(header, "Catalogue discovery", "The discovery banner wording");
        helper.assertValueEqual(chance, "Chance: 29%", "The chance line wording");
        helper.assertValueEqual(success, "Produces 2 sibling seeds", "The success line wording");

        // The result is presented as its named cultivar, never as a generic hybrid.
        CannabisStrain result = catalog.find(recipe.result()).orElseThrow();
        helper.assertValueEqual(result.displayName(), "Blue Cheese", "Test setup: result display name");
        sweepStale(helper, header, chance, success, result.displayName());
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void selfRecipeDisplaysAsCatalogueDiscoveryNotSelectiveBreeding(GameTestHelper helper) {
        CannabisCatalog catalog = CannabisCatalog.server();
        CannabisMutation self = mutationFor(catalog, "cheese");
        helper.assertValueEqual(self.parentA(), "skunk_1", "Test setup: self-recipe parent A");
        helper.assertValueEqual(self.parentB(), "skunk_1", "Test setup: self-recipe parent B");
        helper.assertValueEqual(self.chance(), 0.38F, "Test setup: self-recipe chance");

        String header = CannabisDiscoveryText.header();
        String chance = CannabisDiscoveryText.chance(self);
        String success = CannabisDiscoveryText.success();
        helper.assertValueEqual(header, "Catalogue discovery",
                "A + A -> Z must display as a catalogue discovery");
        helper.assertValueEqual(chance, "Chance: 38%", "The self-recipe chance line wording");
        helper.assertValueEqual(success, "Produces 2 sibling seeds", "The self-recipe success line wording");
        String text = header + " " + chance + " " + success;
        helper.assertFalse(text.toLowerCase().contains("selective"),
                "An A + A -> Z self-recipe must not be described as selective breeding");
        sweepStale(helper, header, chance, success);
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void noRemovedHybridTerminologyInAnyDiscoveryDisplay(GameTestHelper helper) {
        for (CannabisMutation recipe : CannabisCatalog.server().mutations()) {
            String text = CannabisDiscoveryText.header() + " " + CannabisDiscoveryText.chance(recipe)
                    + " " + CannabisDiscoveryText.success();
            helper.assertFalse(STALE_TERMS.matcher(text).find(),
                    "Stale hybrid-line terminology in the JEI discovery display for "
                            + recipe.parentA() + " + " + recipe.parentB() + " -> " + recipe.result() + ": " + text);
        }
        helper.succeed();
    }

    private static void sweepStale(GameTestHelper helper, String... lines) {
        for (String line : lines) {
            helper.assertFalse(STALE_TERMS.matcher(line).find(),
                    "Stale hybrid-line terminology in the JEI discovery display: " + line);
        }
    }
}

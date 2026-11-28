package com.tm.calemicrime.cannabis;

import com.tm.calemicrime.init.InitDataComponents;
import com.tm.calemicrime.main.CCReference;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * Tests for the named-strain lineage carried by {@link CannabisGenetics}: the complete ordered
 * route of named breeding steps that actually produced a seed. Lineage is history only - it must
 * never affect genetics, Quality, discovery, Tier, mutation, or pairing.
 */
@GameTestHolder(CCReference.MOD_ID)
@PrefixGameTestTemplate(false)
public class CannabisLineageStepsGameTests {

    private static CannabisLineageStep step(String parentA, String parentB, String result) {
        return new CannabisLineageStep(parentA, parentB, result);
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void foundationStrainsStartWithEmptyLineage(GameTestHelper helper) {
        // northern_lights_5 is a recipe result, but a foundation seed of it still starts empty:
        // lineage records the route actually used, never catalogue-inferred ancestry.
        for (String id : List.of("afghani", "thai", "northern_lights_5", "skunk_1", "runtz")) {
            helper.assertTrue(CannabisGenetics.pure(id).lineage().isEmpty(),
                    "Foundation seed " + id + " must start with an empty lineage");
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void firstGenerationDiscoveryStoresExactlyItsStep(GameTestHelper helper) {
        CannabisBreeding.PairOutcome outcome = CannabisBreedingGameTests.forcedSuccessOutcome(
                CannabisGenetics.pure("afghani"), CannabisGenetics.pure("thai"), 101);
        helper.assertValueEqual(outcome.kind(), CannabisBreeding.OutcomeKind.DISCOVERY_SUCCESS,
                "The forced roll must discover");
        helper.assertValueEqual(outcome.discoveredStrainId(), "northern_lights_5",
                "The wrong catalogue result was discovered");
        List<CannabisLineageStep> expected = List.of(step("afghani", "thai", "northern_lights_5"));
        helper.assertValueEqual(outcome.sibling0().lineage(), expected,
                "A first-generation discovery must store exactly its own step");
        helper.assertValueEqual(outcome.sibling1().lineage(), expected,
                "The second sibling must store the same step");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void multiGenerationDiscoveriesRetainTheCompleteRoute(GameTestHelper helper) {
        CannabisGenetics nl5 = CannabisBreedingGameTests.forcedSuccessOutcome(
                CannabisGenetics.pure("afghani"), CannabisGenetics.pure("thai"), 201).sibling0();
        helper.assertValueEqual(nl5.strainId(), "northern_lights_5", "First discovery failed");

        CannabisGenetics nl5Haze = CannabisBreedingGameTests.forcedSuccessOutcome(
                nl5, CannabisGenetics.pure("haze"), 202).sibling0();
        helper.assertValueEqual(nl5Haze.strainId(), "nl5_haze", "Second discovery failed");

        CannabisGenetics superSilver = CannabisBreedingGameTests.forcedSuccessOutcome(
                nl5Haze, CannabisGenetics.pure("skunk_1"), 203).sibling0();
        helper.assertValueEqual(superSilver.strainId(), "super_silver_haze", "Third discovery failed");

        helper.assertValueEqual(superSilver.lineage(), List.of(
                        step("afghani", "thai", "northern_lights_5"),
                        step("northern_lights_5", "haze", "nl5_haze"),
                        step("nl5_haze", "skunk_1", "super_silver_haze")),
                "A multi-generation discovery must retain the complete route in order");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void independentParentalBranchesAreBothRetained(GameTestHelper helper) {
        CannabisGenetics doSiDos = CannabisBreedingGameTests.forcedSuccessOutcome(
                CannabisGenetics.pure("girl_scout_cookies"), CannabisGenetics.pure("face_off_og"), 301).sibling0();
        helper.assertValueEqual(doSiDos.strainId(), "do_si_dos", "First branch discovery failed");

        CannabisGenetics purplePunch = CannabisBreedingGameTests.forcedSuccessOutcome(
                CannabisGenetics.pure("larry_og"), CannabisGenetics.pure("granddaddy_purple"), 302).sibling0();
        helper.assertValueEqual(purplePunch.strainId(), "purple_punch", "Second branch discovery failed");

        CannabisGenetics slurricane = CannabisBreedingGameTests.forcedSuccessOutcome(
                doSiDos, purplePunch, 303).sibling0();
        helper.assertValueEqual(slurricane.strainId(), "slurricane", "The branch merge discovery failed");

        helper.assertValueEqual(slurricane.lineage(), List.of(
                        step("girl_scout_cookies", "face_off_og", "do_si_dos"),
                        step("larry_og", "granddaddy_purple", "purple_punch"),
                        step("do_si_dos", "purple_punch", "slurricane")),
                "Both independently built parental branches must be retained in the child's route");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void selfRecipeDiscoveryMergesParentLineageOnce(GameTestHelper helper) {
        CannabisGenetics cheese = CannabisBreedingGameTests.forcedSuccessOutcome(
                CannabisGenetics.pure("skunk_1"), CannabisGenetics.pure("skunk_1"), 401).sibling0();
        helper.assertValueEqual(cheese.strainId(), "cheese", "The self-recipe discovery failed");
        helper.assertValueEqual(cheese.lineage(), List.of(step("skunk_1", "skunk_1", "cheese")),
                "A self-recipe must merge the parent's lineage once, not duplicate it");

        CannabisGenetics exodus = CannabisBreedingGameTests.forcedSuccessOutcome(
                cheese, cheese, 402).sibling0();
        helper.assertValueEqual(exodus.strainId(), "exodus_cheese", "The second self-recipe discovery failed");
        helper.assertValueEqual(exodus.lineage(), List.of(
                        step("skunk_1", "skunk_1", "cheese"),
                        step("cheese", "cheese", "exodus_cheese")),
                "The self-recipe chain must not duplicate the parent's existing lineage");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void selectiveBreedingLeavesLineageUnchanged(GameTestHelper helper) {
        CannabisGenetics dream = CannabisBreedingGameTests.forcedSuccessOutcome(
                CannabisGenetics.pure("blueberry"), CannabisGenetics.pure("haze"), 501).sibling0();
        helper.assertValueEqual(dream.strainId(), "blue_dream", "The discovery failed");
        List<CannabisLineageStep> route = List.of(step("blueberry", "haze", "blue_dream"));
        helper.assertValueEqual(dream.lineage(), route, "The discovery must store its route");

        // blue_dream has no self-recipe: this is ordinary selective same-strain breeding.
        CannabisBreeding.PairOutcome outcome = CannabisBreeding.generatePairOutcome(
                new CannabisBreedingGameTests.RollingRandom(502), CannabisCatalog.server(), dream, dream);
        helper.assertValueEqual(outcome.kind(), CannabisBreeding.OutcomeKind.SELECTIVE,
                "Same-cultivar breeding without a self-recipe must be selective");
        helper.assertValueEqual(outcome.sibling0().strainId(), "blue_dream",
                "Selective breeding must keep the cultivar identity");
        helper.assertValueEqual(outcome.sibling0().lineage(), route,
                "Selective breeding is not a named-strain discovery and must not append a step");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void failedDiscoveryKeepsEachParentLineageSeparately(GameTestHelper helper) {
        CannabisGenetics diesel = CannabisBreedingGameTests.forcedSuccessOutcome(
                CannabisGenetics.pure("chemdawg_91"), CannabisGenetics.pure("super_skunk"), 601).sibling0();
        helper.assertValueEqual(diesel.strainId(), "sour_diesel", "First branch discovery failed");

        CannabisGenetics tangie = CannabisBreedingGameTests.forcedSuccessOutcome(
                CannabisGenetics.pure("california_orange"), CannabisGenetics.pure("skunk_1"), 602).sibling0();
        helper.assertValueEqual(tangie.strainId(), "tangie", "Second branch discovery failed");

        // sour_diesel x tangie has a recipe (sour_tangie), so a roll happens and is forced to fail.
        CannabisBreeding.PairOutcome failed = CannabisBreedingGameTests.forcedFailureOutcome(diesel, tangie, 603);
        helper.assertValueEqual(failed.kind(), CannabisBreeding.OutcomeKind.PARENTAL,
                "The forced failure must produce the parental outcome");
        helper.assertValueEqual(failed.sibling0().lineage(), diesel.lineage(),
                "The sour_diesel offspring must keep only sour_diesel's lineage");
        helper.assertValueEqual(failed.sibling1().lineage(), tangie.lineage(),
                "The tangie offspring must keep only tangie's lineage");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void noRecipeCrossKeepsEachParentLineageSeparately(GameTestHelper helper) {
        CannabisGenetics nl5 = CannabisBreedingGameTests.forcedSuccessOutcome(
                CannabisGenetics.pure("afghani"), CannabisGenetics.pure("thai"), 701).sibling0();
        helper.assertValueEqual(nl5.strainId(), "northern_lights_5", "First discovery failed");
        CannabisGenetics dream = CannabisBreedingGameTests.forcedSuccessOutcome(
                CannabisGenetics.pure("blueberry"), CannabisGenetics.pure("haze"), 702).sibling0();
        helper.assertValueEqual(dream.strainId(), "blue_dream", "Second discovery failed");

        // northern_lights_5 x blue_dream has no recipe: no roll at all.
        CannabisBreedingGameTests.RollingRandom rolling = new CannabisBreedingGameTests.RollingRandom(703);
        CannabisBreeding.PairOutcome noRecipe = CannabisBreeding.generatePairOutcome(
                rolling, CannabisCatalog.server(), nl5, dream);
        helper.assertValueEqual(noRecipe.kind(), CannabisBreeding.OutcomeKind.PARENTAL,
                "A no-recipe cross must produce the parental outcome");
        helper.assertValueEqual(rolling.rollsBeforeFirstBoolean, 0,
                "A no-recipe cross must perform no discovery roll");
        helper.assertValueEqual(noRecipe.sibling0().lineage(), nl5.lineage(),
                "The northern_lights_5 offspring must keep only its own lineage");
        helper.assertValueEqual(noRecipe.sibling1().lineage(), dream.lineage(),
                "The blue_dream offspring must keep only its own lineage");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void bothSiblingsReceiveTheSameNamedLineage(GameTestHelper helper) {
        CannabisGenetics zkittlez = CannabisBreedingGameTests.forcedSuccessOutcome(
                CannabisGenetics.pure("grape_ape"), CannabisGenetics.pure("grapefruit"), 801).sibling0();
        helper.assertValueEqual(zkittlez.strainId(), "zkittlez", "First discovery failed");
        CannabisGenetics gelato = CannabisBreedingGameTests.forcedSuccessOutcome(
                CannabisGenetics.pure("sunset_sherbet"), CannabisGenetics.pure("thin_mint_gsc"), 802).sibling0();
        helper.assertValueEqual(gelato.strainId(), "gelato_41", "Second discovery failed");

        CannabisBreeding.PairOutcome runtz = CannabisBreedingGameTests.forcedSuccessOutcome(zkittlez, gelato, 803);
        helper.assertValueEqual(runtz.kind(), CannabisBreeding.OutcomeKind.DISCOVERY_SUCCESS,
                "The runtz discovery must succeed");
        helper.assertValueEqual(runtz.discoveredStrainId(), "runtz", "The wrong catalogue result was discovered");
        List<CannabisLineageStep> route = List.of(
                step("grape_ape", "grapefruit", "zkittlez"),
                step("sunset_sherbet", "thin_mint_gsc", "gelato_41"),
                step("zkittlez", "gelato_41", "runtz"));
        helper.assertValueEqual(runtz.sibling0().lineage(), route,
                "The runtz route must retain every generation actually used");
        helper.assertValueEqual(runtz.sibling1().lineage(), runtz.sibling0().lineage(),
                "Both siblings of a successful discovery must receive the same named lineage");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void lineageSurvivesSerializationRoundTrips(GameTestHelper helper) {
        CannabisGenetics nl5 = CannabisBreedingGameTests.forcedSuccessOutcome(
                CannabisGenetics.pure("afghani"), CannabisGenetics.pure("thai"), 901).sibling0();
        CannabisGenetics nl5Haze = CannabisBreedingGameTests.forcedSuccessOutcome(
                nl5, CannabisGenetics.pure("haze"), 902).sibling0();
        CannabisGenetics superSilver = CannabisBreedingGameTests.forcedSuccessOutcome(
                nl5Haze, CannabisGenetics.pure("skunk_1"), 903).sibling0();
        helper.assertValueEqual(superSilver.lineage().size(), 3, "Test setup: expected a 3-step route");

        // NBT / codec round-trip.
        var encoded = CannabisGenetics.CODEC.encodeStart(NbtOps.INSTANCE, superSilver).result().orElseThrow();
        CannabisGenetics restored = CannabisGenetics.CODEC.parse(NbtOps.INSTANCE, encoded).result().orElseThrow();
        helper.assertTrue(restored.equals(superSilver),
                "The NBT codec round-trip changed the genetics");
        helper.assertValueEqual(restored.lineage(), superSilver.lineage(),
                "The NBT codec round-trip lost the lineage");

        // Network / stream round-trip.
        ByteBuf buffer = Unpooled.buffer();
        try {
            CannabisGenetics.STREAM_CODEC.encode(buffer, superSilver);
            CannabisGenetics network = CannabisGenetics.STREAM_CODEC.decode(buffer);
            helper.assertTrue(network.equals(superSilver),
                    "The network codec round-trip changed the genetics");
            helper.assertValueEqual(network.lineage(), superSilver.lineage(),
                    "The network codec round-trip lost the lineage");
        }
        finally {
            buffer.release();
        }

        // ItemStack component round-trip (seeds persist through the genetics component).
        ItemStack seed = CannabisStacks.seed(superSilver);
        CannabisGenetics onSeed = seed.get(InitDataComponents.CANNABIS_GENETICS.get());
        helper.assertValueEqual(onSeed.lineage(), superSilver.lineage(),
                "The seed's genetics component lost the lineage");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void repeatedSelectiveBreedingDoesNotGrowLineage(GameTestHelper helper) {
        CannabisGenetics dream = CannabisBreedingGameTests.forcedSuccessOutcome(
                CannabisGenetics.pure("blueberry"), CannabisGenetics.pure("haze"), 1001).sibling0();
        helper.assertValueEqual(dream.strainId(), "blue_dream", "The discovery failed");
        List<CannabisLineageStep> route = List.of(step("blueberry", "haze", "blue_dream"));

        CannabisGenetics line = dream;
        for (int generation = 1; generation <= 5; generation++) {
            line = CannabisBreeding.generatePairOutcome(
                    new CannabisBreedingGameTests.RollingRandom(1000L + generation),
                    CannabisCatalog.server(), line, line).sibling0();
            helper.assertValueEqual(line.strainId(), "blue_dream",
                    "Generation " + generation + " lost the cultivar identity");
            helper.assertValueEqual(line.lineage(), route,
                    "Generation " + generation + " of selective breeding changed the lineage");
            helper.assertValueEqual(line.lineage().size(), 1,
                    "Selective breeding must not make the lineage grow");
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void actualRouteIsStoredNotCatalogueReconstruction(GameTestHelper helper) {
        // The catalogue records one canonical ordering per recipe, but a player may breed the
        // pair in either order. Two northern_lights_5 seeds built the opposite ways must retain
        // the routes that were actually used - a catalogue reconstruction could not tell them
        // apart.
        CannabisGenetics routeA = CannabisBreedingGameTests.forcedSuccessOutcome(
                CannabisGenetics.pure("afghani"), CannabisGenetics.pure("thai"), 1101).sibling0();
        CannabisGenetics routeB = CannabisBreedingGameTests.forcedSuccessOutcome(
                CannabisGenetics.pure("thai"), CannabisGenetics.pure("afghani"), 1102).sibling0();
        helper.assertValueEqual(routeA.strainId(), "northern_lights_5", "First route discovery failed");
        helper.assertValueEqual(routeB.strainId(), "northern_lights_5", "Reversed route discovery failed");
        helper.assertValueEqual(routeA.lineage(), List.of(step("afghani", "thai", "northern_lights_5")),
                "The stored lineage must record the route that was actually used");
        helper.assertValueEqual(routeB.lineage(), List.of(step("thai", "afghani", "northern_lights_5")),
                "The reversed route must be stored as reversed");
        helper.assertFalse(routeA.lineage().equals(routeB.lineage()),
                "Two seeds of the same strain built different ways must retain different routes");
        helper.succeed();
    }
}

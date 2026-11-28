package com.tm.calemicrime.cannabis;

import com.tm.calemicrime.main.CCReference;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * GameTests for the graph-derived Player Tier: the authored tier field is gone, every cultivar's
 * tier comes from its breeding-graph depth, the depth is acyclic, and all 110 strains are reachable.
 */
@GameTestHolder(CCReference.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CannabisTierGameTests {

    private CannabisTierGameTests() {
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void everyStrainHasAGraphDerivedDepthAndTier(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        helper.assertValueEqual(catalogue.strains().size(), 110, "Unexpected strain count");
        for (CannabisStrain strain : catalogue.strains()) {
            java.util.Optional<Integer> depth = catalogue.depthOf(strain.id());
            helper.assertTrue(depth.isPresent(), "Strain " + strain.id() + " has no graph depth");
            int value = depth.orElseThrow();
            helper.assertTrue(value >= 0, "Strain " + strain.id() + " has a negative depth");
            if (strain.foundation()) {
                helper.assertValueEqual(value, 0, "Foundation " + strain.id() + " is not depth 0");
            }
            helper.assertTrue(catalogue.playerTierLabel(strain.id()).isPresent(),
                    "Strain " + strain.id() + " has no player tier label");
            helper.assertValueEqual(CannabisCatalog.playerTier(value), Math.min(value, 4) + 1,
                    "The depth-to-tier mapping changed for " + strain.id());
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void tierMappingIsClampedAtTierFive(GameTestHelper helper) {
        helper.assertValueEqual(CannabisCatalog.playerTier(0), 1, "Depth 0 must be Tier 1");
        helper.assertValueEqual(CannabisCatalog.playerTier(1), 2, "Depth 1 must be Tier 2");
        helper.assertValueEqual(CannabisCatalog.playerTier(2), 3, "Depth 2 must be Tier 3");
        helper.assertValueEqual(CannabisCatalog.playerTier(3), 4, "Depth 3 must be Tier 4");
        helper.assertValueEqual(CannabisCatalog.playerTier(4), 5, "Depth 4 must be Tier 5");
        helper.assertValueEqual(CannabisCatalog.playerTier(5), 5, "Depth 5 must clamp to Tier 5");
        helper.assertValueEqual(CannabisCatalog.playerTier(100), 5, "Deep lines must clamp to Tier 5");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void previouslyShortcutStrainsCarryTheirActualDepth(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        // The old authored tier field listed these strains one or two tiers deeper than their real
        // breeding graph position; the graph-derived tier must reflect reality.
        for (String id : List.of("grape_kush", "purple_kush", "trainwreck_haze", "og_haze",
                "chem_haze", "la_confidential", "motorbreath", "purple_trainwreck", "blue_trainwreck")) {
            helper.assertValueEqual(catalogue.depthOf(id).orElseThrow(), 1,
                    "Strain " + id + " must sit at graph depth 1 (Tier 2)");
        }
        for (String id : List.of("gmo", "tropicana_cookies", "gods_gift", "purple_dream")) {
            helper.assertValueEqual(catalogue.depthOf(id).orElseThrow(), 2,
                    "Strain " + id + " must sit at graph depth 2 (Tier 3)");
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void everyStrainIsReachableThroughRecipes(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        CannabisValidationReport report = catalogue.validation();
        helper.assertTrue(report.valid(), "The bundled catalogue failed validation: " + report.errors());
        helper.assertValueEqual(report.reachable().size(), 110, "Not every strain is reachable");
        for (CannabisStrain strain : catalogue.strains()) {
            helper.assertTrue(report.reachable().contains(strain.id()),
                    "Strain " + strain.id() + " is unreachable");
            if (strain.foundation()) {
                helper.assertTrue(catalogue.mutations().stream().noneMatch(m -> m.result().equals(strain.id())),
                        "Foundation " + strain.id() + " appears as a recipe result");
            }
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void depthsMatchTheRecipeGraphAndAreAcyclic(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        // For every non-foundation strain: depth == max(parent depths) + 1. A cycle would make this
        // fixpoint unstable and the depth unresolved.
        for (CannabisStrain strain : catalogue.strains()) {
            if (strain.foundation()) continue;
            List<CannabisMutation> recipes = catalogue.mutations().stream()
                    .filter(recipe -> recipe.result().equals(strain.id())).toList();
            helper.assertFalse(recipes.isEmpty(), "Non-foundation " + strain.id() + " has no recipe");
            int expected = 0;
            for (CannabisMutation recipe : recipes) {
                expected = Math.max(expected, catalogue.depthOf(recipe.parentA()).orElseThrow() + 1);
                expected = Math.max(expected, catalogue.depthOf(recipe.parentB()).orElseThrow() + 1);
            }
            helper.assertValueEqual(catalogue.depthOf(strain.id()).orElseThrow(), expected,
                    "The graph depth of " + strain.id() + " does not match its parents");
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void cyclicCataloguesAreRejected(GameTestHelper helper) {
        CannabisCatalog server = CannabisCatalog.server();
        CannabisStrain a = server.find("blueberry").orElseThrow();
        CannabisStrain b = server.find("haze").orElseThrow();
        // Both non-foundation, each the result of the other: a genuine cycle in the breeding graph.
        CannabisStrain aChild = new CannabisStrain(a.id(), a.displayName(), a.growTime(), a.flowerTime(),
                a.minHeight(), a.maxHeight(), a.yield(), a.minThc(), a.maxThc(),
                a.foliageTint(), a.budTint(), a.visualVariant(), false, a.lineageNote());
        CannabisStrain bChild = new CannabisStrain(b.id(), b.displayName(), b.growTime(), b.flowerTime(),
                b.minHeight(), b.maxHeight(), b.yield(), b.minThc(), b.maxThc(),
                b.foliageTint(), b.budTint(), b.visualVariant(), false, b.lineageNote());

        var cyclic = CannabisCatalog.create(List.of(aChild, bChild), List.of(
                new CannabisMutation("haze", "blueberry", "blueberry", 0.5F, "cycle test"),
                new CannabisMutation("blueberry", "haze", "haze", 0.5F, "cycle test")));
        helper.assertTrue(cyclic.error().isPresent(),
                "A cyclic breeding graph was accepted");
        helper.succeed();
    }
}

package com.tm.calemicrime.cannabis;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import com.tm.calemicrime.main.CCReference;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Migration guarantees: historical genetics records (including the removed F/S/BX fields) must
 * load safely, migrate deterministically, and never become fatal on read.
 */
@GameTestHolder(CCReference.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CannabisMigrationGameTests {

    private CannabisMigrationGameTests() {
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void legacyGeneticsMigrateDeterministicallyToTheSameGenome(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();

        java.util.Optional<CannabisGenetics> first = parseLegacy("blueberry", "haze", "F2", 35, "");
        java.util.Optional<CannabisGenetics> second = parseLegacy("blueberry", "haze", "F2", 35, "");
        helper.assertTrue(first.isPresent() && second.isPresent(),
                "A legitimate historical genetics record was rejected during migration");
        helper.assertValueEqual(first.orElseThrow(), second.orElseThrow(),
                "Identical legacy genetics migrated to different identities");
        CannabisGenetics migrated = first.orElseThrow();
        CannabisGenome expected = CannabisGenome.blendAnchors(
                CannabisGenome.of(catalogue.find("blueberry").orElseThrow()),
                CannabisGenome.of(catalogue.find("haze").orElseThrow()));
        helper.assertValueEqual(migrated.genome(), expected,
                "The legacy hybrid genome was not the deterministic midparent blend of its anchors");
        helper.assertValueEqual(migrated.stability(), 35,
                "Legacy consistency was not preserved through migration");

        for (int repeat = 0; repeat < 4; repeat++) {
            helper.assertValueEqual(parseLegacy("blueberry", "haze", "F2", 35, "")
                            .orElseThrow().genome(), migrated.genome(),
                    "Legacy genome migration rerolled on load " + repeat);
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void legacyPureAndRecognizedLinesMigrateToTheirCanonicalBaseline(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();

        CannabisGenetics pure = parseLegacy("afghani", "", "", -1, "").orElseThrow();
        helper.assertValueEqual(pure.strainId(), "afghani", "The legacy pure inference changed");
        helper.assertValueEqual(pure.genome(), CannabisGenome.of(catalogue.find("afghani").orElseThrow()),
                "A legacy pure line did not migrate to its canonical genome baseline");

        JsonObject recognized = new JsonObject();
        recognized.addProperty("strain_id", "blue_dream");
        recognized.addProperty("primary", "blueberry");
        recognized.addProperty("secondary", "haze");
        recognized.addProperty("generation", "F1");
        recognized.addProperty("stability", 100);
        java.util.Optional<CannabisGenetics> recognizedResult =
                CannabisGenetics.CODEC.parse(JsonOps.INSTANCE, recognized).result();
        helper.assertTrue(recognizedResult.isPresent(),
                "A historical recognized genetics record was rejected");
        CannabisGenetics migrated = recognizedResult.orElseThrow();
        helper.assertValueEqual(migrated.strainId(), "blue_dream",
                "The legacy recognized identity was lost");
        helper.assertTrue(migrated.isPure(),
                "A legacy recognized line with anchors did not migrate to its pure identity");
        helper.assertValueEqual(migrated.genome(), CannabisGenome.of(catalogue.find("blue_dream").orElseThrow()),
                "A legacy recognized line did not migrate to its cultivar's canonical genome");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void removedFsbxFieldsAreLoadedAndDroppedSafely(GameTestHelper helper) {
        // Every removed field present at once: the record must still decode and the fields must be
        // gone from the re-encoded form.
        java.util.Optional<CannabisGenetics> migrated = parseLegacy("blueberry", "haze", "F1", 20, "blueberry");
        helper.assertTrue(migrated.isPresent(),
                "A historical record carrying the removed F/S/BX fields was rejected");
        CannabisGenetics genetics = migrated.orElseThrow();
        helper.assertFalse(genetics.toString().contains("F1"),
                "The removed generation field survived migration: " + genetics);
        helper.assertValueEqual(genetics.stability(), 20,
                "The remaining consistency value was lost");

        var encoded = (com.google.gson.JsonObject) CannabisGenetics.CODEC.encodeStart(
                JsonOps.INSTANCE, genetics).result().orElseThrow();
        helper.assertFalse(encoded.has("generation"),
                "The re-encoded record still writes the removed generation field");
        helper.assertFalse(encoded.has("backcross_target"),
                "The re-encoded record still writes the removed backcross_target field");

        // A record with an invalid stability is malformed and must be rejected, not crash.
        JsonObject malformed = new JsonObject();
        malformed.addProperty("primary", "blueberry");
        malformed.addProperty("secondary", "haze");
        malformed.addProperty("stability", 500);
        helper.assertTrue(CannabisGenetics.CODEC.parse(JsonOps.INSTANCE, malformed).result().isEmpty(),
                "An out-of-range legacy consistency was accepted");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void threeFieldLegacyGeneticsStillMigrate(GameTestHelper helper) {
        java.util.Optional<CannabisGenetics> hybrid = parseMinimal("blueberry", "haze");
        helper.assertTrue(hybrid.isPresent(),
                "The legacy three-field hybrid representation was rejected");
        CannabisGenetics migrated = hybrid.orElseThrow();
        helper.assertFalse(migrated.hasRecognizedIdentity(),
                "A legacy hybrid line gained an identity it did not have");
        helper.assertValueEqual(migrated.stability(), CannabisGenetics.FRESH_CROSS_CONSISTENCY,
                "The legacy hybrid line lost its inferred baseline consistency");

        java.util.Optional<CannabisGenetics> pure = parseMinimal("thai", "");
        helper.assertTrue(pure.isPresent(),
                "The legacy three-field pure representation was rejected");
        helper.assertValueEqual(pure.orElseThrow().strainId(), "thai",
                "The legacy three-field pure line lost its inferred identity");
        helper.assertValueEqual(pure.orElseThrow().stability(),
                CannabisGenetics.MAX_STABILITY, "The legacy three-field pure line lost its stability");
        helper.succeed();
    }

    private static java.util.Optional<CannabisGenetics> parseLegacy(String primary, String secondary,
                                                                    String generation, int stability,
                                                                    String backcrossTarget) {
        JsonObject value = new JsonObject();
        value.addProperty("primary", primary);
        if (!secondary.isEmpty()) value.addProperty("secondary", secondary);
        if (!generation.isEmpty()) value.addProperty("generation", generation);
        if (stability >= 0) value.addProperty("stability", stability);
        if (!backcrossTarget.isEmpty()) value.addProperty("backcross_target", backcrossTarget);
        return CannabisGenetics.CODEC.parse(JsonOps.INSTANCE, value).result();
    }

    private static java.util.Optional<CannabisGenetics> parseMinimal(String primary, String secondary) {
        JsonObject value = new JsonObject();
        value.addProperty("primary", primary);
        if (!secondary.isEmpty()) value.addProperty("secondary", secondary);
        return CannabisGenetics.CODEC.parse(JsonOps.INSTANCE, value).result();
    }
}

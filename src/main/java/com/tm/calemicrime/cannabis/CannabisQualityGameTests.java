package com.tm.calemicrime.cannabis;

import com.tm.calemicrime.main.CCReference;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * GameTests for the deterministic baseline-relative Quality model: canonical lines score exactly
 * zero, the grade bands are exact, Tier never participates, and every cultivar's envelope corner
 * reaches the Exceptional band.
 */
@GameTestHolder(CCReference.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CannabisQualityGameTests {

    private CannabisQualityGameTests() {
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void everyCanonicalCultivarIsExactlyStandard(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        for (CannabisStrain strain : catalogue.strains()) {
            CannabisQuality.Assessment assessment =
                    CannabisQuality.assess(CannabisGenetics.pure(strain.id()), catalogue);
            helper.assertValueEqual(assessment.relativeScorePercent(), 0.0F,
                    "Canonical " + strain.id() + " did not score exactly zero against its own baseline: "
                            + assessment.relativeScorePercent());
            helper.assertValueEqual(assessment.grade(), CannabisQuality.Grade.STANDARD,
                    "Canonical " + strain.id() + " was not graded Standard");
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void gradeThresholdsAreExactAndInclusiveOnTheUpperBound(GameTestHelper helper) {
        helper.assertValueEqual(CannabisQuality.Grade.of(4.999F), CannabisQuality.Grade.STANDARD,
                "Just below 5 must remain Standard");
        helper.assertValueEqual(CannabisQuality.Grade.of(CannabisQuality.SELECTED_THRESHOLD),
                CannabisQuality.Grade.SELECTED, "Exactly 5 must be Selected");
        helper.assertValueEqual(CannabisQuality.Grade.of(11.999F), CannabisQuality.Grade.SELECTED,
                "Just below 12 must remain Selected");
        helper.assertValueEqual(CannabisQuality.Grade.of(CannabisQuality.SUPERIOR_THRESHOLD),
                CannabisQuality.Grade.SUPERIOR, "Exactly 12 must be Superior");
        helper.assertValueEqual(CannabisQuality.Grade.of(24.999F), CannabisQuality.Grade.SUPERIOR,
                "Just below 25 must remain Superior");
        helper.assertValueEqual(CannabisQuality.Grade.of(CannabisQuality.ELITE_THRESHOLD),
                CannabisQuality.Grade.ELITE, "Exactly 25 must be Elite");
        helper.assertValueEqual(CannabisQuality.Grade.of(37.999F), CannabisQuality.Grade.ELITE,
                "Just below 38 must remain Elite");
        helper.assertValueEqual(CannabisQuality.Grade.of(CannabisQuality.EXCEPTIONAL_THRESHOLD),
                CannabisQuality.Grade.EXCEPTIONAL, "Exactly 38 must be Exceptional");
        helper.assertValueEqual(CannabisQuality.Grade.of(99.0F), CannabisQuality.Grade.EXCEPTIONAL,
                "Unbounded scores must stay Exceptional");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void tierNeverParticipatesInQuality(GameTestHelper helper) {
        // The same cultivar, identical genome, at two different catalogue depths (Tier 1 vs Tier 2):
        // the score must be identical because Tier is not an input to Quality.
        CannabisStrain nl5 = CannabisCatalog.server().find("northern_lights_5").orElseThrow();
        CannabisStrain blueberry = CannabisCatalog.server().find("blueberry").orElseThrow();
        CannabisStrain haze = CannabisCatalog.server().find("haze").orElseThrow();

        CannabisStrain foundationNl5 = new CannabisStrain(nl5.id(), nl5.displayName(), nl5.growTime(),
                nl5.flowerTime(), nl5.minHeight(), nl5.maxHeight(), nl5.yield(), nl5.minThc(), nl5.maxThc(),
                nl5.foliageTint(), nl5.budTint(), nl5.visualVariant(), true, nl5.lineageNote());
        CannabisCatalog tier1 = CannabisCatalog.create(
                List.of(foundationNl5, blueberry, haze), List.of()).getOrThrow();
        CannabisStrain childNl5 = new CannabisStrain(nl5.id(), nl5.displayName(), nl5.growTime(),
                nl5.flowerTime(), nl5.minHeight(), nl5.maxHeight(), nl5.yield(), nl5.minThc(), nl5.maxThc(),
                nl5.foliageTint(), nl5.budTint(), nl5.visualVariant(), false, nl5.lineageNote());
        CannabisCatalog tier2 = CannabisCatalog.create(List.of(childNl5, blueberry, haze),
                List.of(new CannabisMutation("blueberry", "haze", nl5.id(), 0.5F, "tier test recipe")))
                .getOrThrow();

        helper.assertValueEqual(tier1.depthOf(nl5.id()).orElseThrow(), 0, "Test setup: the first catalog depth changed");
        helper.assertValueEqual(tier2.depthOf(nl5.id()).orElseThrow(), 1, "Test setup: the second catalog depth changed");

        CannabisGenome improved = CannabisGenome.with(CannabisGenome.of(nl5), CannabisTrait.YIELD,
                nl5.yield() + 1, nl5.yield() + 1);
        CannabisGenetics line1 = new CannabisGenetics(nl5.id(), nl5.id(), "", CannabisGenetics.MAX_STABILITY,
                null, improved);
        CannabisQuality.Assessment first = CannabisQuality.assess(line1, tier1);
        CannabisQuality.Assessment second = CannabisQuality.assess(line1, tier2);
        helper.assertValueEqual(first, second,
                "The same genome scored differently at different catalogue tiers");
        helper.assertTrue(first.relativeScorePercent() > 0.0F,
                "A yield improvement did not improve the relative score");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void differentGenomesOfTheSameStrainShareAGradeWithinABand(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        CannabisStrain nl5 = catalogue.find("northern_lights_5").orElseThrow();
        CannabisGenome canonical = CannabisGenome.of(nl5);

        // Two different improved genomes of the same cultivar, both small improvements: they must
        // land in the same grade band.
        CannabisGenome yieldUp = CannabisGenome.with(canonical, CannabisTrait.YIELD,
                nl5.yield() + 1, nl5.yield() + 1);
        CannabisGenome yieldUpThcDown = CannabisGenome.with(canonical, CannabisTrait.YIELD,
                nl5.yield() + 1, nl5.yield() + 1);
        yieldUpThcDown = CannabisGenome.with(yieldUpThcDown, CannabisTrait.THC,
                (int) Math.round(nl5.minThc() - 1), (int) Math.round(nl5.maxThc() - 1));

        CannabisQuality.Assessment first = CannabisQuality.assess(
                new CannabisGenetics(nl5.id(), nl5.id(), "", CannabisGenetics.MAX_STABILITY, null, yieldUp),
                catalogue);
        CannabisQuality.Assessment second = CannabisQuality.assess(
                new CannabisGenetics(nl5.id(), nl5.id(), "", CannabisGenetics.MAX_STABILITY, null, yieldUpThcDown),
                catalogue);
        helper.assertValueEqual(first.grade(), second.grade(),
                "Two same-band genomes of the same strain received different grades: "
                        + first.relativeScorePercent() + " vs " + second.relativeScorePercent());
        helper.assertValueEqual(first.grade(), CannabisQuality.Grade.SELECTED,
                "The controlled small improvement escaped the Selected band: " + first.relativeScorePercent());
        helper.assertTrue(first.relativeScorePercent() > second.relativeScorePercent(),
                "Lowering THC potential while raising yield did not score lower");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void everyCultivarCanReachExceptionalWithinItsEnvelope(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        float worst = 1000.0F;
        String worstId = "";
        for (CannabisStrain strain : catalogue.strains()) {
            CannabisEnvelope envelope = catalogue.envelopeOf(strain.id()).orElseThrow();
            float corner = envelope.cornerScore(strain);
            helper.assertTrue(corner >= CannabisQuality.EXCEPTIONAL_THRESHOLD,
                    "Cultivar " + strain.id() + " cannot reach Exceptional inside its envelope: " + corner);
            if (corner < worst) {
                worst = corner;
                worstId = strain.id();
            }
        }
        helper.assertTrue(worst >= 45.0F,
                "The weakest envelope corner fell below the validated minimum (" + worstId + ": " + worst + ")");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void qualityIsDeterministicAcrossPersistence(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        for (CannabisStrain strain : catalogue.strains()) {
            CannabisGenetics original = CannabisGenetics.pure(strain.id());
            var encoded = CannabisGenetics.CODEC.encodeStart(NbtOps.INSTANCE, original).result().orElseThrow();
            CannabisGenetics restored = CannabisGenetics.CODEC.parse(NbtOps.INSTANCE, encoded)
                    .result().orElseThrow();
            helper.assertValueEqual(CannabisQuality.assess(original, catalogue),
                    CannabisQuality.assess(restored, catalogue),
                    "Quality changed after a codec round-trip for " + strain.id());
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void consistencyNeverAltersQuality(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        CannabisStrain blueberry = catalogue.find("blueberry").orElseThrow();
        CannabisStrain haze = catalogue.find("haze").orElseThrow();
        CannabisGenome genome = CannabisGenome.blendAnchors(
                CannabisGenome.of(blueberry), CannabisGenome.of(haze));
        CannabisGenetics unstable = new CannabisGenetics("", "blueberry", "haze", 20,
                List.of("blueberry", "haze"), genome);
        CannabisGenetics stable = new CannabisGenetics("", "blueberry", "haze", 100,
                List.of("blueberry", "haze"), genome);

        helper.assertValueEqual(CannabisQuality.assess(unstable, catalogue),
                CannabisQuality.assess(stable, catalogue),
                "Consistency changed the Quality of an otherwise identical genome");
        helper.succeed();
    }
}

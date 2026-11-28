package com.tm.calemicrime.cannabis;

import java.util.Objects;

/** Deterministic breeder score of a cannabis line. */
public final class CannabisQuality {

    public static final float SELECTED_THRESHOLD = 5.0F;
    public static final float SUPERIOR_THRESHOLD = 12.0F;
    public static final float ELITE_THRESHOLD = 25.0F;
    public static final float EXCEPTIONAL_THRESHOLD = 38.0F;

    private static final double THC_WEIGHT = 0.2;
    private static final double THROUGHPUT_WEIGHT = 1.0 - THC_WEIGHT;

    private CannabisQuality() {
    }

    /** Player-facing quality grades, in ascending order. */
    public enum Grade {
        STANDARD("Standard"),
        SELECTED("Selected"),
        SUPERIOR("Superior"),
        ELITE("Elite"),
        EXCEPTIONAL("Exceptional");

        private final String label;

        Grade(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }

        public net.minecraft.ChatFormatting chatFormatting() {
            return switch (this) {
                case STANDARD -> net.minecraft.ChatFormatting.GRAY;
                case SELECTED -> net.minecraft.ChatFormatting.GREEN;
                case SUPERIOR -> net.minecraft.ChatFormatting.AQUA;
                case ELITE -> net.minecraft.ChatFormatting.GOLD;
                case EXCEPTIONAL -> net.minecraft.ChatFormatting.LIGHT_PURPLE;
            };
        }

        public static Grade of(float relativeScorePercent) {
            if (!Float.isFinite(relativeScorePercent)) return STANDARD;
            if (relativeScorePercent < SELECTED_THRESHOLD) return STANDARD;
            if (relativeScorePercent < SUPERIOR_THRESHOLD) return SELECTED;
            if (relativeScorePercent < ELITE_THRESHOLD) return SUPERIOR;
            if (relativeScorePercent < EXCEPTIONAL_THRESHOLD) return ELITE;
            return EXCEPTIONAL;
        }
    }

    /** Continuous relative Quality score and its derived grade. */
    public record Assessment(float relativeScorePercent, Grade grade) {
        public Assessment {
            grade = Objects.requireNonNull(grade, "grade");
        }
    }

    public record TraitDeltas(
            int yieldDelta,
            int growthTimeDelta,
            int floweringTimeDelta,
            float thcPotentialDelta,
            int heightMinDelta,
            int heightMaxDelta
    ) {
        /** Positive means faster than the baseline. */
        public int growthTimeFasterBy() {
            return growthTimeDelta;
        }

        /** Positive means earlier flowering than the baseline. */
        public int floweringTimeFasterBy() {
            return floweringTimeDelta;
        }
    }

    public static Assessment assess(CannabisGenetics genetics, CannabisCatalog catalogue) {
        Objects.requireNonNull(genetics, "genetics");
        Objects.requireNonNull(catalogue, "catalogue");
        CannabisGenome baseline = baselineFor(genetics, catalogue);
        float score = relativeScorePercent(genetics.genome(), baseline);
        return new Assessment(score, Grade.of(score));
    }

    public static CannabisGenome baselineFor(CannabisGenetics genetics, CannabisCatalog catalogue) {
        if (genetics.hasRecognizedIdentity()) {
            return catalogue.find(genetics.strainId()).map(CannabisGenome::of)
                    .orElse(CannabisGenome.neutral());
        }
        var first = catalogue.find(genetics.primary());
        var second = catalogue.find(genetics.secondary());
        if (first.isPresent() && second.isPresent()) {
            return CannabisGenome.blendAnchors(CannabisGenome.of(first.get()), CannabisGenome.of(second.get()));
        }
        if (first.isPresent()) {
            return CannabisGenome.of(first.get());
        }
        return CannabisGenome.neutral();
    }

    /** Continuous relative Quality score in percent. */
    public static float relativeScorePercent(CannabisGenome genome, CannabisGenome baseline) {
        Objects.requireNonNull(genome, "genome");
        Objects.requireNonNull(baseline, "baseline");
        double baselineThroughput = throughput(baseline);
        double throughput = throughput(genome);
        double ratio = throughput / baselineThroughput;
        double throughputPart = (ratio - 1.0) / (1.0 + 0.5 * (ratio - 1.0));
        double baselineCentral = thcCentral(baseline);
        double central = thcCentral(genome);
        // A zero-THC baseline has no relative denominator
        double thcRelative = (central - baselineCentral) / (baselineCentral == 0.0 ? 1.0 : baselineCentral);
        double thcPart = thcRelative / (1.0 + 3.0 * Math.abs(thcRelative));
        return (float) ((THROUGHPUT_WEIGHT * throughputPart + THC_WEIGHT * thcPart) * 100.0);
    }

    /** Per-trait deltas of a line's phenotype against its baseline's phenotype. */
    public static TraitDeltas deltas(CannabisGenome genome, CannabisGenome baseline) {
        CannabisPhenotype line = CannabisPhenotype.of(genome);
        CannabisPhenotype base = CannabisPhenotype.of(baseline);
        return new TraitDeltas(
                line.yield() - base.yield(),
                base.growTime() - line.growTime(),
                base.flowerTime() - line.flowerTime(),
                Math.round((line.thcCentral() - base.thcCentral()) * 10.0F) / 10.0F,
                line.heightMin() - base.heightMin(),
                line.heightMax() - base.heightMax());
    }

    /** Expected product units per growth cycle for a phenotype. */
    private static double throughput(CannabisGenome genome) {
        CannabisPhenotype phenotype = CannabisPhenotype.of(genome);
        double expectedBuds = Math.max(2.0, phenotype.yield() + (phenotype.heightMax() - phenotype.heightMin()) / 2.0);
        double expectedLeaf = 1.0 + (phenotype.heightMin() + phenotype.heightMax()) / 4.0 + 0.5;
        double cycleTicks = phenotype.growTime() + phenotype.flowerTime() + 3.0;
        return (expectedBuds + expectedLeaf) / cycleTicks;
    }

    private static double thcCentral(CannabisGenome genome) {
        int[] alleles = genome.alleles(CannabisTrait.THC);
        return (Math.min(alleles[0], alleles[1]) + Math.max(alleles[0], alleles[1])) / 2.0;
    }
}

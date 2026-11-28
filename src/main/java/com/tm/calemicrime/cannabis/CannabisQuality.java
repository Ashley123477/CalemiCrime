package com.tm.calemicrime.cannabis;

import java.util.Objects;

/**
 * Deterministic breeder score of a cannabis line: baseline-relative productivity with a modest
 * THC contribution. This is not the commercial potency grade or a unit-price multiplier.
 *
 * <p>The breeder score is a pure function of the line's genome and its identity: a recognized cultivar is
 * scored against the canonical genome of its own cultivar; a player-bred hybrid line is scored
 * against the midparent blend of its two anchor cultivars. Nothing mutable is stored — the same
 * persisted genome always produces the same breeder score, on either side, across reloads.</p>
 *
 * <p>Score principles (throughput-based): yield matters; lower growth time and lower flowering
 * time are beneficial; THC potential contributes modestly with diminishing returns; height counts
 * only through its real useful phenotype effect (the harvest yield bonus and leaf count it
 * produces); Consistency never contributes. Neither Tier, catalogue depth, nor lineage depth
 * participate.</p>
 */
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

        /** Player-facing tooltip colour shared by seed and commercial-product displays. */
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

    /** Per-trait deltas of a line against its baseline, for tooltips and inspection. */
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

    /**
     * Assesses a line against the canonical baseline of its own identity.
     */
    public static Assessment assess(CannabisGenetics genetics, CannabisCatalog catalogue) {
        Objects.requireNonNull(genetics, "genetics");
        Objects.requireNonNull(catalogue, "catalogue");
        CannabisGenome baseline = baselineFor(genetics, catalogue);
        float score = relativeScorePercent(genetics.genome(), baseline);
        return new Assessment(score, Grade.of(score));
    }

    /**
     * The canonical baseline genome a line is compared against: its own cultivar's canonical
     * genome for recognized lines, the midparent blend of its anchor cultivars for hybrids, and
     * the neutral genome when anchors are missing from the active catalogue.
     */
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

    /**
     * Continuous relative Quality score in percent: positive means this line is more productive
     * per cycle than the baseline line. The baseline genome itself scores exactly 0.
     */
    public static float relativeScorePercent(CannabisGenome genome, CannabisGenome baseline) {
        Objects.requireNonNull(genome, "genome");
        Objects.requireNonNull(baseline, "baseline");
        double baselineThroughput = throughput(baseline);
        double throughput = throughput(genome);
        double ratio = throughput / baselineThroughput;
        double throughputPart = (ratio - 1.0) / (1.0 + 0.5 * (ratio - 1.0));
        double baselineCentral = thcCentral(baseline);
        double central = thcCentral(genome);
        // A zero-THC baseline has no relative denominator. Use percentage points in
        // that case: its unchanged genome stays at zero and descendants remain finite.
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

    /**
     * Expected product units per growth cycle for a phenotype: expected buds (yield plus the real
     * height harvest bonus) plus expected leaf, over the cycle's tick budget.
     */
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

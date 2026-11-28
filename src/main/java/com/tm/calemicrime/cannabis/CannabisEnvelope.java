package com.tm.calemicrime.cannabis;

import net.minecraft.util.Mth;

/**
 * Deterministic per-cultivar breeding envelope: the per-allele intervals a line of a recognized
 * cultivar may legally occupy through recombination and true genetic mutation.
 *
 * <p>Derived purely from the cultivar's canonical statistics (no per-cultivar hand tuning): each
 * trait keeps a small unfavorable drift margin and its favorable boundary is expanded, one integer
 * step at a time in a fixed rotation, until the envelope's most favorable corner reaches
 * {@link #TARGET_CORNER_SCORE} relative Quality (or the trait's hard bound is reached first).
 * Because recombination only draws from parental alleles and mutation moves at most one step with
 * an envelope clamp, every genome reachable by same-cultivar breeding, discovery, or mutation
 * stays inside its cultivar's envelope.</p>
 *
 * <p>The corner guarantee means every named cultivar can theoretically reach the Exceptional
 * grade (the corner always scores above the +38% threshold).</p>
 */
public record CannabisEnvelope(
        int thcLo, int thcHi,
        int heightLo, int heightHi,
        int yieldLo, int yieldHi,
        int growthLo, int growthHi,
        int floweringLo, int floweringHi
) {

    /** Relative Quality the most favorable corner of every cultivar must reach. */
    public static final float TARGET_CORNER_SCORE = 45.0F;
    /** Unfavorable THC drift margin below the cultivar's floor. */
    private static final int THC_DRIFT_MARGIN = 2;
    /** Unfavorable yield drift margin below the cultivar's point yield. */
    private static final int YIELD_DRIFT_MARGIN = 1;

    /**
     * Derives the cultivar's envelope from its canonical statistics.
     */
    public static CannabisEnvelope of(CannabisStrain strain) {
        int tA = CannabisTrait.THC.clampRounded(strain.minThc());
        int tB = CannabisTrait.THC.clampRounded(strain.maxThc());
        int yield = strain.yield();
        int growth = strain.growTime();
        int flowering = strain.flowerTime();
        int heightMax = strain.maxHeight();

        int thcLo = Mth.clamp(tA - THC_DRIFT_MARGIN, CannabisTrait.THC.min(), CannabisTrait.THC.max());
        int yieldLo = Mth.clamp(yield - YIELD_DRIFT_MARGIN, CannabisTrait.YIELD.min(), CannabisTrait.YIELD.max());
        int growthHi = Mth.clamp(growth + 1, CannabisTrait.GROWTH.min(), CannabisTrait.GROWTH.max());
        int floweringHi = Mth.clamp(flowering + 1, CannabisTrait.FLOWERING.min(), CannabisTrait.FLOWERING.max());
        int heightLo = CannabisTrait.HEIGHT.min();

        int thcHi = tB;
        int heightHi = heightMax;
        int yieldHi = yield;
        int growthLo = growth;
        int floweringLo = flowering;

        int cursor = 0;
        while (true) {
            if (cornerScore(strain, thcHi, heightHi, yieldHi, growthLo, floweringLo) >= TARGET_CORNER_SCORE - 1e-4F) {
                break;
            }
            boolean expanded = false;
            for (int step = 0; step < 5; step++) {
                int trait = cursor % 5;
                cursor++;
                switch (trait) {
                    case 0 -> {
                        if (growthLo > CannabisTrait.GROWTH.min()) {
                            growthLo--;
                            expanded = true;
                        }
                        break;
                    }
                    case 1 -> {
                        if (floweringLo > CannabisTrait.FLOWERING.min()) {
                            floweringLo--;
                            expanded = true;
                        }
                        break;
                    }
                    case 2 -> {
                        if (yieldHi < CannabisTrait.YIELD.max()) {
                            yieldHi++;
                            expanded = true;
                        }
                        break;
                    }
                    case 3 -> {
                        if (thcHi < CannabisTrait.THC.max()) {
                            thcHi++;
                            expanded = true;
                        }
                        break;
                    }
                    default -> {
                        if (heightHi < CannabisTrait.HEIGHT.max()) {
                            heightHi++;
                            expanded = true;
                        }
                        break;
                    }
                }
                if (expanded) break;
            }
            if (!expanded) break;
        }

        return new CannabisEnvelope(
                thcLo, thcHi, heightLo, heightHi, yieldLo, yieldHi,
                growthLo, growthHi, floweringLo, floweringHi);
    }

    /** The per-allele interval of one trait inside this envelope. */
    public int[] interval(CannabisTrait trait) {
        return switch (trait) {
            case THC -> new int[]{thcLo, thcHi};
            case HEIGHT -> new int[]{heightLo, heightHi};
            case YIELD -> new int[]{yieldLo, yieldHi};
            case GROWTH -> new int[]{growthLo, growthHi};
            case FLOWERING -> new int[]{floweringLo, floweringHi};
        };
    }

    /** True when every allele of the genome lies inside this cultivar's envelope. */
    public boolean contains(CannabisGenome genome) {
        return genome.withinEnvelope(this);
    }

    /** The nearest genome (per allele) inside this cultivar's envelope. */
    public CannabisGenome clip(CannabisGenome genome) {
        return genome.clipTo(this);
    }

    /** The most favorable point of the envelope: the cultivar's theoretical best line. */
    public CannabisGenome corner() {
        return new CannabisGenome(
                thcHi, thcHi,
                heightLo, heightHi,
                yieldHi, yieldHi,
                growthLo, growthLo,
                floweringLo, floweringLo);
    }

    /**
     * Relative Quality (percent) of the envelope's most favorable corner against the cultivar's
     * canonical baseline. Every bundled cultivar must score at least the Exceptional threshold.
     */
    public float cornerScore(CannabisStrain strain) {
        return CannabisQuality.relativeScorePercent(corner(), CannabisGenome.of(strain));
    }

    private static float cornerScore(CannabisStrain strain, int thcHi, int heightHi, int yieldHi,
                                     int growthLo, int floweringLo) {
        CannabisGenome corner = new CannabisGenome(
                thcHi, thcHi,
                CannabisTrait.HEIGHT.min(), heightHi,
                yieldHi, yieldHi,
                growthLo, growthLo,
                floweringLo, floweringLo);
        return CannabisQuality.relativeScorePercent(corner, CannabisGenome.of(strain));
    }
}

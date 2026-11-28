package com.tm.calemicrime.cannabis;

/**
 * A heritable cannabis trait together with the bounded integer scale of its alleles.
 *
 * <p>Alleles are stored as plain integers so genomes stay fixed-size, cheap to copy, and safe to
 * persist or synchronize. The phenotype layer maps them onto gameplay values.</p>
 */
public enum CannabisTrait {
    THC(0, 40),
    HEIGHT(2, 4),
    YIELD(2, 8),
    GROWTH(3, CannabisCatalog.MAX_GROWTH_TIME),
    FLOWERING(3, CannabisCatalog.MAX_GROWTH_TIME);

    private final int minValue;
    private final int maxValue;

    CannabisTrait(int minValue, int maxValue) {
        this.minValue = minValue;
        this.maxValue = maxValue;
    }

    public int min() {
        return minValue;
    }

    public int max() {
        return maxValue;
    }

    public int span() {
        return maxValue - minValue;
    }

    public int clamp(int value) {
        return Math.max(minValue, Math.min(maxValue, value));
    }

    /** Bounded integer closest to {@code value}. */
    public int clampRounded(double value) {
        return clamp((int) Math.round(value));
    }
}

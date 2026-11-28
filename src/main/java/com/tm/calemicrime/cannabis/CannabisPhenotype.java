package com.tm.calemicrime.cannabis;

/**
 * Deterministic gameplay expression of a genome: the ranges and tendencies a plant expresses.
 *
 * <p>Derived purely from the genotype, so it never rerolls when a tooltip renders, a chunk
 * unloads, a server restarts, or an item moves inventories. Runtime draws (harvested THC, chosen
 * section count) sample within these bounds at their natural moments.</p>
 */
public record CannabisPhenotype(
        float thcMin, float thcMax,
        int heightMin, int heightMax,
        int yield,
        int growTime,
        int flowerTime
) {

    public static CannabisPhenotype of(CannabisGenome genome) {
        int[] thc = genome.alleles(CannabisTrait.THC);
        int[] height = genome.alleles(CannabisTrait.HEIGHT);
        int[] yield = genome.alleles(CannabisTrait.YIELD);
        int[] growth = genome.alleles(CannabisTrait.GROWTH);
        int[] flowering = genome.alleles(CannabisTrait.FLOWERING);
        return new CannabisPhenotype(
                (float) Math.min(thc[0], thc[1]), (float) Math.max(thc[0], thc[1]),
                Math.min(height[0], height[1]), Math.max(height[0], height[1]),
                CannabisTrait.YIELD.clampRounded((yield[0] + yield[1]) / 2.0),
                CannabisTrait.GROWTH.clampRounded((growth[0] + growth[1]) / 2.0),
                CannabisTrait.FLOWERING.clampRounded((flowering[0] + flowering[1]) / 2.0));
    }

    public float thcCentral() {
        return (thcMin + thcMax) / 2.0F;
    }

    public int heightCentral() {
        return (heightMin + heightMax) / 2;
    }

    public String thcLabel() {
        return quintileLabel((int) Math.round(thcCentral()), 0, 40);
    }

    public String heightLabel() {
        int central = heightCentral();
        if (central <= 2) return "Short";
        if (central >= 4) return "Tall";
        if (heightMin == 2 && heightMax == 4) return "Variable";
        return "Medium";
    }

    public String yieldLabel() {
        return quintileLabel(yield, 2, 8);
    }

    public String growthLabel() {
        return speedLabel(growTime);
    }

    public String floweringLabel() {
        return speedLabel(flowerTime);
    }

    /** Human-readable category across the trait's full range: Very Low…Very High. */
    public static String quintileLabel(int value, int min, int max) {
        int span = max - min;
        if (span <= 0) return "Average";
        int index = (int) ((long) (value - min) * 5L / span);
        return switch (Math.max(0, Math.min(4, index))) {
            case 0 -> "Very Low";
            case 1 -> "Low";
            case 2 -> "Average";
            case 3 -> "High";
            default -> "Very High";
        };
    }

    private static String speedLabel(int ticks) {
        if (ticks <= 6) return "Very Fast";
        if (ticks <= 9) return "Fast";
        if (ticks <= 12) return "Average";
        if (ticks <= 18) return "Slow";
        return "Very Slow";
    }
}

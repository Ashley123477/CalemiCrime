package com.tm.calemicrime.item.drug;

/** Saturating tick arithmetic for second-based config, potency scaling and edible bonuses. */
public final class DrugTiming {
    // Leave headroom for vanilla cooldown end-tick addition. Ordinary configured durations are unchanged.
    public static final int MAX_TICKS = Integer.MAX_VALUE / 2;
    private DrugTiming() {}

    public static int secondsToTicks(int seconds) {
        return clamp((long) seconds * 20);
    }

    public static int addTicks(int ticks, int extra) {
        return clamp((long) ticks + extra);
    }

    public static int scaleTicks(int ticks, double scale) {
        if (!Double.isFinite(scale) || scale < 0) throw new IllegalArgumentException("Invalid duration scale");
        return clamp(Math.round(ticks * scale));
    }

    private static int clamp(long ticks) {
        return (int) Math.max(0, Math.min(MAX_TICKS, ticks));
    }
}

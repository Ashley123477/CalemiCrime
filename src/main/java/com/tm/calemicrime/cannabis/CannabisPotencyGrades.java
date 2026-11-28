package com.tm.calemicrime.cannabis;

/** Fixed commercial bands: changing yield or timing cannot change potency or unit value. */
public final class CannabisPotencyGrades {
    private CannabisPotencyGrades() {}
    public static CannabisQuality.Grade of(float thc) {
        if (!Float.isFinite(thc) || thc<0 || thc>40) throw new IllegalArgumentException("THC must be 0..40%");
        return thc<16 ? CannabisQuality.Grade.STANDARD : thc<20 ? CannabisQuality.Grade.SELECTED
                : thc<25 ? CannabisQuality.Grade.SUPERIOR : thc<30 ? CannabisQuality.Grade.ELITE
                : CannabisQuality.Grade.EXCEPTIONAL;
    }
    public static String range(CannabisQuality.Grade grade) {
        return switch(grade) {
            case STANDARD -> "0–<16% THC";
            case SELECTED -> "16–<20% THC";
            case SUPERIOR -> "20–<25% THC";
            case ELITE -> "25–<30% THC";
            case EXCEPTIONAL -> "30–40% THC";
        };
    }
}

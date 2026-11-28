package com.tm.calemicrime.cannabis;

/** Player-facing text for the JEI catalogue-discovery display. */
public final class CannabisDiscoveryText {

    private CannabisDiscoveryText() {
    }

    /** Banner for every recipe in the category. */
    public static final String HEADER = "Catalogue discovery";

    public static final String SUCCESS = "Produces 2 sibling seeds";

    public static String header() {
        return HEADER;
    }

    /** The per-pair discovery chance, e.g. {@code "Chance: 36%"}. */
    public static String chance(CannabisMutation recipe) {
        return String.format("Chance: %.0f%%", recipe.chance() * 100F);
    }

    public static String success() {
        return SUCCESS;
    }
}

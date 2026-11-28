package com.tm.calemicrime.cannabis;

/**
 * Player-facing text for the JEI catalogue-discovery display.
 *
 * <p>The current breeding model knows only named catalogue strains: a discovery recipe
 * (A + B -> Z, including self-recipes A + A -> Z) makes one roll and, on success, yields two
 * named sibling seeds of the result cultivar. These strings must never reintroduce the removed
 * hybrid-line vocabulary (selected hybrid, hybrid line, procedural hybrid, F1/F2/S1/BX,
 * manual pollination, stabilising lines) or describe a result as a generic or selected hybrid.
 * The result cultivar itself is identified by the recipe title and the result slot.
 */
public final class CannabisDiscoveryText {

    private CannabisDiscoveryText() {
    }

    /** Banner for every recipe in the category: catalogue discoveries are explicit named routes. */
    public static final String HEADER = "Catalogue discovery";

    /** Outcome line: a successful discovery yields two sibling seeds of the result cultivar. */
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

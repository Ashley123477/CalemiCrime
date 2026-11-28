package com.tm.calemicrime.cannabis;

import java.util.Locale;

/**
 * One step of a named cultivar's lineage: the ordered parent strain pair and the named
 * result strain that a discovery produced.
 *
 * <p>Lineage is history only. It records the ACTUAL route used to produce a seed - the
 * strain identifiers exactly as they were bred - and must never be reconstructed from
 * catalogue recipes. It never influences genetics, Quality, Tier, discovery chances,
 * mutation, or pairing.</p>
 */
public record CannabisLineageStep(String parentA, String parentB, String result) {

    /**
     * Shared persistence/wire bound. Opposite parent orders record distinct actual steps;
     * allow both for every supported catalogue recipe, plus room for historical routes.
     * Pairing checks capacity before rolling, so catalogue churn cannot create invalid seeds.
     */
    public static final int MAX_STEPS = 2 * CannabisCatalog.MAX_MUTATIONS;

    /**
     * Player-facing rendering of this step, e.g. {@code "Afghani × Thai → Northern Lights #5"}.
     * Presentation only: strain ids resolve to catalogue display names whenever available and
     * fall back to the raw id, so an id is never silently invented.
     */
    public String display(CannabisCatalog catalog) {
        return displayStrain(parentA, catalog) + " × " + displayStrain(parentB, catalog)
                + " → " + displayStrain(result, catalog);
    }

    private static String displayStrain(String id, CannabisCatalog catalog) {
        return catalog.find(id).map(CannabisStrain::displayName).orElse(id);
    }

    public CannabisLineageStep {
        parentA = normalize(parentA);
        parentB = normalize(parentB);
        result = normalize(result);
    }

    private static String normalize(String value) {
        if (value == null) {
            throw new IllegalArgumentException("A lineage step cannot carry a null strain id");
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("A lineage step strain id must not be blank");
        }
        if (normalized.length() > CannabisGenetics.MAX_STRAIN_ID_LENGTH) {
            throw new IllegalArgumentException("A lineage step strain id exceeds "
                    + CannabisGenetics.MAX_STRAIN_ID_LENGTH + " characters");
        }
        return normalized;
    }
}

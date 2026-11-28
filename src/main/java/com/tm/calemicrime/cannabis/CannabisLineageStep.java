package com.tm.calemicrime.cannabis;

import java.util.Locale;

/** One step of a named cultivar's lineage. */
public record CannabisLineageStep(String parentA, String parentB, String result) {

    /** Shared persistence/wire bound. */
    public static final int MAX_STEPS = 2 * CannabisCatalog.MAX_MUTATIONS;

    /** Player-facing rendering of this step, e.g. */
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

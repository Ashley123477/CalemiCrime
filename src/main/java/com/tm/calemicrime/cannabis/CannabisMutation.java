package com.tm.calemicrime.cannabis;

/**
 * A catalogue strain-discovery recipe: the unordered parent pair, the recognized cultivar it can
 * discover, and the per-pair success chance. The catalogue's genetic mutation mechanic (per-allele
 * drift) is unrelated to these recipes and never consults them.
 */
public record CannabisMutation(
        String parentA,
        String parentB,
        String result,
        float chance,
        String lineageNote
) {

    public String pairKey() {
        return pairKey(parentA, parentB);
    }

    public static String pairKey(String first, String second) {
        return first.compareTo(second) <= 0 ? first + "|" + second : second + "|" + first;
    }
}

package com.tm.calemicrime.cannabis;

/** A catalogue strain-discovery recipe. */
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

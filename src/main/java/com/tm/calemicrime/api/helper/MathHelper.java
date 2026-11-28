package com.tm.calemicrime.api.helper;

public final class MathHelper {

    private MathHelper() {
    }

    public static int scaleInt(int value, int maxValue, int desiredMaxScale) {
        return maxValue <= 0 ? 0 : (int) (value * (double) desiredMaxScale / maxValue);
    }
}

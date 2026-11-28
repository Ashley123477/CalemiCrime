package com.tm.calemicrime.cannabis;

import net.minecraft.util.Mth;

public record CannabisStrain(
        String id,
        String displayName,
        int growTime,
        int flowerTime,
        int minHeight,
        int maxHeight,
        int yield,
        float minThc,
        float maxThc,
        String foliageTint,
        String budTint,
        int visualVariant,
        boolean foundation,
        String lineageNote
) {

    public int foliageColor() {
        return parseColor(foliageTint, 0x77A85A);
    }

    public int budColor() {
        return parseColor(budTint, 0xB8D38B);
    }

    public String heightLabel() {
        return maxHeight <= 2 ? "Short" : minHeight >= 4 ? "Tall" : "Medium";
    }

    public String growthLabel() {
        return growTime <= 7 ? "Fast" : growTime >= 12 ? "Slow" : "Medium";
    }

    public String floweringLabel() {
        return flowerTime <= 6 ? "Fast" : flowerTime >= 10 ? "Slow" : "Medium";
    }

    public String yieldLabel() {
        return yield <= 3 ? "Low" : yield >= 7 ? "Very High" : yield >= 6 ? "High" : "Medium";
    }

    private static int parseColor(String value, int fallback) {
        if (value == null || value.isBlank()) {
            return 0xFF000000 | (fallback & 0x00FFFFFF);
        }

        try {
            int rgb = Mth.clamp(
                    Integer.parseInt(value.replace("#", ""), 16),
                    0,
                    0xFFFFFF
            );

            return 0xFF000000 | rgb;
        } catch (NumberFormatException ignored) {
            return 0xFF000000 | (fallback & 0x00FFFFFF);
        }
    }
}

package com.tm.calemicrime.cannabis;

import net.minecraft.ChatFormatting;

public final class CannabisTierColors {

    private CannabisTierColors() {
    }

    public static ChatFormatting formatting(int tier) {
        int clamped = Math.max(1, Math.min(CannabisCatalog.MAX_PLAYER_TIER_DEPTH + 1, tier));
        return switch (clamped) {
            case 1 -> ChatFormatting.DARK_GRAY;
            case 2 -> ChatFormatting.DARK_GREEN;
            case 3 -> ChatFormatting.BLUE;
            case 4 -> ChatFormatting.DARK_PURPLE;
            default -> ChatFormatting.GOLD;
        };
    }

    /** The ARGB int for GUI drawing. */
    public static int color(int tier) {
        return 0xFF000000 | formatting(tier).getColor();
    }
}

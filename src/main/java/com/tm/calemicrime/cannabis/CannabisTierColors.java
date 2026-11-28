package com.tm.calemicrime.cannabis;

import net.minecraft.ChatFormatting;

/**
 * The single player-facing colour mapping for cannabis breeding tiers, shared by every display
 * that shows a Tier (JEI genetics page, seed tooltip, inspect command). Tiers follow the
 * catalogue rarity/progression scale: 1 common, 2 uncommon, 3 rare, 4 epic, 5 legendary.
 *
 * <p>{@link #formatting(int)} is the one switch over the tier value; {@link #color(int)} derives
 * its ARGB int from that same formatting, so GUI and chat displays can never drift apart. The
 * mapping never uses white (Tier 1 is dark gray) and the tier calculation itself lives in
 * {@link CannabisCatalog#playerTier(int)}, which this class only colours.</p>
 */
public final class CannabisTierColors {

    private CannabisTierColors() {
    }

    /**
     * The rarity colour for a player tier, clamped defensively for out-of-range values.
     * Tier 1 = common = dark gray, Tier 2 = uncommon = green, Tier 3 = rare = blue,
     * Tier 4 = epic = purple, Tier 5 = legendary = gold.
     */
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

    /** The ARGB int for GUI drawing (JEI), derived from {@link #formatting(int)}. */
    public static int color(int tier) {
        return 0xFF000000 | formatting(tier).getColor();
    }
}

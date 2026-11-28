package com.tm.calemicrime.guide;

import com.mojang.serialization.DataResult;

import java.util.List;
import java.util.Locale;

/**
 * A top-level guide section. Categories are data-driven: each JSON file under
 * {@code data/<namespace>/guide/} defines one category, so new content areas never require new
 * code.
 */
public record GuideCategory(String id, String titleKey, int order, List<GuideEntry> entries) {

    public static final int MAX_CATEGORIES = 32;

    public static DataResult<GuideCategory> parse(String id, String titleKey, int order, List<GuideEntry> entries) {
        String normalizedId = id == null ? "" : id.trim().toLowerCase(Locale.ROOT);
        if (normalizedId.isEmpty()) {
            return DataResult.error(() -> "Guide category is missing an id");
        }
        if (normalizedId.length() > GuideEntry.MAX_ID_LENGTH) {
            return DataResult.error(() -> "Guide category id exceeds " + GuideEntry.MAX_ID_LENGTH + " characters");
        }
        String normalizedTitleKey = titleKey == null ? "" : titleKey.trim();
        if (normalizedTitleKey.length() > GuidePage.MAX_TITLE_KEY_LENGTH) {
            return DataResult.error(() -> "Guide category title key exceeds "
                    + GuidePage.MAX_TITLE_KEY_LENGTH + " characters");
        }
        if (entries == null || entries.isEmpty()) {
            return DataResult.error(() -> "Guide category " + normalizedId + " has no entries");
        }
        if (entries.size() > GuideEntry.MAX_ENTRIES_PER_CATEGORY) {
            return DataResult.error(() -> "Guide category " + normalizedId + " exceeds "
                    + GuideEntry.MAX_ENTRIES_PER_CATEGORY + " entries");
        }
        return DataResult.success(
                new GuideCategory(normalizedId, normalizedTitleKey, order, List.copyOf(entries)));
    }
}

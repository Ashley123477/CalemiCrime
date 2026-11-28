package com.tm.calemicrime.guide;

import com.mojang.serialization.DataResult;

import java.util.List;

/** One chapter of a guide category: a stable id, a translatable title, and ordered pages. */
public record GuideEntry(String id, String titleKey, List<GuidePage> pages) {

    public static final int MAX_ENTRIES_PER_CATEGORY = 64;
    public static final int MAX_ID_LENGTH = 128;

    public static DataResult<GuideEntry> parse(String id, String titleKey, List<GuidePage> pages) {
        String normalizedId = id == null ? "" : id.trim().toLowerCase(java.util.Locale.ROOT);
        if (normalizedId.isEmpty()) {
            return DataResult.error(() -> "Guide entry is missing an id");
        }
        if (normalizedId.length() > MAX_ID_LENGTH) {
            return DataResult.error(() -> "Guide entry id exceeds " + MAX_ID_LENGTH + " characters");
        }
        String normalizedTitleKey = titleKey == null ? "" : titleKey.trim();
        if (normalizedTitleKey.length() > GuidePage.MAX_TITLE_KEY_LENGTH) {
            return DataResult.error(() -> "Guide entry title key exceeds "
                    + GuidePage.MAX_TITLE_KEY_LENGTH + " characters");
        }
        if (pages == null || pages.isEmpty()) {
            return DataResult.error(() -> "Guide entry " + normalizedId + " has no pages");
        }
        if (pages.size() > GuidePage.MAX_PAGES_PER_ENTRY) {
            return DataResult.error(() -> "Guide entry " + normalizedId + " exceeds "
                    + GuidePage.MAX_PAGES_PER_ENTRY + " pages");
        }
        return DataResult.success(
                new GuideEntry(normalizedId, normalizedTitleKey, List.copyOf(pages)));
    }
}

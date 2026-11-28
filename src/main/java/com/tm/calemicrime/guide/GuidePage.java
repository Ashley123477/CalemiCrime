package com.tm.calemicrime.guide;

import com.mojang.serialization.DataResult;

import java.util.List;

/** One rendered page of a guide entry: a title plus an ordered list of content blocks. */
public record GuidePage(int index, String titleKey, List<GuideBlock> blocks) {

    public static final int MAX_PAGES_PER_ENTRY = 16;
    public static final int MAX_BLOCKS_PER_PAGE = 64;
    public static final int MAX_TITLE_KEY_LENGTH = 128;

    public static DataResult<GuidePage> parse(int index, String titleKey, List<GuideBlock> blocks) {
        if (blocks == null || blocks.isEmpty()) {
            return DataResult.error(() -> "Guide page " + index + " has no blocks");
        }
        if (blocks.size() > MAX_BLOCKS_PER_PAGE) {
            return DataResult.error(() -> "Guide page " + index + " exceeds " + MAX_BLOCKS_PER_PAGE + " blocks");
        }
        String normalizedTitleKey = titleKey == null ? "" : titleKey.trim();
        if (normalizedTitleKey.length() > MAX_TITLE_KEY_LENGTH) {
            return DataResult.error(() -> "Guide page title key exceeds " + MAX_TITLE_KEY_LENGTH + " characters");
        }
        return DataResult.success(new GuidePage(index, normalizedTitleKey, List.copyOf(blocks)));
    }
}

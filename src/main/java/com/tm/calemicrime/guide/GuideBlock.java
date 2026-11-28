package com.tm.calemicrime.guide;

import com.mojang.serialization.DataResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * One piece of rendered guide content. The model is intentionally small and generic: every block
 * is plain text plus a kind, so new content areas need no code changes.
 */
public sealed interface GuideBlock permits GuideBlock.Heading, GuideBlock.Paragraph,
        GuideBlock.Bullet, GuideBlock.Callout, GuideBlock.Item, GuideBlock.Sequence {

    int MAX_TEXT_LENGTH = 2048;
    int MAX_ITEM_ID_LENGTH = 190;
    int MAX_SEQUENCE_ITEMS = 8;
    int MAX_SEQUENCE_LABEL_LENGTH = 32;

    String HEADING = "heading";
    String PARAGRAPH = "paragraph";
    String BULLET = "bullet";
    String CALLOUT = "callout";
    String ITEM = "item";
    String SEQUENCE = "sequence";
    String TIP = "tip";
    String WARNING = "warning";

    Set<String> KINDS = Set.of(HEADING, PARAGRAPH, BULLET, CALLOUT, ITEM, SEQUENCE);
    Set<String> CALLOUT_VARIANTS = Set.of("tip", "warning");

    /**
     * Parses one data-driven block. Unknown kinds and oversized text are rejected so malformed
     * packs fail safely at reload time instead of while the player is reading.
     */
    static DataResult<GuideBlock> parse(String kind, String variant, String text, String itemId) {
        return parse(kind, variant, text, itemId, null, null);
    }

    /**
     * Parses one data-driven block, including {@link #SEQUENCE} blocks. The sequence lists apply
     * only to sequence blocks and are ignored for every other kind.
     */
    static DataResult<GuideBlock> parse(String kind, String variant, String text, String itemId,
                                        List<String> sequenceItems, List<String> sequenceLabels) {
        String normalizedKind = kind == null ? "" : kind.trim().toLowerCase(Locale.ROOT);
        if (!KINDS.contains(normalizedKind)) {
            return DataResult.error(() -> "Unknown guide block kind: " + kind);
        }
        String normalizedText = text == null ? "" : text;
        if (normalizedText.length() > MAX_TEXT_LENGTH) {
            return DataResult.error(() -> "Guide block text exceeds " + MAX_TEXT_LENGTH + " characters");
        }
        switch (normalizedKind) {
            case HEADING:
                return DataResult.success(new Heading(normalizedText));
            case PARAGRAPH:
                return DataResult.success(new Paragraph(normalizedText));
            case BULLET:
                return DataResult.success(new Bullet(normalizedText));
            case CALLOUT:
                String normalizedVariant = variant == null ? "" : variant.trim().toLowerCase(Locale.ROOT);
                if (!CALLOUT_VARIANTS.contains(normalizedVariant)) {
                    return DataResult.error(() -> "Unknown guide callout variant: " + variant);
                }
                return DataResult.success(new Callout(normalizedVariant, normalizedText));
            case ITEM:
                String normalizedItemId = itemId == null ? "" : itemId.trim();
                if (normalizedItemId.isEmpty()) {
                    return DataResult.error(() -> "Guide item block is missing an item id");
                }
                if (normalizedItemId.length() > MAX_ITEM_ID_LENGTH) {
                    return DataResult.error(() -> "Guide item id exceeds " + MAX_ITEM_ID_LENGTH + " characters");
                }
                return DataResult.success(new Item(normalizedItemId, normalizedText));
            case SEQUENCE:
                return parseSequence(sequenceItems, sequenceLabels);
            default:
                return DataResult.error(() -> "Unknown guide block kind: " + kind);
        }
    }

    private static DataResult<GuideBlock> parseSequence(List<String> itemIds, List<String> labels) {
        if (itemIds == null || itemIds.isEmpty()) {
            return DataResult.error(() -> "Guide sequence block needs at least one item id");
        }
        if (itemIds.size() > MAX_SEQUENCE_ITEMS) {
            return DataResult.error(() -> "Guide sequence block supports at most " + MAX_SEQUENCE_ITEMS
                    + " items, got " + itemIds.size());
        }
        for (String id : itemIds) {
            String normalized = id == null ? "" : id.trim();
            if (normalized.isEmpty()) {
                return DataResult.error(() -> "Guide sequence block has a blank item id");
            }
            if (normalized.length() > MAX_ITEM_ID_LENGTH) {
                return DataResult.error(() -> "Guide sequence item id exceeds " + MAX_ITEM_ID_LENGTH + " characters");
            }
        }
        List<String> normalizedLabels = List.of();
        if (labels != null) {
            if (labels.size() != itemIds.size()) {
                return DataResult.error(() -> "Guide sequence block has " + labels.size()
                        + " labels but " + itemIds.size() + " items");
            }
            List<String> cleaned = new ArrayList<>(labels.size());
            for (String label : labels) {
                String value = label == null ? "" : label.strip();
                if (value.length() > MAX_SEQUENCE_LABEL_LENGTH) {
                    return DataResult.error(() -> "Guide sequence label exceeds "
                            + MAX_SEQUENCE_LABEL_LENGTH + " characters: " + value);
                }
                cleaned.add(value);
            }
            normalizedLabels = List.copyOf(cleaned);
        }
        List<String> cleanedIds = new ArrayList<>(itemIds.size());
        for (String id : itemIds) {
            cleanedIds.add(id.trim());
        }
        return DataResult.success(new Sequence(List.copyOf(cleanedIds), normalizedLabels));
    }

    record Heading(String text) implements GuideBlock {
    }

    record Paragraph(String text) implements GuideBlock {
    }

    record Bullet(String text) implements GuideBlock {
    }

    record Callout(String variant, String text) implements GuideBlock {
    }

    /** An optional item icon next to the text; unresolvable ids render text only. */
    record Item(String itemId, String text) implements GuideBlock {
    }

    /**
     * A horizontal icon sequence — a process visual such as seed to plant to harvest. Icons are
     * resolved entirely on the client; unresolvable ids render an empty slot. {@code labels} may
     * be empty or hold one short caption per item (same order).
     */
    record Sequence(List<String> itemIds, List<String> labels) implements GuideBlock {
    }
}

package com.tm.calemicrime.guide;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * The fully parsed guide: an ordered list of categories. All ordering is deterministic:
 * categories by (order, id), entries and pages by their definition order, so two clients loading
 * the same data always see the same book.
 */
public record GuideBook(List<GuideCategory> categories) {

    public static final GuideBook EMPTY = new GuideBook(List.of());

    public static GuideBook of(List<GuideCategory> categories) {
        List<GuideCategory> sorted = new ArrayList<>(categories);
        sorted.sort(Comparator.comparingInt(GuideCategory::order).thenComparing(GuideCategory::id));
        return new GuideBook(List.copyOf(sorted));
    }

    public Optional<GuideCategory> category(String id) {
        String normalized = id == null ? "" : id.trim().toLowerCase(java.util.Locale.ROOT);
        return categories.stream().filter(category -> category.id().equals(normalized)).findFirst();
    }

    public Optional<GuideEntry> entry(String categoryId, String entryId) {
        String normalizedEntry = entryId == null ? "" : entryId.trim().toLowerCase(java.util.Locale.ROOT);
        return category(categoryId)
                .flatMap(category -> category.entries().stream()
                        .filter(entry -> entry.id().equals(normalizedEntry))
                        .findFirst());
    }

    /** Flat deterministic entry order across all categories, used for next/previous navigation. */
    public List<EntryRef> flatEntries() {
        List<EntryRef> flat = new ArrayList<>();
        for (GuideCategory category : categories) {
            for (GuideEntry entry : category.entries()) {
                flat.add(new EntryRef(category.id(), entry.id()));
            }
        }
        return List.copyOf(flat);
    }

    public Optional<EntryRef> next(EntryRef current) {
        return step(current, 1);
    }

    public Optional<EntryRef> previous(EntryRef current) {
        return step(current, -1);
    }

    private Optional<EntryRef> step(EntryRef current, int direction) {
        List<EntryRef> flat = flatEntries();
        int index = flat.indexOf(current);
        if (index < 0) return Optional.empty();
        int next = index + direction;
        return (next >= 0 && next < flat.size()) ? Optional.of(flat.get(next)) : Optional.empty();
    }

    /** A category-qualified entry reference. */
    public record EntryRef(String categoryId, String entryId) {
    }
}

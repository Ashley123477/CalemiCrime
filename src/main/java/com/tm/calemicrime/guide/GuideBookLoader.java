package com.tm.calemicrime.guide;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mojang.serialization.DataResult;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Parses data-driven guide definitions. Every file under the guide data directory defines one
 * category. Malformed files, unknown block kinds, and duplicate ids are skipped with logged
 * errors instead of failing the whole pack stack.
 */
public final class GuideBookLoader {

    private GuideBookLoader() {
    }

    /** The parsed book plus one human-readable error per skipped definition. */
    public record LoadResult(GuideBook book, List<String> errors) {
        public boolean hasErrors() {
            return !errors.isEmpty();
        }
    }

    /** One parsed category definition, or nothing plus the reasons it was rejected. */
    public record CategoryParse(Optional<GuideCategory> category, List<String> errors) {
    }

    public static LoadResult load(Gson gson, Map<ResourceLocation, JsonElement> resources) {
        List<String> errors = new ArrayList<>();
        // Deterministic processing order regardless of resource map iteration order.
        List<ResourceLocation> locations = new ArrayList<>(resources.keySet());
        locations.sort(ResourceLocation::compareTo);

        Map<String, GuideCategory> categoriesById = new LinkedHashMap<>();
        for (ResourceLocation location : locations) {
            CategoryParse parsed = parseCategory(gson, resources.get(location));
            parsed.errors().forEach(error -> errors.add(location + ": " + error));
            parsed.category().ifPresent(category -> {
                if (categoriesById.putIfAbsent(category.id(), category) != null) {
                    errors.add(location + ": duplicate guide category id '" + category.id()
                            + "' (defined by an earlier resource); skipped");
                }
            });
        }

        List<GuideCategory> categories = new ArrayList<>(categoriesById.values());
        if (categories.size() > GuideCategory.MAX_CATEGORIES) {
            errors.add("Guide exceeds " + GuideCategory.MAX_CATEGORIES
                    + " categories; only the first " + GuideCategory.MAX_CATEGORIES + " were kept");
            categories = new ArrayList<>(categories.subList(0, GuideCategory.MAX_CATEGORIES));
        }
        return new LoadResult(GuideBook.of(categories), List.copyOf(errors));
    }

    /** Parses one category resource. Never throws: problems are reported in the result. */
    public static CategoryParse parseCategory(Gson gson, JsonElement element) {
        CategoryData data;
        try {
            data = gson.fromJson(element, CategoryData.class);
        }
        catch (RuntimeException exception) {
            return new CategoryParse(Optional.empty(),
                    List.of("guide category JSON is malformed: " + exception.getMessage()));
        }
        if (data == null) {
            return new CategoryParse(Optional.empty(), List.of("guide category JSON is empty"));
        }

        List<GuideEntry> entries = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        if (data.entries != null) {
            for (EntryData entryData : data.entries) {
                List<GuidePage> pages = new ArrayList<>();
                List<String> entryErrors = new ArrayList<>();
                if (entryData != null && entryData.pages != null) {
                    for (int i = 0; i < entryData.pages.size(); i++) {
                        PageData pageData = entryData.pages.get(i);
                        String pageLabel = "page " + (i + 1);
                        List<GuideBlock> blocks = new ArrayList<>();
                        if (pageData != null && pageData.blocks != null) {
                            for (int b = 0; b < pageData.blocks.size(); b++) {
                                BlockData blockData = pageData.blocks.get(b);
                                String blockLabel = pageLabel + ", block " + (b + 1);
                                collect(GuideBlock.parse(
                                                blockData == null ? null : blockData.type,
                                                blockData == null ? null : blockData.variant,
                                                blockData == null ? null : blockData.text,
                                                blockData == null ? null : blockData.id,
                                                blockData == null ? null : blockData.items,
                                                blockData == null ? null : blockData.labels),
                                        blocks::add,
                                        error -> entryErrors.add(blockLabel + ": " + error));
                            }
                        }
                        collect(GuidePage.parse(i, pageData == null ? null : pageData.title, blocks),
                                pages::add,
                                error -> entryErrors.add(pageLabel + ": " + error));
                    }
                }
                collect(GuideEntry.parse(
                                entryData == null ? null : entryData.id,
                                entryData == null ? null : entryData.title,
                                pages),
                        parsedEntry -> {
                            if (!entries.stream().anyMatch(existing -> existing.id().equals(parsedEntry.id()))) {
                                entries.add(parsedEntry);
                            } else {
                                entryErrors.add("duplicate guide entry id '"
                                        + parsedEntry.id() + "'; skipped");
                            }
                        },
                        error -> entryErrors.add("entry: " + error));
                errors.addAll(entryErrors);
            }
        }

        List<String> allErrors = new ArrayList<>(errors);
        DataResult<GuideCategory> categoryResult = GuideCategory.parse(data.id, data.title, data.order, entries);
        categoryResult.error().ifPresent(error -> allErrors.add(error.message()));
        return new CategoryParse(categoryResult.result(), List.copyOf(allErrors));
    }

    private static <T> Optional<T> collect(DataResult<T> result, Consumer<T> onValue,
                                            Consumer<String> onError) {
        result.result().ifPresent(onValue);
        if (result.isError()) {
            result.error().ifPresent(error -> onError.accept(error.message()));
            return Optional.empty();
        }
        return result.result();
    }

    /** Raw category file shape; the domain model is validated separately. */
    public static final class CategoryData {
        public String id;
        public String title;
        public Integer order;
        public List<EntryData> entries;
    }

    public static final class EntryData {
        public String id;
        public String title;
        public List<PageData> pages;
    }

    public static final class PageData {
        public String title;
        public List<BlockData> blocks;
    }

    public static final class BlockData {
        public String type;
        public String variant;
        public String text;
        public String id;
        /** Sequence blocks only: ordered item ids for the icon row. */
        public List<String> items;
        /** Sequence blocks only: optional captions, one per item, same order. */
        public List<String> labels;
    }
}

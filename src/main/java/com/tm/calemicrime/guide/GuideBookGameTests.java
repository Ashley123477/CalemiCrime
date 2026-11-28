package com.tm.calemicrime.guide;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.tm.calemicrime.main.CCReference;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Model-level tests for the general-purpose guide. These never open the screen: they verify the
 * data contract (ids, ordering, safety) of the book itself.
 */
@GameTestHolder(CCReference.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GuideBookGameTests {

    private static final Gson GSON = new Gson();
    private static final List<String> REQUIRED_CANNABIS_ENTRIES = List.of(
            "overview", "growing", "breeding", "strain_discovery", "genetics",
            "genotype_phenotype", "quality", "consistency", "selective_breeding",
            "named_strains", "lineage", "processing");

    private GuideBookGameTests() {
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void bundledGuideLoadsTheCompleteCannabisCategory(GameTestHelper helper) {
        GuideBook book = GuideBookData.book();
        helper.assertFalse(book.categories().isEmpty(), "The bundled guide loaded no categories");

        Optional<GuideCategory> cannabis = book.category("cannabis");
        helper.assertTrue(cannabis.isPresent(), "The bundled guide is missing the cannabis category");
        if (cannabis.isEmpty()) return;

        for (String requiredId : REQUIRED_CANNABIS_ENTRIES) {
            Optional<GuideEntry> entry = cannabis.get().entries().stream()
                    .filter(e -> e.id().equals(requiredId))
                    .findFirst();
            helper.assertTrue(entry.isPresent(), "The cannabis category is missing entry " + requiredId);
            if (entry.isPresent()) {
                helper.assertTrue(!entry.get().pages().isEmpty(),
                        "Guide entry " + requiredId + " has no pages");
                for (GuidePage page : entry.get().pages()) {
                    helper.assertTrue(!page.blocks().isEmpty(),
                            "Guide entry " + requiredId + " has an empty page");
                }
            }
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void guideOrderingIsDeterministicAcrossParseOrders(GameTestHelper helper) {
        Map<ResourceLocation, JsonElement> first = new LinkedHashMap<>();
        first.put(ResourceLocation.withDefaultNamespace("guide_zeta"), categoryJson("zeta", 20, "one"));
        first.put(ResourceLocation.withDefaultNamespace("guide_alpha"), categoryJson("alpha", 10, "one"));
        Map<ResourceLocation, JsonElement> second = new LinkedHashMap<>();
        second.put(ResourceLocation.withDefaultNamespace("guide_alpha"), categoryJson("alpha", 10, "one"));
        second.put(ResourceLocation.withDefaultNamespace("guide_zeta"), categoryJson("zeta", 20, "one"));

        GuideBook a = GuideBookLoader.load(GSON, first).book();
        GuideBook b = GuideBookLoader.load(GSON, second).book();
        helper.assertValueEqual(a, b, "Guide category order depends on resource map order");
        helper.assertValueEqual(a.categories().get(0).id(), "alpha",
                "Categories were not sorted by order first");
        helper.assertValueEqual(a.categories().get(1).id(), "zeta", "Categories were not sorted by order first");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void duplicateAndMalformedDefinitionsFailSafely(GameTestHelper helper) {
        Map<ResourceLocation, JsonElement> resources = new HashMap<>();
        resources.put(ResourceLocation.withDefaultNamespace("guide_alpha"), categoryJson("alpha", 1, "one"));
        resources.put(ResourceLocation.withDefaultNamespace("guide_alpha_dup"), categoryJson("alpha", 9, "dup"));
        resources.put(ResourceLocation.withDefaultNamespace("guide_broken"),
                JsonParser.parseString("[1, 2, 3]"));
        resources.put(ResourceLocation.withDefaultNamespace("guide_badblock"),
                categoryJson("badblock", 2, "one", "unknown_kind"));
        resources.put(ResourceLocation.withDefaultNamespace("guide_dupentry"),
                categoryJsonWithDuplicateEntry("dupentry", 3));

        GuideBookLoader.LoadResult result = GuideBookLoader.load(GSON, resources);
        helper.assertTrue(result.hasErrors(), "The guide reported no problems for bad definitions");
        helper.assertTrue(result.book().category("alpha").isPresent(),
                "A valid category was lost next to malformed definitions");
        helper.assertTrue(result.book().category("badblock").isEmpty(),
                "A category with an unknown block kind was accepted");
        helper.assertFalse(result.book().category("dupentry").isEmpty(),
                "A category with one duplicate entry was dropped entirely");
        if (result.book().category("dupentry").isPresent()) {
            long entries = result.book().category("dupentry").get().entries().stream()
                    .filter(e -> e.id().equals("one")).count();
            helper.assertValueEqual(entries, 1L, "Duplicate entry ids both survived");
        }
        helper.assertTrue(result.book().category("alpha").get().order() == 1,
                "A later duplicate category replaced the first definition");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void multipleUnrelatedCategoriesCoexist(GameTestHelper helper) {
        Map<ResourceLocation, JsonElement> resources = new LinkedHashMap<>();
        resources.put(ResourceLocation.withDefaultNamespace("guide_economy"), categoryJson("economy", 5, "taxes"));
        resources.put(ResourceLocation.withDefaultNamespace("guide_plots"), categoryJson("plots", 5, "renting"));
        resources.put(ResourceLocation.withDefaultNamespace("guide_security"), categoryJson("security", 1, "regions"));

        GuideBook book = GuideBookLoader.load(GSON, resources).book();
        helper.assertValueEqual(book.categories().size(), 3, "Unrelated categories did not coexist");
        helper.assertValueEqual(book.categories().get(0).id(), "security",
                "Lower order did not sort first");
        helper.assertValueEqual(book.categories().get(1).id(), "economy",
                "Tied orders were not broken by id");
        helper.assertValueEqual(book.categories().get(2).id(), "plots",
                "Tied orders were not broken by id");

        List<GuideBook.EntryRef> flat = book.flatEntries();
        helper.assertValueEqual(flat.size(), 3, "Flat entry navigation lost an entry");
        helper.assertValueEqual(flat.get(0).categoryId(), "security", "Flat navigation order changed");
        helper.assertValueEqual(book.next(flat.get(0)).orElseThrow().categoryId(), "economy",
                "Next navigation did not cross category boundaries");
        helper.assertTrue(book.previous(flat.get(0)).isEmpty(),
                "Previous navigation escaped the start of the book");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void genericModelHasNoCannabisRequirement(GameTestHelper helper) {
        Map<ResourceLocation, JsonElement> resources = new LinkedHashMap<>();
        resources.put(ResourceLocation.withDefaultNamespace("guide_misc"), categoryJson("misc", 1, "hello"));
        resources.put(ResourceLocation.withDefaultNamespace("guide_other"), categoryJson("other", 2, "world"));

        GuideBook book = GuideBookLoader.load(GSON, resources).book();
        helper.assertTrue(book.category("cannabis").isEmpty(),
                "A non-cannabis book pretended to contain the cannabis category");
        helper.assertTrue(book.entry("cannabis", "overview").isEmpty(),
                "A non-cannabis book resolved a cannabis entry");
        List<GuideBook.EntryRef> flat = book.flatEntries();
        helper.assertValueEqual(flat.size(), 2, "Flat entry navigation lost an entry");
        helper.assertValueEqual(book.next(flat.get(0)).orElseThrow().entryId(), "world",
                "Next navigation across categories failed");
        helper.assertTrue(book.next(flat.get(1)).isEmpty(),
                "Next navigation escaped the end of the book");
        helper.assertTrue(book.previous(flat.get(0)).isEmpty(),
                "Previous navigation escaped the start of the book");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void oversizedDefinitionsAreRejected(GameTestHelper helper) {
        JsonObject tooManyBlocks = new JsonObject();
        tooManyBlocks.addProperty("type", "paragraph");
        tooManyBlocks.addProperty("text", "x");
        JsonObject page = new JsonObject();
        com.google.gson.JsonArray blocks = new com.google.gson.JsonArray();
        for (int i = 0; i < GuidePage.MAX_BLOCKS_PER_PAGE + 1; i++) {
            blocks.add(tooManyBlocks.deepCopy());
        }
        page.add("blocks", blocks);
        JsonObject entry = new JsonObject();
        entry.addProperty("id", "big");
        entry.addProperty("title", "guide.test.big");
        com.google.gson.JsonArray pages = new com.google.gson.JsonArray();
        pages.add(page);
        entry.add("pages", pages);
        JsonObject category = new JsonObject();
        category.addProperty("id", "oversize");
        category.addProperty("title", "guide.test.oversize");
        category.addProperty("order", 1);
        com.google.gson.JsonArray entries = new com.google.gson.JsonArray();
        entries.add(entry);
        category.add("entries", entries);

        Map<ResourceLocation, JsonElement> resources = new HashMap<>();
        resources.put(ResourceLocation.withDefaultNamespace("guide_oversize"), category);
        GuideBookLoader.LoadResult result = GuideBookLoader.load(GSON, resources);
        helper.assertTrue(result.book().category("oversize").isEmpty(),
                "A page with too many blocks was accepted");
        helper.assertTrue(result.hasErrors(), "Oversized blocks produced no error");

        JsonObject longText = new JsonObject();
        longText.addProperty("type", "paragraph");
        longText.addProperty("text", "a".repeat(GuideBlock.MAX_TEXT_LENGTH + 1));
        Map<ResourceLocation, JsonElement> longResources = new HashMap<>();
        longResources.put(ResourceLocation.withDefaultNamespace("guide_longtext"),
                categoryJsonWithBlock("longtext", 1, longText));
        helper.assertTrue(GuideBookLoader.load(GSON, longResources).book().category("longtext").isEmpty(),
                "Oversized guide text was accepted");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void sequenceBlocksValidateItemsAndLabels(GameTestHelper helper) {
        // Valid: a labeled sequence parses and keeps item/label order.
        com.mojang.serialization.DataResult<GuideBlock> ok = GuideBlock.parse(GuideBlock.SEQUENCE, null, null, null,
                List.of("calemicrime:cannabis_seeds", "calemicrime:cannabis"),
                List.of("Seed", "Plant"));
        helper.assertFalse(ok.isError(), "A valid sequence block was rejected");
        if (ok.result().isPresent() && ok.result().get() instanceof GuideBlock.Sequence seq) {
            helper.assertValueEqual(seq.itemIds().size(), 2, "Sequence lost an item");
            helper.assertValueEqual(seq.itemIds().get(0), "calemicrime:cannabis_seeds", "Sequence item order changed");
            helper.assertValueEqual(seq.labels().get(1), "Plant", "Sequence label order changed");
        } else {
            helper.fail("A valid sequence block did not parse into a Sequence");
        }

        // Valid without labels: labels normalize to an empty list.
        com.mojang.serialization.DataResult<GuideBlock> noLabels = GuideBlock.parse(GuideBlock.SEQUENCE, null, null, null,
                List.of("calemicrime:kush"), null);
        helper.assertFalse(noLabels.isError(), "An unlabeled sequence was rejected");
        if (noLabels.result().isPresent() && noLabels.result().get() instanceof GuideBlock.Sequence seq) {
            helper.assertValueEqual(seq.labels().size(), 0, "Missing labels must normalize to an empty list");
        }

        // Missing or empty items.
        helper.assertTrue(GuideBlock.parse(GuideBlock.SEQUENCE, null, null, null, null, null).isError(),
                "A sequence without items must be rejected");
        helper.assertTrue(GuideBlock.parse(GuideBlock.SEQUENCE, null, null, null, List.of(), null).isError(),
                "An empty sequence must be rejected");

        // Too many items.
        List<String> tooMany = new ArrayList<>();
        for (int i = 0; i < GuideBlock.MAX_SEQUENCE_ITEMS + 1; i++) {
            tooMany.add("test:item" + i);
        }
        helper.assertTrue(GuideBlock.parse(GuideBlock.SEQUENCE, null, null, null, tooMany, null).isError(),
                "An oversized sequence must be rejected");

        // Label count mismatch, blank id, oversized label.
        helper.assertTrue(GuideBlock.parse(GuideBlock.SEQUENCE, null, null, null,
                List.of("a:b", "c:d"), List.of("one")).isError(),
                "A label count mismatch must be rejected");
        helper.assertTrue(GuideBlock.parse(GuideBlock.SEQUENCE, null, null, null,
                List.of("   "), null).isError(), "A blank sequence item id must be rejected");
        helper.assertTrue(GuideBlock.parse(GuideBlock.SEQUENCE, null, null, null,
                List.of("a:b"), List.of("l".repeat(GuideBlock.MAX_SEQUENCE_LABEL_LENGTH + 1))).isError(),
                "An oversized sequence label must be rejected");

        // Sequence lists must not affect other block kinds.
        helper.assertFalse(GuideBlock.parse(GuideBlock.PARAGRAPH, null, "hello", null,
                List.of("calemicrime:kush"), null).isError(),
                "Sequence lists must not affect other block kinds");
        helper.succeed();
    }

    private static JsonObject categoryJson(String id, int order, String entryId) {
        return categoryJson(id, order, entryId, "paragraph");
    }

    private static JsonObject categoryJson(String id, int order, String entryId, String blockType) {
        JsonObject block = new JsonObject();
        block.addProperty("type", blockType);
        block.addProperty("text", "Sample text for " + entryId);
        JsonObject page = new JsonObject();
        com.google.gson.JsonArray blocks = new com.google.gson.JsonArray();
        blocks.add(block);
        page.add("blocks", blocks);
        JsonObject entry = new JsonObject();
        entry.addProperty("id", entryId);
        entry.addProperty("title", "guide.test." + entryId);
        com.google.gson.JsonArray pages = new com.google.gson.JsonArray();
        pages.add(page);
        entry.add("pages", pages);
        JsonObject category = new JsonObject();
        category.addProperty("id", id);
        category.addProperty("title", "guide.test." + id);
        category.addProperty("order", order);
        com.google.gson.JsonArray entries = new com.google.gson.JsonArray();
        entries.add(entry);
        category.add("entries", entries);
        return category;
    }

    private static JsonObject categoryJsonWithDuplicateEntry(String id, int order) {
        JsonObject category = categoryJson(id, order, "one");
        com.google.gson.JsonArray entries = category.getAsJsonArray("entries");
        entries.add(entries.get(0).deepCopy());
        return category;
    }

    private static JsonObject categoryJsonWithBlock(String id, int order, JsonObject block) {
        JsonObject page = new JsonObject();
        com.google.gson.JsonArray blocks = new com.google.gson.JsonArray();
        blocks.add(block);
        page.add("blocks", blocks);
        JsonObject entry = new JsonObject();
        entry.addProperty("id", "one");
        entry.addProperty("title", "guide.test.one");
        com.google.gson.JsonArray pages = new com.google.gson.JsonArray();
        pages.add(page);
        entry.add("pages", pages);
        JsonObject category = new JsonObject();
        category.addProperty("id", id);
        category.addProperty("title", "guide.test." + id);
        category.addProperty("order", order);
        com.google.gson.JsonArray entries = new com.google.gson.JsonArray();
        entries.add(entry);
        category.add("entries", entries);
        return category;
    }
}

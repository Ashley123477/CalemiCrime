package com.tm.calemicrime.file;

import com.google.gson.reflect.TypeToken;
import com.tm.calemicrime.util.FileHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

public class LootBoxFile {

    public static ArrayList<LootEntry> list;

    public static void init() { reload(); }

    public static boolean reload() {
        try {
            list = FileHelper.readFileOrCreate("LootBoxLoot", getDefaults(), new TypeToken<ArrayList<LootEntry>>(){},
                    entries -> entries.stream().allMatch(entry -> entry != null && entry.isValidConfiguration()));
            return true;
        } catch (RuntimeException failure) {
            if (list == null) throw failure;
            com.mojang.logging.LogUtils.getLogger().error("LootBoxLoot reload rejected; keeping previous values", failure);
            return false;
        }
    }

    private static ArrayList<LootEntry> getDefaults() {

        ArrayList<LootEntry> entries = new ArrayList<>();
        entries.add(new LootEntry("generic", "dirt", "minecraft:dirt", 2, 0));
        entries.add(new LootEntry("generic", "cobblestone", "minecraft:cobblestone", 4, 1));
        entries.add(new LootEntry("generic", "oak_planks", "minecraft:oak_planks", 6, 2));
        entries.add(new LootEntry("generic", "diamond", "minecraft:diamond", 1, 3));
        entries.add(new LootEntry("generic", "nether_start", "minecraft:nether_star", 1, 4));
        return entries;
    }

    public static LootEntry getLootBoxReward(Player player, String pool) {
        return selectReward(list, pool, player.getRandom());
    }

    /** Preserve rarity weights, uniform groups, then uniform entries within the chosen rarity/group. */
    public static LootEntry selectReward(List<LootEntry> configured, String pool, RandomSource random) {
        if (configured == null || pool == null) return null;
        List<LootEntry> valid = new ArrayList<>();
        boolean[] populated = new boolean[5];
        for (LootEntry entry : configured) {
            if (entry == null || !pool.equals(entry.pool()) || entry.group() == null
                    || entry.rarityIndex() < 0 || entry.rarityIndex() >= populated.length) continue;
            ItemStack stack = entry.getStack();
            if (stack.isEmpty() || entry.count() <= 0 || entry.count() > stack.getMaxStackSize()) continue;
            valid.add(entry);
            populated[entry.rarityIndex()] = true;
        }
        int[] weights = {50, 20, 15, 10, 5};
        int total = 0;
        for (int rarity = 0; rarity < weights.length; rarity++) if (populated[rarity]) total += weights[rarity];
        if (total == 0) return null;
        int draw = random.nextInt(total);
        int chosenRarity = 0;
        for (; chosenRarity < weights.length; chosenRarity++) {
            if (!populated[chosenRarity]) continue;
            draw -= weights[chosenRarity];
            if (draw < 0) break;
        }
        List<String> groups = new ArrayList<>();
        for (LootEntry entry : valid) {
            if (entry.rarityIndex() == chosenRarity && !groups.contains(entry.group())) groups.add(entry.group());
        }
        String group = groups.get(random.nextInt(groups.size()));
        List<LootEntry> candidates = new ArrayList<>();
        for (LootEntry entry : valid) {
            if (entry.rarityIndex() == chosenRarity && group.equals(entry.group())) candidates.add(entry);
        }
        return candidates.get(random.nextInt(candidates.size()));
    }

    public static final class LootEntry {

        private final String pool;
        private final String group;
        private final String itemArg;
        private final Integer count;
        private final Integer rarityIndex;
        private final String customData;

        public LootEntry(String pool, String group, String itemArg, int count, int rarityIndex) {
            this(pool, group, itemArg, count, rarityIndex, null);
        }

        public LootEntry(String pool, String group, String itemArg, int count, int rarityIndex, String customData) {
            this.customData = customData;
            this.pool = pool;
            this.group = group;
            this.itemArg = itemArg;
            this.count = count;
            this.rarityIndex = rarityIndex;
        }

        private String itemId() {
            if (itemArg == null) return "";
            int tagStart = itemArg.indexOf('{');
            return (tagStart < 0 ? itemArg : itemArg.substring(0, tagStart)).trim();
        }

        private String itemData() {
            int tagStart = itemArg == null ? -1 : itemArg.indexOf('{');
            if (tagStart >= 0) {
                if (customData != null && !customData.isBlank())
                    throw new IllegalArgumentException("Specify inline legacy NBT or customData, not both");
                return itemArg.substring(tagStart);
            }
            return customData;
        }

        public boolean isValidConfiguration() {
            if (pool == null || pool.isBlank() || group == null || group.isBlank()
                    || count == null || count <= 0 || rarityIndex == null || rarityIndex < 0 || rarityIndex >= 5
                    || ResourceLocation.tryParse(itemId()) == null) return false;
            try {
                String data = itemData();
                if (data != null && !data.isBlank()) TagParser.parseTag(data);
                return true;
            } catch (Exception malformed) {
                return false;
            }
        }

        /** Old cape Pattern NBT becomes modern custom_data; plain reward IDs retain their behavior. */
        public ItemStack getStack() {
            if (!isValidConfiguration()) return ItemStack.EMPTY;
            ResourceLocation id = ResourceLocation.parse(itemId());
            if (!BuiltInRegistries.ITEM.containsKey(id)) return ItemStack.EMPTY;
            try {
                ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.get(id), count);
                String data = itemData();
                if (data != null && !data.isBlank())
                    stack.set(DataComponents.CUSTOM_DATA, CustomData.of(TagParser.parseTag(data)));
                return stack;
            } catch (Exception malformed) {
                return ItemStack.EMPTY;
            }
        }

        public String pool() {
            return pool;
        }

        public String group() {
            return group;
        }

        public String itemArg() {
            return itemArg;
        }

        public int count() {
            return count;
        }

        public int rarityIndex() {
            return rarityIndex;
        }
    }
}

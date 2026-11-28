package com.tm.calemicrime.integration.ceconomy;

import com.ashley.ceconomy.trades.TradeItemConverters;
import com.tm.calemicrime.main.CCReference;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

/** Converts only the legacy data read by ItemLootBox through ItemStackData. */
public final class LootBoxTradeConverter {
    private LootBoxTradeConverter() {}

    public static void register() {
        TradeItemConverters.registerLegacy(CCReference.MOD_ID, LootBoxTradeConverter::convert);
    }

    static void convert(ResourceLocation item, CompoundTag legacy, CompoundTag components, int depth) {
        if (!item.equals(ResourceLocation.fromNamespaceAndPath(CCReference.MOD_ID, "loot_box"))
                || !legacy.contains("Pool")) return;
        if (!legacy.contains("Pool", Tag.TAG_STRING)) {
            throw new IllegalArgumentException(item + ".Pool must be a string (loot-box pool name)");
        }
        // Pool names come from the user's loot configuration, not a hardcoded trade list.
        // An empty string retains ItemLootBox's existing generic-pool fallback.
        CompoundTag custom = new CompoundTag();
        if (components.contains("minecraft:custom_data")) {
            if (!components.contains("minecraft:custom_data", Tag.TAG_COMPOUND)) {
                throw new IllegalArgumentException(item + ": minecraft:custom_data must be a compound");
            }
            custom = components.getCompound("minecraft:custom_data").copy();
            if (custom.contains("Pool")) {
                throw new IllegalArgumentException(item + ": conflicting legacy Pool and minecraft:custom_data.Pool");
            }
        }
        custom.put("Pool", legacy.get("Pool").copy());
        components.put("minecraft:custom_data", custom);
        legacy.remove("Pool");
        // Leave every other field for CEconomy's strict vanilla/unsupported-data validation.
    }
}

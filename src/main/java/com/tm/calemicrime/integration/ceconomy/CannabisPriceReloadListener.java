package com.tm.calemicrime.integration.ceconomy;

import com.ashley.ceconomy.api.trade.TradeMatchRegistry;
import com.google.gson.*;
import com.mojang.logging.LogUtils;
import com.tm.calemicrime.cannabis.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.*;
import net.minecraft.util.profiling.ProfilerFiller;
import java.util.Map;

/** Build an immutable replacement before publishing. An invalid reload retains the valid provider. */
public final class CannabisPriceReloadListener extends SimpleJsonResourceReloadListener {
    public CannabisPriceReloadListener() { super(new Gson(),"cannabis_prices"); }
    @Override protected void apply(Map<ResourceLocation,JsonElement> resources,ResourceManager manager,ProfilerFiller profiler) {
        try {
            JsonElement json=resources.get(ResourceLocation.fromNamespaceAndPath("calemicrime","prices"));
            if(json==null)throw new IllegalArgumentException("Missing calemicrime:cannabis_prices/prices.json");
            var table=CannabisPriceTable.parse(json.getAsJsonObject(),CannabisCatalog.server());
            TradeMatchRegistry.reload(CannabisTradeProvider.ID,()->new CannabisTradeProvider(table));
            LogUtils.getLogger().info("Loaded cannabis strain/THC-grade buyer price table; posts require an explicit binding");
        } catch(RuntimeException invalid) {
            LogUtils.getLogger().error("Cannabis buyer price reload rejected; retaining last valid provider",invalid);
        }
    }
}

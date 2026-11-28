package com.tm.calemicrime.event;

import com.tm.calemicrime.cannabis.CannabisCatalog;
import com.tm.calemicrime.cannabis.CannabisStacks;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.item.trading.MerchantOffer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.BasicItemListing;
import net.neoforged.neoforge.event.village.VillagerTradesEvent;
import net.neoforged.neoforge.event.village.WandererTradesEvent;

/** Makes only foundation genetics available through ordinary survival play. */
public final class CannabisFoundationTradeEvents {

    @SubscribeEvent
    public void addFarmerTrade(VillagerTradesEvent event) {
        if (event.getType() == VillagerProfession.FARMER) {
            event.getTrades().get(1).add(randomFoundationTrade());
        }
    }

    @SubscribeEvent
    public void addWanderingTrade(WandererTradesEvent event) {
        event.getGenericTrades().add(randomFoundationTrade());
    }

    private static VillagerTrades.ItemListing randomFoundationTrade() {
        return (merchant, random) -> {
            var foundations = CannabisCatalog.server().foundations();
            if (foundations.isEmpty()) return null;
            var strain = foundations.get(random.nextInt(foundations.size()));
            MerchantOffer offer = new BasicItemListing(5, CannabisStacks.seed(strain.id()), 1, 2, 0.05F)
                    .getOffer(merchant, random);
            return offer;
        };
    }
}

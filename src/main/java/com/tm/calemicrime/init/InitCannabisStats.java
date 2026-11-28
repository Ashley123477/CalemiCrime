package com.tm.calemicrime.init;

import com.tm.calemicrime.main.CCReference;
import com.tm.calemicrime.cannabis.knowledge.CannabisKnowledgeView;
import com.tm.calemicrime.cannabis.knowledge.CannabisKnowledge;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.StatFormatter;
import net.minecraft.stats.Stats;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Vanilla custom statistic, usable by FTB Quests without an FTB dependency. */
public final class InitCannabisStats {
    private static final DeferredRegister<ResourceLocation> CUSTOM=DeferredRegister.create(Registries.CUSTOM_STAT,CCReference.MOD_ID);
    public static final DeferredHolder<ResourceLocation,ResourceLocation> STRAINS_DISCOVERED=CUSTOM.register("cannabis_strains_discovered",
            ()->ResourceLocation.fromNamespaceAndPath(CCReference.MOD_ID,"cannabis_strains_discovered"));
    public static final DeferredHolder<ResourceLocation,ResourceLocation> SUCCESSFUL_BREEDINGS=CUSTOM.register("cannabis_successful_breedings",
            ()->ResourceLocation.fromNamespaceAndPath(CCReference.MOD_ID,"cannabis_successful_breedings"));
    private InitCannabisStats() {}
    public static void register(IEventBus bus) {
        CUSTOM.register(bus);
        bus.addListener(InitCannabisStats::setup);
    }
    private static void setup(FMLCommonSetupEvent event) {
        // Instantiate on both sides before any quest editor enumerates Stats.CUSTOM.
        event.enqueueWork(()->{
            Stats.CUSTOM.get(STRAINS_DISCOVERED.get(),StatFormatter.DEFAULT);
            Stats.CUSTOM.get(SUCCESSFUL_BREEDINGS.get(),StatFormatter.DEFAULT);
        });
    }
    public static void sync(ServerPlayer player,CannabisKnowledgeView knowledge) {
        if(player instanceof FakePlayer)return;
        var stat=Stats.CUSTOM.get(STRAINS_DISCOVERED.get(),StatFormatter.DEFAULT);
        int unique=knowledge.acquired().size();
        // The ledger is authoritative. Reconcile on login/reload/knowledge changes,
        // rather than counting seed stacks, pickup events or packet deliveries.
        if(player.getStats().getValue(stat)!=unique)player.getStats().setValue(player,stat,unique);
        var breedingStat=Stats.CUSTOM.get(SUCCESSFUL_BREEDINGS.get(),StatFormatter.DEFAULT);
        int successful=CannabisKnowledge.get(player.server).successfulBreedings(player.getUUID());
        if(player.getStats().getValue(breedingStat)!=successful)player.getStats().setValue(player,breedingStat,successful);
    }
}

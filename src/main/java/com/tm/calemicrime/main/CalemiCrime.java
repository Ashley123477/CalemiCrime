package com.tm.calemicrime.main;

import com.tm.calemicrime.client.render.RenderDryingRack;
import com.tm.calemicrime.cannabis.CannabisCatalog;
import com.tm.calemicrime.cannabis.CannabisCatalogReloadListener;
import com.tm.calemicrime.guide.GuideBookReloadListener;
import com.tm.calemicrime.client.render.RenderRadiationProjector;
import com.tm.calemicrime.command.CrimeCommandsBase;
import com.tm.calemicrime.event.*;
import com.tm.calemicrime.file.*;
import com.tm.calemicrime.init.*;
import com.tm.calemicrime.integration.ceconomy.LootBoxTradeConverter;
import com.tm.calemicrime.packet.CCPacketHandler;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.capability.ICurioItem;

/**
 * The main class for Calemi's Economy
 */
@Mod(CCReference.MOD_ID)
public class CalemiCrime {

    /**
     * A reference to the instance of the mod.
     */
    public static CalemiCrime instance;

    /**
     * Used to register the client and common setup methods.
     */
    public static IEventBus MOD_EVENT_BUS;

    public static final ResourceKey<DamageType> BLACK_TAR_EXPIRE = damageType("black_tar_expire");
    public static final ResourceKey<DamageType> RADIATION = damageType("radiation");

    /**
     * Everything starts here.
     */
    public CalemiCrime(IEventBus modEventBus, ModContainer modContainer) {
        if(net.neoforged.fml.ModList.get().isLoaded("ceconomy"))LootBoxTradeConverter.register();

        //Initializes the instance.
        instance = this;

        MOD_EVENT_BUS = modEventBus;
        MOD_EVENT_BUS.addListener(this::onCommonSetup);
        MOD_EVENT_BUS.addListener(CCPacketHandler::registerPackets);
        MOD_EVENT_BUS.addListener(this::onSetupComplete);

        CannabisCatalog.bootstrap();
        InitDataComponents.register(MOD_EVENT_BUS);
        InitItems.init(MOD_EVENT_BUS);
        InitCannabisStats.register(MOD_EVENT_BUS);
        InitBlockEntityTypes.BLOCK_ENTITY_TYPES.register(MOD_EVENT_BUS);
        InitRecipes.RECIPES.register(MOD_EVENT_BUS);
        InitRecipes.RECIPE_TYPES.register(MOD_EVENT_BUS);
        InitFluids.register(MOD_EVENT_BUS);
        InitMobEffects.MOB_EFFECTS.register(MOD_EVENT_BUS);
        InitSounds.SOUNDS.register(MOD_EVENT_BUS);
        if(net.neoforged.fml.ModList.get().isLoaded("ceconomy"))InitDisplayLinkBehaviours.register(MOD_EVENT_BUS);

        LootBoxFile.init();
        RegionTeamsFile.init();
        UnstuckLocationsFile.init();

        NeoForge.EVENT_BUS.register(this);

        CCConfig.init(modContainer);
    }

    private void onCommonSetup(final FMLCommonSetupEvent event) {
        CCPacketHandler.init();
        event.enqueueWork(() -> CuriosApi.registerCurio(InitItems.CAPE.get(), (ICurioItem) InitItems.CAPE.get()));
        NeoForge.EVENT_BUS.register(new MiscPreventionEvents());
        NeoForge.EVENT_BUS.register(new ToxicItemEvents());
        NeoForge.EVENT_BUS.register(new DrugEvents());
        NeoForge.EVENT_BUS.register(new CannabisFoundationTradeEvents());
        NeoForge.EVENT_BUS.register(new CannabisCatalogSyncEvents());
        NeoForge.EVENT_BUS.register(new GuideBookSyncEvents());
        NeoForge.EVENT_BUS.register(new LootRewardSessionEvents());
        // FTB Teams owns party membership; never evict players from its teams.

    }

    private static ResourceKey<DamageType> damageType(String name) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath(CCReference.MOD_ID, name));
    }

    public static DamageSource damageSource(Level level, ResourceKey<DamageType> damageType) {
        return level.damageSources().source(damageType);
    }

    private void onSetupComplete(final FMLLoadCompleteEvent event) {
        InitCompostables.init();
        if(net.neoforged.fml.ModList.get().isLoaded("ceconomy"))event.enqueueWork(InitDisplayLinkBehaviours::init);
    }

    @SubscribeEvent
    public void onServerStarting(RegisterCommandsEvent event) {
        CrimeCommandsBase.register(event.getDispatcher());
    }

    @SubscribeEvent
    public void addReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new CannabisCatalogReloadListener());
        if(net.neoforged.fml.ModList.get().isLoaded("ceconomy"))
            event.addListener(new com.tm.calemicrime.integration.ceconomy.CannabisPriceReloadListener());
        event.addListener(new GuideBookReloadListener());
    }

    @SubscribeEvent
    public void clearCannabisBuyerOnStop(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        if(net.neoforged.fml.ModList.get().isLoaded("ceconomy"))
            com.ashley.ceconomy.api.trade.TradeMatchRegistry.unregister(com.tm.calemicrime.integration.ceconomy.CannabisTradeProvider.ID);
    }
}

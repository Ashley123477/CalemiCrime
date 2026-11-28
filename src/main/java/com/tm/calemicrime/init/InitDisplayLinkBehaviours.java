package com.tm.calemicrime.init;

import com.simibubi.create.api.behaviour.display.DisplaySource;
import com.simibubi.create.api.registry.CreateRegistries;
import com.tm.calemicrime.displaylink.TradingPostDisplaySource;
import com.tm.calemicrime.main.CCReference;
import com.ashley.ceconomy.registry.BlockEntityTypeRegistry;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class InitDisplayLinkBehaviours {

    public static final DeferredRegister<DisplaySource> DISPLAY_SOURCES =
            DeferredRegister.create(CreateRegistries.DISPLAY_SOURCE, CCReference.MOD_ID);

    public static final DeferredHolder<DisplaySource, TradingPostDisplaySource> TRADING_POST =
            DISPLAY_SOURCES.register("trading_post", TradingPostDisplaySource::new);

    public static void register(IEventBus eventBus) {
        DISPLAY_SOURCES.register(eventBus);
    }

    public static void init() {
        DisplaySource.BY_BLOCK_ENTITY.add(BlockEntityTypeRegistry.TRADING_POST.get(), TRADING_POST.get());
    }
}

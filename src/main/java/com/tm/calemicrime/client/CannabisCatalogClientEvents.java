package com.tm.calemicrime.client;

import com.tm.calemicrime.main.CCReference;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

@EventBusSubscriber(modid = CCReference.MOD_ID, value = Dist.CLIENT)
public final class CannabisCatalogClientEvents {

    private CannabisCatalogClientEvents() {
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientCannabisCatalogHandler.reset();
    }
}

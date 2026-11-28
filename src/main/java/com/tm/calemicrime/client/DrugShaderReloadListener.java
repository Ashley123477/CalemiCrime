package com.tm.calemicrime.client;

import com.tm.calemicrime.main.CCReference;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;

@EventBusSubscriber(modid = CCReference.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class DrugShaderReloadListener {
    private DrugShaderReloadListener() {}

    @SubscribeEvent
    public static void register(RegisterClientReloadListenersEvent event) {
        // Reload apply runs on the render thread. Rebuild lazily after reload finishes,
        // using the fresh resource manager without resetting the player's current high.
        event.registerReloadListener((ResourceManagerReloadListener) manager -> DrugClientEvents.reloadShader());
    }
}

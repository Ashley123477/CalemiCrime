package com.tm.calemicrime.packet;

import com.tm.calemicrime.util.PlayerRequestLimiter;
import java.time.Duration;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

@EventBusSubscriber(modid = "calemicrime")
public final class RequestLimits {
    public static final PlayerRequestLimiter NOTEBOOK = new PlayerRequestLimiter(Duration.ofMillis(100));
    public static final PlayerRequestLimiter PLOTS = new PlayerRequestLimiter(Duration.ofMillis(200));
    private RequestLimits() {}

    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        NOTEBOOK.remove(event.getEntity().getUUID());
        PLOTS.remove(event.getEntity().getUUID());
    }
    @SubscribeEvent public static void stop(ServerStoppedEvent event) { NOTEBOOK.clear(); PLOTS.clear(); }
}

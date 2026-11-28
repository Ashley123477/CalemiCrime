package com.tm.calemicrime.event;

import com.mojang.logging.LogUtils;
import com.tm.calemicrime.cannabis.CannabisCatalog;
import com.tm.calemicrime.packet.CCPacketHandler;
import com.tm.calemicrime.packet.PacketCannabisCatalogSync;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import org.slf4j.Logger;

/** Sends the current authoritative snapshot after login and after successful server data synchronization. */
public final class CannabisCatalogSyncEvents {

    private static final Logger LOGGER = LogUtils.getLogger();

    @SubscribeEvent
    public void onDatapackSync(OnDatapackSyncEvent event) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        PacketCannabisCatalogSync payload = new PacketCannabisCatalogSync(catalogue);
        var players = event.getRelevantPlayers().toList();
        players.forEach(player -> CCPacketHandler.INSTANCE.sendTo(payload, player, null));
        if (event.getPlayer() == null) {
            LOGGER.info("Synchronized reloaded cannabis catalogue hash {} to {} player(s)",
                    catalogue.fingerprint(), players.size());
        }
        else {
            LOGGER.debug("Synchronized cannabis catalogue hash {} to joining player {}",
                    catalogue.fingerprint(), event.getPlayer().getGameProfile().getName());
        }
    }
}

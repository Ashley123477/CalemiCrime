package com.tm.calemicrime.client;

import com.mojang.logging.LogUtils;
import com.tm.calemicrime.cannabis.CannabisCatalog;
import com.tm.calemicrime.cannabis.CannabisCatalogClientChangedEvent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

@OnlyIn(Dist.CLIENT)
public final class ClientCannabisCatalogHandler {

    private static final Logger LOGGER = LogUtils.getLogger();

    private ClientCannabisCatalogHandler() {
    }

    public static void install(CannabisCatalog catalogue) {
        if (!CannabisCatalog.installSynchronizedClient(catalogue)) {
            LOGGER.debug("Cannabis catalogue sync already matches hash {}", catalogue.fingerprint());
            return;
        }
        LOGGER.info("Installed synchronized server cannabis catalogue: {}, schema {}, hash {}",
                catalogue.validation().summary(), CannabisCatalog.NETWORK_SCHEMA_VERSION, catalogue.fingerprint());
        NeoForge.EVENT_BUS.post(new CannabisCatalogClientChangedEvent(
                CannabisCatalog.client(), CannabisCatalog.clientSource()));
    }

    public static void reset() {
        if (!CannabisCatalog.resetClientToBundled()) return;
        CannabisCatalog catalogue = CannabisCatalog.client();
        LOGGER.info("Restored bundled cannabis catalogue after disconnect: {}, hash {}",
                catalogue.validation().summary(), catalogue.fingerprint());
        NeoForge.EVENT_BUS.post(new CannabisCatalogClientChangedEvent(
                catalogue, CannabisCatalog.clientSource()));
    }
}

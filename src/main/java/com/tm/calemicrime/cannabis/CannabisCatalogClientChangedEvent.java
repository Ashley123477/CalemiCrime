package com.tm.calemicrime.cannabis;

import net.neoforged.bus.api.Event;

/** Fired on the client main thread after its active catalogue snapshot changes. */
public final class CannabisCatalogClientChangedEvent extends Event {

    private final CannabisCatalog catalogue;
    private final CannabisCatalogSource source;

    public CannabisCatalogClientChangedEvent(CannabisCatalog catalogue, CannabisCatalogSource source) {
        this.catalogue = catalogue;
        this.source = source;
    }

    public CannabisCatalog catalogue() {
        return catalogue;
    }

    public CannabisCatalogSource source() {
        return source;
    }
}

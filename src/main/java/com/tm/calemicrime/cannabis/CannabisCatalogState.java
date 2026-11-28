package com.tm.calemicrime.cannabis;

import com.mojang.serialization.DataResult;

import java.util.Objects;

/** Atomically publishes immutable server, client, and bundled catalogue snapshots. */
public final class CannabisCatalogState {

    private volatile Views views;

    public CannabisCatalogState(CannabisCatalog initial) {
        Objects.requireNonNull(initial, "initial");
        views = new Views(initial, initial, new ClientView(initial, CannabisCatalogSource.BUNDLED));
    }

    public CannabisCatalog bundled() {
        return views.bundled();
    }

    public CannabisCatalog server() {
        return views.server();
    }

    public CannabisCatalog client() {
        return views.client().catalog();
    }

    public CannabisCatalogSource clientSource() {
        return views.client().source();
    }

    public synchronized void installBundled(CannabisCatalog catalogue) {
        Objects.requireNonNull(catalogue, "catalogue");
        Views current = views;
        ClientView client = current.client().source() == CannabisCatalogSource.BUNDLED
                ? new ClientView(catalogue, CannabisCatalogSource.BUNDLED)
                : current.client();
        views = new Views(catalogue, catalogue, client);
    }

    public synchronized void installServer(CannabisCatalog catalogue) {
        Objects.requireNonNull(catalogue, "catalogue");
        Views current = views;
        views = new Views(current.bundled(), catalogue, current.client());
    }

    public synchronized boolean installServerCandidate(DataResult<CannabisCatalog> candidate) {
        if (candidate.isError()) return false;
        var result = candidate.result();
        if (result.isEmpty()) return false;
        CannabisCatalog catalogue = result.orElseThrow();
        Views current = views;
        views = new Views(current.bundled(), catalogue, current.client());
        return true;
    }

    public synchronized boolean installClient(CannabisCatalog catalogue) {
        Objects.requireNonNull(catalogue, "catalogue");
        Views current = views;
        ClientView oldClient = current.client();
        if (oldClient.source() == CannabisCatalogSource.SERVER
                && oldClient.catalog().fingerprint().equals(catalogue.fingerprint())) {
            return false;
        }
        views = new Views(current.bundled(), current.server(),
                new ClientView(catalogue, CannabisCatalogSource.SERVER));
        return true;
    }

    public synchronized boolean resetClient() {
        Views current = views;
        if (current.client().source() == CannabisCatalogSource.BUNDLED
                && current.client().catalog() == current.bundled()) {
            return false;
        }
        views = new Views(current.bundled(), current.server(),
                new ClientView(current.bundled(), CannabisCatalogSource.BUNDLED));
        return true;
    }

    private record ClientView(CannabisCatalog catalog, CannabisCatalogSource source) {
    }

    private record Views(CannabisCatalog bundled, CannabisCatalog server, ClientView client) {
    }
}

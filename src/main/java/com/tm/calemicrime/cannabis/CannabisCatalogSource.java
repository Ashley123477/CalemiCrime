package com.tm.calemicrime.cannabis;

/** Identifies which immutable snapshot currently backs client-facing catalogue reads. */
public enum CannabisCatalogSource {
    BUNDLED,
    SERVER
}

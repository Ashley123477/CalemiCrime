package com.tm.calemicrime.guide;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Separate server-authoritative and received client snapshots, also isolated in an integrated
 * server process. Common-side storage keeps dedicated servers free of screen references.
 */
public final class GuideBookData {

    private static final Logger LOGGER = LoggerFactory.getLogger("CalemiCrime.Guide");

    private static final GuideBookState STATE = new GuideBookState();

    private GuideBookData() {
    }

    public static GuideBook book() {
        return STATE.server();
    }

    public static void install(GuideBook book) {
        STATE.installServer(book == null ? GuideBook.EMPTY : book);
    }

    public static GuideBook clientBook() { return STATE.client(); }
    public static void installClient(GuideBook book) { STATE.installClient(book); }
    public static void resetClient() { STATE.resetClient(); }

    public static void reportErrors(java.util.List<String> errors) {
        for (String error : errors) {
            LOGGER.warn("Guide definition rejected: {}", error);
        }
    }
}

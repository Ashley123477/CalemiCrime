package com.tm.calemicrime.corpse;

import de.maxhenkel.corpse.entities.CorpseEntity;

/** Real elapsed time, independent of entity ticks, chunk loading and server uptime. */
public final class CorpseLifetime {
    public static final long SKELETON_MILLIS = 15L * 60 * 1000;
    public static final long LIFETIME_MILLIS = 60L * 60 * 1000;
    private static final String FALLBACK_TIMESTAMP = "calemicrime:corpse_created_at";

    private CorpseLifetime() {}

    public static long elapsedMillis(CorpseEntity corpse, long now) {
        long timestamp = corpse.getDeath().getTimestamp();
        if (timestamp <= 0) {
            // Malformed/command-created corpses have no death date. Give them one once,
            // saved in entity persistent data, so unloading cannot reset their lifetime.
            var data = corpse.getPersistentData();
            timestamp = data.getLong(FALLBACK_TIMESTAMP);
            if (timestamp <= 0) {
                timestamp = now;
                data.putLong(FALLBACK_TIMESTAMP, timestamp);
            }
        }
        return elapsedMillis(timestamp, now);
    }

    public static long elapsedMillis(long timestamp, long now) {
        // A backwards clock adjustment must not overflow or expire a new corpse.
        return timestamp > 0 && now >= timestamp ? now - timestamp : 0;
    }

    public static boolean expired(long elapsedMillis) {
        return elapsedMillis >= LIFETIME_MILLIS;
    }
}

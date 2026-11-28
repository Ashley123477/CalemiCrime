package com.tm.calemicrime.util;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.LongSupplier;

/** Per-player cooldown using a monotonic clock. Used only from the server thread. */
public final class PlayerRequestLimiter {
    private final Map<UUID, Long> accepted = new HashMap<>();
    private final long interval;
    private final LongSupplier clock;

    public PlayerRequestLimiter(Duration interval) { this(interval, System::nanoTime); }
    public PlayerRequestLimiter(Duration interval, LongSupplier clock) {
        this.interval = interval.toNanos();
        if (this.interval <= 0) throw new IllegalArgumentException("Cooldown must be positive");
        this.clock = java.util.Objects.requireNonNull(clock);
    }

    public boolean allow(UUID player) {
        long now = clock.getAsLong();
        Long previous = accepted.get(player);
        if (previous != null && now - previous < interval) return false;
        accepted.put(player, now);
        return true;
    }

    public void remove(UUID player) { accepted.remove(player); }
    public void clear() { accepted.clear(); }
}

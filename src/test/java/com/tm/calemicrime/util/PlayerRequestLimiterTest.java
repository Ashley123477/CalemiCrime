package com.tm.calemicrime.util;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PlayerRequestLimiterTest {
    @Test void limitsEachPlayerAndRejectedRequestsDoNotExtendCooldown() {
        var time = new AtomicLong(-1_000_000_000L); // nanoTime's origin may be negative.
        var limiter = new PlayerRequestLimiter(Duration.ofMillis(200), time::get);
        var a = UUID.randomUUID(); var b = UUID.randomUUID();
        assertTrue(limiter.allow(a));
        assertTrue(limiter.allow(b));
        time.addAndGet(199_999_999L);
        assertFalse(limiter.allow(a));
        time.incrementAndGet();
        assertTrue(limiter.allow(a));
        assertFalse(limiter.allow(a));
    }

    @Test void logoutAndServerStopReleaseState() {
        var limiter = new PlayerRequestLimiter(Duration.ofMillis(100), () -> 0L);
        var a = UUID.randomUUID(); var b = UUID.randomUUID();
        assertTrue(limiter.allow(a)); assertTrue(limiter.allow(b));
        limiter.remove(a);
        assertTrue(limiter.allow(a)); assertFalse(limiter.allow(b));
        limiter.clear();
        assertTrue(limiter.allow(a)); assertTrue(limiter.allow(b));
    }

    @Test void handlesMonotonicClockWraparound() {
        var time = new AtomicLong(Long.MAX_VALUE - 50);
        var limiter = new PlayerRequestLimiter(Duration.ofNanos(100), time::get);
        var id = UUID.randomUUID();
        assertTrue(limiter.allow(id));
        time.addAndGet(99); assertFalse(limiter.allow(id));
        time.incrementAndGet(); assertTrue(limiter.allow(id));
    }
}

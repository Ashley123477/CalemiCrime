package com.tm.calemicrime.corpse;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CorpseLifetimeTest {
    @Test void expiresAtSixtyMinutesRegardlessOfLoadedTicks() {
        long death = 1_792_704_600_000L;
        assertFalse(CorpseLifetime.expired(CorpseLifetime.elapsedMillis(death, death + 3_599_999)));
        assertTrue(CorpseLifetime.expired(CorpseLifetime.elapsedMillis(death, death + 3_600_000)));
        assertTrue(CorpseLifetime.expired(CorpseLifetime.elapsedMillis(death, death + 86_400_000)));
    }

    @Test void invalidDatesAndClockRollbackDoNotOverflow() {
        assertEquals(0, CorpseLifetime.elapsedMillis(0, Long.MAX_VALUE));
        assertEquals(0, CorpseLifetime.elapsedMillis(-1, Long.MAX_VALUE));
        assertEquals(0, CorpseLifetime.elapsedMillis(2000, 1000));
        assertEquals(0, CorpseLifetime.elapsedMillis(Long.MAX_VALUE, Long.MIN_VALUE));
        assertTrue(CorpseLifetime.expired(CorpseLifetime.elapsedMillis(1, Long.MAX_VALUE)));
    }
}

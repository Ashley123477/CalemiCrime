package com.tm.calemicrime.item.drug;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DrugTimingTest {
    @Test void ordinarySecondsAndBonusesKeepTheirTiming() {
        assertEquals(0, DrugTiming.secondsToTicks(0));
        assertEquals(2400, DrugTiming.secondsToTicks(120));
        assertEquals(3000, DrugTiming.addTicks(2400, 600));
        assertEquals(3720, DrugTiming.scaleTicks(2400, 1.55));
    }

    @Test void acceptedConfigExtremesAndScalingNeverWrapOrBecomeInfinite() {
        for (int seconds : new int[]{DrugTiming.MAX_TICKS / 20, DrugTiming.MAX_TICKS / 20 + 1,
                Integer.MAX_VALUE / 20, Integer.MAX_VALUE / 20 + 1, Integer.MAX_VALUE}) {
            int ticks = DrugTiming.secondsToTicks(seconds);
            assertTrue(ticks > 0 && ticks <= DrugTiming.MAX_TICKS);
            assertTrue(DrugTiming.addTicks(ticks, 12000) > 0);
            assertTrue(DrugTiming.scaleTicks(ticks, 1.55) > 0);
        }
        assertEquals(DrugTiming.MAX_TICKS, DrugTiming.secondsToTicks(Integer.MAX_VALUE));
        assertEquals(DrugTiming.MAX_TICKS, DrugTiming.addTicks(Integer.MAX_VALUE, Integer.MAX_VALUE));
        assertEquals(DrugTiming.MAX_TICKS, DrugTiming.scaleTicks(Integer.MAX_VALUE, 1.55));
        assertEquals(0, DrugTiming.secondsToTicks(-1));
    }
}

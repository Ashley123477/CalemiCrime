package com.tm.calemicrime.plots;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PlotsDistanceTest {
    private static final String OVERWORLD = "minecraft:overworld";

    @Test void measuresHorizontalDistanceFromTheCurrentViewerPosition() {
        assertEquals("240 blocks away", PlotsDistance.label(OVERWORLD, 110, -220, OVERWORLD, 110, 20));
        assertEquals("5 blocks away", PlotsDistance.label(OVERWORLD, 110, -220, OVERWORLD, 107, -224));
        assertEquals("0 blocks away", PlotsDistance.label(OVERWORLD, 110, -220, OVERWORLD, 110, -220));
    }

    @Test void roundsToWholeBlocksAndUsesSingularForOneBlock() {
        assertEquals("1 block away", PlotsDistance.label(OVERWORLD, 0, 0, OVERWORLD, 0.6, 0));
        assertEquals("2 blocks away", PlotsDistance.label(OVERWORLD, 0, 0, OVERWORLD, 1.6, 0));
    }

    @Test void groupsLargeDistancesAndHandlesOppositeWorldEdges() {
        assertEquals("1,200 blocks away", PlotsDistance.label(OVERWORLD, 0, 0, OVERWORLD, 1200, 0));
        assertEquals("60,000,000 blocks away", PlotsDistance.label(OVERWORLD, -30000000, 0, OVERWORLD, 30000000, 0));
    }

    @Test void otherDimensionsNeverShowAMisleadingCoordinateDistance() {
        assertEquals("Different dimension", PlotsDistance.label("minecraft:the_nether", 0, 0, OVERWORLD, 0, 0));
        assertEquals("5 blocks away", PlotsDistance.label("custom:moon", 3, 4, "custom:moon", 0, 0));
        assertEquals("Distance unavailable", PlotsDistance.label(OVERWORLD, 0, 0, null, 0, 0));
    }
}

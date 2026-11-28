package com.tm.calemicrime.plots;

import com.tm.calemicrime.plots.PlotPreview.Box;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PlotPreviewTest {
    @Test void emptyRoomStillIncludesFloorWallsAndRoofContext() {
        var room=new Box(10,64,10,18,68,18);
        var scene=PlotPreview.scene(List.of(room),-64,320);
        assertTrue(scene.contains(9,63,9));
        assertTrue(scene.contains(10,56,10));
        assertFalse(scene.contains(10,55,10));
        assertTrue(scene.contains(18,80,18));
        assertTrue(scene.encloses(room));
        assertEquals(40,scene.sizeX());assertEquals(44,scene.sizeY());
    }
    @Test void everyLinkedRoomIsIncludedWithoutHighlightingTheGap() {
        var first=new Box(-18,66,-18,-12,70,-12);
        var second=new Box(-10,66,-18,-4,70,-12);
        var scene=PlotPreview.scene(List.of(first,second),-64,320);
        assertTrue(scene.encloses(first));assertTrue(scene.encloses(second));
        assertFalse(first.contains(-11,67,-17));assertFalse(second.contains(-11,67,-17));
    }
    @Test void extremePlotsAreRejectedExplicitlyInsteadOfSilentlyCropped() {
        var plot=new Box(-1000,-64,-1000,1000,320,1000);
        assertThrows(IllegalArgumentException.class,()->PlotPreview.scene(List.of(plot),-64,320));
        assertEquals(2000,plot.sizeX());
    }
    @Test void actualLargestAndTallestServerPlotsFitWithTheirBuildingContext() {
        for(var plot:List.of(new Box(0,80,0,152,121,77),new Box(0,80,0,41,244,41))) {
            var scene=PlotPreview.scene(List.of(plot),-64,320);
            assertTrue(scene.encloses(plot));assertTrue(scene.contains(-16,72,-16));
            assertFalse(scene.contains(0,71,0));
            assertTrue(scene.contains(plot.endX()+15,plot.endY()+31,plot.endZ()+15));
            assertTrue(PlotPreview.supported(scene));
        }
    }
    @Test void contextClampsToDimensionHeightAndWorldEdges() {
        for(var plot:List.of(new Box(-30_000_000,-64,-30_000_000,-29_999_998,-60,-29_999_998),
                new Box(29_999_997,314,29_999_997,30_000_000,320,30_000_000))) {
            var scene=PlotPreview.scene(List.of(plot),-64,320);
            assertTrue(scene.encloses(plot));assertTrue(scene.y()>=-64);assertTrue(scene.endY()<=320);
            assertTrue(scene.y()<=plot.y()-8 || scene.y()==-64);
            assertTrue(scene.x()>=-30_000_000);assertTrue(scene.endX()<=30_000_001);
        }
    }
    @Test void exclusiveEndsMatchCplotsProtection() {
        var b=new Box(-3,64,-3,3,68,3);
        assertTrue(b.contains(-3,64,-3));assertTrue(b.contains(2,67,2));
        assertFalse(b.contains(3,67,2));assertFalse(b.contains(2,68,2));assertFalse(b.contains(2,67,3));
    }
    @Test void malformedOrUnboundedRegionsAreRejected() {
        assertThrows(IllegalArgumentException.class,()->new Box(0,0,0,0,1,1));
        assertThrows(IllegalArgumentException.class,()->new Box(Integer.MIN_VALUE,0,0,0,1,1));
        assertThrows(IllegalArgumentException.class,()->PlotPreview.scene(List.of(),-64,320));
    }
}

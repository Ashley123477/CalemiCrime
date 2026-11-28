package com.tm.calemicrime.plots;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PlotPreviewCompressionTest {
    @Test void incompressibleAndAirHeavyScenesRoundTrip() {
        byte[] random=new byte[2*1024*1024];new Random(78).nextBytes(random);
        for(byte[] value:List.of(random,new byte[4*1024*1024])) {
            var encoded=PlotPreviewCompression.compress(value);
            assertArrayEquals(value,PlotPreviewCompression.inflate(encoded,value.length));
        }
    }
    @Test void truncatedTrailingAndFalseLengthTransfersAreRejected() {
        byte[] data=new byte[8192];new Random(12).nextBytes(data);byte[] encoded=PlotPreviewCompression.compress(data);
        assertThrows(IllegalArgumentException.class,()->PlotPreviewCompression.inflate(Arrays.copyOf(encoded,encoded.length-1),data.length));
        assertThrows(IllegalArgumentException.class,()->PlotPreviewCompression.inflate(Arrays.copyOf(encoded,encoded.length+1),data.length));
        assertThrows(IllegalArgumentException.class,()->PlotPreviewCompression.inflate(encoded,data.length-1));
        assertThrows(IllegalArgumentException.class,()->PlotPreviewCompression.inflate(encoded,data.length+1));
        assertThrows(IllegalArgumentException.class,()->PlotPreviewCompression.inflate(encoded,PlotPreviewCompression.MAX_RAW+1));
    }
}

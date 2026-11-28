package com.tm.calemicrime.plots;

import java.util.Locale;

/** Distance to the listed plot position, using the same horizontal measure as Nearest sorting. */
public final class PlotsDistance {
    private PlotsDistance() {}

    public static String label(String plotDimension, int plotX, int plotZ,
                               String viewerDimension, double viewerX, double viewerZ) {
        if (viewerDimension == null) return "Distance unavailable";
        if (!plotDimension.equals(viewerDimension)) return "Different dimension";
        long blocks = Math.round(Math.hypot(plotX - viewerX, plotZ - viewerZ));
        return String.format(Locale.UK, "%,d %s away", blocks, blocks == 1 ? "block" : "blocks");
    }
}

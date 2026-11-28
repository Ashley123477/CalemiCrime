package com.tm.calemicrime.cannabis;

import com.tm.calemicrime.main.CCConfig;

public final class CannabisTiming {
    private CannabisTiming() {}
    public static int seconds(int steps) { return Math.multiplyExact(steps,CCConfig.cannabis.growthStepSeconds.get()); }
    public static String duration(int steps) {
        int seconds=seconds(steps);
        return seconds%60==0?seconds/60+" min":seconds/60+" min "+seconds%60+" sec";
    }
    public static int cycleSteps(CannabisPhenotype phenotype) { return phenotype.growTime()+phenotype.flowerTime()+3; }
}

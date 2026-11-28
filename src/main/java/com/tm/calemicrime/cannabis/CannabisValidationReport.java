package com.tm.calemicrime.cannabis;

import java.util.List;
import java.util.Set;

public record CannabisValidationReport(
        int strainCount,
        int mutationCount,
        Set<String> reachable,
        List<String> errors,
        List<String> warnings
) {
    public boolean valid() {
        return errors.isEmpty();
    }

    public String summary() {
        return strainCount + " strains, " + mutationCount + " mutations, " + reachable.size()
                + " reachable, " + errors.size() + " errors, " + warnings.size() + " warnings";
    }
}

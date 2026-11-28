package com.tm.calemicrime.cannabis;

import java.util.Objects;
import java.util.Optional;

/** Explicit catalogue-resolution state for genetics originating from stacks or saved plants. */
public record CannabisGeneticsResolution(Status status, CannabisGenetics genetics, Optional<CannabisStrain> strain) {

    public enum Status {
        RESOLVED,
        LEGACY_MISSING,
        UNKNOWN
    }

    public CannabisGeneticsResolution {
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(genetics, "genetics");
        Objects.requireNonNull(strain, "strain");
        if (status == Status.UNKNOWN) {
            if (strain.isPresent()) {
                throw new IllegalArgumentException("Unknown cannabis genetics cannot carry resolved statistics");
            }
        }
        else if (strain.isEmpty()) {
            throw new IllegalArgumentException(status + " cannabis genetics must carry resolved statistics");
        }
    }

    public static CannabisGeneticsResolution resolved(CannabisGenetics genetics, CannabisStrain strain) {
        return new CannabisGeneticsResolution(Status.RESOLVED, genetics, Optional.of(strain));
    }

    public static CannabisGeneticsResolution legacyMissing(CannabisGenetics genetics, CannabisStrain strain) {
        return new CannabisGeneticsResolution(Status.LEGACY_MISSING, genetics, Optional.of(strain));
    }

    public static CannabisGeneticsResolution unknown(CannabisGenetics genetics) {
        return new CannabisGeneticsResolution(Status.UNKNOWN, genetics, Optional.empty());
    }

    public boolean hasStatistics() {
        return strain.isPresent();
    }
}

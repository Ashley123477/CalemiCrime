package com.tm.calemicrime.cannabis;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.TreeSet;

/**
 * Fixed-size genetic identity and genotype carried by seeds, plants, and products.
 *
 * <p>{@code strainId} names a recognized catalogue cultivar and is empty for a player-created
 * hybrid line. {@code primary}/{@code secondary} are the line's two display anchors (for a
 * recognized line the anchor is the cultivar itself). {@code contributors} is the bounded set of
 * catalogue cultivars present in its ancestry (never an unbounded family tree). {@code genome} is
 * the fixed-size diploid genotype. {@code stability} is the line's internal Consistency value:
 * how predictably the line breeds; it never influences Quality. {@code breedingAttempts} counts
 * the rounds of selective breeding applied to the current named cultivar line (0 for foundation
 * and newly discovered lines); like {@code lineage}, it is provenance/history only and never
 * influences any gameplay calculation. {@code lineage} is the ordered
 * list of named breeding steps that actually produced this line (empty for foundation seeds);
 * it is history only and never influences any gameplay calculation.</p>
 *
 * <p>Historical records may still carry {@code generation} and {@code backcross_target} keys;
 * they are legacy presentation metadata from the removed F/S/BX naming system and are discarded
 * safely on read rather than rejected.</p>
 */
public record CannabisGenetics(
        String strainId,
        String primary,
        String secondary,
        int stability,
        int breedingAttempts,
        List<String> contributors,
        CannabisGenome genome,
        List<CannabisLineageStep> lineage
) {

    public static final int MAX_STRAIN_ID_LENGTH = 128;
    public static final int MIN_STABILITY = 0;
    public static final int MAX_STABILITY = 100;
    /** Consistency of a legacy procedural line (recorded hybrid data loaded from old saves). */
    public static final int FRESH_CROSS_CONSISTENCY = 20;
    /** Bounded ancestry set size: constant regardless of how many generations a line has bred. */
    public static final int MAX_CONTRIBUTORS = 8;
    public static final String DEFAULT_STRAIN = "northern_lights_5";
    private static final java.util.concurrent.atomic.AtomicReference<CannabisGenetics> DEFAULT_CACHE =
            new java.util.concurrent.atomic.AtomicReference<>();

    private static final Codec<List<String>> CONTRIBUTORS_CODEC = Codec.STRING.listOf(0, MAX_CONTRIBUTORS * 2);
    private static final Codec<CannabisLineageStep> LINEAGE_STEP_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("parent_a").forGetter(CannabisLineageStep::parentA),
            Codec.STRING.fieldOf("parent_b").forGetter(CannabisLineageStep::parentB),
            Codec.STRING.fieldOf("result").forGetter(CannabisLineageStep::result))
            .apply(instance, CannabisLineageStep::new));
    private static final Codec<List<CannabisLineageStep>> LINEAGE_CODEC =
            LINEAGE_STEP_CODEC.listOf(0, CannabisLineageStep.MAX_STEPS);
    private static final StreamCodec<ByteBuf, String> STRAIN_ID_STREAM_CODEC =
            ByteBufCodecs.stringUtf8(MAX_STRAIN_ID_LENGTH);

    /**
     * Tolerant codec: the legacy {@code generation} and {@code backcross_target} keys from the
     * removed F/S/BX system are accepted and discarded, never validated or written back.
     */
    private static final Codec<RawGenetics> RAW_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.optionalFieldOf("strain_id", "").forGetter(RawGenetics::strainId),
            Codec.STRING.fieldOf("primary").forGetter(RawGenetics::primary),
            Codec.STRING.optionalFieldOf("secondary", "").forGetter(RawGenetics::secondary),
            Codec.STRING.optionalFieldOf("generation", "").forGetter(RawGenetics::legacyGeneration),
            Codec.INT.optionalFieldOf("stability").forGetter(RawGenetics::stability),
            Codec.INT.optionalFieldOf("breeding_attempts").forGetter(RawGenetics::breedingAttempts),
            Codec.STRING.optionalFieldOf("backcross_target", "").forGetter(RawGenetics::legacyBackcrossTarget),
            CONTRIBUTORS_CODEC.optionalFieldOf("contributors").forGetter(RawGenetics::contributors),
            CannabisGenome.CODEC.optionalFieldOf("genome").forGetter(RawGenetics::genome),
            LINEAGE_CODEC.optionalFieldOf("lineage").forGetter(RawGenetics::lineage)
    ).apply(instance, RawGenetics::new));

    public static final Codec<CannabisGenetics> CODEC = RAW_CODEC.comapFlatMap(
            raw -> decode(raw.strainId(), raw.primary(), raw.secondary(),
                    raw.stability(), raw.contributors().orElse(null), raw.genome().orElse(null),
                    raw.lineage().orElse(null), raw.breedingAttempts()),
            genetics -> new RawGenetics(genetics.strainId(), genetics.primary(), genetics.secondary(),
                    "", java.util.Optional.of(genetics.stability()),
                    java.util.Optional.of(genetics.breedingAttempts()), "",
                    java.util.Optional.of(genetics.contributors()),
                    java.util.Optional.of(genetics.genome()),
                    java.util.Optional.of(genetics.lineage())));

    public static final StreamCodec<ByteBuf, CannabisGenetics> STREAM_CODEC = StreamCodec.of(
            (buffer, genetics) -> {
                STRAIN_ID_STREAM_CODEC.encode(buffer, genetics.strainId());
                STRAIN_ID_STREAM_CODEC.encode(buffer, genetics.primary());
                STRAIN_ID_STREAM_CODEC.encode(buffer, genetics.secondary());
                ByteBufCodecs.VAR_INT.encode(buffer, genetics.stability());
                ByteBufCodecs.VAR_INT.encode(buffer, genetics.breedingAttempts());
                ByteBufCodecs.VAR_INT.encode(buffer, genetics.contributors().size());
                for (String contributor : genetics.contributors()) {
                    STRAIN_ID_STREAM_CODEC.encode(buffer, contributor);
                }
                CannabisGenome.STREAM_CODEC.encode(buffer, genetics.genome());
                ByteBufCodecs.VAR_INT.encode(buffer, genetics.lineage().size());
                for (CannabisLineageStep step : genetics.lineage()) {
                    STRAIN_ID_STREAM_CODEC.encode(buffer, step.parentA());
                    STRAIN_ID_STREAM_CODEC.encode(buffer, step.parentB());
                    STRAIN_ID_STREAM_CODEC.encode(buffer, step.result());
                }
            },
            buffer -> {
                String strainId = STRAIN_ID_STREAM_CODEC.decode(buffer);
                String primary = STRAIN_ID_STREAM_CODEC.decode(buffer);
                String secondary = STRAIN_ID_STREAM_CODEC.decode(buffer);
                int stability = ByteBufCodecs.VAR_INT.decode(buffer);
                int breedingAttempts = ByteBufCodecs.VAR_INT.decode(buffer);
                int contributorCount = ByteBufCodecs.VAR_INT.decode(buffer);
                if (contributorCount < 0 || contributorCount > MAX_CONTRIBUTORS * 2) {
                    throw new DecoderException("Cannabis genetics ancestry exceeds "
                            + MAX_CONTRIBUTORS * 2 + " network entries: " + contributorCount);
                }
                List<String> contributors = new ArrayList<>(contributorCount);
                for (int i = 0; i < contributorCount; i++) {
                    contributors.add(STRAIN_ID_STREAM_CODEC.decode(buffer));
                }
                CannabisGenome genome;
                try {
                    genome = CannabisGenome.STREAM_CODEC.decode(buffer);
                }
                catch (RuntimeException invalid) {
                    throw new DecoderException("Invalid cannabis genome received from the network", invalid);
                }
                int lineageCount = ByteBufCodecs.VAR_INT.decode(buffer);
                if (lineageCount < 0 || lineageCount > CannabisLineageStep.MAX_STEPS) {
                    throw new DecoderException("Cannabis genetics lineage exceeds "
                            + CannabisLineageStep.MAX_STEPS + " network entries: " + lineageCount);
                }
                List<CannabisLineageStep> lineage = new ArrayList<>(lineageCount);
                for (int i = 0; i < lineageCount; i++) {
                    lineage.add(new CannabisLineageStep(STRAIN_ID_STREAM_CODEC.decode(buffer),
                            STRAIN_ID_STREAM_CODEC.decode(buffer), STRAIN_ID_STREAM_CODEC.decode(buffer)));
                }
                try {
                    return decode(strainId, primary, secondary, Optional.of(stability), contributors, genome, lineage,
                            java.util.Optional.of(breedingAttempts))
                            .resultOrPartial(error -> new IllegalArgumentException(error))
                            .orElseThrow(() -> new DecoderException("Invalid cannabis genetics received from the network"));
                }
                catch (IllegalArgumentException exception) {
                    throw new DecoderException("Invalid cannabis genetics received from the network: "
                            + exception.getMessage(), exception);
                }
            });

    public CannabisGenetics {
        strainId = normalizeIdentifier(strainId);
        primary = normalizeIdentifier(primary);
        secondary = normalizeIdentifier(secondary);
        // Breeding Attempts is provenance only; a malformed negative value decodes as zero rounds.
        breedingAttempts = Math.max(0, breedingAttempts);

        List<String> normalized = new ArrayList<>();
        if (contributors != null) {
            for (String contributor : contributors) {
                normalized.add(normalizeIdentifier(contributor));
            }
        }
        if (normalized.isEmpty()) {
            normalized.add(primary);
            if (!secondary.isEmpty()) normalized.add(secondary);
        }
        TreeSet<String> unique = new TreeSet<>(normalized);
        if (unique.size() > MAX_CONTRIBUTORS) {
            unique = evictToBound(unique, primary, secondary);
        }
        contributors = List.copyOf(unique);

        String strainError = identifierError("strain", strainId, true);
        if (strainError != null) throw new IllegalArgumentException(strainError);
        String primaryError = identifierError("primary", primary, false);
        if (primaryError != null) throw new IllegalArgumentException(primaryError);
        String secondaryError = identifierError("secondary", secondary, true);
        if (secondaryError != null) throw new IllegalArgumentException(secondaryError);
        for (String contributor : contributors) {
            String contributorError = identifierError("contributor", contributor, false);
            if (contributorError != null) throw new IllegalArgumentException(contributorError);
        }
        if (!contributors.contains(primary)) {
            throw new IllegalArgumentException("Cannabis ancestry must include its primary anchor " + primary);
        }
        if (!secondary.isEmpty() && !contributors.contains(secondary)) {
            throw new IllegalArgumentException("Cannabis ancestry must include its secondary anchor " + secondary);
        }
        if (stability < MIN_STABILITY || stability > MAX_STABILITY) {
            throw new IllegalArgumentException("Cannabis consistency must be between 0 and 100: " + stability);
        }

        if (secondary.isEmpty()) {
            if (!strainId.equals(primary)) {
                throw new IllegalArgumentException("A reference cannabis line must use its strain as its ancestry anchor");
            }
            if (stability != MAX_STABILITY) {
                throw new IllegalArgumentException("A reference cannabis line must be fully consistent");
            }
        }
        else {
            if (!strainId.isEmpty()) {
                throw new IllegalArgumentException("A player-bred cannabis line cannot carry a recognized strain id");
            }
        }

        if (genome == null) {
            genome = CannabisGenome.migrate(strainId, primary, secondary);
        }
        lineage = lineage == null ? List.of() : List.copyOf(lineage);
        if (lineage.size() > CannabisLineageStep.MAX_STEPS) {
            throw new IllegalArgumentException("Cannabis lineage exceeds " + CannabisLineageStep.MAX_STEPS + " steps");
        }
    }

    /** Convenience constructor for lines with no recorded lineage (foundation seeds, legacy data). */
    public CannabisGenetics(String strainId, String primary, String secondary, int stability,
                            @Nullable List<String> contributors, CannabisGenome genome) {
        this(strainId, primary, secondary, stability, 0, contributors, genome, List.of());
    }

    /** A pure reference line of a recognized catalogue cultivar (zero selective-breeding rounds). */
    public static CannabisGenetics pure(String strainId) {
        return new CannabisGenetics(strainId, strainId, "", MAX_STABILITY, null, null);
    }

    /** A copy of this line carrying a different Breeding Attempts value. */
    public CannabisGenetics withBreedingAttempts(int attempts) {
        return new CannabisGenetics(strainId, primary, secondary, stability, attempts,
                contributors, genome, lineage);
    }


    /** Lenient constructor used by codecs and NBT; malformed input yields an error result, never a throw. */
    public static DataResult<CannabisGenetics> decode(String strainId, String primary, String secondary,
                                                      java.util.Optional<Integer> stability,
                                                      @Nullable List<String> contributors,
                                                      @Nullable CannabisGenome genome) {
        return decode(strainId, primary, secondary, stability, contributors, genome, null,
                java.util.Optional.empty());
    }

    /** Lenient constructor used by codecs and NBT; malformed input yields an error result, never a throw. */
    public static DataResult<CannabisGenetics> decode(String strainId, String primary, String secondary,
                                                      java.util.Optional<Integer> stability,
                                                      @Nullable List<String> contributors,
                                                      @Nullable CannabisGenome genome,
                                                      @Nullable List<CannabisLineageStep> lineage) {
        return decode(strainId, primary, secondary, stability, contributors, genome, lineage,
                java.util.Optional.empty());
    }

    /**
     * Lenient constructor used by codecs and NBT; malformed input yields an error result, never a
     * throw. A missing Breeding Attempts value decodes as 0 and a negative value clamps to 0.
     */
    public static DataResult<CannabisGenetics> decode(String strainId, String primary, String secondary,
                                                      java.util.Optional<Integer> stability,
                                                      @Nullable List<String> contributors,
                                                      @Nullable CannabisGenome genome,
                                                      @Nullable List<CannabisLineageStep> lineage,
                                                      java.util.Optional<Integer> breedingAttempts) {
        strainId = normalizeIdentifier(strainId);
        primary = normalizeIdentifier(primary);
        secondary = normalizeIdentifier(secondary);

        // Legacy recognized lines could carry display anchors (e.g. a Blueberry x Haze result
        // recorded as blue_dream with its anchors). Under the current identity model a recognized
        // line is pure: the cultivar identity wins and the stale anchors are dropped, never fatal.
        boolean legacyRecognizedWithAnchors = !strainId.isEmpty() && !secondary.isEmpty();
        if (legacyRecognizedWithAnchors) {
            secondary = "";
            primary = strainId;
        }
        // A single-anchor legacy record (no strain_id, no secondary) was a pure reference line.
        if (strainId.isEmpty() && secondary.isEmpty() && !primary.isEmpty()) {
            strainId = primary;
        }

        int consistency;
        if (legacyRecognizedWithAnchors) {
            consistency = MAX_STABILITY;
        }
        else if (stability.isPresent()) {
            consistency = stability.get();
        }
        else {
            consistency = secondary.isEmpty() ? MAX_STABILITY : FRESH_CROSS_CONSISTENCY;
        }
        try {
            return DataResult.success(new CannabisGenetics(strainId, primary, secondary, consistency,
                    breedingAttempts.orElse(0), contributors, genome, lineage));
        }
        catch (IllegalArgumentException exception) {
            return DataResult.error(() -> exception.getMessage());
        }
    }

    public static CannabisGenetics defaultGenetics() {
        CannabisGenetics value = DEFAULT_CACHE.get();
        if (value == null) {
            synchronized (DEFAULT_CACHE) {
                value = DEFAULT_CACHE.get();
                if (value == null) {
                    value = pure(DEFAULT_STRAIN);
                    DEFAULT_CACHE.set(value);
                }
            }
        }
        return value;
    }

    public static boolean isCanonicalStrainId(String value) {
        return value != null && value.equals(normalizeIdentifier(value))
                && identifierError("strain", value, false) == null;
    }

    public boolean isPure() {
        return secondary.isEmpty();
    }

    public boolean hasRecognizedIdentity() {
        return !strainId.isEmpty();
    }

    public boolean isProceduralLine() {
        return strainId.isEmpty();
    }

    public boolean isStable() {
        return stability == MAX_STABILITY;
    }

    public boolean hasSameAncestry(CannabisGenetics other) {
        return primary.equals(other.primary) && secondary.equals(other.secondary);
    }

    public boolean hasSameContributors(CannabisGenetics other) {
        return contributors.equals(other.contributors);
    }

    public boolean hasAncestor(String candidate) {
        return contributors.contains(normalizeIdentifier(candidate));
    }

    /** The display anchor used when this line parents a new hybrid line. */
    public String anchorId() {
        return hasRecognizedIdentity() ? strainId : primary;
    }

    /** Deterministic phenotype expression of this line's genotype. */
    public CannabisPhenotype phenotype() {
        return CannabisPhenotype.of(genome);
    }

    /** Short deterministic line identity used to name multi-line player creations. */
    public String shortLineId() {
        String basis = String.join("\0", strainId, primary, secondary,
                Integer.toString(stability), String.join(",", contributors),
                genome.fingerprint());
        long hash = 0xcbf29ce484222325L;
        for (int i = 0; i < basis.length(); i++) {
            hash ^= basis.charAt(i);
            hash *= 0x100000001b3L;
        }
        return "x" + Long.toHexString(hash & 0xFFFFFFFFFL);
    }

    /** Player-facing Consistency category for this line. */
    public String consistencyLabel() {
        if (stability == MAX_STABILITY) return "Stable";
        if (stability >= 75) return "Near-stable";
        if (stability >= 50) return "Improving";
        if (stability >= 25) return "Developing";
        return "Unstable";
    }

    public String displayName(CannabisCatalog catalog) {
        if (hasRecognizedIdentity()) {
            return catalog.find(strainId).map(CannabisStrain::displayName)
                    .orElse("Unknown cannabis strain [" + strainId + "]");
        }
        return "Hybrid Line " + shortLineId();
    }

    public String parentageDisplay(CannabisCatalog catalog) {
        if (secondary.isEmpty()) return displayLine(primary, catalog);
        return displayLine(primary, catalog) + " × " + displayLine(secondary, catalog);
    }

    /** Bounded readable summary of the catalogue lines present in this line's ancestry. */
    public String lineageDisplay(CannabisCatalog catalog, int limit) {
        List<String> names = new ArrayList<>();
        for (String contributor : contributors) {
            if (names.size() >= limit) break;
            names.add(displayLine(contributor, catalog));
        }
        int remaining = contributors.size() - names.size();
        return String.join(", ", names) + (remaining > 0 ? " +" + remaining + " more" : "");
    }

    /**
     * Stable bounded key used anywhere component identity must not collapse distinct lines.
     * Breeding Attempts is deliberately excluded: provenance must not alter component identity.
     */
    public String componentKey() {
        return String.join("\0", strainId, primary, secondary,
                Integer.toString(stability), String.join(",", contributors),
                Arrays.toString(genome.toArray()));
    }

    /**
     * Trims an oversized contributor set to the bound. The identity anchors are protected: the
     * invariants below require them to be present, so eviction may only drop other contributors.
     */
    private static TreeSet<String> evictToBound(TreeSet<String> contributors, String primary, String secondary) {
        TreeSet<String> bounded = new TreeSet<>();
        bounded.add(primary);
        if (!secondary.isEmpty()) bounded.add(secondary);
        for (String contributor : contributors) {
            if (bounded.size() >= MAX_CONTRIBUTORS) break;
            bounded.add(contributor);
        }
        return bounded;
    }

    private static String displayLine(String id, CannabisCatalog catalog) {
        return catalog.find(id).map(CannabisStrain::displayName).orElse(id);
    }

    private static String normalizeIdentifier(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
    }

    private static String identifierError(String field, String value, boolean allowEmpty) {
        if (value.isEmpty()) return allowEmpty ? null : "Cannabis " + field + " identifier is blank";
        if (value.length() > MAX_STRAIN_ID_LENGTH) {
            return "Cannabis " + field + " identifier exceeds " + MAX_STRAIN_ID_LENGTH + " characters";
        }
        if (ResourceLocation.tryParse(value) == null) {
            return "Malformed cannabis " + field + " identifier: " + value;
        }
        return null;
    }

    /** Tolerant raw shape; legacy keys are read but never written back. */
    private record RawGenetics(String strainId, String primary, String secondary, String legacyGeneration,
                               java.util.Optional<Integer> stability,
                               java.util.Optional<Integer> breedingAttempts, String legacyBackcrossTarget,
                               java.util.Optional<List<String>> contributors,
                               java.util.Optional<CannabisGenome> genome,
                               java.util.Optional<List<CannabisLineageStep>> lineage) {
    }
}

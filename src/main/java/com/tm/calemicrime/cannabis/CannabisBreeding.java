package com.tm.calemicrime.cannabis;

import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The cannabis breeding engine. */
public final class CannabisBreeding {

    /** Probability that any single offspring allele mutates by one step. */
    public static final double MUTATION_CHANCE = 0.010D;
    public static final double DISCOVERY_CANONICAL_WEIGHT = 0.85D;
    /** Fixed mutation processing order over the ten alleles. */
    public static final CannabisTrait[] MUTATION_TRAIT_ORDER = {
            CannabisTrait.THC, CannabisTrait.HEIGHT, CannabisTrait.YIELD,
            CannabisTrait.GROWTH, CannabisTrait.FLOWERING
    };

    /** Why a pair produces its offspring, recorded for inspection and tests. */
    public enum OutcomeKind implements StringRepresentable {
        /** Same recognized cultivar without a self-recipe. */
        SELECTIVE("Selective"),
        /** A catalogue discovery recipe fired and its single roll succeeded. */
        DISCOVERY_SUCCESS("Discovery"),
        PARENTAL("Parental");

        private final String label;

        OutcomeKind(String label) {
            this.label = label;
        }

        @Override
        public String getSerializedName() {
            return label;
        }
    }

    /** The single shared outcome of a locked pair. */
    public record PairOutcome(
            OutcomeKind kind,
            String discoveredStrainId,
            CannabisGenetics sibling0,
            CannabisGenetics sibling1
    ) {
        public PairOutcome {
            discoveredStrainId = discoveredStrainId == null ? "" : discoveredStrainId.trim().toLowerCase(Locale.ROOT);
        }

        public boolean discoverySucceeded() {
            return kind == OutcomeKind.DISCOVERY_SUCCESS;
        }
    }

    /** A planned pair, before the outcome is generated (used for inspection). */
    public record Plan(
            CannabisGenetics firstParent,
            CannabisGenetics secondParent,
            @Nullable CannabisMutation discovery
    ) {
        public boolean hasDiscoveryRecipe() {
            return discovery != null;
        }

        public String description(CannabisCatalog catalogue) {
            String parents = firstParent.displayName(catalogue) + " + " + secondParent.displayName(catalogue);
            if (!canPreserveLineage(catalogue, firstParent, secondParent)) {
                return parents + " → cannot pair: combined breeding history exceeds " + CannabisLineageStep.MAX_STEPS + " steps";
            }
            String fallback = " else sibling seeds keeping their parents' identities";
            if (discovery == null) {
                return parents + " → sibling seeds keeping their parents' identities";
            }
            return parents + " → " + catalogue.find(discovery.result())
                    .map(CannabisStrain::displayName).orElse(discovery.result())
                    + " (" + Math.round(discovery.chance() * 100.0F) + "% chance)" + fallback;
        }
    }

    private CannabisBreeding() {
    }

    /** Plans a pair for inspection without consuming any randomness. */
    public static Plan plan(CannabisCatalog catalogue, CannabisGenetics first, CannabisGenetics second) {
        return new Plan(first, second, catalogue.findMutation(first, second).orElse(null));
    }

    /** Generates the pair's single shared outcome. */
    public static PairOutcome generatePairOutcome(RandomSource random, CannabisCatalog catalogue,
                                                  CannabisGenetics first, CannabisGenetics second) {
        if (!canPreserveLineage(catalogue, first, second)) {
            throw new IllegalArgumentException("Combined cannabis lineage exceeds " + CannabisLineageStep.MAX_STEPS + " steps");
        }
        boolean sameCultivar = first.hasRecognizedIdentity() && first.strainId().equals(second.strainId());
        CannabisMutation recipe = catalogue.findMutation(first, second).orElse(null);

        if (sameCultivar) {
            if (recipe == null) {
                // Selective breeding of the same recognized cultivar
                CannabisGenetics a = selectiveSibling(random, catalogue, first, second);
                CannabisGenetics b = selectiveSibling(random, catalogue, first, second);
                return new PairOutcome(OutcomeKind.SELECTIVE, "", a, b);
            }
            return discoveryPairOutcome(random, catalogue, first, second, recipe, true);
        }

        if (recipe != null) {
            return discoveryPairOutcome(random, catalogue, first, second, recipe, false);
        }
        return new PairOutcome(OutcomeKind.PARENTAL, "",
                parentalSibling(random, catalogue, first, second, first, false),
                parentalSibling(random, catalogue, first, second, second, false));
    }

    public static boolean canPreserveLineage(CannabisCatalog catalogue, CannabisGenetics first, CannabisGenetics second) {
        return catalogue.findMutation(first, second).isEmpty()
                || mergedLineage(first.lineage(), second.lineage()).size() < CannabisLineageStep.MAX_STEPS;
    }

    /** One catalogue roll decides the pair. */
    private static PairOutcome discoveryPairOutcome(RandomSource random, CannabisCatalog catalogue,
                                                    CannabisGenetics first, CannabisGenetics second,
                                                    CannabisMutation recipe,
                                                    boolean sameCultivar) {
        boolean success = random.nextDouble() < recipe.chance();
        if (success) {
            CannabisGenetics a = discoverySibling(random, catalogue, first, second, recipe.result());
            CannabisGenetics b = discoverySibling(random, catalogue, first, second, recipe.result());
            return new PairOutcome(OutcomeKind.DISCOVERY_SUCCESS, recipe.result(), a, b);
        }
        return new PairOutcome(OutcomeKind.PARENTAL, "",
                parentalSibling(random, catalogue, first, second, first, sameCultivar),
                parentalSibling(random, catalogue, first, second, second, sameCultivar));
    }

    private static CannabisGenetics selectiveSibling(RandomSource random, CannabisCatalog catalogue,
                                                     CannabisGenetics first, CannabisGenetics second) {
        String strainId = first.strainId();
        catalogue.find(strainId).orElseThrow();
        CannabisEnvelope envelope = catalogue.envelopeOf(strainId).orElse(null);
        CannabisGenome recombined = recombine(random, first.genome(), second.genome(), true);
        if (envelope != null) recombined = recombined.clipTo(envelope);
        // Selective breeding is not a named-strain discovery
        int attempts = Math.max(first.breedingAttempts(), second.breedingAttempts()) + 1;
        return new CannabisGenetics(strainId, strainId, "", CannabisGenetics.MAX_STABILITY, attempts, null,
                recombineMutation(random, recombined, envelope), first.lineage());
    }

    private static CannabisGenetics discoverySibling(RandomSource random, CannabisCatalog catalogue,
                                                     CannabisGenetics first, CannabisGenetics second,
                                                     String resultId) {
        CannabisStrain result = catalogue.find(resultId).orElseThrow();
        CannabisEnvelope envelope = catalogue.envelopeOf(resultId).orElse(null);
        CannabisGenome recombined = recombine(random, first.genome(), second.genome(), false);
        CannabisGenome blended = recombined.blendWith(CannabisGenome.of(result), DISCOVERY_CANONICAL_WEIGHT);
        if (envelope != null) blended = blended.clipTo(envelope);
        // Both Z siblings record the same full named route
        List<CannabisLineageStep> lineage = new ArrayList<>(mergedLineage(first.lineage(), second.lineage()));
        lineage.add(new CannabisLineageStep(first.strainId(), second.strainId(), resultId));
        // A newly discovered cultivar starts a new selective-breeding line
        return new CannabisGenetics(resultId, resultId, "", CannabisGenetics.MAX_STABILITY, 0, null,
                recombineMutation(random, blended, envelope), lineage);
    }

    /** Merges two ordered lineage histories. */
    private static List<CannabisLineageStep> mergedLineage(List<CannabisLineageStep> a, List<CannabisLineageStep> b) {
        if (a.isEmpty()) return b;
        if (b.isEmpty()) return a;
        List<CannabisLineageStep> merged = new ArrayList<>(a);
        for (CannabisLineageStep step : b) {
            if (!merged.contains(step)) merged.add(step);
        }
        return merged;
    }

    private static CannabisGenetics parentalSibling(RandomSource random, CannabisCatalog catalogue,
                                                    CannabisGenetics first, CannabisGenetics second,
                                                    CannabisGenetics identityParent,
                                                    boolean spanPreservingHeight) {
        String strainId = identityParent.anchorId();
        catalogue.find(strainId).orElseThrow();
        CannabisEnvelope envelope=catalogue.envelopeOf(strainId).orElse(null);
        CannabisGenome recombined = recombine(random, first.genome(), second.genome(), spanPreservingHeight);
        if(envelope!=null) recombined=recombined.clipTo(envelope);
        int attempts;
        if (first.hasRecognizedIdentity() && first.strainId().equals(second.strainId())) {
            // A failed self-recipe
            attempts = Math.max(first.breedingAttempts(), second.breedingAttempts()) + 1;
        }
        else {
            // A failed A + B recipe or a no-recipe cross
            attempts = identityParent.breedingAttempts();
        }
        // No new named cultivar was discovered
        return new CannabisGenetics(strainId, strainId, "", CannabisGenetics.MAX_STABILITY, attempts, null,
                recombineMutation(random, recombined, envelope), identityParent.lineage());
    }

    public static CannabisGenome recombine(RandomSource random, CannabisGenome first, CannabisGenome second,
                                           boolean spanPreservingHeight) {
        int[] out = new int[CannabisGenome.ALLELE_COUNT];
        for (CannabisTrait trait : CannabisTrait.values()) {
            int index = trait.ordinal() * 2;
            int[] a = first.alleles(trait);
            int[] b = second.alleles(trait);
            if (trait == CannabisTrait.HEIGHT && spanPreservingHeight) {
                int lo = Math.min(Math.min(a[0], a[1]), Math.min(b[0], b[1]));
                int hi = Math.max(Math.max(a[0], a[1]), Math.max(b[0], b[1]));
                out[index] = lo;
                out[index + 1] = hi;
            }
            else {
                out[index] = random.nextBoolean() ? a[0] : a[1];
                out[index + 1] = random.nextBoolean() ? b[0] : b[1];
            }
        }
        return CannabisGenome.fromArray(out);
    }

    /** True genetic mutation over the recombined genome, in fixed allele order. */
    public static CannabisGenome recombineMutation(RandomSource random, CannabisGenome genome,
                                                   @Nullable CannabisEnvelope envelope) {
        int[] out = genome.toArray().clone();
        for (CannabisTrait trait : MUTATION_TRAIT_ORDER) {
            int index = trait.ordinal() * 2;
            for (int allele = 0; allele < 2; allele++) {
                if (random.nextDouble() >= MUTATION_CHANCE) continue;
                int step = random.nextBoolean() ? 1 : -1;
                int value = out[index + allele] + step;
                if (envelope != null) {
                    int[] interval = envelope.interval(trait);
                    value = Math.max(interval[0], Math.min(interval[1], value));
                }
                out[index + allele] = trait.clamp(value);
            }
        }
        return CannabisGenome.fromArray(out);
    }

}

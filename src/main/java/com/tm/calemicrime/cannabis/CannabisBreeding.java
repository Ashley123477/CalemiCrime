package com.tm.calemicrime.cannabis;

import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The cannabis breeding engine: one shared, once-generated outcome per locked plant pair.
 *
 * <p>When two eligible flowering or ready plants lock a pair, {@link #generatePairOutcome} is called exactly
 * once with the two parent genomes in canonical pair order (smaller position first). It performs
 * at most ONE catalogue discovery roll and returns both independently generated sibling genomes
 * plus that single decision. Both parents persist the identical outcome, so a save/load, partial
 * harvest, chunk unload, or one-parent destruction can never reroll or duplicate the breeding
 * event. Reproductive maturity releases each assigned sibling; immature removal instead locks
 * it inside a parent recovery seed until the remaining flowering completes.</p>
 *
 * <p>Sibling generation: per-trait Mendelian recombination (one allele from each parent) — except
 * Height in recognized same-cultivar breeding, which preserves the parental height span (min/max of
 * all four parental height alleles) instead of collapsing it; then envelope clipping for recognised
 * offspring; then true per-allele mutation at {@link #MUTATION_CHANCE} with fixed processing order.</p>
 */
public final class CannabisBreeding {

    /** Probability that any single offspring allele mutates by one step. */
    public static final double MUTATION_CHANCE = 0.010D;
    /** Discovery blend weight toward the discovered cultivar's canonical genome. */
    public static final double DISCOVERY_CANONICAL_WEIGHT = 0.85D;
    /** Fixed mutation processing order over the ten alleles (trait order, low allele first). */
    public static final CannabisTrait[] MUTATION_TRAIT_ORDER = {
            CannabisTrait.THC, CannabisTrait.HEIGHT, CannabisTrait.YIELD,
            CannabisTrait.GROWTH, CannabisTrait.FLOWERING
    };

    /** Why a pair produces its offspring, recorded for inspection and tests. */
    public enum OutcomeKind implements StringRepresentable {
        /** Same recognized cultivar without a self-recipe: the pair is a selective cross. */
        SELECTIVE("Selective"),
        /** A catalogue discovery recipe fired and its single roll succeeded. */
        DISCOVERY_SUCCESS("Discovery"),
        /** No discovery (none applied, or the single roll failed): each sibling keeps the
         * named identity of its own parent. */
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

    /**
     * The single shared outcome of a locked pair: one discovery decision plus two independently
     * generated sibling offspring genomes. Sibling 0 belongs to the plant at the smaller position
     * (canonical pair order); sibling 1 to the plant at the larger position.
     */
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

    /**
     * Plans a pair for inspection without consuming any randomness.
     */
    public static Plan plan(CannabisCatalog catalogue, CannabisGenetics first, CannabisGenetics second) {
        return new Plan(first, second, catalogue.findMutation(first, second).orElse(null));
    }

    /**
     * Generates the pair's single shared outcome. {@code first} must be the plant at the smaller
     * position (canonical pair order). Performs at most one catalogue discovery roll.
     */
    public static PairOutcome generatePairOutcome(RandomSource random, CannabisCatalog catalogue,
                                                  CannabisGenetics first, CannabisGenetics second) {
        if (!canPreserveLineage(catalogue, first, second)) {
            throw new IllegalArgumentException("Combined cannabis lineage exceeds " + CannabisLineageStep.MAX_STEPS + " steps");
        }
        boolean sameCultivar = first.hasRecognizedIdentity() && first.strainId().equals(second.strainId());
        CannabisMutation recipe = catalogue.findMutation(first, second).orElse(null);

        if (sameCultivar) {
            if (recipe == null) {
                // Selective breeding of the same recognized cultivar: no discovery roll at all.
                CannabisGenetics a = selectiveSibling(random, catalogue, first, second);
                CannabisGenetics b = selectiveSibling(random, catalogue, first, second);
                return new PairOutcome(OutcomeKind.SELECTIVE, "", a, b);
            }
            return discoveryPairOutcome(random, catalogue, first, second, recipe, true);
        }

        if (recipe != null) {
            return discoveryPairOutcome(random, catalogue, first, second, recipe, false);
        }
        // No recipe: two sibling seeds keeping their parents' named identities, one decision.
        return new PairOutcome(OutcomeKind.PARENTAL, "",
                parentalSibling(random, catalogue, first, second, first, false),
                parentalSibling(random, catalogue, first, second, second, false));
    }

    /** Check the possible discovery before consuming randomness or locking either root.
     * No-recipe/selective crosses retain each parent's own history and need no extra space. */
    public static boolean canPreserveLineage(CannabisCatalog catalogue, CannabisGenetics first, CannabisGenetics second) {
        return catalogue.findMutation(first, second).isEmpty()
                || mergedLineage(first.lineage(), second.lineage()).size() < CannabisLineageStep.MAX_STEPS;
    }

    /** One catalogue roll decides the pair; both siblings follow the single decision. */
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
        // A failed discovery never invents an unnamed line: each sibling keeps its own
        // parent's named identity (span-preserving height for a same-cultivar self-recipe).
        return new PairOutcome(OutcomeKind.PARENTAL, "",
                parentalSibling(random, catalogue, first, second, first, sameCultivar),
                parentalSibling(random, catalogue, first, second, second, sameCultivar));
    }

    /** Same-cultivar selective sibling: recognized identity, span-preserving height, envelope, mutation. */
    private static CannabisGenetics selectiveSibling(RandomSource random, CannabisCatalog catalogue,
                                                     CannabisGenetics first, CannabisGenetics second) {
        String strainId = first.strainId();
        catalogue.find(strainId).orElseThrow();
        CannabisEnvelope envelope = catalogue.envelopeOf(strainId).orElse(null);
        CannabisGenome recombined = recombine(random, first.genome(), second.genome(), true);
        if (envelope != null) recombined = recombined.clipTo(envelope);
        // Selective breeding is not a named-strain discovery: the offspring inherit the line's
        // existing lineage unchanged (no new step, so the route never grows indefinitely).
        // It is one more round of the line's selective-breeding history.
        int attempts = Math.max(first.breedingAttempts(), second.breedingAttempts()) + 1;
        return new CannabisGenetics(strainId, strainId, "", CannabisGenetics.MAX_STABILITY, attempts, null,
                recombineMutation(random, recombined, envelope), first.lineage());
    }

    /** Discovery sibling: 85% canonical reset of the discovered cultivar, envelope, mutation. */
    private static CannabisGenetics discoverySibling(RandomSource random, CannabisCatalog catalogue,
                                                     CannabisGenetics first, CannabisGenetics second,
                                                     String resultId) {
        CannabisStrain result = catalogue.find(resultId).orElseThrow();
        CannabisEnvelope envelope = catalogue.envelopeOf(resultId).orElse(null);
        CannabisGenome recombined = recombine(random, first.genome(), second.genome(), false);
        CannabisGenome blended = recombined.blendWith(CannabisGenome.of(result), DISCOVERY_CANONICAL_WEIGHT);
        if (envelope != null) blended = blended.clipTo(envelope);
        // Both Z siblings record the same full named route: the merged parental history plus
        // this discovery as the final step (a self-recipe merges the parent's history once).
        List<CannabisLineageStep> lineage = new ArrayList<>(mergedLineage(first.lineage(), second.lineage()));
        lineage.add(new CannabisLineageStep(first.strainId(), second.strainId(), resultId));
        // A newly discovered cultivar starts a new selective-breeding line: attempts reset to 0.
        return new CannabisGenetics(resultId, resultId, "", CannabisGenetics.MAX_STABILITY, 0, null,
                recombineMutation(random, blended, envelope), lineage);
    }

    /**
     * Merges two ordered lineage histories: all of {@code a}'s steps in order, then {@code b}'s
     * steps that are not already present. A step's parents always precede it in its own
     * history, so the merged list keeps chronological dependency order; identical steps shared
     * by both histories are not duplicated.
     */
    private static List<CannabisLineageStep> mergedLineage(List<CannabisLineageStep> a, List<CannabisLineageStep> b) {
        if (a.isEmpty()) return b;
        if (b.isEmpty()) return a;
        List<CannabisLineageStep> merged = new ArrayList<>(a);
        for (CannabisLineageStep step : b) {
            if (!merged.contains(step)) merged.add(step);
        }
        return merged;
    }

    /**
     * Parental sibling: the offspring keeps the named identity of its own parent
     * ({@code identityParent}'s recognized cultivar, or its primary anchor when a legacy
     * procedural line is still in the world) while its genome is the ordinary recombined,
     * mutated genotype of the two parents. Sibling 0 keeps the first parent's identity,
     * sibling 1 the second parent's.
     */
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
            // A failed self-recipe (A + A -> A + A) is not a discovery: the resulting siblings
            // are an ordinary selective-breeding generation of the same line.
            attempts = Math.max(first.breedingAttempts(), second.breedingAttempts()) + 1;
        }
        else {
            // A failed A + B recipe or a no-recipe cross: each offspring keeps its own
            // identity parent's Breeding Attempts unchanged.
            attempts = identityParent.breedingAttempts();
        }
        // No new named cultivar was discovered: this sibling keeps ONLY its own parent's
        // lineage - the two parental histories are not merged.
        return new CannabisGenetics(strainId, strainId, "", CannabisGenetics.MAX_STABILITY, attempts, null,
                recombineMutation(random, recombined, envelope), identityParent.lineage());
    }

    /**
     * Per-trait recombination: one allele from each parent per trait (RNG-drawn). For recognized
     * same-cultivar breeding, Height is span-preserving instead: the offspring inherits the full
     * span of the parental height allele pool (min and max), so ordinary same-cultivar breeding
     * does not silently collapse height heterozygosity into a midpoint penalty.
     */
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

    /**
     * True genetic mutation over the recombined genome, in fixed allele order: each allele mutates
     * with probability {@link #MUTATION_CHANCE} by exactly one step, direction 50/50, clamped to
     * the trait bounds and (when given) the cultivar's breeding envelope. No hidden state.
     */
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

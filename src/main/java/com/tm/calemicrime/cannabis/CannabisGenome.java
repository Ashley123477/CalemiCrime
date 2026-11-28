package com.tm.calemicrime.cannabis;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Fixed-size heritable genome: exactly one diploid pair of bounded integer alleles per trait.
 *
 * <p>The genome is the genotype of a line. It is deterministic once created, copied as a value,
 * recombined between two parents at breeding time, and never rerolled afterwards. The phenotype
 * (gameplay expression) is derived from it purely, so the same persisted genome always expresses
 * the same tendencies.</p>
 */
public record CannabisGenome(
        int thcA, int thcB,
        int heightA, int heightB,
        int yieldA, int yieldB,
        int growthA, int growthB,
        int floweringA, int floweringB
) {

    public static final int TRAIT_COUNT = 5;
    public static final int ALLELE_COUNT = TRAIT_COUNT * 2;

    private static final Codec<Integer> THC = Codec.intRange(CannabisTrait.THC.min(), CannabisTrait.THC.max());
    private static final Codec<Integer> HEIGHT = Codec.intRange(CannabisTrait.HEIGHT.min(), CannabisTrait.HEIGHT.max());
    private static final Codec<Integer> YIELD = Codec.intRange(CannabisTrait.YIELD.min(), CannabisTrait.YIELD.max());
    private static final Codec<Integer> GROWTH = Codec.intRange(CannabisTrait.GROWTH.min(), CannabisTrait.GROWTH.max());
    private static final Codec<Integer> FLOWERING = Codec.intRange(CannabisTrait.FLOWERING.min(), CannabisTrait.FLOWERING.max());

    public static final Codec<CannabisGenome> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            THC.fieldOf("thc_a").forGetter(CannabisGenome::thcA),
            THC.fieldOf("thc_b").forGetter(CannabisGenome::thcB),
            HEIGHT.fieldOf("height_a").forGetter(CannabisGenome::heightA),
            HEIGHT.fieldOf("height_b").forGetter(CannabisGenome::heightB),
            YIELD.fieldOf("yield_a").forGetter(CannabisGenome::yieldA),
            YIELD.fieldOf("yield_b").forGetter(CannabisGenome::yieldB),
            GROWTH.fieldOf("growth_a").forGetter(CannabisGenome::growthA),
            GROWTH.fieldOf("growth_b").forGetter(CannabisGenome::growthB),
            FLOWERING.fieldOf("flowering_a").forGetter(CannabisGenome::floweringA),
            FLOWERING.fieldOf("flowering_b").forGetter(CannabisGenome::floweringB)
    ).apply(instance, CannabisGenome::new));

    public static final StreamCodec<ByteBuf, CannabisGenome> STREAM_CODEC = StreamCodec.of(
            (buffer, genome) -> {
                ByteBufCodecs.VAR_INT.encode(buffer, genome.thcA());
                ByteBufCodecs.VAR_INT.encode(buffer, genome.thcB());
                ByteBufCodecs.VAR_INT.encode(buffer, genome.heightA());
                ByteBufCodecs.VAR_INT.encode(buffer, genome.heightB());
                ByteBufCodecs.VAR_INT.encode(buffer, genome.yieldA());
                ByteBufCodecs.VAR_INT.encode(buffer, genome.yieldB());
                ByteBufCodecs.VAR_INT.encode(buffer, genome.growthA());
                ByteBufCodecs.VAR_INT.encode(buffer, genome.growthB());
                ByteBufCodecs.VAR_INT.encode(buffer, genome.floweringA());
                ByteBufCodecs.VAR_INT.encode(buffer, genome.floweringB());
            },
            buffer -> {
                int[] alleles = new int[ALLELE_COUNT];
                for (int i = 0; i < ALLELE_COUNT; i++) alleles[i] = ByteBufCodecs.VAR_INT.decode(buffer);
                return fromArray(alleles);
            });

    public CannabisGenome {
        if (!within(CannabisTrait.THC, thcA) || !within(CannabisTrait.THC, thcB)) {
            throw new IllegalArgumentException("Cannabis THC alleles must be within "
                    + CannabisTrait.THC.min() + "–" + CannabisTrait.THC.max() + ": " + thcA + ", " + thcB);
        }
        if (!within(CannabisTrait.HEIGHT, heightA) || !within(CannabisTrait.HEIGHT, heightB)) {
            throw new IllegalArgumentException("Cannabis height alleles must be within "
                    + CannabisTrait.HEIGHT.min() + "–" + CannabisTrait.HEIGHT.max() + ": " + heightA + ", " + heightB);
        }
        if (!within(CannabisTrait.YIELD, yieldA) || !within(CannabisTrait.YIELD, yieldB)) {
            throw new IllegalArgumentException("Cannabis yield alleles must be within "
                    + CannabisTrait.YIELD.min() + "–" + CannabisTrait.YIELD.max() + ": " + yieldA + ", " + yieldB);
        }
        if (!within(CannabisTrait.GROWTH, growthA) || !within(CannabisTrait.GROWTH, growthB)) {
            throw new IllegalArgumentException("Cannabis growth alleles must be within "
                    + CannabisTrait.GROWTH.min() + "–" + CannabisTrait.GROWTH.max() + ": " + growthA + ", " + growthB);
        }
        if (!within(CannabisTrait.FLOWERING, floweringA) || !within(CannabisTrait.FLOWERING, floweringB)) {
            throw new IllegalArgumentException("Cannabis flowering alleles must be within "
                    + CannabisTrait.FLOWERING.min() + "–" + CannabisTrait.FLOWERING.max() + ": " + floweringA + ", " + floweringB);
        }
    }

    /** The two alleles of one trait, in canonical (unordered) storage order. */
    public int[] alleles(CannabisTrait trait) {
        return switch (trait) {
            case THC -> new int[]{thcA, thcB};
            case HEIGHT -> new int[]{heightA, heightB};
            case YIELD -> new int[]{yieldA, yieldB};
            case GROWTH -> new int[]{growthA, growthB};
            case FLOWERING -> new int[]{floweringA, floweringB};
        };
    }

    public static CannabisGenome with(CannabisGenome base, CannabisTrait trait, int first, int second) {
        int[] merged = base.toArray();
        merged[trait.ordinal() * 2] = trait.clamp(first);
        merged[trait.ordinal() * 2 + 1] = trait.clamp(second);
        return fromArray(merged);
    }

    public int[] toArray() {
        return new int[]{thcA, thcB, heightA, heightB, yieldA, yieldB, growthA, growthB, floweringA, floweringB};
    }

    public static CannabisGenome fromArray(int[] alleles) {
        if (alleles == null || alleles.length != ALLELE_COUNT) {
            throw new IllegalArgumentException("Cannabis genome requires exactly " + ALLELE_COUNT + " alleles");
        }
        return new CannabisGenome(alleles[0], alleles[1], alleles[2], alleles[3], alleles[4],
                alleles[5], alleles[6], alleles[7], alleles[8], alleles[9]);
    }

    /**
     * Canonical founder genome of a catalogue cultivar, derived from its existing statistics:
     * THC/height carry the cultivar's range as the two alleles, point statistics are homozygous.
     */
    public static CannabisGenome of(CannabisStrain strain) {
        return new CannabisGenome(
                CannabisTrait.THC.clampRounded(strain.minThc()), CannabisTrait.THC.clampRounded(strain.maxThc()),
                strain.minHeight(), strain.maxHeight(),
                strain.yield(), strain.yield(),
                strain.growTime(), strain.growTime(),
                strain.flowerTime(), strain.flowerTime());
    }

    /** Neutral baseline used only for lines whose anchors are absent from the active catalogue. */
    public static CannabisGenome neutral() {
        return new CannabisGenome(20, 20, 3, 3, 5, 5, 10, 10, 9, 9);
    }

    /**
     * Deterministic migration genome for a pre-genome identity: the per-allele midparent blend of
     * the two anchors' canonical genomes. The same identity always migrates to the same genome.
     */
    public static CannabisGenome migrate(String recognizedId, String primary, String secondary) {
        try {
            CannabisCatalog catalogue = CannabisCatalog.presentation();
            if (recognizedId != null && !recognizedId.isEmpty()) {
                return canonical(catalogue, recognizedId);
            }
            if (secondary == null || secondary.isEmpty()) {
                return canonical(catalogue, primary);
            }
            return blendAnchors(canonical(catalogue, primary), canonical(catalogue, secondary));
        }
        catch (RuntimeException notReady) {
            // Catalogue statics are still initializing (or unavailable); the neutral baseline is
            // deterministic and bounded, so it is the only safe fallback here.
            return neutral();
        }
    }

    public static CannabisGenome blendAnchors(CannabisGenome first, CannabisGenome second) {
        int[] out = new int[ALLELE_COUNT];
        for (CannabisTrait trait : CannabisTrait.values()) {
            int[] a = first.alleles(trait);
            int[] b = second.alleles(trait);
            int[] merged = {
                    trait.clampRounded((a[0] + b[0]) / 2.0),
                    trait.clampRounded((a[1] + b[1]) / 2.0)
            };
            System.arraycopy(merged, 0, out, trait.ordinal() * 2, 2);
        }
        return fromArray(out);
    }

    /**
     * Deterministic per-allele blend toward {@code other}; {@code weight} is the share of the other
     * genome in the result. Used when a catalogue mutation is recognized.
     */
    public CannabisGenome blendWith(CannabisGenome other, double weight) {
        if (weight < 0.0 || weight > 1.0) {
            throw new IllegalArgumentException("Genome blend weight must be within 0–1: " + weight);
        }
        int[] out = new int[ALLELE_COUNT];
        for (CannabisTrait trait : CannabisTrait.values()) {
            int[] a = alleles(trait);
            int[] b = other.alleles(trait);
            out[trait.ordinal() * 2] = trait.clampRounded(a[0] + (b[0] - a[0]) * weight);
            out[trait.ordinal() * 2 + 1] = trait.clampRounded(a[1] + (b[1] - a[1]) * weight);
        }
        return fromArray(out);
    }

    /** True when every allele lies inside the cultivar's breeding envelope. */
    public boolean withinEnvelope(CannabisEnvelope envelope) {
        for (CannabisTrait trait : CannabisTrait.values()) {
            int[] interval = envelope.interval(trait);
            for (int allele : alleles(trait)) {
                if (allele < interval[0] || allele > interval[1]) return false;
            }
        }
        return true;
    }

    /** The nearest genome (per allele) that lies inside the cultivar's breeding envelope. */
    public CannabisGenome clipTo(CannabisEnvelope envelope) {
        int[] out = new int[ALLELE_COUNT];
        for (CannabisTrait trait : CannabisTrait.values()) {
            int[] interval = envelope.interval(trait);
            int[] alleles = this.alleles(trait);
            out[trait.ordinal() * 2] = Math.max(interval[0], Math.min(interval[1], alleles[0]));
            out[trait.ordinal() * 2 + 1] = Math.max(interval[0], Math.min(interval[1], alleles[1]));
        }
        return fromArray(out);
    }

    /** Bounded deterministic fingerprint over the full allele vector. */
    public String fingerprint() {
        long hash = 0xcbf29ce484222325L;
        for (int allele : toArray()) {
            hash ^= allele;
            hash *= 0x100000001b3L;
        }
        return Long.toHexString(hash & 0xFFFFFFFFFL);
    }

    private static boolean within(CannabisTrait trait, int value) {
        return value >= trait.min() && value <= trait.max();
    }

    private static int[] merge(CannabisGenome base, CannabisTrait trait, int[] alleles) {
        int[] out = base.toArray();
        System.arraycopy(alleles, 0, out, trait.ordinal() * 2, 2);
        return out;
    }

    private static CannabisGenome canonical(CannabisCatalog catalogue, String id) {
        if (catalogue == null) return neutral();
        return catalogue.find(id).map(CannabisGenome::of).orElse(neutral());
    }
}

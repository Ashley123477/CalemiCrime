package com.tm.calemicrime.cannabis;

import net.minecraft.world.item.ItemStack;

/**
 * The JEI catalogue-breeding identity of a cannabis seed.
 *
 * <p>Vanilla ItemStack identity stays exact (item + full {@code cannabis_genetics} component,
 * so genetically unique seeds remain unique ItemStacks in ordinary inventories). For JEI
 * recipe/uses lookup, catalogue breeding is based on NAMED CULTIVAR identity: any seed whose
 * genetics carry a strain id the active catalogue recognizes resolves to that strain's single
 * identity — regardless of Breeding Attempts, genome (and therefore Quality), Consistency,
 * lineage, or any other provenance data. A Blue Cheese seed with zero breeding attempts and one
 * with fifty are the same JEI breeding ingredient.</p>
 *
 * <p>Seeds without a recognized named strain id (unknown ids, unnamed procedural lines, legacy
 * data) keep their full component key: they stay individually unique and never match a
 * catalogue recipe, so no catalogue matches are fabricated for them. A component-less legacy
 * seed resolves to the default legacy strain, matching the canonical seed exactly as before.</p>
 */
public final class CannabisJeiIdentity {

    private static final String STRAIN_PREFIX = "strain:";

    private CannabisJeiIdentity() {
    }

    /** The JEI catalogue-breeding identity key of the given seed stack under the given catalogue. */
    public static String breedingIdentity(ItemStack stack, CannabisCatalog catalog) {
        CannabisGenetics genetics = CannabisStacks.resolveGenetics(stack, catalog).genetics();
        if (genetics.hasRecognizedIdentity() && catalog.find(genetics.strainId()).isPresent()) {
            return strainKey(genetics.strainId());
        }
        return genetics.componentKey();
    }

    /** The JEI catalogue-breeding identity key of a recognized named strain. */
    public static String strainKey(String strainId) {
        return STRAIN_PREFIX + strainId;
    }
}

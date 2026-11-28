package com.tm.calemicrime.cannabis;

import com.tm.calemicrime.init.InitDataComponents;
import com.tm.calemicrime.init.InitItems;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

public final class CannabisStacks {

    private CannabisStacks() {
    }

    public static CannabisGenetics genetics(ItemStack stack) {
        return genetics(stack, CannabisCatalog.server());
    }

    public static CannabisGenetics clientGenetics(ItemStack stack) {
        return genetics(stack, CannabisCatalog.client());
    }

    public static CannabisGenetics genetics(ItemStack stack, CannabisCatalog catalog) {
        return resolveGenetics(stack, catalog).genetics();
    }

    /** Compact product identity takes precedence; legacy stock retains its genetics fallback. */
    public static int productColor(ItemStack stack, CannabisCatalog catalog, boolean bud) {
        var product = product(stack);
        if (product != null) return product.color(catalog, bud);
        return resolveGenetics(stack, catalog).strain()
                .map(strain -> bud ? strain.budColor() : strain.foliageColor())
                .orElse(bud ? 0xFFB8D38B : 0xFF77A85A);
    }

    public static CannabisGeneticsResolution resolveGenetics(ItemStack stack) {
        return resolveGenetics(stack, CannabisCatalog.server());
    }

    public static CannabisGeneticsResolution clientResolveGenetics(ItemStack stack) {
        return resolveGenetics(stack, CannabisCatalog.client());
    }

    public static CannabisGeneticsResolution resolveGenetics(ItemStack stack, CannabisCatalog catalog) {
        CannabisGenetics value = stack.get(InitDataComponents.CANNABIS_GENETICS.get());
        if (value != null) {
            return catalog.resolve(value);
        }

        CannabisGeneticsResolution fallback = catalog.resolve(CannabisGenetics.defaultGenetics());
        CannabisStrain strain = fallback.strain().orElseThrow(
                () -> new IllegalStateException("The cannabis catalogue has no default legacy strain"));
        return CannabisGeneticsResolution.legacyMissing(CannabisGenetics.defaultGenetics(), strain);
    }

    public static CannabisPotency potency(ItemStack stack) {
        return potency(stack, CannabisCatalog.server());
    }

    public static CannabisPotency clientPotency(ItemStack stack) {
        return potency(stack, CannabisCatalog.client());
    }

    public static CannabisPotency potency(ItemStack stack, CannabisCatalog catalog) {
        CannabisPotency value = stack.get(InitDataComponents.CANNABIS_THC.get());
        if (value != null) return value;

        CannabisGeneticsResolution resolution = resolveGenetics(stack, catalog);
        if (resolution.status() == CannabisGeneticsResolution.Status.UNKNOWN) {
            return CannabisPotency.ZERO;
        }
        return CannabisPotency.rounded(resolution.genetics().phenotype().thcCentral());
    }

    public static float thc(ItemStack stack) {
        return potency(stack).percent();
    }

    public static float clientThc(ItemStack stack) {
        return clientPotency(stack).percent();
    }

    public static ItemStack seed(CannabisGenetics genetics) {
        ItemStack stack = new ItemStack(InitItems.CANNABIS_SEEDS.get());
        stack.set(InitDataComponents.CANNABIS_GENETICS.get(), genetics);
        return stack;
    }

    public static ItemStack seed(String strainId) {
        return seed(CannabisGenetics.pure(strainId));
    }

    /**
     * Derives the compact commercial identity of a harvested product from its source line, exactly
     * once, using the authoritative (server-side) catalogue. This is the single
     * plant-to-product boundary: everything after harvest carries only cultivar + Quality.
     */
    public static CannabisProductData productData(CannabisGenetics genetics) {
        return CannabisProductData.of(genetics, CannabisCatalog.server());
    }

    /**
     * The one constructor for harvested/commercial cannabis products. Products carry exactly the
     * {@code cannabis_product} component — never full genetics or an exact THC draw — so vanilla
     * stack equality groups them by cultivar and Quality alone.
     */
    public static ItemStack product(ItemLike item, CannabisProductData data, int count) {
        ItemStack stack = new ItemStack(item, count);
        stack.set(InitDataComponents.CANNABIS_PRODUCT.get(), data);
        return stack;
    }

    /** The compact commercial identity carried by a product stack, or null for legacy items. */
    public static CannabisProductData product(ItemStack stack) {
        return stack.get(InitDataComponents.CANNABIS_PRODUCT.get());
    }

    /** Existing compact grades are grandfathered. Ungraded stock never invents premium value. */
    public static CannabisProductData commercialData(ItemStack stack) {
        CannabisProductData data=product(stack);
        if(data!=null)return data;
        CannabisGenetics genetics=genetics(stack);
        String strain=genetics.hasRecognizedIdentity()?genetics.strainId():CannabisProductData.hybridStrainId(genetics.primary(),genetics.secondary());
        return new CannabisProductData(strain,CannabisQuality.Grade.STANDARD,0);
    }

    /** Harvested THC: a runtime draw within the line's inherited THC potential. */
    public static float rollThc(RandomSource random, CannabisPhenotype phenotype) {
        return CannabisPotency.rounded(
                Mth.lerp(random.nextFloat(), phenotype.thcMin(), phenotype.thcMax())).percent();
    }

    /** Plant section count: a runtime draw within the line's inherited height range (2–4 sections). */
    public static int chooseHeight(RandomSource random, CannabisPhenotype phenotype) {
        return phenotype.heightMin() + random.nextInt(phenotype.heightMax() - phenotype.heightMin() + 1);
    }

}

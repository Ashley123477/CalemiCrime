package com.tm.calemicrime.item;

import com.tm.calemicrime.cannabis.CannabisProductData;
import com.tm.calemicrime.cannabis.CannabisStacks;
import com.tm.calemicrime.cannabis.CannabisCatalog;
import com.tm.calemicrime.init.InitDataComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * Harvested/commercial cannabis products (fresh bud, fresh leaf, dried leaf).
 *
 * <p>The player-facing surface is deliberately simple: the cultivar name (from the compact
 * product identity, using the catalogue display name where available) and the line's Quality
 * grade. No genome, alleles, lineage, Breeding Attempts, Consistency, or exact plant THC —
 * that detail belongs to the reproductive seed/plant side.</p>
 */
public class ItemCannabisProduct extends Item {

    public enum Kind {
        FRESH_BUD("Fresh Cannabis Bud"),
        FRESH_LEAF("Cannabis Leaves"),
        DRIED_LEAF("Dried Cannabis Leaves");

        private final String label;

        Kind(String label) {
            this.label = label;
        }
    }

    private final Kind kind;

    public ItemCannabisProduct(Kind kind) {
        super(new Properties());
        this.kind = kind;
    }

    @Override
    public Component getName(ItemStack stack) {
        // JEI ingredients and recipe previews are deliberately untyped. Absence
        // of components is not evidence that this example is the default strain.
        if(!stack.has(InitDataComponents.CANNABIS_PRODUCT.get()) && !stack.has(InitDataComponents.CANNABIS_GENETICS.get()))
            return Component.translatable(getDescriptionId());
        CannabisCatalog catalogue = CannabisCatalog.presentation();
        return Component.literal(cultivarDisplay(stack, catalogue) + " " + kind.label);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        CannabisProductData product = CannabisStacks.product(stack);
        if (product == null) {
            boolean legacy=stack.has(InitDataComponents.CANNABIS_GENETICS.get()) || stack.has(InitDataComponents.CANNABIS_THC.get());
            tooltip.add(Component.translatable(legacy?"tooltip.calemicrime.cannabis.legacy_product":"tooltip.calemicrime.cannabis.generic_product")
                    .withStyle(legacy?ChatFormatting.YELLOW:ChatFormatting.GRAY));
        }
        else {
            tooltip.add(Component.literal("Strain: " + product.displayName(CannabisCatalog.client()))
                    .withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.literal("Potency: " + product.grade().label())
                    .withStyle(product.grade().chatFormatting()));
            tooltip.add(Component.literal(product.potencyLabel()).withStyle(ChatFormatting.DARK_GREEN));
        }
        if (kind == Kind.FRESH_BUD) {
            tooltip.add(Component.literal("Dry on a Drying Rack before use").withStyle(ChatFormatting.YELLOW));
        }
    }

    /** Cultivar name for this stack: the compact product identity, or the legacy genetics fallback. */
    private static String cultivarDisplay(ItemStack stack, CannabisCatalog catalogue) {
        CannabisProductData product = stack.get(InitDataComponents.CANNABIS_PRODUCT.get());
        if (product != null) return product.displayName(catalogue);
        return CannabisStacks.genetics(stack, catalogue).displayName(catalogue);
    }
}

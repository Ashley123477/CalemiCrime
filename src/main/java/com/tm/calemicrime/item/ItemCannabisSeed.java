package com.tm.calemicrime.item;

import com.tm.calemicrime.cannabis.*;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.fml.loading.FMLEnvironment;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Seed tooltip: the normal hover stays concise (name, Tier for named cultivars, breeder score,
 * Breeding Attempts) and carries the modifier-key hints. Holding Shift additionally reveals
 * the phenotype with comparisons to the line's standard baseline and Consistency; holding
 * Ctrl + Shift additionally reveals the FULL stored named-strain lineage - the breeding steps
 * actually recorded on the seed, never a catalogue reconstruction. No raw alleles, no
 * generation jargon.
 */
public class ItemCannabisSeed extends BlockItem {

    private static final String HINT_GENETICS = "Hold Shift for genetics";
    private static final String HINT_LINEAGE = "Hold Ctrl + Shift for lineage";

    /**
     * Test hook for the client-side Shift state: headless GameTest worlds have no keyboard, so
     * the Shift genetics view is exercised by overriding this directly. {@code null}
     * restores real keyboard polling.
     */
    @Nullable
    private static Boolean shiftHeldOverride;

    /**
     * Test hook for the client-side Ctrl state: headless GameTest worlds have no keyboard, so
     * the Ctrl + Shift lineage view is exercised by overriding this directly. {@code null}
     * restores real keyboard polling.
     */
    @Nullable
    private static Boolean ctrlHeldOverride;

    public ItemCannabisSeed(Block block) {
        super(block, new Item.Properties().stacksTo(1));
    }

    /** GameTest hook: force the Shift modifier state; {@code null} restores real keyboard polling. */
    public static void setShiftHeldForTests(@Nullable Boolean held) {
        shiftHeldOverride = held;
    }

    /** GameTest hook: force the Ctrl modifier state; {@code null} restores real keyboard polling. */
    public static void setCtrlHeldForTests(@Nullable Boolean held) {
        ctrlHeldOverride = held;
    }

    @Override
    public Component getName(ItemStack stack) {
        CannabisCatalog catalogue = CannabisCatalog.presentation();
        return Component.literal(CannabisStacks.genetics(stack, catalogue).displayName(catalogue) + " Seed");
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        CannabisGeneticsResolution resolution = CannabisStacks.clientResolveGenetics(stack);
        CannabisGenetics genetics = resolution.genetics();
        CannabisCatalog catalogue = CannabisCatalog.client();
        // The physical modifier keys decide the view, NOT {@link TooltipFlag#isAdvanced()}:
        // that flag mirrors the F3 + H "advanced item tooltips" option, not the Shift key.
        boolean shift = shiftHeld();
        boolean ctrlShift = shift && ctrlHeld();

        if (genetics.hasRecognizedIdentity()) {
            // The complete "Tier N" line carries the centralized catalogue rarity colour.
            catalogue.depthOf(genetics.strainId()).ifPresent(depth -> {
                int tier = CannabisCatalog.playerTier(depth);
                tooltip.add(Component.literal("Tier " + tier).withStyle(CannabisTierColors.formatting(tier)));
            });
        }

        if (resolution.status() != CannabisGeneticsResolution.Status.RESOLVED) {
            if (resolution.status() == CannabisGeneticsResolution.Status.UNKNOWN) {
                tooltip.add(Component.literal("No statistics in the active cannabis catalogue")
                        .withStyle(ChatFormatting.RED));
            }
            else {
                tooltip.add(Component.literal("Legacy seed: using default genetics")
                        .withStyle(ChatFormatting.YELLOW));
            }
            return;
        }

        CannabisQuality.Assessment quality = CannabisQuality.assess(genetics, catalogue);
        var recovery=stack.get(com.tm.calemicrime.init.InitDataComponents.CANNABIS_RECOVERY.get());
        if(recovery!=null)tooltip.add(Component.literal("Unfinished flowering: "+CannabisTiming.duration(recovery.remainingFlowerSteps())
                +" remaining; locked offspring, replant to finish").withStyle(ChatFormatting.YELLOW));
        if(recovery!=null && recovery.poorConditionTicks()>0)tooltip.add(Component.literal("Retained harvest stress: "+(recovery.poorConditionTicks()/1200)+" loaded min in poor conditions").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Breeder score: " + quality.grade().label())
                .withStyle(qualityStyle(quality.grade())));
        tooltip.add(Component.literal("Breeding Attempts: " + genetics.breedingAttempts())
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(hint(HINT_GENETICS));
        tooltip.add(hint(HINT_LINEAGE));

        if (!shift) return;

        CannabisGenome baseline = CannabisQuality.baselineFor(genetics, catalogue);
        CannabisQuality.TraitDeltas deltas = CannabisQuality.deltas(genetics.genome(), baseline);
        String baselineWord = genetics.hasRecognizedIdentity() ? "standard" : "base";
        boolean referenceKnown=com.tm.calemicrime.cannabis.knowledge.CannabisKnowledgePresentation.view().cultivated().contains(genetics.strainId());
        CannabisPhenotype phenotype = genetics.phenotype();

        String thcRange = phenotype.thcMin() < phenotype.thcMax()
                ? String.format("%.0f–%.0f%%", phenotype.thcMin(), phenotype.thcMax())
                : String.format("%.0f%%", phenotype.thcMin());
        tooltip.add(Component.literal("Yield: " + phenotype.yieldLabel() + (referenceKnown?"  ("+formatDelta(deltas.yieldDelta())+" vs "+baselineWord+")":""))
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Growth time: " + CannabisTiming.duration(phenotype.growTime()) + (referenceKnown?"  ("+formatDelta(-deltas.growthTimeFasterBy())+" vs "+baselineWord+")":""))
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Flowering time: " + CannabisTiming.duration(phenotype.flowerTime()) + (referenceKnown?"  ("+formatDelta(-deltas.floweringTimeFasterBy())+" vs "+baselineWord+")":""))
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("THC potential: " + thcRange + (referenceKnown?"  ("+formatDelta(deltas.thcPotentialDelta())+"% vs "+baselineWord+")":""))
                .withStyle(ChatFormatting.DARK_GREEN));
        tooltip.add(Component.literal("Height: " + phenotype.heightMin() + "–" + phenotype.heightMax()
                        + " sections  (" + phenotype.heightLabel() + ")")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Farmland + plant: "+(phenotype.heightMin()+1)+"–"+(phenotype.heightMax()+1)+" blocks high").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Timing pauses unloaded or dark; no offline harvests").withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.literal("Cross-pollination: adjacent plants, both flowering or ready to harvest").withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.literal("Roots at the same height; leave a gap to isolate").withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.literal("Consistency: " + genetics.stability() + "% ("
                        + genetics.consistencyLabel() + ")")
                .withStyle(genetics.isStable() ? ChatFormatting.GREEN : ChatFormatting.YELLOW));

        if (ctrlShift) {
            appendStoredLineage(tooltip, genetics, catalogue);
        }
    }

    /**
     * The FULL stored named-strain lineage in breeding order, taken verbatim from
     * {@link CannabisGenetics#lineage()} (never reconstructed from catalogue recipes). Strain
     * ids are resolved to display names whenever the active catalogue knows them; an empty
     * lineage reports the foundation / no-history state.
     */
    private static void appendStoredLineage(List<Component> tooltip, CannabisGenetics genetics, CannabisCatalog catalogue) {
        if (genetics.lineage().isEmpty()) {
            tooltip.add(Component.literal("Lineage: Foundation / No breeding history")
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
            return;
        }
        tooltip.add(Component.literal("Lineage:").withStyle(ChatFormatting.LIGHT_PURPLE));
        for (CannabisLineageStep step : genetics.lineage()) {
            if(com.tm.calemicrime.cannabis.knowledge.CannabisKnowledgePresentation.knows(step.parentA(),step.parentB(),step.result()))
                tooltip.add(Component.literal(step.display(catalogue)).withStyle(ChatFormatting.LIGHT_PURPLE));
            else tooltip.add(Component.literal("Undiscovered breeding route — learn it in your field guide").withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    private static Component hint(String text) {
        return Component.literal(text).withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC);
    }

    /**
     * The physical Shift key for the detailed genetics view. GameTests override the state
     * directly via {@link #setShiftHeldForTests(Boolean)} (a headless GameTest world has no
     * keyboard); otherwise the live client keyboard is polled. The client-only keyboard poll
     * lives in an {@link OnlyIn(Dist.CLIENT)} method so a dedicated server never resolves the
     * client {@link Minecraft} class, and is additionally gated on the active dist.
     */
    private static boolean shiftHeld() {
        if (shiftHeldOverride != null) return shiftHeldOverride;
        if (FMLEnvironment.dist != Dist.CLIENT) return false;
        return pollShiftKeyboard();
    }

    /**
     * The Ctrl modifier for the Ctrl + Shift lineage view. GameTests override the state
     * directly via {@link #setCtrlHeldForTests(Boolean)} (a headless GameTest world has no
     * keyboard); otherwise the live client keyboard is polled. The client-only keyboard poll
     * lives in an {@link OnlyIn(Dist.CLIENT)} method so a dedicated server never resolves the
     * client {@link Minecraft} class, and is additionally gated on the active dist.
     */
    private static boolean ctrlHeld() {
        if (ctrlHeldOverride != null) return ctrlHeldOverride;
        if (FMLEnvironment.dist != Dist.CLIENT) return false;
        return pollCtrlKeyboard();
    }

    @OnlyIn(Dist.CLIENT)
    private static boolean pollShiftKeyboard() {
        if (Minecraft.getInstance() == null) return false;
        try {
            return Screen.hasShiftDown();
        }
        catch (RuntimeException | UnsatisfiedLinkError error) {
            return false;
        }
    }

    @OnlyIn(Dist.CLIENT)
    private static boolean pollCtrlKeyboard() {
        if (Minecraft.getInstance() == null) return false;
        try {
            return Screen.hasControlDown();
        }
        catch (RuntimeException | UnsatisfiedLinkError error) {
            return false;
        }
    }

    private static ChatFormatting qualityStyle(CannabisQuality.Grade grade) {
        return switch (grade) {
            case STANDARD -> ChatFormatting.GRAY;
            case SELECTED -> ChatFormatting.GREEN;
            case SUPERIOR -> ChatFormatting.AQUA;
            case ELITE -> ChatFormatting.GOLD;
            case EXCEPTIONAL -> ChatFormatting.LIGHT_PURPLE;
        };
    }

    private static String formatDelta(int delta) {
        if (delta > 0) return "+" + delta;
        if (delta < 0) return String.valueOf(delta);
        return "±0";
    }

    private static String formatDelta(float delta) {
        if (delta > 0) return "+" + String.format("%.1f", delta);
        if (delta < 0) return String.format("%.1f", delta);
        return "±0";
    }
}

package com.tm.calemicrime.item.drug;

import com.tm.calemicrime.cannabis.CannabisCatalog;
import com.tm.calemicrime.cannabis.CannabisProductData;
import com.tm.calemicrime.cannabis.CannabisQuality;
import com.tm.calemicrime.cannabis.CannabisStacks;
import com.tm.calemicrime.init.InitDataComponents;
import com.tm.calemicrime.init.InitMobEffects;
import com.tm.calemicrime.main.CCConfig;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.ArrayList;
import java.util.List;

/**
 * Dried cannabis bud: the commercial end of the processing chain.
 *
 * <p>Like every harvested product it carries only the compact product identity (cultivar +
 * Quality grade). The drug effect scales with that grade — an effective potency per grade keeps
 * the historical logarithmic curve — and a drugged-food source snapshot stores only the product
 * identity, never full genetics or an exact THC draw, so identically-graded kush keeps one
 * stack identity end to end.</p>
 */
public class ItemKush extends ItemDrug {

    @Override
    public Component getName(ItemStack stack) {
        if(!stack.has(InitDataComponents.CANNABIS_PRODUCT.get()) && !stack.has(InitDataComponents.CANNABIS_GENETICS.get()))
            return Component.translatable(getDescriptionId());
        CannabisCatalog catalogue = CannabisCatalog.presentation();
        if(stack.is(com.tm.calemicrime.init.InitItems.TEENTH_OF_KUSH.get()))return Component.literal("Teenth of "+cultivarDisplay(stack,catalogue)+" cannabis");
        return Component.literal(cultivarDisplay(stack, catalogue) + " Dried Cannabis Bud");
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        CannabisProductData product = CannabisStacks.product(stack);
        if (product == null) {
            boolean legacy=stack.has(InitDataComponents.CANNABIS_GENETICS.get()) || stack.has(InitDataComponents.CANNABIS_THC.get());
            tooltip.add(Component.translatable(legacy?"tooltip.calemicrime.cannabis.legacy_product":"tooltip.calemicrime.cannabis.generic_product")
                    .withStyle(legacy?ChatFormatting.YELLOW:ChatFormatting.GRAY));
            return;
        }
        tooltip.add(Component.literal("Strain: " + product.displayName(CannabisCatalog.client()))
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Potency: " + product.grade().label())
                .withStyle(product.grade().chatFormatting()));
        tooltip.add(Component.literal(potencyClass(product.grade())).withStyle(ChatFormatting.GREEN));
        tooltip.add(Component.literal(product.potencyLabel()).withStyle(ChatFormatting.DARK_GREEN));
    }

    @Override
    public int getDuration() {
        return DrugTiming.secondsToTicks(CCConfig.drugs.kushEffectDuration.get());
    }

    @Override
    public List<MobEffectInstance> getEffects(DrugUseContext context) {
        CannabisProductData product = CannabisStacks.product(context.sourceStack());
        CannabisQuality.Grade grade = product == null ? CannabisQuality.Grade.STANDARD : product.grade();
        // Logarithmic scaling rewards potent genetics while keeping cannabis below harder-drug durations.
        float thc = effectiveThc(grade);
        double durationScale = Math.min(1.55, 0.70 + Math.log1p(thc / 8.0) * 0.42);
        int duration = DrugTiming.addTicks(Math.max(20, DrugTiming.scaleTicks(getDuration(), durationScale)),
                context.additiveDuration());
        // Five distinguishable visual doses. Existing duration and movement penalties stay intact.
        int highAmplifier = grade.ordinal();
        List<MobEffectInstance> effects = new ArrayList<>();
        effects.add(new MobEffectInstance(InitMobEffects.KUSH_HIGH, duration, highAmplifier));
        effects.add(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, duration, Math.min(1, highAmplifier)));
        effects.add(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, duration, 0));
        effects.add(new MobEffectInstance(MobEffects.HUNGER, 30 * 20, 0));
        return effects;
    }

    @Override
    public DataComponentPatch snapshotSourceComponents(ItemStack sourceStack) {
        CannabisProductData product = CannabisStacks.product(sourceStack);
        if (product == null) return DataComponentPatch.EMPTY;
        return DataComponentPatch.builder()
                .set(InitDataComponents.CANNABIS_PRODUCT.get(), product)
                .build();
    }

    @Override
    public void validateSourceComponents(DataComponentPatch sourceComponents) {
        // An empty snapshot marks a legacy kush dose captured before product identities existed.
        if (sourceComponents.isEmpty()) return;
        var product = sourceComponents.get(InitDataComponents.CANNABIS_PRODUCT.get());
        if (sourceComponents.size() != 1 || product.isEmpty()) {
            throw new IllegalArgumentException(
                    "Cannabis source snapshots must contain exactly the product data");
        }
    }

    @Override
    public String sourceSnapshotKey(DataComponentPatch sourceComponents) {
        validateSourceComponents(sourceComponents);
        if (sourceComponents.isEmpty()) return "legacy";
        CannabisProductData product =
                sourceComponents.get(InitDataComponents.CANNABIS_PRODUCT.get()).orElseThrow();
        return product.strainId() + '\0' + product.grade().name() + '\0' + product.potencyVersion() + '\0' + product.byproduct();
    }

    @Override
    public void onExpired(Player player) {}

    /** Representative potency of a grade, keeping the historical THC-shaped effect curve. */
    private static float effectiveThc(CannabisQuality.Grade grade) {
        return switch (grade) {
            case STANDARD -> 14.0F;
            case SELECTED -> 18.0F;
            case SUPERIOR -> 22.0F;
            case ELITE -> 27.0F;
            case EXCEPTIONAL -> 32.0F;
        };
    }

    private static String potencyClass(CannabisQuality.Grade grade) {
        return switch (grade) {
            case STANDARD -> "Mild potency";
            case SELECTED -> "Moderate potency";
            case SUPERIOR -> "Strong potency";
            case ELITE -> "Very strong potency";
            case EXCEPTIONAL -> "Exceptional potency";
        };
    }

    /** Cultivar name for this stack: the compact product identity, or the legacy genetics fallback. */
    private static String cultivarDisplay(ItemStack stack, CannabisCatalog catalogue) {
        CannabisProductData product = stack.get(InitDataComponents.CANNABIS_PRODUCT.get());
        if (product != null) return product.displayName(catalogue);
        return CannabisStacks.genetics(stack, catalogue).displayName(catalogue);
    }
}

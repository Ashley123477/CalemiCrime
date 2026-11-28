package com.tm.calemicrime.event;

import com.tm.calemicrime.init.InitItems;
import com.tm.calemicrime.item.drug.IItemDrug;
import com.tm.calemicrime.item.drug.DrugUseContext;
import com.tm.calemicrime.main.CCReference;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.item.Item;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = CCReference.MOD_ID, value = Dist.CLIENT)
public class ItemTooltipEvents {

    @SubscribeEvent
    @OnlyIn(Dist.CLIENT)
    public static void onInformationEvent(ItemTooltipEvent event) {

        Item item = event.getItemStack().getItem();

        if (item instanceof IItemDrug drug) {
            java.util.List<MobEffectInstance> effects = drug.getEffects(DrugUseContext.preview(event.getItemStack()));
            if (effects.size() > 1) {

                event.getToolTip().add(Component.literal(ChatFormatting.GRAY + "When consumed:"));

                for (int i = 1; i < effects.size(); i++){

                    MobEffectInstance effectInstance = effects.get(i);

                    MutableComponent mutablecomponent = Component.translatable(effectInstance.getDescriptionId());
                    MobEffect mobeffect = effectInstance.getEffect().value();
                    if (effectInstance.getAmplifier() > 0) {
                        mutablecomponent = Component.translatable("potion.withAmplifier", mutablecomponent, Component.translatable("potion.potency." + effectInstance.getAmplifier()));
                    }

                    if (effectInstance.getDuration() > 20) {
                        mutablecomponent = Component.translatable("potion.withDuration", mutablecomponent, MobEffectUtil.formatDuration(effectInstance, 1, 20));
                    }

                    event.getToolTip().add(mutablecomponent.withStyle(mobeffect.getCategory().getTooltipFormatting()));
                }
            }
        }

        if (item == InitItems.CANNABIS_LEAF.get()) {
            event.getToolTip().add(Component.literal(ChatFormatting.GRAY + "Obtained by harvesting " + highlight("Cannabis Plant")));
            event.getToolTip().add(Component.literal(ChatFormatting.GRAY + "Hold "  + highlight("Shears") + " & Use on " + highlight("Cannabis Plant")));
        }

        else if (item == InitItems.COCA_LEAF.get()) {
            event.getToolTip().add(Component.literal(ChatFormatting.GRAY + "Obtained by harvesting " + highlight("Coca Plant")));
            event.getToolTip().add(Component.literal(ChatFormatting.GRAY + "Hold " + highlight("Shears") + " & Use on " + highlight("Coca Plant")));
        }

        else if (item == InitItems.CRACKED_TANIUN.get()) {
            event.getToolTip().add(Component.literal(ChatFormatting.GRAY + "Obtained by cracking " + highlight("Taniun Soaked Seeds") +" in " + highlight("Lava")));
            event.getToolTip().add(Component.literal(ChatFormatting.GRAY + "Hold " + highlight("Taniun Soaked Seeds") + " & Hold Use on " + highlight("Lava")));
        }

    }

    private static String highlight(String value) {
        return ChatFormatting.YELLOW + value + ChatFormatting.GRAY;
    }
}

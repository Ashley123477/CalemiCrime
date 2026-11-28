package com.tm.calemicrime.event;

import com.tm.calemicrime.api.helper.LogHelper;
import com.tm.calemicrime.init.InitFluids;
import com.tm.calemicrime.item.ItemToxic;
import com.tm.calemicrime.main.CCReference;
import com.tm.calemicrime.main.CalemiCrime;
import com.tm.calemicrime.util.HazardHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;

public class ToxicItemEvents {

    @SubscribeEvent
    public void onToxicLore(ItemTooltipEvent event) {

        if (isToxicItem(event.getItemStack())) {
            event.getToolTip().add(Component.literal(ChatFormatting.GREEN + "TOXIC"));
            event.getToolTip().add(Component.literal(ChatFormatting.DARK_GRAY + "" + ChatFormatting.ITALIC + "Holding this item without full set of Hazmat gear will poison you!"));
        }
    }

    private boolean isToxicItem(ItemStack stack) {

        if (stack.getItem() instanceof ItemToxic) {
            return true;
        }

        return FluidUtil.getFluidContained(stack)
                .map(fluid -> fluid.getFluid() == InitFluids.METHYLAMINE.get() || fluid.getFluid() == InitFluids.ERGOTAMINE.get())
                .orElse(false);
    }

    @SubscribeEvent
    public void onPlayerHoldingToxicItem(EntityTickEvent.Post event) {

        if (!(event.getEntity() instanceof Player player)) {
            return;
        }

        if (player.level().getGameTime() % 20 == 0) {


            for (int slot = 0; slot < 41; slot++) {

                ItemStack stack = player.getInventory().getItem(slot);

                float protection = HazardHelper.getHazardProtection(player);

                if (isToxicItem(stack) && protection < 1) {

                    player.hurt(CalemiCrime.damageSource(player.level(), CalemiCrime.RADIATION), 1 - protection);
                    return;
                }
            }
        }
    }
}

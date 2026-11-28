package com.tm.calemicrime.event;

import com.tm.calemicrime.api.helper.LogHelper;
import com.tm.calemicrime.effect.DrugHighEffect;
import com.tm.calemicrime.item.drug.DrugUseContext;
import com.tm.calemicrime.item.drug.DruggedContents;
import com.tm.calemicrime.item.drug.IItemDrug;
import com.tm.calemicrime.main.CCReference;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.bus.api.SubscribeEvent;

public class DrugEvents {

    @SubscribeEvent
    public void onDruggedFoodConsumed(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide()) return;
        ItemStack productStack = event.getItem();
        int additiveDuration = DruggedContents.foodAdditiveDuration(productStack);
        DruggedContents.read(productStack).resultOrPartial(error ->
                LogHelper.log(CCReference.MOD_NAME, "Ignoring malformed drugged food: " + error))
                .flatMap(optional -> optional)
                .ifPresent(contents -> contents.doses().forEach(dose -> {
                    ItemStack sourceStack = dose.sourceStack();
                    if (sourceStack.getItem() instanceof IItemDrug drug) {
                        drug.onConsumed(DrugUseContext.food(sourceStack, productStack, player,
                                dose.quantity(), additiveDuration));
                    }
                }));
    }

    @SubscribeEvent
    public void onEffectExpire(MobEffectEvent.Expired event) {
        if (event.getEntity().level().isClientSide()) return;
        if (event.getEffectInstance() == null) {
            return;
        }

        LogHelper.log(CCReference.MOD_NAME, "EXPIRE");

        if (event.getEffectInstance().getEffect().value() instanceof DrugHighEffect highEffect && event.getEntity() instanceof Player player) {
            highEffect.item().onExpired(player);
        }
    }

    @SubscribeEvent
    public void onEffectRemoved(MobEffectEvent.Remove event) {
        if (event.getEntity().level().isClientSide()) return;
        if (event.getEffectInstance() == null) {
            return;
        }

        LogHelper.log(CCReference.MOD_NAME, "REMOVE");

        if (event.getEffectInstance().getEffect().value() instanceof DrugHighEffect highEffect && event.getEntity() instanceof Player player) {
            highEffect.item().onExpired(player);
        }
    }
}

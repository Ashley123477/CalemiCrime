package com.tm.calemicrime.mixin;

import com.simibubi.create.content.kinetics.crusher.CrushingWheelControllerBlockEntity;
import com.simibubi.create.content.processing.recipe.ProcessingInventory;
import com.tm.calemicrime.cannabis.CannabisProductData;
import com.tm.calemicrime.cannabis.CannabisStacks;
import com.tm.calemicrime.init.InitDataComponents;
import com.tm.calemicrime.init.InitItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Preserve the actual input identity after Create rolls its crushing outputs. */
@Mixin(CrushingWheelControllerBlockEntity.class)
public abstract class CannabisCrushingMixin {
    @Shadow public ProcessingInventory inventory;
    @Unique private CannabisProductData calemicrime$crushedProduct;
    @Inject(method="applyRecipe",at=@At("HEAD"),remap=false)
    private void calemicrime$capture(CallbackInfo ci) {
        var input=inventory.getStackInSlot(0);
        calemicrime$crushedProduct=input.is(InitItems.KUSH.get())?CannabisStacks.commercialData(input):null;
    }
    @Inject(method="applyRecipe",at=@At("RETURN"),remap=false)
    private void calemicrime$transfer(CallbackInfo ci) {
        if(calemicrime$crushedProduct==null)return;
        for(int slot=0;slot<inventory.getSlots();slot++) {
            var output=inventory.getStackInSlot(slot);
            if(BuiltInRegistries.ITEM.getKey(output.getItem()).equals(ResourceLocation.parse("crimeadditions:ground_up_kush")))
                output.set(InitDataComponents.CANNABIS_PRODUCT.get(),calemicrime$crushedProduct);
        }
        calemicrime$crushedProduct=null;
    }
}

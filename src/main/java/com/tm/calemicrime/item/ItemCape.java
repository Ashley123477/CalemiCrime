package com.tm.calemicrime.item;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import com.tm.calemicrime.api.helper.ItemStackData;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.capability.ICurioItem;

public class ItemCape extends Item implements ICurioItem {

    public ItemCape() {
        super(new Properties().stacksTo(1));
    }

    @Override
    public Component getName(ItemStack stack) {
        int patternID = ItemStackData.get(stack).getInt("Pattern");
        return Component.translatable("item.calemicrime.cape." + patternID);
    }


    @Override
    public boolean canEquipFromUse(SlotContext slotContext, ItemStack stack) {
        return true;
    }
}

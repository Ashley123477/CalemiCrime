package com.tm.calemicrime.item;

import net.minecraft.core.Holder;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;

/**
 * CalemiCrime's native hazmat armor. Radiation protection is granted per worn
 * piece by {@code HazardHelper}, with a complete set providing full protection.
 */
public class ItemHazmatArmor extends ArmorItem {

    public ItemHazmatArmor(Holder<ArmorMaterial> material, Type type, Properties properties) {
        super(material, type, properties);
    }
}

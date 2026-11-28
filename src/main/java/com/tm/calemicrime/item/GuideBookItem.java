package com.tm.calemicrime.item;

import net.minecraft.world.item.Item;

/**
 * The CalemiCrime guide book. Deliberately free of any client references:
 * the dedicated server loads this class during item registration, and client
 * screen classes must not be resolved on that path. Opening the screen is
 * handled client-side by {@code GuideBookClientEvents}.
 */
public class GuideBookItem extends Item {

    public GuideBookItem() {
        super(new Properties().stacksTo(1));
    }
}

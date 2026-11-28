package com.tm.calemicrime.effect;

import com.tm.calemicrime.item.drug.IItemDrug;
import com.tm.calemicrime.item.drug.ItemDrug;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

import java.util.function.Supplier;

public class DrugHighEffect extends MobEffect {

    private final Supplier<? extends IItemDrug> item;
    public String shaderName;

    public DrugHighEffect(Supplier<? extends IItemDrug> item, String shaderName) {
        super(MobEffectCategory.NEUTRAL, 0);
        this.item = item;
        this.shaderName = shaderName;
    }

    public IItemDrug item() {
        return item.get();
    }
}

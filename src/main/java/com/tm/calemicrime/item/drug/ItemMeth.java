package com.tm.calemicrime.item.drug;

import com.tm.calemicrime.init.InitMobEffects;
import com.tm.calemicrime.main.CCConfig;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;

public class ItemMeth extends ItemDrug {

    @Override
    public int getDuration() {
        return DrugTiming.secondsToTicks(CCConfig.drugs.methEffectDuration.get());
    }

    @Override
    public List<MobEffectInstance> getEffects(DrugUseContext context) {
        List<MobEffectInstance> effects = new ArrayList<>();
        effects.add(new MobEffectInstance(InitMobEffects.METH_HIGH, DrugTiming.addTicks(getDuration(), context.additiveDuration())));
        effects.add(new MobEffectInstance(MobEffects.DIG_SPEED, DrugTiming.addTicks(getDuration(), context.additiveDuration()), 2));
        effects.add(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, DrugTiming.addTicks(getDuration(), context.additiveDuration()), 2));
        return effects;
    }

    @Override
    public void onExpired(Player player) {}
}

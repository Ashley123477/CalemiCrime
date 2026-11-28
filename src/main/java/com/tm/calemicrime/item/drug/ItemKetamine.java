package com.tm.calemicrime.item.drug;

import com.tm.calemicrime.init.InitMobEffects;
import com.tm.calemicrime.main.CCConfig;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;

public class ItemKetamine extends ItemDrug {

    @Override
    public int getDuration() {
        return DrugTiming.secondsToTicks(CCConfig.drugs.ketamineEffectDuration.get());
    }

    @Override
    public List<MobEffectInstance> getEffects(DrugUseContext context) {
        List<MobEffectInstance> effects = new ArrayList<>();
        effects.add(new MobEffectInstance(InitMobEffects.KETAMINE_HIGH, DrugTiming.addTicks(getDuration(), context.additiveDuration())));
        effects.add(new MobEffectInstance(MobEffects.NIGHT_VISION, DrugTiming.addTicks(getDuration(), context.additiveDuration())));
        return effects;
    }

    @Override
    public void onExpired(Player player) {}
}

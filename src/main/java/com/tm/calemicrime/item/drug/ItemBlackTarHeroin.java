package com.tm.calemicrime.item.drug;

import com.tm.calemicrime.init.InitMobEffects;
import com.tm.calemicrime.main.CCConfig;
import com.tm.calemicrime.main.CalemiCrime;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;

public class ItemBlackTarHeroin extends ItemDrug {

    @Override
    public int getDuration() {
        return DrugTiming.secondsToTicks(CCConfig.drugs.blackTarHeroinEffectDuration.get());
    }

    @Override
    public List<MobEffectInstance> getEffects(DrugUseContext context) {
        List<MobEffectInstance> effects = new ArrayList<>();
        effects.add(new MobEffectInstance(InitMobEffects.BLACK_TAR_HEROIN_HIGH, DrugTiming.addTicks(getDuration(), context.additiveDuration())));
        effects.add(new MobEffectInstance(MobEffects.DAMAGE_BOOST, DrugTiming.addTicks(getDuration(), context.additiveDuration()), 1));
        effects.add(new MobEffectInstance(MobEffects.HEALTH_BOOST, DrugTiming.addTicks(getDuration(), context.additiveDuration()), 1));
        return effects;
    }

    @Override
    public void onExpired(Player player) {
        player.hurt(CalemiCrime.damageSource(player.level(), CalemiCrime.BLACK_TAR_EXPIRE), Integer.MAX_VALUE);
    }
}

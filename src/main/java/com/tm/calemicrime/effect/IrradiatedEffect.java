package com.tm.calemicrime.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;

public class IrradiatedEffect extends MobEffect {

    public IrradiatedEffect() {
        super(MobEffectCategory.HARMFUL, 0xFFE600);
    }

    @Override
    public boolean applyEffectTick(LivingEntity entity, int amplifier) {
        return true;
    }
}

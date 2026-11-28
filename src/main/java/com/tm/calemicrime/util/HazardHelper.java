package com.tm.calemicrime.util;

import com.tm.calemicrime.api.helper.SoundHelper;
import com.tm.calemicrime.init.InitMobEffects;
import com.tm.calemicrime.init.InitSounds;
import com.tm.calemicrime.item.ItemHazmatArmor;
import com.tm.calemicrime.main.CCConfig;
import com.tm.calemicrime.main.CalemiCrime;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public class HazardHelper {

    public static float getHazardProtection(Player player) {

        float protection = 0;

        for (int i = 0; i < 4; i++) {

            if (player.getInventory().getArmor(i).getItem() instanceof ItemHazmatArmor) {
                protection += 0.25F;
            }
        }

        return protection;
    }

    public static void attemptRadiationDamage(Player player, float radiationStrength) {
        if (player.level().isClientSide() || !Float.isFinite(radiationStrength) || radiationStrength <= 0) return;
        float protection = getHazardProtection(player);

        if (protection < 1) {
            player.hurt(CalemiCrime.damageSource(player.level(), CalemiCrime.RADIATION), radiationStrength - (radiationStrength * protection));

            // Apply the Irradiated effect if the player doesn't have full protection
            player.addEffect(new MobEffectInstance(InitMobEffects.IRRADIATED, 20 * 3));
        }

        for (int i = 0; i < 4; i++) {

            int damageChance = Math.max(1, CCConfig.server.hazmatSuitRadiationDamageChance.get());
            int rand = player.level().getRandom().nextInt(damageChance);

            if (rand <= radiationStrength * 10) {

                ItemStack stack = player.getInventory().getArmor(i);

                if (stack.getItem() instanceof ItemHazmatArmor) {

                    EquipmentSlot slot = switch (i) {
                        case 0 -> EquipmentSlot.FEET;
                        case 1 -> EquipmentSlot.LEGS;
                        case 2 -> EquipmentSlot.CHEST;
                        default -> EquipmentSlot.HEAD;
                    };
                    stack.hurtAndBreak(1, player, slot);
                }
            }
        }
    }

    public static void playGeigerSound(Player player, float radiationStrength) {
        if (player.level().isClientSide() || !Float.isFinite(radiationStrength) || radiationStrength <= 0) return;

        SoundEvent sound = InitSounds.GEIGER_LOW.get();

        if (radiationStrength > 1.5F) {
            sound = InitSounds.GEIGER_MEDIUM.get();
        }

        if (radiationStrength > 2.5F) {
            sound = InitSounds.GEIGER_HIGH.get();
        }

        SoundHelper.playAtPlayer(player, sound, 0.5F, 1);
    }
}

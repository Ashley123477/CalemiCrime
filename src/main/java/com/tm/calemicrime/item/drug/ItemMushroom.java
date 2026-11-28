package com.tm.calemicrime.item.drug;

import com.tm.calemicrime.block.base.BlockItemBase;
import com.tm.calemicrime.init.InitItems;
import com.tm.calemicrime.init.InitMobEffects;
import com.tm.calemicrime.main.CCConfig;
import com.tm.calemicrime.main.CalemiCrime;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

public class ItemMushroom extends BlockItemBase implements IItemDrug {

    public ItemMushroom() {
        super(InitItems.PSILOCYBIN_MUSHROOM.get());
    }

    @Override
    public int getDuration() {
        return DrugTiming.secondsToTicks(CCConfig.drugs.mushroomEffectDuration.get());
    }

    @Override
    public List<MobEffectInstance> getEffects(DrugUseContext context) {
        List<MobEffectInstance> effects = new ArrayList<>();
        int trip = 0;
        if (context.isAuthoritative()) {
            trip = context.consumer().getRandom().nextDouble() < CCConfig.drugs.mushroomBadTripChance.get() ? 1 : 0;
        }
        effects.add(new MobEffectInstance(InitMobEffects.MUSHROOM_HIGH, DrugTiming.addTicks(getDuration(), context.additiveDuration()), trip));
        effects.add(new MobEffectInstance(MobEffects.DAMAGE_BOOST, DrugTiming.addTicks(getDuration(), context.additiveDuration())));
        return effects;
    }

    @Override
    public void onConsumed(DrugUseContext context) {
        if (!context.isAuthoritative()) return;
        if (context.sourceStack().getItem() != this) throw new IllegalArgumentException("Mushroom source mismatch");
        // Replace the old high: vanilla otherwise keeps a previous bad trip's higher amplifier.
        context.consumer().removeEffect(InitMobEffects.MUSHROOM_HIGH);
        IItemDrug.super.onConsumed(context);
        if (context.consumer() instanceof net.minecraft.server.level.ServerPlayer player) {
            com.tm.calemicrime.hallucination.KnownPlayers.sendTo(player);
        }
    }

    @Override
    public void onExpired(Player player) {}

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity livingEntity) {
        if (!level.isClientSide() && livingEntity instanceof Player player) {
            onConsumed(DrugUseContext.direct(stack, player));
            player.getCooldowns().addCooldown(this, Math.max(0, getDuration() - (10 * 20)));
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
        }
        return stack;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return DrugTiming.secondsToTicks(CCConfig.drugs.timeToConsumeDrug.get());
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.EAT;
    }
}

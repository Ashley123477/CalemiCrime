package com.tm.calemicrime.item;

import com.tm.calemicrime.api.helper.ItemStackData;
import com.tm.calemicrime.loot.LootRewardSessions;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

import java.util.List;

public class ItemLootBox extends Item {

    public ItemLootBox() {
        super(new Properties());
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltipList, TooltipFlag advanced) {

        String texture = ItemStackData.get(stack).getString("Pool");

        if (texture.equals("")) {
            texture = "generic";
        }

        tooltipList.add(Component.literal(ChatFormatting.GOLD + "Pool: " + ChatFormatting.YELLOW + texture.toUpperCase()));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {

        if (hand == InteractionHand.MAIN_HAND) {
            player.startUsingItem(hand);
            return InteractionResultHolder.success(player.getItemInHand(hand));
        }

        return InteractionResultHolder.pass(player.getItemInHand(hand));
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity livingEntity) {

        if (!level.isClientSide() && livingEntity instanceof ServerPlayer player) {
            String pool = ItemStackData.get(stack).getString("Pool");
            if (pool.equals("")) {
                pool = "generic";
            }

            if (LootRewardSessions.begin(player, pool)) {
                stack.shrink(1);
            }
        }

        return stack;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 20 * 2;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack pStack) {
        return UseAnim.BOW;
    }
}

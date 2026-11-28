package com.tm.calemicrime.item;

import com.tm.calemicrime.cannabis.knowledge.CannabisAdminGuide;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import java.util.List;

/** Possessing the item is not authorization: every open checks the current server permission. */
public final class AdminCannabisFieldGuideItem extends Item {
    public AdminCannabisFieldGuideItem(){super(new Properties().stacksTo(1).rarity(Rarity.EPIC));}
    @Override public boolean isFoil(ItemStack stack){return true;}
    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> tooltip,TooltipFlag flag){
        tooltip.add(Component.translatable("item.calemicrime.admin_cannabis_field_guide.reference").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.calemicrime.admin_cannabis_field_guide.permission").withStyle(ChatFormatting.DARK_PURPLE));
    }
    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand){
        var stack=player.getItemInHand(hand);
        if(player instanceof ServerPlayer reader && !CannabisAdminGuide.open(reader)){
            reader.displayClientMessage(Component.translatable("item.calemicrime.admin_cannabis_field_guide.denied"),true);
            return InteractionResultHolder.fail(stack);
        }
        return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
    }
}

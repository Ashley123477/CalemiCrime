package com.tm.calemicrime.item;

import com.tm.calemicrime.cannabis.knowledge.CannabisKnowledge;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerPlayer;

/** The item holds no progress; the server opens the current reader's notebook. */
public final class CannabisFieldGuideItem extends Item {
    public CannabisFieldGuideItem(){super(new Properties().stacksTo(1));}
    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand){
        if(player instanceof ServerPlayer reader){com.tm.calemicrime.event.CannabisKnowledgeEvents.scanSeeds(reader);CannabisKnowledge.get(reader.server).sync(reader,true);}
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand),level.isClientSide);
    }
}

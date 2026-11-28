package com.tm.calemicrime.event;

import com.tm.calemicrime.cannabis.*;
import com.tm.calemicrime.cannabis.knowledge.CannabisKnowledge;
import com.tm.calemicrime.init.InitItems;
import com.tm.calemicrime.main.CCReference;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid=CCReference.MOD_ID)
public final class CannabisKnowledgeEvents {
    public static boolean scanSeeds(ServerPlayer player){
        if(player instanceof FakePlayer)return false;boolean changed=false;
        for(var stack:player.getInventory().items)changed|=observe(player,stack);
        changed|=observe(player,player.getOffhandItem());changed|=observe(player,player.containerMenu.getCarried());
        return changed;
    }
    private static boolean observe(ServerPlayer player,ItemStack stack){
        if(stack.isEmpty()||!stack.is(InitItems.CANNABIS_SEEDS.get()))return false;
        var identity=CannabisStacks.resolveGenetics(stack,CannabisCatalog.server());
        if(identity.status()==CannabisGeneticsResolution.Status.UNKNOWN || !identity.genetics().hasRecognizedIdentity())return false;
        return CannabisKnowledge.get(player.server).acquire(player.getUUID(),identity.genetics().strainId());
    }
    @SubscribeEvent public static void tick(PlayerTickEvent.Post event){if(event.getEntity() instanceof ServerPlayer p && p.tickCount%20==0 && scanSeeds(p))CannabisKnowledge.get(p.server).sync(p,false);}
    @SubscribeEvent public static void pickup(net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent.Post event){if(event.getPlayer() instanceof ServerPlayer p && !(p instanceof FakePlayer) && event.getOriginalStack().getCount()>event.getCurrentStack().getCount() && observe(p,event.getOriginalStack()))CannabisKnowledge.get(p.server).sync(p,false);}
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event){if(event.getEntity() instanceof ServerPlayer p && !(p instanceof FakePlayer)){scanSeeds(p);CannabisKnowledge.get(p.server).sync(p,false);}}
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent event){if(event.getEntity() instanceof ServerPlayer p && !(p instanceof FakePlayer))CannabisKnowledge.get(p.server).sync(p,false);}
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void reload(OnDatapackSyncEvent event){event.getRelevantPlayers().filter(p->!(p instanceof FakePlayer)).forEach(p->{scanSeeds(p);CannabisKnowledge.get(p.server).sync(p,false);});}
}

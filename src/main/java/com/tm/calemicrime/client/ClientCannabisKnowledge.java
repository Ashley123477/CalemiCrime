package com.tm.calemicrime.client;

import com.tm.calemicrime.cannabis.*;
import com.tm.calemicrime.cannabis.knowledge.*;
import com.tm.calemicrime.packet.PacketCannabisKnowledge;
import com.tm.calemicrime.main.CCReference;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import java.util.UUID;

/** Fail closed across disconnects, reader changes and catalogue synchronization. */
@EventBusSubscriber(modid=CCReference.MOD_ID,value=Dist.CLIENT)
public final class ClientCannabisKnowledge {
    private static UUID viewer;
    private static PacketCannabisKnowledge snapshot;
    public static boolean ready(){return snapshot!=null && viewer!=null && viewer.equals(snapshot.player()) && snapshot.fingerprint().equals(CannabisCatalog.client().fingerprint());}
    public static CannabisKnowledgeView view(){return ready()?snapshot.view():CannabisKnowledgeView.EMPTY;}
    public static int stepSeconds(){return ready()?snapshot.stepSeconds():60;}
    public static void begin(UUID player){clear();viewer=player;}
    public static void clear(){viewer=null;snapshot=null;CannabisKnowledgePresentation.install(CannabisKnowledgeView.EMPTY);NeoForge.EVENT_BUS.post(new CannabisKnowledgeClientChangedEvent());}
    public static void install(PacketCannabisKnowledge value){
        if(viewer==null || !viewer.equals(value.player()))return;
        if(snapshot!=null && snapshot.scope().equals(value.scope()) && value.revision()<snapshot.revision())return;
        snapshot=value;CannabisKnowledgePresentation.install(view());NeoForge.EVENT_BUS.post(new CannabisKnowledgeClientChangedEvent());
        if(value.open())net.minecraft.client.Minecraft.getInstance().setScreen(new com.tm.calemicrime.client.screen.CannabisFieldGuideScreen());
    }
    public static boolean activeConnection(net.minecraft.network.Connection connection){var listener=net.minecraft.client.Minecraft.getInstance().getConnection();return listener!=null&&listener.getConnection()==connection;}
    public static void installFrom(PacketCannabisKnowledge value,net.minecraft.network.Connection connection){if(activeConnection(connection))install(value);}
    public static void openAdminFrom(com.tm.calemicrime.packet.PacketCannabisAdminGuide value,net.minecraft.network.Connection connection){
        if(activeConnection(connection) && value.player().equals(viewer))
            net.minecraft.client.Minecraft.getInstance().setScreen(new com.tm.calemicrime.client.screen.CannabisFieldGuideScreen(value));
    }
    @SubscribeEvent public static void login(ClientPlayerNetworkEvent.LoggingIn event){begin(event.getPlayer().getUUID());}
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event){clear();}
    @SubscribeEvent public static void catalogChanged(CannabisCatalogClientChangedEvent event){CannabisKnowledgePresentation.install(view());NeoForge.EVENT_BUS.post(new CannabisKnowledgeClientChangedEvent());}
}

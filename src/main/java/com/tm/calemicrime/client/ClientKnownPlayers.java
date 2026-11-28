package com.tm.calemicrime.client;
import com.tm.calemicrime.hallucination.KnownPlayer;
import com.tm.calemicrime.main.CCReference;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import java.util.List;
@EventBusSubscriber(modid=CCReference.MOD_ID,value=Dist.CLIENT)
public final class ClientKnownPlayers {
    private static List<KnownPlayer> players=List.of();
    public static void install(List<KnownPlayer> snapshot) { players=List.copyOf(snapshot); }
    public static List<KnownPlayer> profiles() { return players; }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { players=List.of(); }
}

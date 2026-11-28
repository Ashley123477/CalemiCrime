package com.tm.calemicrime.event;

import com.tm.calemicrime.guide.GuideBookData;
import com.tm.calemicrime.packet.CCPacketHandler;
import com.tm.calemicrime.packet.PacketGuideBookSync;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;

/** OnDatapackSync covers both initial play connection and completed server data reloads. */
public final class GuideBookSyncEvents {
    @SubscribeEvent
    public void sync(OnDatapackSyncEvent event) {
        PacketGuideBookSync packet = new PacketGuideBookSync(GuideBookData.book());
        event.getRelevantPlayers().forEach(player -> CCPacketHandler.INSTANCE.sendTo(packet, player, null));
    }
}

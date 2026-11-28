package com.tm.calemicrime.cannabis.knowledge;

import com.tm.calemicrime.cannabis.*;
import com.tm.calemicrime.main.CCConfig;
import com.tm.calemicrime.packet.*;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayer;
import java.util.*;

/** An operator reference generated from the catalogue, never from a player's saved ledger. */
public final class CannabisAdminGuide {
    private CannabisAdminGuide() {}

    public static Optional<PacketCannabisAdminGuide> snapshot(ServerPlayer reader) {
        if(reader instanceof FakePlayer || !reader.createCommandSourceStack().hasPermission(2))return Optional.empty();
        var catalog=CannabisCatalog.server();var ids=new LinkedHashSet<String>();
        catalog.strains().forEach(strain->ids.add(strain.id()));
        var routes=new LinkedHashMap<String,Float>();
        catalog.mutations().forEach(route->routes.put(CannabisAttempt.routeKey(route.parentA(),route.parentB(),route.result()),route.chance()));
        var view=new CannabisKnowledgeView(ids,ids,routes,List.of(),Set.of(),List.of());
        return Optional.of(new PacketCannabisAdminGuide(reader.getUUID(),catalog.fingerprint(),CCConfig.cannabis.growthStepSeconds.get(),view));
    }

    public static boolean open(ServerPlayer reader) {
        var snapshot=snapshot(reader);
        if(snapshot.isEmpty())return false;
        CCPacketHandler.INSTANCE.sendTo(snapshot.get(),reader,null);
        return true;
    }
}

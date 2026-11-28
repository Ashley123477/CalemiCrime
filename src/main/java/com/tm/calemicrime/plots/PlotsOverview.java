package com.tm.calemicrime.plots;

import com.ashley.cplots.persistence.PersistentPlots;
import com.ashley.cplots.api.util.helper.RegionTeamHelper;
import com.ashley.cplots.file.PlotsFile;
import com.tm.calemicrime.packet.*;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import java.util.*;

/** CalemiCrime presentation over CPlots' persistent ledger; never loads chunks or changes rentals. */
@EventBusSubscriber(modid="calemicrime")
public final class PlotsOverview {
    public record Row(String name,String type,String dimension,int x,int y,int z,String tenant,long remaining,long cost,float hours,int state,boolean mine) {}
    public record Count(String type,int total,int rented,int available) {}
    private record Session(UUID id,long updated) {}
    private static final Map<UUID,Session> SESSIONS=new HashMap<>();
    private PlotsOverview() {}
    public static boolean touchSession(ServerPlayer player, UUID id) {
        var session = SESSIONS.get(player.getUUID());
        long now = System.nanoTime();
        if (session == null || !session.id().equals(id) || now - session.updated() > 300_000_000_000L) return false;
        SESSIONS.put(player.getUUID(), new Session(id, now));
        return true;
    }
    public static void open(ServerPlayer player) {
        if(!RequestLimits.PLOTS.allow(player.getUUID()))return;
        UUID id=UUID.randomUUID();SESSIONS.put(player.getUUID(),new Session(id,System.nanoTime()));
        send(player,id,0,PlotsQuery.INITIAL,true);
    }
    public static void request(ServerPlayer player,UUID id,int revision,PlotsQuery query,boolean close) {
        var session=SESSIONS.get(player.getUUID());long now=System.nanoTime();
        if(session==null || !session.id().equals(id))return;
        if(close){SESSIONS.remove(player.getUUID());return;}
        if(now-session.updated()>300_000_000_000L){SESSIONS.remove(player.getUUID());return;}
        if(!RequestLimits.PLOTS.allow(player.getUUID()))return;
        SESSIONS.put(player.getUUID(),new Session(id,now));send(player,id,revision,query,false);
    }
    private static String bounded(String value){return value==null?"":value.substring(0,Math.min(128,value.length()));}
    private static void send(ServerPlayer player,UUID id,int revision,PlotsQuery query,boolean open) {
        var ledger=PersistentPlots.ledger();long now=PersistentPlots.now();
        var team=RegionTeamHelper.getTeam(player);UUID teamId=team==null?null:team.getId();
        List<Row> all=new ArrayList<>();
        for(var lease:ledger.leases.values()) {
            var resident=lease.tenant==null?null:RegionTeamHelper.getTeam(lease.tenant);
            boolean rented=resident!=null && lease.expires>now;
            boolean configured=(lease.fileKey.isEmpty() || PlotsFile.list.containsKey(lease.fileKey)) && !lease.type.isBlank();
            boolean available=!rented && configured && !ledger.paused;
            int state=rented?1:available?0:configured?2:3;
            boolean mine=rented && teamId!=null && teamId.equals(lease.tenant);
            String name=lease.fileKey.isBlank()?"Plot at "+lease.x+", "+lease.z:lease.fileKey;
            Row row=new Row(bounded(name),bounded(lease.type),bounded(lease.dimension),lease.x,lease.y,lease.z,
                    rented?bounded(resident.getName()):"",rented?Math.max(0,lease.expires-now):0,lease.cost,lease.hours,state,mine);
            all.add(row);
        }
        var result=PlotsBrowser.select(all,query,player.level().dimension().location().toString(),player.getX(),player.getZ());
        var visible=all.stream().filter(row -> PlotsBrowser.inScope(row,query)).toList();
        CCPacketHandler.INSTANCE.sendTo(new PacketPlotsOverview(id,player.getUUID(),open,ledger.paused,revision,query.withPage(result.page()),result.pages(),result.matched(),
                visible.size(),(int)visible.stream().filter(r->r.state()==1).count(),(int)visible.stream().filter(r->r.state()==0).count(),
                result.rows(),result.counts()),player,null);
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event){SESSIONS.remove(event.getEntity().getUUID());}
    @SubscribeEvent public static void stop(ServerStoppedEvent event){SESSIONS.clear();}
}

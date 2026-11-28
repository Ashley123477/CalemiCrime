package com.tm.calemicrime.packet;
import com.tm.calemicrime.plots.PlotsOverview.*;
import com.tm.calemicrime.plots.PlotsQuery;
import net.minecraft.network.FriendlyByteBuf;
import java.util.*;
import java.util.function.Supplier;
public record PacketPlotsOverview(UUID session,UUID reader,boolean open,boolean paused,int revision,PlotsQuery query,int pages,int matched,
                                  int total,int rented,int available,List<Row> rows,List<Count> counts) implements CrimePayload {
    public PacketPlotsOverview {rows=List.copyOf(rows);counts=List.copyOf(counts);if(revision<0 || pages<1 || query.page()>=pages || matched<0 || rows.size()>query.pageSize() || counts.size()>query.pageSize() || (query.tab()==3 ? !rows.isEmpty() : !counts.isEmpty()))throw new IllegalArgumentException("Invalid plots page");}
    public PacketPlotsOverview(FriendlyByteBuf b){this(b.readUUID(),b.readUUID(),b.readBoolean(),b.readBoolean(),b.readVarInt(),PacketPlotsRequest.readQuery(b),b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readVarInt(),readRows(b),readCounts(b));}
    private static List<Row> readRows(FriendlyByteBuf b){int n=b.readVarInt();if(n<0||n>PlotsQuery.MAX_ROWS)throw new IllegalArgumentException("Oversized plots page");var rows=new ArrayList<Row>();
        for(int i=0;i<n;i++)rows.add(new Row(b.readUtf(128),b.readUtf(128),b.readUtf(128),b.readInt(),b.readInt(),b.readInt(),b.readUtf(128),b.readLong(),b.readLong(),b.readFloat(),b.readVarInt(),b.readBoolean()));return rows;}
    private static List<Count> readCounts(FriendlyByteBuf b){int n=b.readVarInt();if(n<0||n>PlotsQuery.MAX_ROWS)throw new IllegalArgumentException("Oversized plots counts");var counts=new ArrayList<Count>();
        for(int i=0;i<n;i++)counts.add(new Count(b.readUtf(128),b.readVarInt(),b.readVarInt(),b.readVarInt()));return counts;}
    public void toBytes(FriendlyByteBuf b){b.writeUUID(session);b.writeUUID(reader);b.writeBoolean(open);b.writeBoolean(paused);b.writeVarInt(revision);PacketPlotsRequest.writeQuery(b,query);b.writeVarInt(pages);b.writeVarInt(matched);b.writeVarInt(total);b.writeVarInt(rented);b.writeVarInt(available);
        b.writeVarInt(rows.size());for(var r:rows){b.writeUtf(r.name(),128);b.writeUtf(r.type(),128);b.writeUtf(r.dimension(),128);b.writeInt(r.x());b.writeInt(r.y());b.writeInt(r.z());b.writeUtf(r.tenant(),128);b.writeLong(r.remaining());b.writeLong(r.cost());b.writeFloat(r.hours());b.writeVarInt(r.state());b.writeBoolean(r.mine());}
        b.writeVarInt(counts.size());for(var c:counts){b.writeUtf(c.type(),128);b.writeVarInt(c.total());b.writeVarInt(c.rented());b.writeVarInt(c.available());}}
    public void handle(Supplier<NetworkEvent.Context> supplier){var context=supplier.get();var connection=context.getConnection();context.enqueueWork(()->{
        if(net.neoforged.fml.loading.FMLEnvironment.dist==net.neoforged.api.distmarker.Dist.CLIENT)com.tm.calemicrime.client.screen.PlotsOverviewScreen.receive(this,connection);
    });}
    @Override public Type<? extends net.minecraft.network.protocol.common.custom.CustomPacketPayload> type(){return CCPacketHandler.typeFor(PacketPlotsOverview.class);}
}

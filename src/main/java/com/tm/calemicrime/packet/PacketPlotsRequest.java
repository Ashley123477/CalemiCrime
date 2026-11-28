package com.tm.calemicrime.packet;
import net.minecraft.network.FriendlyByteBuf;
import com.tm.calemicrime.plots.PlotsQuery;
import java.util.*;
import java.util.function.Supplier;
public record PacketPlotsRequest(UUID session,int revision,PlotsQuery query,boolean close) implements CrimePayload {
    public PacketPlotsRequest {Objects.requireNonNull(session);Objects.requireNonNull(query);if(revision<0)throw new IllegalArgumentException("Invalid plots revision");}
    public PacketPlotsRequest(FriendlyByteBuf b){this(b.readUUID(),b.readVarInt(),readQuery(b),b.readBoolean());}
    static PlotsQuery readQuery(FriendlyByteBuf b){return new PlotsQuery(b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readUtf(80),b.readUtf(128),b.readVarInt());}
    static void writeQuery(FriendlyByteBuf b,PlotsQuery q){b.writeVarInt(q.page());b.writeVarInt(q.pageSize());b.writeVarInt(q.tab());b.writeUtf(q.search(),80);b.writeUtf(q.type(),128);b.writeVarInt(q.sort());}
    public void toBytes(FriendlyByteBuf b){b.writeUUID(session);b.writeVarInt(revision);writeQuery(b,query);b.writeBoolean(close);}
    public void handle(Supplier<NetworkEvent.Context> supplier){var context=supplier.get();context.enqueueWork(()->{
        var player=context.getSender();if(player!=null)com.tm.calemicrime.plots.PlotsOverview.request(player,session,revision,query,close);
    });context.setPacketHandled(true);}
    @Override public Type<? extends net.minecraft.network.protocol.common.custom.CustomPacketPayload> type(){return CCPacketHandler.typeFor(PacketPlotsRequest.class);}
}

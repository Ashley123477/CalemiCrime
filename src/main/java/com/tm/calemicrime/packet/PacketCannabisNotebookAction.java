package com.tm.calemicrime.packet;

import com.tm.calemicrime.cannabis.knowledge.CannabisKnowledge;
import com.tm.calemicrime.init.InitItems;
import net.minecraft.network.FriendlyByteBuf;
import java.util.function.Supplier;

/** Only personal presentation preferences can be changed. No unlocks or target UUID. */
public record PacketCannabisNotebookAction(int action,String strain) implements CrimePayload {
    public PacketCannabisNotebookAction{if(action<0||action>1||strain==null||strain.length()>128)throw new IllegalArgumentException("Invalid notebook action");}
    public PacketCannabisNotebookAction(FriendlyByteBuf b){this(b.readVarInt(),b.readUtf(128));}
    public void toBytes(FriendlyByteBuf b){b.writeVarInt(action);b.writeUtf(strain,128);}
    public void handle(Supplier<NetworkEvent.Context> supplier){var context=supplier.get();context.enqueueWork(()->{
        var player=context.getSender();if(player==null || !RequestLimits.NOTEBOOK.allow(player.getUUID()))return;
        boolean hasBook=player.getInventory().items.stream().anyMatch(s->s.is(InitItems.CANNABIS_FIELD_GUIDE.get()))
                ||player.getOffhandItem().is(InitItems.CANNABIS_FIELD_GUIDE.get());
        if(!hasBook)return;var knowledge=CannabisKnowledge.get(player.server);
        boolean changed=action==0?knowledge.bookmark(player.getUUID(),strain):knowledge.compare(player.getUUID(),strain);
        if(changed)knowledge.sync(player,false);
    });context.setPacketHandled(true);}
    @Override public Type<? extends net.minecraft.network.protocol.common.custom.CustomPacketPayload> type(){return CCPacketHandler.typeFor(PacketCannabisNotebookAction.class);}
}

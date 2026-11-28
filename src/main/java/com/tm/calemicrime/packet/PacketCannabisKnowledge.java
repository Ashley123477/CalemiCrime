package com.tm.calemicrime.packet;

import com.tm.calemicrime.cannabis.knowledge.CannabisKnowledgeView;
import com.tm.calemicrime.client.ClientCannabisKnowledge;
import net.minecraft.network.FriendlyByteBuf;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import java.util.UUID;
import java.util.function.Supplier;

/** Server-to-reader only; there is deliberately no client progress-grant packet. */
public record PacketCannabisKnowledge(UUID scope,UUID player,long revision,String fingerprint,
        int stepSeconds,CannabisKnowledgeView view,boolean open) implements CrimePayload {
    public PacketCannabisKnowledge {
        if(scope==null||player==null||revision<0||!fingerprint.matches("[0-9a-f]{64}")||stepSeconds<1||stepSeconds>3600||view==null)
            throw new IllegalArgumentException("Invalid cannabis knowledge snapshot");
    }
    public PacketCannabisKnowledge(FriendlyByteBuf b){this(b.readUUID(),b.readUUID(),b.readVarLong(),b.readUtf(64),b.readVarInt(),CannabisKnowledgeView.load(java.util.Objects.requireNonNull(b.readNbt())),b.readBoolean());}
    public void toBytes(FriendlyByteBuf b){b.writeUUID(scope);b.writeUUID(player);b.writeVarLong(revision);b.writeUtf(fingerprint,64);b.writeVarInt(stepSeconds);b.writeNbt(view.save());b.writeBoolean(open);}
    public void handle(Supplier<NetworkEvent.Context> supplier){var context=supplier.get();var connection=context.getConnection();context.enqueueWork(()->{
        if(FMLEnvironment.dist==Dist.CLIENT)ClientCannabisKnowledge.installFrom(this,connection);
    });context.setPacketHandled(true);}
    @Override public Type<? extends net.minecraft.network.protocol.common.custom.CustomPacketPayload> type(){return CCPacketHandler.typeFor(PacketCannabisKnowledge.class);}
}

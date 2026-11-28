package com.tm.calemicrime.packet;

import com.tm.calemicrime.cannabis.knowledge.CannabisKnowledgeView;
import com.tm.calemicrime.client.ClientCannabisKnowledge;
import net.minecraft.network.FriendlyByteBuf;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import java.util.UUID;
import java.util.function.Supplier;

/** Separate from discovery sync: this snapshot must never install personal unlocks or stats. */
public record PacketCannabisAdminGuide(UUID player,String fingerprint,int stepSeconds,CannabisKnowledgeView view) implements CrimePayload {
    public PacketCannabisAdminGuide {
        if(player==null || fingerprint==null || !fingerprint.matches("[0-9a-f]{64}") || stepSeconds<1 || stepSeconds>3600 || view==null)
            throw new IllegalArgumentException("Invalid admin guide snapshot");
    }
    public PacketCannabisAdminGuide(FriendlyByteBuf buffer){this(buffer.readUUID(),buffer.readUtf(64),buffer.readVarInt(),CannabisKnowledgeView.load(java.util.Objects.requireNonNull(buffer.readNbt())));}
    public void toBytes(FriendlyByteBuf buffer){buffer.writeUUID(player);buffer.writeUtf(fingerprint,64);buffer.writeVarInt(stepSeconds);buffer.writeNbt(view.save());}
    public void handle(Supplier<NetworkEvent.Context> supplier){var context=supplier.get();var connection=context.getConnection();context.enqueueWork(()->{
        if(FMLEnvironment.dist==Dist.CLIENT)ClientCannabisKnowledge.openAdminFrom(this,connection);
    });context.setPacketHandled(true);}
    @Override public Type<? extends net.minecraft.network.protocol.common.custom.CustomPacketPayload> type(){return CCPacketHandler.typeFor(PacketCannabisAdminGuide.class);}
}

package com.tm.calemicrime.packet;

import com.tm.calemicrime.hallucination.KnownPlayer;
import com.tm.calemicrime.hallucination.KnownPlayers;
import com.tm.calemicrime.client.ClientKnownPlayers;
import net.minecraft.network.FriendlyByteBuf;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import io.netty.handler.codec.DecoderException;
import java.util.*;
import java.util.function.Supplier;

/** Bounded server-to-client snapshot, sent only to a player beginning or resuming a mushroom high. */
public final class PacketKnownPlayers implements CrimePayload {
    private final List<KnownPlayer> players;
    public PacketKnownPlayers(List<KnownPlayer> players) {
        if (players.size()>KnownPlayers.MAX_SNAPSHOT) throw new IllegalArgumentException("Too many hallucination profiles");
        this.players=List.copyOf(players);
    }
    public PacketKnownPlayers(FriendlyByteBuf buffer) {
        int count=buffer.readVarInt();
        if(count<0 || count>KnownPlayers.MAX_SNAPSHOT) throw new DecoderException("Invalid hallucination profile count");
        List<KnownPlayer> decoded=new ArrayList<>(count);
        try {
            for(int i=0;i<count;i++) decoded.add(new KnownPlayer(buffer.readUUID(),buffer.readUtf(16),
                buffer.readUtf(KnownPlayer.MAX_TEXTURE),buffer.readUtf(KnownPlayer.MAX_SIGNATURE)));
        } catch (IllegalArgumentException invalid) { throw new DecoderException("Invalid hallucination profile",invalid); }
        players=List.copyOf(decoded);
    }
    public List<KnownPlayer> players() { return players; }
    public void toBytes(FriendlyByteBuf buffer) {
        buffer.writeVarInt(players.size());
        for(KnownPlayer player:players) {buffer.writeUUID(player.id());buffer.writeUtf(player.name(),16);
            buffer.writeUtf(player.texture(),KnownPlayer.MAX_TEXTURE);buffer.writeUtf(player.signature(),KnownPlayer.MAX_SIGNATURE);}
    }
    public void handle(Supplier<NetworkEvent.Context> context) {
        context.get().enqueueWork(()-> { if(FMLEnvironment.dist==Dist.CLIENT) ClientKnownPlayers.install(players); });
        context.get().setPacketHandled(true);
    }
}

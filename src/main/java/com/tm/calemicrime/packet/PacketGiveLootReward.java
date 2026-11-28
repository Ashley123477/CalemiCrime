package com.tm.calemicrime.packet;

import com.tm.calemicrime.loot.LootRewardSessions;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;
import java.util.function.Supplier;

public class PacketGiveLootReward implements CrimePayload {

    private UUID sessionId;

    public PacketGiveLootReward() {}

    public PacketGiveLootReward(UUID sessionId) {
        this.sessionId = sessionId;
    }

    public PacketGiveLootReward(FriendlyByteBuf buf) {
        sessionId = buf.readUUID();
    }

    public void toBytes (FriendlyByteBuf buf) {
        buf.writeUUID(sessionId);
    }

    public void handle (Supplier<NetworkEvent.Context> ctx) {

        ctx.get().enqueueWork(() -> {

            ServerPlayer player = ctx.get().getSender();

            if (player != null) {
                LootRewardSessions.redeem(player, sessionId);
            }
        });

        ctx.get().setPacketHandled(true);
    }
}

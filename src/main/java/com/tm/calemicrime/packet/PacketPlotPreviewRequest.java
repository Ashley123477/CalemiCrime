package com.tm.calemicrime.packet;

import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;

public record PacketPlotPreviewRequest(UUID session, UUID request, String dimension, int x, int y, int z) implements CrimePayload {
    public PacketPlotPreviewRequest(FriendlyByteBuf b) { this(b.readUUID(), b.readUUID(), b.readUtf(128), b.readInt(), b.readInt(), b.readInt()); }
    public void toBytes(FriendlyByteBuf b) { b.writeUUID(session); b.writeUUID(request); b.writeUtf(dimension,128); b.writeInt(x); b.writeInt(y); b.writeInt(z); }
    public void handle(Supplier<NetworkEvent.Context> supplier) {
        var context = supplier.get();
        context.enqueueWork(() -> { if (context.getSender() != null) com.tm.calemicrime.plots.PlotPreviewService.request(context.getSender(), this); });
        context.setPacketHandled(true);
    }
    @Override public Type<? extends net.minecraft.network.protocol.common.custom.CustomPacketPayload> type() { return CCPacketHandler.typeFor(PacketPlotPreviewRequest.class); }
}

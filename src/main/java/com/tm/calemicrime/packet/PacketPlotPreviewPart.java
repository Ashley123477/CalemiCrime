package com.tm.calemicrime.packet;

import com.tm.calemicrime.plots.PlotPreviewCompression;
import java.util.*;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;

public record PacketPlotPreviewPart(UUID session,UUID request,int rawLength,int compressedLength,int index,byte[] data) implements CrimePayload {
    public PacketPlotPreviewPart {
        if(rawLength<1 || rawLength>PlotPreviewCompression.MAX_RAW || compressedLength<1 || compressedLength>PlotPreviewCompression.MAX_COMPRESSED
                || index<0 || (long)index*PlotPreviewCompression.PART_BYTES>=compressedLength
                || data.length!=Math.min(PlotPreviewCompression.PART_BYTES,compressedLength-index*PlotPreviewCompression.PART_BYTES))throw new IllegalArgumentException("Invalid preview part");
    }
    public PacketPlotPreviewPart(FriendlyByteBuf b) {this(b.readUUID(),b.readUUID(),b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readByteArray(PlotPreviewCompression.PART_BYTES));}
    public void toBytes(FriendlyByteBuf b) {b.writeUUID(session);b.writeUUID(request);b.writeVarInt(rawLength);b.writeVarInt(compressedLength);b.writeVarInt(index);b.writeByteArray(data);}
    public void handle(Supplier<NetworkEvent.Context> supplier) {
        var context=supplier.get();var connection=context.getConnection();
        context.enqueueWork(() -> {
            if(net.neoforged.fml.loading.FMLEnvironment.dist==net.neoforged.api.distmarker.Dist.CLIENT)
                com.tm.calemicrime.client.screen.PlotPreviewScreen.receivePart(this,connection);
        });
    }
    @Override public Type<? extends net.minecraft.network.protocol.common.custom.CustomPacketPayload> type(){return CCPacketHandler.typeFor(PacketPlotPreviewPart.class);}
}

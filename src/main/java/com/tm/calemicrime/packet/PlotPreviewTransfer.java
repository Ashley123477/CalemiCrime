package com.tm.calemicrime.packet;

import com.tm.calemicrime.plots.PlotPreviewCompression;
import io.netty.buffer.Unpooled;
import java.util.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

public final class PlotPreviewTransfer {
    private PlotPreviewTransfer() {}
    public static List<PacketPlotPreviewPart> encode(PacketPlotPreview packet) {
        var buffer=new FriendlyByteBuf(Unpooled.buffer());
        try {
            packet.toBytes(buffer);byte[] raw=new byte[buffer.readableBytes()];buffer.readBytes(raw);
            byte[] compressed=PlotPreviewCompression.compress(raw);List<PacketPlotPreviewPart> parts=new ArrayList<>();
            for(int offset=0;offset<compressed.length;offset+=PlotPreviewCompression.PART_BYTES)
                parts.add(new PacketPlotPreviewPart(packet.session(),packet.request(),raw.length,compressed.length,offset/PlotPreviewCompression.PART_BYTES,
                        Arrays.copyOfRange(compressed,offset,Math.min(compressed.length,offset+PlotPreviewCompression.PART_BYTES))));
            return parts;
        }finally{buffer.release();}
    }
    public static void send(PacketPlotPreview packet,ServerPlayer player) {for(var part:encode(packet))PacketDistributor.sendToPlayer(player,part);}

    public static final class Assembly {
        private final UUID session,request;
        private final int rawLength,compressedLength;
        private final byte[][] parts;
        private int received;
        public Assembly(PacketPlotPreviewPart first) {
            session=first.session();request=first.request();rawLength=first.rawLength();compressedLength=first.compressedLength();
            parts=new byte[(compressedLength+PlotPreviewCompression.PART_BYTES-1)/PlotPreviewCompression.PART_BYTES][];
        }
        public PacketPlotPreview accept(PacketPlotPreviewPart part) {
            if(!session.equals(part.session()) || !request.equals(part.request()) || rawLength!=part.rawLength() || compressedLength!=part.compressedLength())throw new IllegalArgumentException("Mismatched preview transfer");
            if(parts[part.index()]!=null) {
                if(!Arrays.equals(parts[part.index()],part.data()))throw new IllegalArgumentException("Conflicting preview part");return null;
            }
            parts[part.index()]=part.data();if(++received<parts.length)return null;
            byte[] compressed=new byte[compressedLength];int offset=0;for(byte[] bytes:parts){System.arraycopy(bytes,0,compressed,offset,bytes.length);offset+=bytes.length;}
            var buffer=new FriendlyByteBuf(Unpooled.wrappedBuffer(PlotPreviewCompression.inflate(compressed,rawLength)));
            try {
                var packet=new PacketPlotPreview(buffer);
                if(buffer.isReadable() || !packet.session().equals(session) || !packet.request().equals(request))throw new IllegalArgumentException("Invalid preview transfer identity");
                return packet;
            }finally{buffer.release();}
        }
    }
}

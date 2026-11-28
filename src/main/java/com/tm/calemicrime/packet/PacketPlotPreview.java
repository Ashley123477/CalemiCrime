package com.tm.calemicrime.packet;

import com.tm.calemicrime.plots.PlotPreview;
import com.tm.calemicrime.plots.PlotPreview.Box;
import java.util.*;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.nbt.CompoundTag;
import com.tm.calemicrime.plots.FramedAppearance;

/** Block states and sanitized FramedBlocks visual data; never inventories or raw block entity NBT. */
public record PacketPlotPreview(UUID session, UUID request, String dimension, String message, List<Box> regions,
                                Box scene, boolean cropped, int missingChunks, int[] palette, short[] cells,
                                Map<Integer,CompoundTag> materials) implements CrimePayload {
    public PacketPlotPreview(UUID session,UUID request,String dimension,String message,List<Box> regions,Box scene,boolean cropped,int missingChunks,int[] palette,short[] cells) {
        this(session,request,dimension,message,regions,scene,cropped,missingChunks,palette,cells,Map.of());
    }
    public PacketPlotPreview {
        regions = List.copyOf(regions);
        materials=Map.copyOf(materials);
        if (regions.size() > PlotPreview.MAX_REGIONS || missingChunks < 0 || palette.length > 4096
                || !PlotPreview.supported(scene) || materials.size()>FramedAppearance.MAX_ENTRIES
                || (cells.length != 0 && cells.length != PlotPreview.volume(scene))
                || (cells.length > 0 && palette.length == 0)) throw new IllegalArgumentException("Invalid plot scene");
        for (short index : cells) if (index < 0 || index >= palette.length) throw new IllegalArgumentException("Invalid scene palette index");
        for(var entry:materials.entrySet())if(entry.getKey()<0 || entry.getKey()>=cells.length || !entry.getValue().equals(FramedAppearance.clean(entry.getValue())))
            throw new IllegalArgumentException("Invalid framed appearance");
    }
    public PacketPlotPreview(FriendlyByteBuf b) {
        this(b.readUUID(), b.readUUID(), b.readUtf(128), b.readUtf(256), readRegions(b), readBox(b), b.readBoolean(),
                b.readVarInt(), b.readVarIntArray(4096), readCells(b),readMaterials(b));
    }
    private static Box readBox(FriendlyByteBuf b) { return new Box(b.readInt(),b.readInt(),b.readInt(),b.readInt(),b.readInt(),b.readInt()); }
    private static void writeBox(FriendlyByteBuf b, Box v) { b.writeInt(v.x());b.writeInt(v.y());b.writeInt(v.z());b.writeInt(v.endX());b.writeInt(v.endY());b.writeInt(v.endZ()); }
    private static List<Box> readRegions(FriendlyByteBuf b) {
        int size = b.readVarInt(); if (size < 0 || size > PlotPreview.MAX_REGIONS) throw new IllegalArgumentException("Too many plot volumes");
        List<Box> result = new ArrayList<>(); for (int i=0;i<size;i++) result.add(readBox(b)); return result;
    }
    private static short[] readCells(FriendlyByteBuf b) {
        int size = b.readVarInt(); if (size < 0 || size > PlotPreview.MAX_CELLS) throw new IllegalArgumentException("Oversized scene");
        short[] result = new short[size]; for(int i=0;i<size;i++) result[i]=b.readShort(); return result;
    }
    private static Map<Integer,CompoundTag> readMaterials(FriendlyByteBuf b) {
        int size=b.readVarInt();if(size<0 || size>FramedAppearance.MAX_ENTRIES)throw new IllegalArgumentException("Too many material definitions");
        List<CompoundTag> palette=new ArrayList<>();for(int i=0;i<size;i++) {
            var tag=b.readNbt();if(tag==null || !tag.equals(FramedAppearance.clean(tag)))throw new IllegalArgumentException("Unsafe appearance data");palette.add(tag);
        }
        int count=b.readVarInt();if(count<0 || count>FramedAppearance.MAX_ENTRIES)throw new IllegalArgumentException("Too many framed blocks");
        Map<Integer,CompoundTag> result=new HashMap<>();
        for(int i=0;i<count;i++) {
            int cell=b.readVarInt(),material=b.readVarInt();if(material<0 || material>=palette.size() || result.put(cell,palette.get(material))!=null)throw new IllegalArgumentException("Invalid material reference");
        }
        return result;
    }
    public void toBytes(FriendlyByteBuf b) {
        b.writeUUID(session);b.writeUUID(request);b.writeUtf(dimension,128);b.writeUtf(message,256);
        b.writeVarInt(regions.size());for(var box:regions) writeBox(b,box);writeBox(b,scene);
        b.writeBoolean(cropped);b.writeVarInt(missingChunks);b.writeVarIntArray(palette);b.writeVarInt(cells.length);for(short cell:cells)b.writeShort(cell);
        Map<CompoundTag,Integer> definitions=new LinkedHashMap<>();for(var tag:materials.values())definitions.computeIfAbsent(tag,t -> definitions.size());
        b.writeVarInt(definitions.size());for(var tag:definitions.keySet())b.writeNbt(tag);
        b.writeVarInt(materials.size());for(var entry:materials.entrySet()){b.writeVarInt(entry.getKey());b.writeVarInt(definitions.get(entry.getValue()));}
    }
    public void handle(Supplier<NetworkEvent.Context> supplier) {
        var context=supplier.get();var connection=context.getConnection();
        context.enqueueWork(() -> {
            if(net.neoforged.fml.loading.FMLEnvironment.dist==net.neoforged.api.distmarker.Dist.CLIENT)
                com.tm.calemicrime.client.screen.PlotPreviewScreen.receive(this,connection);
        });
    }
    @Override public Type<? extends net.minecraft.network.protocol.common.custom.CustomPacketPayload> type() { return CCPacketHandler.typeFor(PacketPlotPreview.class); }
}

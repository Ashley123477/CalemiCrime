package com.tm.calemicrime.integration.review;

import com.tm.calemicrime.packet.*;
import com.tm.calemicrime.plots.PlotPreview;
import com.tm.calemicrime.plots.PlotPreview.Box;
import com.tm.calemicrime.plots.FramedAppearance;
import com.tm.calemicrime.plots.PlotPreviewCompression;
import net.minecraft.nbt.CompoundTag;
import io.netty.buffer.Unpooled;
import java.util.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.FriendlyByteBuf;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("calemicrime")
@PrefixGameTestTemplate(false)
public final class PlotPreviewGameTests {
    private static PacketPlotPreview packet(Box scene,int[] palette,short[] cells) {
        return new PacketPlotPreview(UUID.randomUUID(),UUID.randomUUID(),"minecraft:overworld","",List.of(scene),scene,false,0,palette,cells);
    }
    private static void rejects(GameTestHelper h,Runnable action) {
        try {action.run();}catch(IllegalArgumentException expected){return;}
        h.fail("Invalid scene accepted");
    }
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void maximumPreviewFitsNetworkAndRoundTripsEveryCell(GameTestHelper h) {
        short[] cells=new short[PlotPreview.MAX_CELLS];for(int i=0;i<cells.length;i++)cells[i]=(short)(i%3);
        var p=packet(new Box(0,0,0,256,128,256),new int[]{0,1,2},cells);var b=new FriendlyByteBuf(Unpooled.buffer());
        try {
            p.toBytes(b);h.assertTrue(b.readableBytes()<=PlotPreviewCompression.MAX_RAW,"Preview exceeds raw transfer budget");
            var copy=new PacketPlotPreview(b);
            h.assertTrue(Arrays.equals(cells,copy.cells()),"Preview cells changed on wire");
            h.assertTrue(Arrays.equals(p.palette(),copy.palette()),"Palette changed on wire");
            h.assertValueEqual(copy.regions(),p.regions(),"Exact volumes changed on wire");
            h.assertValueEqual(b.readableBytes(),0,"Unread preview bytes");
        }finally{b.release();}
        h.succeed();
    }
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void invalidPreviewGeometryAndPaletteAreRejected(GameTestHelper h) {
        var one=new Box(0,0,0,1,1,1);
        rejects(h,()->packet(new Box(0,0,0,257,1,1),new int[]{0},new short[257]));
        rejects(h,()->packet(one,new int[]{0},new short[]{1}));
        rejects(h,()->packet(one,new int[]{0},new short[]{-1}));
        rejects(h,()->packet(one,new int[0],new short[]{0}));
        rejects(h,()->packet(one,new int[4097],new short[]{0}));
        rejects(h,()->packet(one,new int[]{0},new short[]{0,0}));
        h.succeed();
    }
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void oversizedSceneIsRejectedBeforeCellAllocation(GameTestHelper h) {
        var b=new FriendlyByteBuf(Unpooled.buffer());
        try {
            b.writeUUID(UUID.randomUUID());b.writeUUID(UUID.randomUUID());b.writeUtf("minecraft:overworld");b.writeUtf("");b.writeVarInt(0);
            b.writeInt(0);b.writeInt(0);b.writeInt(0);b.writeInt(1);b.writeInt(1);b.writeInt(1);
            b.writeBoolean(false);b.writeVarInt(0);b.writeVarIntArray(new int[]{0});b.writeVarInt(Integer.MAX_VALUE);
            rejects(h,()->new PacketPlotPreview(b));
        }finally{b.release();}
        h.succeed();
    }
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void previewRequestRetainsSessionSelectionAndDimension(GameTestHelper h) {
        var request=new PacketPlotPreviewRequest(UUID.randomUUID(),UUID.randomUUID(),"minecraft:the_nether",-400,70,900);
        var b=new FriendlyByteBuf(Unpooled.buffer());
        try {request.toBytes(b);h.assertValueEqual(new PacketPlotPreviewRequest(b),request,"Preview selection changed on wire");}
        finally {b.release();}
        h.succeed();
    }
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void visualAllowlistPreservesTwoCamosAndExcludesPrivateData(GameTestHelper h) {
        var source=new CompoundTag();source.putString("owner","private-owner");source.putString("Items","private-items");source.putString("front_text","private-text");
        source.putInt("offsets",458886);source.putBoolean("glowing",true);
        for(String key:List.of("camo","camo_two")) {
            var camo=new CompoundTag();camo.putString("type","framedblocks:block");camo.putString("inventory","private");
            var state=new CompoundTag();state.putString("Name",key.equals("camo")?"minecraft:stone":"minecraft:glass");
            camo.put("state",state);source.put(key,camo);
        }
        var cleaned=FramedAppearance.clean(source);
        h.assertTrue(cleaned.contains("camo") && cleaned.contains("camo_two") && cleaned.getBoolean("glowing"),"Lost visual material/flags");
        h.assertValueEqual(cleaned.getInt("offsets"),458886,"Lost collapsible shape offsets");
        h.assertTrue(!cleaned.contains("owner") && !cleaned.contains("Items") && !cleaned.contains("front_text") && !cleaned.getCompound("camo").contains("inventory"),"Private data escaped visual allowlist");
        h.assertValueEqual(FramedAppearance.clean(cleaned),cleaned,"Appearance sanitizer is not stable");h.succeed();
    }
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void largeIncompressiblePreviewUsesBoundedPartsAndReassemblesOutOfOrder(GameTestHelper h) {
        var random=new Random(78);short[] cells=new short[128*128*128];for(int i=0;i<cells.length;i++)cells[i]=(short)random.nextInt(4096);
        int[] palette=java.util.stream.IntStream.range(0,4096).toArray();
        var tag=new CompoundTag();tag.putByte("updated",(byte)3);
        var p=new PacketPlotPreview(UUID.randomUUID(),UUID.randomUUID(),"minecraft:overworld","",List.of(new Box(0,0,0,128,128,128)),new Box(0,0,0,128,128,128),false,0,palette,cells,Map.of(0,tag));
        var parts=PlotPreviewTransfer.encode(p);h.assertTrue(parts.size()>1,"No multipart test coverage");
        var assembly=new PlotPreviewTransfer.Assembly(parts.getFirst());PacketPlotPreview decoded=null;
        for(int i=parts.size()-1;i>=0;i--) {
            var b=new FriendlyByteBuf(Unpooled.buffer());
            try {parts.get(i).toBytes(b);h.assertTrue(b.readableBytes()<1048576,"Part exceeds payload limit");decoded=assembly.accept(new PacketPlotPreviewPart(b));}
            finally{b.release();}
        }
        h.assertTrue(decoded!=null && Arrays.equals(decoded.cells(),cells) && decoded.materials().equals(p.materials()),"Multipart data/materials changed");h.succeed();
    }
}

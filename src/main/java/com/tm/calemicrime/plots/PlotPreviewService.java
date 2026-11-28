package com.tm.calemicrime.plots;

import com.ashley.cplots.persistence.PersistentPlots;
import com.ashley.cplots.persistence.PlotLedger;
import com.ashley.cplots.api.util.helper.RegionTeamHelper;
import com.tm.calemicrime.packet.*;
import com.tm.calemicrime.plots.PlotPreview.Box;
import com.tm.calemicrime.util.PlayerRequestLimiter;
import com.mojang.serialization.Codec;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/** Read-only snapshots: copy live sections or read saved sections through Minecraft's IO worker.
 * No chunk tickets, generation, entity loading, ticking, teleporting or world mutation. */
@EventBusSubscriber(modid="calemicrime")
public final class PlotPreviewService {
    private static final PlayerRequestLimiter LIMIT = new PlayerRequestLimiter(Duration.ofSeconds(2));
    private static final Map<UUID, UUID> PENDING = new HashMap<>();
    private static final Codec<PalettedContainer<BlockState>> STATES = PalettedContainer.codecRW(
            Block.BLOCK_STATE_REGISTRY, BlockState.CODEC, PalettedContainer.Strategy.SECTION_STATES, Blocks.AIR.defaultBlockState());
    private record Chunk(int x, int z, Map<Integer, PalettedContainer<BlockState>> sections, Map<BlockPos,CompoundTag> materials, boolean missing) {}
    private PlotPreviewService() {}

    public static void request(ServerPlayer player, PacketPlotPreviewRequest request) {
        if (!PlotsOverview.touchSession(player,request.session()) || !LIMIT.allow(player.getUUID())) return;
        var ledger = PersistentPlots.ledger();
        var lease = ledger.leases.get(PlotLedger.key(request.dimension(),request.x(),request.y(),request.z()));
        if (lease == null) { error(player,request,"This plot no longer exists."); return; }
        // Previews exist to inspect plots that are up for rent. A rented plot may only be previewed by
        // its tenant team (or staff), otherwise rival gangs could x-ray each other's bases.
        if (!mayPreview(player,lease.tenant,lease.expires)) { error(player,request,"This plot is rented. Only its tenants can preview it."); return; }
        List<Box> regions = new ArrayList<>();
        for (var region : ledger.regions.values()) {
            if (region.global || !lease.key().equals(region.leaseKey) || !lease.dimension.equals(region.dimension)) continue;
            if (regions.size() == PlotPreview.MAX_REGIONS) { error(player,request,"This plot has too many linked volumes to preview."); return; }
            regions.add(new Box(region.x+region.offsetX,region.y+region.offsetY,region.z+region.offsetZ,
                    region.x+region.offsetX+region.sizeX,region.y+region.offsetY+region.sizeY,region.z+region.offsetZ+region.sizeZ));
        }
        if (regions.isEmpty()) { error(player,request,"No local rental volume is linked to this rent acceptor."); return; }
        if (!(PersistentPlots.level(lease) instanceof ServerLevel level)) { error(player,request,"This dimension is unavailable."); return; }
        if (PENDING.containsKey(player.getUUID()) || PENDING.size() >= 4) { error(player,request,"Preview service is busy. Retry in a moment."); return; }
        Box scene;
        try {scene=PlotPreview.scene(regions,level.getMinBuildHeight(),level.getMaxBuildHeight());}
        catch(IllegalArgumentException tooLarge){error(player,request,tooLarge.getMessage());return;}
        // The scene adds street/roof context around the plot. Rented neighbours inside that margin that this
        // player may not preview are blanked, so a vacant plot cannot be used to look into an adjacent base.
        Map<String,com.ashley.cplots.persistence.PlotLedger.Lease> byKey=new HashMap<>();
        for(var other:ledger.leases.values()) byKey.put(other.key(),other);
        List<Box> hidden=new ArrayList<>();
        for (var region : ledger.regions.values()) {
            if (region.global || lease.key().equals(region.leaseKey) || !lease.dimension.equals(region.dimension)) continue;
            var other=byKey.get(region.leaseKey);
            if (other==null || mayPreview(player,other.tenant,other.expires)) continue;
            var box=new Box(region.x+region.offsetX,region.y+region.offsetY,region.z+region.offsetZ,
                    region.x+region.offsetX+region.sizeX,region.y+region.offsetY+region.sizeY,region.z+region.offsetZ+region.sizeZ);
            if (box.x()<scene.endX() && box.endX()>scene.x() && box.y()<scene.endY() && box.endY()>scene.y()
                    && box.z()<scene.endZ() && box.endZ()>scene.z()) hidden.add(box);
        }
        PENDING.put(player.getUUID(),request.request());
        var server = player.getServer();
        List<CompletableFuture<Chunk>> reads = new ArrayList<>();
        for (int cx=scene.x()>>4;cx<=(scene.endX()-1)>>4;cx++) for(int cz=scene.z()>>4;cz<=(scene.endZ()-1)>>4;cz++)
            reads.add(read(level,cx,cz,scene));
        CompletableFuture.allOf(reads.toArray(CompletableFuture[]::new))
                .thenApplyAsync(ignored -> snapshot(request,regions,hidden,scene,reads.stream().map(CompletableFuture::join).toList()), Util.backgroundExecutor())
                .whenComplete((packet,failure) -> server.execute(() -> {
                    if (!request.request().equals(PENDING.get(player.getUUID()))) return;
                    PENDING.remove(player.getUUID());
                    if (server.getPlayerList().getPlayer(player.getUUID()) != player || !PlotsOverview.touchSession(player,request.session())) return;
                    if(failure != null) error(player,request,"The building snapshot could not be read. Retry in a moment.");
                    else try {CCPacketHandler.INSTANCE.sendTo(packet,player,null);}
                    catch(IllegalArgumentException tooComplex){error(player,request,"This scene is too complex for the preview transfer budget.");}
                }));
    }

    private static CompletableFuture<Chunk> read(ServerLevel level,int x,int z,Box scene) {
        var live = level.getChunkSource().getChunkNow(x,z);
        if(live != null) {
            Map<Integer,PalettedContainer<BlockState>> copy = new HashMap<>();
            Map<BlockPos,CompoundTag> materials=new HashMap<>();
            for(int sy=scene.y()>>4;sy<=(scene.endY()-1)>>4;sy++) {
                var section = live.getSection(level.getSectionIndexFromSectionY(sy));
                if(!section.hasOnlyAir()) copy.put(sy,section.getStates().copy());
            }
            for(var entity:live.getBlockEntities().values()) {
                var p=entity.getBlockPos();
                if(scene.contains(p.getX(),p.getY(),p.getZ()) && net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(entity.getBlockState().getBlock()).getNamespace().equals("framedblocks"))
                    materials.put(p,FramedAppearance.clean(entity.saveWithoutMetadata(level.registryAccess())));
            }
            return CompletableFuture.completedFuture(new Chunk(x,z,copy,materials,false));
        }
        return level.getChunkSource().chunkMap.read(new ChunkPos(x,z)).thenApplyAsync(saved -> {
            if(saved.isEmpty()) return new Chunk(x,z,Map.of(),Map.of(),true);
            Map<Integer,PalettedContainer<BlockState>> sections = new HashMap<>();
            Map<BlockPos,CompoundTag> materials=new HashMap<>();
            var tag = saved.get();
            // The world has already been converted to this Minecraft version; do not instantiate a live chunk.
            if(!tag.contains("sections",Tag.TAG_LIST)) return new Chunk(x,z,Map.of(),Map.of(),true);
            for(var entry:tag.getList("sections",Tag.TAG_COMPOUND)) {
                var section=(net.minecraft.nbt.CompoundTag)entry; int sy=section.getByte("Y");
                if(sy < (scene.y()>>4) || sy > ((scene.endY()-1)>>4) || !section.contains("block_states",Tag.TAG_COMPOUND)) continue;
                sections.put(sy,STATES.parse(NbtOps.INSTANCE,section.getCompound("block_states")).getOrThrow());
            }
            for(var entry:tag.getList("block_entities",Tag.TAG_COMPOUND)) {
                var entity=(CompoundTag)entry;
                if(!entity.getString("id").startsWith("framedblocks:"))continue;
                var p=new BlockPos(entity.getInt("x"),entity.getInt("y"),entity.getInt("z"));
                if(scene.contains(p.getX(),p.getY(),p.getZ()))materials.put(p,FramedAppearance.clean(entity));
            }
            return new Chunk(x,z,sections,materials,false);
        },Util.backgroundExecutor()).exceptionally(failure -> new Chunk(x,z,Map.of(),Map.of(),true));
    }

    private static PacketPlotPreview snapshot(PacketPlotPreviewRequest request,List<Box> regions,List<Box> hidden,Box scene,List<Chunk> chunks) {
        Map<Integer,Integer> palette = new LinkedHashMap<>();
        palette.put(Block.getId(Blocks.AIR.defaultBlockState()),0);
        short[] cells = new short[scene.sizeX()*scene.sizeY()*scene.sizeZ()];
        Map<Integer,CompoundTag> materials=new HashMap<>();
        for(var chunk:chunks) for(var entry:chunk.sections.entrySet()) {
            int bottom=entry.getKey()<<4;var states=entry.getValue();
            for(int y=Math.max(bottom,scene.y());y<Math.min(bottom+16,scene.endY());y++)
                for(int z=Math.max(chunk.z<<4,scene.z());z<Math.min((chunk.z+1)<<4,scene.endZ());z++)
                    for(int x=Math.max(chunk.x<<4,scene.x());x<Math.min((chunk.x+1)<<4,scene.endX());x++) {
                        if(isHidden(hidden,x,y,z))continue;
                        int id=Block.getId(states.get(x&15,y&15,z&15));
                        var index=palette.get(id);
                        if(index==null) { if(palette.size()>=4096)throw new IllegalStateException("Scene palette exceeds limit");index=palette.size();palette.put(id,index); }
                        cells[((y-scene.y())*scene.sizeZ()+z-scene.z())*scene.sizeX()+x-scene.x()]=index.shortValue();
                    }
        }
        for(var chunk:chunks)for(var entry:chunk.materials.entrySet()) {
            var p=entry.getKey();if(isHidden(hidden,p.getX(),p.getY(),p.getZ()))continue;int index=((p.getY()-scene.y())*scene.sizeZ()+p.getZ()-scene.z())*scene.sizeX()+p.getX()-scene.x();
            materials.put(index,entry.getValue());
        }
        boolean cropped=regions.stream().anyMatch(b -> !scene.encloses(b));
        return new PacketPlotPreview(request.session(),request.request(),request.dimension(),"",regions,scene,cropped,
                (int)chunks.stream().filter(Chunk::missing).count(),palette.keySet().stream().mapToInt(Integer::intValue).toArray(),cells,materials);
    }
    private static boolean isHidden(List<Box> hidden,int x,int y,int z) {
        for(var box:hidden) if(box.contains(x,y,z)) return true;
        return false;
    }
    private static boolean mayPreview(ServerPlayer player,UUID tenant,long expires) {
        boolean rented=tenant!=null && RegionTeamHelper.getTeam(tenant)!=null && expires>PersistentPlots.now();
        if (!rented || player.hasPermissions(2)) return true;
        var team=RegionTeamHelper.getTeam(player);
        return team!=null && tenant.equals(team.getId());
    }
    private static void error(ServerPlayer player,PacketPlotPreviewRequest r,String message) {
        CCPacketHandler.INSTANCE.sendTo(new PacketPlotPreview(r.session(),r.request(),r.dimension(),message,List.of(),
                new Box(0,0,0,1,1,1),false,0,new int[0],new short[0]),player,null);
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e) { PENDING.remove(e.getEntity().getUUID()); LIMIT.remove(e.getEntity().getUUID()); }
    @SubscribeEvent public static void stop(ServerStoppedEvent e) { PENDING.clear(); LIMIT.clear(); }
}

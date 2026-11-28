package com.tm.calemicrime.integration.review;

import com.ashley.cplots.persistence.*;
import com.tm.calemicrime.client.screen.*;
import com.tm.calemicrime.client.PlotWorldOverlay;
import com.tm.calemicrime.packet.*;
import com.tm.calemicrime.plots.PlotPreview.Box;
import com.mojang.serialization.Codec;
import io.netty.buffer.Unpooled;
import java.nio.file.*;
import java.util.*;
import net.minecraft.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import org.lwjgl.glfw.GLFW;

/** Disposable integrated-world acceptance, including the real play channel and GPU rendering. */
@EventBusSubscriber(modid="calemicrime",value=Dist.CLIENT)
public final class PlotPreviewClientChecks {
    private static boolean started,requested,done;
    private static volatile boolean fixtureReady,remoteStayedUnloaded;
    private static volatile Throwable fixtureFailure;
    private static int step,ticks;
    private static long deadline;
    private static long heartbeat;
    private static String capture;
    private static PacketPlotPreview livePreview;
    private static final StringBuilder evidence=new StringBuilder();
    private static Path output(){return Path.of(System.getProperty("calemicrime.plotPreviewEvidence"));}
    private static Object field(Object o,String n)throws Exception {var f=o.getClass().getDeclaredField(n);f.setAccessible(true);return f.get(o);}
    private static void require(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static void click(Screen s,String label){
        var b=(Button)s.children().stream().filter(c -> c instanceof Button button && button.getMessage().getString().startsWith(label)).findFirst().orElseThrow();
        require(b.active,"Inactive button: "+label);b.onPress();ticks=0;
    }
    private static void fail(Throwable failure)throws Exception {
        done=true;Files.writeString(output().resolve("client-failed.txt"),"Step "+step+": "+failure+"\n"+evidence);failure.printStackTrace();Minecraft.getInstance().stop();
    }
    @SubscribeEvent public static void frame(RenderFrameEvent.Post event)throws Exception {
        if(Boolean.getBoolean("calemicrime.plotPreviewChecks") && !done && System.currentTimeMillis()>heartbeat) {
            heartbeat=System.currentTimeMillis()+5000;
            var mc=Minecraft.getInstance();
            Files.writeString(output().resolve("client-state.txt"),"step="+step+", ticks="+ticks+", ready="+fixtureReady+", screen="+mc.screen+", overlay="+mc.getOverlay()+", paused="+mc.isPaused()+"\n"
                    +(mc.screen instanceof PlotsOverviewScreen?field(mc.screen,"snapshot"):""));
        }
        if(!Boolean.getBoolean("calemicrime.plotPreviewChecks") || capture==null || done)return;
        try(var image=Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget())) {
            int structurePixels=0;
            int outlinePixels=0;
            for(int y=image.getHeight()/5;y<image.getHeight()*3/4;y++)for(int x=20;x<image.getWidth()-20;x++) {
                int rgba=image.getPixelRGBA(x,y),red=rgba&255,green=rgba>>8&255,blue=rgba>>16&255;
                if(red>50 && red>green*1.12 && red>blue*1.3)structurePixels++;
                if(green>180 && green>red*1.3 && green>blue*1.3)outlinePixels++;
            }
            require(structurePixels>100,"Building textures are missing from rendered preview: "+capture);
            if(capture.equals("world-overlay"))require(outlinePixels>250,"Actual world outline must be visible through solid walls");
            image.writeToFile(output().resolve(capture+".png"));capture=null;
        }catch(Throwable failure){fail(failure);}
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event)throws Exception {
        if(!Boolean.getBoolean("calemicrime.plotPreviewChecks") || done)return;
        try{run();}catch(Throwable failure){fail(failure);}
    }
    private static void run()throws Exception {
        var mc=Minecraft.getInstance();
        if(!started && mc.getOverlay()==null && mc.screen instanceof AccessibilityOnboardingScreen)mc.setScreen(new TitleScreen());
        if(!started && mc.getOverlay()==null && mc.screen instanceof TitleScreen) {
            started=true;deadline=System.currentTimeMillis()+240000;
            mc.options.pauseOnLostFocus=false;mc.options.guiScale().set(2);mc.options.framerateLimit().set(60);
            mc.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
            GLFW.glfwSetWindowSize(mc.getWindow().getWindow(),1280,720);mc.resizeDisplay();GLFW.glfwHideWindow(mc.getWindow().getWindow());
            String world="plot-preview-"+System.currentTimeMillis();
            mc.createWorldOpenFlows().createFreshLevel(world,new LevelSettings(world,GameType.CREATIVE,false,Difficulty.PEACEFUL,true,new GameRules(),WorldDataConfiguration.DEFAULT),
                    new WorldOptions(2077,false,false),WorldPresets::createNormalWorldDimensions,new TitleScreen());
        }
        if(started && System.currentTimeMillis()>deadline)throw new AssertionError("Client timed out");
        if(fixtureFailure!=null)throw new AssertionError(fixtureFailure);
        if(mc.level==null || mc.player==null || mc.getOverlay()!=null)return;
        if(!requested) {
            requested=true;var server=mc.getSingleplayerServer();server.execute(() -> {
                try {
                    var level=server.overworld();var ledger=PersistentPlots.ledger();ledger.leases.clear();ledger.regions.clear();
                    for(int y=172;y<=178;y++)for(int z=-15;z<25;z++)for(int x=-15;x<25;x++) {
                        boolean room=x>=0 && x<=10 && z>=0 && z<=10 && y>172 && y<178;
                        boolean wall=y==172 && x>=-1 && x<=11 && z>=-1 && z<=11
                                || y>172 && y<178 && (x==-1 || x==11) && z>=-1 && z<=11
                                || y>172 && y<178 && (z==-1 || z==11) && x>=-1 && x<=11;
                        boolean cave=x>=16 && x<=21 && z>=16 && z<=21 && y>=173 && y<=175;
                        level.setBlock(new BlockPos(x,y,z),(room || cave?Blocks.AIR:wall?Blocks.BRICKS:Blocks.DIRT).defaultBlockState(),2);
                    }
                    for(int y=179;y<=187;y++)for(int z=-1;z<=11;z++)for(int x=-1;x<=11;x++) {
                        BlockState state=y==179?Blocks.STONE_BRICKS.defaultBlockState():y==187?Blocks.DARK_OAK_PLANKS.defaultBlockState()
                                :x==-1 || x==11 || z==-1 || z==11 ? (y>=182 && y<=184 && (x==4 || x==5 || z==4 || z==5)?Blocks.GLASS.defaultBlockState():Blocks.BRICKS.defaultBlockState())
                                :Blocks.AIR.defaultBlockState();
                        level.setBlock(new BlockPos(x,y,z),state,2);
                    }
                    // Keep synthetic ledger entries valid under CPlots' loaded-block reconciliation.
                    level.setBlock(new BlockPos(0,180,0),com.ashley.cplots.registry.BlockRegistry.RENT_ACCEPTOR.get().defaultBlockState(),2);
                    level.setBlock(new BlockPos(0,179,0),com.ashley.cplots.registry.BlockRegistry.REGION_PROTECTOR.get().defaultBlockState(),2);
                    addPlot(ledger,0,180,"01_Empty_Room");
                    PersistentPlots.apply((com.ashley.cplots.block.entity.RentAcceptorBlockEntity)level.getBlockEntity(new BlockPos(0,180,0)),
                            ledger.leases.get(PlotLedger.key("minecraft:overworld",0,180,0)));
                    PersistentPlots.loadProtector((com.ashley.cplots.block.entity.RegionProtectorBlockEntity)level.getBlockEntity(new BlockPos(0,179,0)));
                    var states=new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY,Blocks.AIR.defaultBlockState(),PalettedContainer.Strategy.SECTION_STATES);
                    for(int y=4;y<=11;y++)for(int z=0;z<=10;z++)for(int x=0;x<=10;x++)
                        if(y==4 || y==11 || x==0 || x==10 || z==0 || z==10)states.set(x,y,z,(y==4?Blocks.STONE_BRICKS:y==11?Blocks.DARK_OAK_PLANKS:Blocks.BRICKS).defaultBlockState());
                    Codec<PalettedContainer<BlockState>> codec=PalettedContainer.codecRW(Block.BLOCK_STATE_REGISTRY,BlockState.CODEC,PalettedContainer.Strategy.SECTION_STATES,Blocks.AIR.defaultBlockState());
                    var section=new CompoundTag();section.putByte("Y",(byte)11);section.put("block_states",codec.encodeStart(NbtOps.INSTANCE,states).getOrThrow());
                    var sections=new ListTag();sections.add(section);var chunk=new CompoundTag();chunk.put("sections",sections);chunk.putString("Status","minecraft:full");
                    chunk.putInt("xPos",10000);chunk.putInt("zPos",10000);chunk.putInt("DataVersion",SharedConstants.getCurrentVersion().getDataVersion().getVersion());
                    level.getChunkSource().chunkMap.write(new ChunkPos(10000,10000),chunk).join();
                    addPlot(ledger,160000,181,"02_Saved_Building");
                    addPlot(ledger,160032,181,"03_Bank_Rental","Bank");
                    remoteStayedUnloaded=level.getChunkSource().getChunkNow(10000,10000)==null;
                    fixtureReady=true;
                }catch(Throwable failure){fixtureFailure=failure;}
            });return;
        }
        if(!fixtureReady || capture!=null || ++ticks<25)return;
        if(step==0) {mc.getConnection().sendCommand("plots");step++;ticks=0;return;}
        if(step==1 && mc.screen instanceof PlotsOverviewScreen s) {click(s,"Available");step++;return;}
        if(step==2 && mc.screen instanceof PlotsOverviewScreen s) {
            var page=(PacketPlotsOverview)field(s,"snapshot");if(page.query().tab()!=1 || page.rows().size()!=2)return;
            require(page.total()==2 && page.available()==2,"Unfiltered browser totals include a hidden Bank rental");
            require(page.rows().stream().noneMatch(r->r.type().equalsIgnoreCase("Bank")),"Bank appears in unfiltered Available");
            click(s,"By type");step=20;return;
        }
        if(step==20 && mc.screen instanceof PlotsOverviewScreen s) {
            var page=(PacketPlotsOverview)field(s,"snapshot");if(page.query().tab()!=3 || page.counts().size()!=2)return;
            int bank=-1;for(int i=0;i<page.counts().size();i++)if(page.counts().get(i).type().equals("Bank"))bank=i;
            require(bank>=0 && page.counts().get(bank).available()==1,"Bank type and availability count missing");
            s.mouseClicked(s.width/2.0,118+bank*(int)field(s,"rowHeight"),0);step=21;ticks=0;return;
        }
        if(step==21 && mc.screen instanceof PlotsOverviewScreen s) {
            var page=(PacketPlotsOverview)field(s,"snapshot");if(!page.query().type().equals("Bank"))return;
            require(page.query().tab()==1 && page.rows().size()==1 && page.rows().getFirst().type().equals("Bank"),"Bank type drilldown failed");
            click(s,"Clear");step=22;return;
        }
        if(step==22 && mc.screen instanceof PlotsOverviewScreen s) {
            var page=(PacketPlotsOverview)field(s,"snapshot");if(!page.query().type().isEmpty() || page.rows().size()!=2)return;
            require(page.total()==2 && page.available()==2,"Clearing Bank filter did not restore normal totals");
            evidence.append("Bank hidden from unfiltered Available and totals; By type retains Bank availability and opens its rental; Clear restores non-bank list.\n");
            s.mouseClicked(s.width/2.0,118,0);step=3;ticks=0;return;
        }
        if(step==9) {
            require(mc.screen==null,"World overlay did not return to game");
            mc.getSingleplayerServer().execute(() -> {
                remoteStayedUnloaded=remoteStayedUnloaded && mc.getSingleplayerServer().overworld().getChunkSource().getChunkNow(10000,10000)==null;
            });step++;ticks=0;return;
        }
        if(step==10) {
            require(remoteStayedUnloaded,"Preview loaded the remote chunk");
            evidence.append("Remote saved building previewed without loading or generating its chunk. World overlay returns to game.\n");
            var id=mc.player.getUUID();mc.getSingleplayerServer().execute(() -> {
                var player=mc.getSingleplayerServer().getPlayerList().getPlayer(id);
                player.teleportTo(mc.getSingleplayerServer().overworld(),-12,186,-12,Set.of(),-45,14);
                player.getAbilities().flying=true;player.onUpdateAbilities();player.setNoGravity(true);
            });
            PlotWorldOverlay.show(livePreview,"Empty room",true);step=11;ticks=0;return;
        }
        if(step==11) {capture="world-overlay";step=12;ticks=0;return;}
        if(step==12) {
            PlotWorldOverlay.key(new InputEvent.Key(GLFW.GLFW_KEY_ESCAPE,0,GLFW.GLFW_PRESS,GLFW.GLFW_MOD_SHIFT));
            var target=PlotWorldOverlay.class.getDeclaredField("target");target.setAccessible(true);
            require(target.get(null)==null,"Shift + Escape failed to clear outline");
            evidence.append("Actual world overlay rendered above the local building; Shift + Escape cleared it.\n");
            Files.writeString(output().resolve("client-passed.txt"),evidence.toString());
            done=true;mc.level.disconnect();mc.disconnect();mc.stop();return;
        }
        if(!(mc.screen instanceof PlotPreviewScreen s))return;
        var value=(PacketPlotPreview)field(s,"snapshot");if(value==null)return;
        require(value.message().isEmpty(),"Preview failed: "+value.message());
        require(field(s,"scene")!=null,"Preview rendering failed: "+field(s,"message"));
        if(step==3) {
            livePreview=value;
            require(value.regions().equals(List.of(new Box(1,180,1,9,184,9))),"Wrong exact rental region");
            require(value.scene().y()==172,"Lower building context was clipped to the rental floor");
            require(state(value,-1,174,2).is(Blocks.BRICKS),"Lower-story wall missing");
            require(state(value,18,174,18).isAir(),"Source cave should remain unmodified");
            var rendered=(BlockAndTintGetter)field(s,"scene");
            require(rendered.getBlockState(new BlockPos(18,174,18)).is(Blocks.DIRT),"Natural cave is exposed in preview");
            require(rendered.getBlockState(new BlockPos(2,174,2)).isAir(),"Built basement was filled in");
            evidence.append("Lower-story walls preserved; natural cave filled only in rendered view; built basement and source air remain intact.\n");
            require(state(value,2,181,2).isAir(),"Rental interior not empty");
            require(state(value,-1,181,2).is(Blocks.BRICKS),"Building wall outside rental missing");
            require(state(value,2,187,2).is(Blocks.DARK_OAK_PLANKS),"Roof above rental missing");
            roundTrip(value);capture="live-cutaway";evidence.append("Real /plots row click opens exact air-only region, external walls, floor and roof; packet round trip passes.\n");
            step++;ticks=0;return;
        }
        if(step==4) {click(s,"Cutaway");capture="live-full-building";step++;return;}
        if(step==5) {
            click(s,"Reset view");
            double cursorX=s.width*.75,cursorY=135;float cx=s.width/2f,cy=(64+s.height-86)/2f;
            float originalZoom=(float)field(s,"zoom");
            float anchorX=(float)(cursorX-cx-(float)field(s,"panX"))/originalZoom;
            float anchorY=(float)(cursorY-cy-(float)field(s,"panY"))/originalZoom;
            s.mouseScrolled(cursorX,cursorY,0,2);
            require(Math.abs((cursorX-cx-(float)field(s,"panX"))/(float)field(s,"zoom")-anchorX)<.01,"Zoom moved cursor's world X anchor");
            require(Math.abs((cursorY-cy-(float)field(s,"panY"))/(float)field(s,"zoom")-anchorY)<.01,"Zoom moved cursor's world Y anchor");
            float panBefore=(float)field(s,"panX");s.mouseScrolled(cursorX,cursorY,1,0);
            require((float)field(s,"panX")==panBefore+12,"Horizontal scrolling did not pan");
            s.mouseDragged(cursorX,cursorY,2,8,3);
            require((float)field(s,"panX")==panBefore+20,"Middle drag did not pan");
            click(s,"Reset view");
            evidence.append("Cursor-anchored wheel zoom, horizontal scrolling and middle-drag panning passed.\n");
            float before=(float)field(s,"zoom");s.mouseScrolled(s.width/2.0,120,0,2);require((float)field(s,"zoom")>before,"Zoom failed");
            s.mouseDragged(s.width/2.0,120,0,25,10);s.mouseDragged(s.width/2.0,120,1,12,-6);
            require((float)field(s,"yaw")!=35 && (float)field(s,"panX")==12,"Rotate/pan failed");
            click(s,"Height -");capture="live-height-zoom-pan";step++;return;
        }
        if(step==6) {
            // A stale response must not replace this preview.
            var stale=new PacketPlotPreview(value.session(),UUID.randomUUID(),value.dimension(),"",value.regions(),value.scene(),value.cropped(),value.missingChunks(),value.palette(),value.cells());
            PlotPreviewScreen.receive(stale,mc.getConnection().getConnection());require(field(s,"snapshot")==value,"Stale response accepted");
            GLFW.glfwSetWindowSize(mc.getWindow().getWindow(),854,480);mc.resizeDisplay();capture="small-window";step=61;ticks=0;return;
        }
        if(step==61) {
            GLFW.glfwSetWindowSize(mc.getWindow().getWindow(),1280,720);mc.resizeDisplay();
            s.onClose();step=7;ticks=0;return;
        }
        if(step==7)return;
        if(step==8) {
            require(value.missingChunks()>0,"Unsaved chunks were not marked unavailable");
            require(state(value,160000,181,160002).is(Blocks.BRICKS),"Saved building walls missing");
            require(state(value,160002,182,160002).isAir(),"Saved rental interior not empty");
            capture="saved-building";step=81;ticks=0;return;
        }
        if(step==81) {click(s,"Show in world");step=9;return;}
    }
    @SubscribeEvent public static void browser(ClientTickEvent.Post e)throws Exception {
        if(!Boolean.getBoolean("calemicrime.plotPreviewChecks") || done || step!=7)return;
        var mc=Minecraft.getInstance();if(!(mc.screen instanceof PlotsOverviewScreen s) || ++ticks<25)return;
        var page=(PacketPlotsOverview)field(s,"snapshot");if(page.rows().size()!=2)return;
        require(page.query().tab()==1,"Back lost the availability filter");
        s.mouseClicked(s.width/2.0,110+(int)field(s,"rowHeight")+8,0);step=8;ticks=0;
        evidence.append("Cutaway/full-building, height, zoom, drag rotation/pan, stale reply rejection and Back filter preservation passed.\n");
    }
    private static void addPlot(PlotLedger ledger,int offset,int y,String name) {
        addPlot(ledger,offset,y,name,"Residential");
    }
    private static void addPlot(PlotLedger ledger,int offset,int y,String name,String type) {
        var l=new PlotLedger.Lease();l.dimension="minecraft:overworld";l.x=offset;l.y=y;l.z=offset;l.type=type;l.fileKey="";
        // Friendly display name comes from fileKey; define it so the availability predicate stays true.
        l.fileKey=name;
        var definitions=new HashMap<>(com.ashley.cplots.file.PlotsFile.list);
        definitions.put(name,new com.ashley.cplots.file.PlotsFile.PlotEntry(type,24,100,false,60));
        com.ashley.cplots.file.PlotsFile.list=Map.copyOf(definitions);
        ledger.leases.put(l.key(),l);
        var r=new PlotLedger.Region();r.dimension=l.dimension;r.x=offset;r.y=y-1;r.z=offset;r.offsetX=1;r.offsetY=1;r.offsetZ=1;r.sizeX=8;r.sizeY=4;r.sizeZ=8;r.leaseKey=l.key();
        ledger.regions.put(r.key(),r);
    }
    private static BlockState state(PacketPlotPreview p,int x,int y,int z) {
        var b=p.scene();return Block.stateById(p.palette()[p.cells()[((y-b.y())*b.sizeZ()+z-b.z())*b.sizeX()+x-b.x()]]);
    }
    private static void roundTrip(PacketPlotPreview p) {
        var b=new FriendlyByteBuf(Unpooled.buffer());
        try {p.toBytes(b);require(b.readableBytes()<1048576,"Preview exceeds payload limit");var copy=new PacketPlotPreview(b);
            require(copy.regions().equals(p.regions()) && copy.scene().equals(p.scene()) && Arrays.equals(copy.cells(),p.cells()) && Arrays.equals(copy.palette(),p.palette()),"Scene packet round trip changed data");
        }finally{b.release();}
    }
}

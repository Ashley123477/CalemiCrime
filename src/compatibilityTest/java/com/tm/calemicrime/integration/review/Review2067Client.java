package com.tm.calemicrime.integration.review;

import com.ashley.cplots.persistence.*;
import com.tm.calemicrime.api.helper.ItemStackData;
import com.tm.calemicrime.cannabis.*;
import com.tm.calemicrime.client.screen.*;
import com.tm.calemicrime.file.LootBoxFile;
import com.tm.calemicrime.init.*;
import com.tm.calemicrime.loot.LootRewardSessions;
import com.tm.calemicrime.packet.PacketPlotsOverview;
import com.tm.calemicrime.plots.PlotsQuery;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.lwjgl.glfw.GLFW;
import java.nio.file.*;
import java.util.*;

/** Actual registered colors, play-channel loot and plot browser controls in a disposable world. */
@EventBusSubscriber(modid="calemicrime",value=Dist.CLIENT)
public final class Review2067Client {
    private static boolean started,requested,done;
    private static volatile boolean fixtureReady;
    private static int step,ticks;
    private static long deadline;
    private static final StringBuilder evidence=new StringBuilder();
    private static Path output(){return Path.of(System.getProperty("calemicrime.review2067Evidence"));}
    private static Object field(Object o,String name)throws Exception{var f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}
    private static PlotsQuery query(PlotsOverviewScreen s)throws Exception{return (PlotsQuery)field(s,"query");}
    private static PacketPlotsOverview snapshot(PlotsOverviewScreen s)throws Exception{return (PacketPlotsOverview)field(s,"snapshot");}
    private static void require(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static void click(PlotsOverviewScreen s,String label){
        var b=(Button)s.children().stream().filter(c->c instanceof Button button&&button.getMessage().getString().startsWith(label)).findFirst().orElseThrow();
        require(b.active,"Inactive "+label);b.onPress();ticks=0;
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event)throws Exception {
        if(!Boolean.getBoolean("calemicrime.review2067")||done)return;
        try{run();}catch(Throwable failure){done=true;Files.writeString(output().resolve("client-failed.txt"),"Step "+step+": "+failure+"\n"+evidence);failure.printStackTrace();Minecraft.getInstance().stop();}
    }
    private static void run()throws Exception{
        var mc=Minecraft.getInstance();
        if(!started&&mc.getOverlay()==null&&mc.screen instanceof AccessibilityOnboardingScreen)mc.setScreen(new TitleScreen());
        if(!started&&mc.getOverlay()==null&&mc.screen instanceof TitleScreen){
            started=true;deadline=System.currentTimeMillis()+240000;
            colors(mc);
            mc.options.pauseOnLostFocus=false;mc.options.guiScale().set(2);mc.options.framerateLimit().set(60);
            mc.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
            GLFW.glfwSetWindowSize(mc.getWindow().getWindow(),1280,720);mc.resizeDisplay();
            GLFW.glfwHideWindow(mc.getWindow().getWindow());
            String name="review-2067-"+System.currentTimeMillis();
            mc.createWorldOpenFlows().createFreshLevel(name,new LevelSettings(name,GameType.CREATIVE,false,Difficulty.PEACEFUL,true,new GameRules(),WorldDataConfiguration.DEFAULT),new WorldOptions(2067,false,false),WorldPresets::createNormalWorldDimensions,new TitleScreen());
        }
        if(started&&System.currentTimeMillis()>deadline)throw new AssertionError("Client regression timed out at "+step);
        if(mc.level==null||mc.player==null||mc.getOverlay()!=null)return;
        if(!requested){
            requested=true;var id=mc.player.getUUID();mc.getSingleplayerServer().execute(()->{
                var ledger=PersistentPlots.ledger();ledger.leases.clear();
                for(int i=0;i<65;i++){
                    var lease=new PlotLedger.Lease();lease.dimension="minecraft:overworld";lease.x=50000+i*40;lease.y=80;lease.z=630;
                    lease.fileKey="";lease.type=String.format("Type_%02d",i);lease.cost=100;lease.hours=168;lease.reset=false;
                    ledger.leases.put(lease.key(),lease);
                }
                fixtureReady=true;
            });return;
        }
        if(!fixtureReady||++ticks<12)return;
        if(step==0){mc.getConnection().sendCommand("plots");step=1;ticks=0;return;}
        if(step==10){
            if(!(mc.screen instanceof ScreenLootBox screen))return;
            var options=(net.minecraft.world.item.ItemStack[])field(screen,"stacks");
            for(var option:options){
                require(ItemStackData.get(option).getInt("Pattern")==7,"Network loot lost cape pattern");
                require(option.getHoverName().getString().equals(net.minecraft.network.chat.Component.translatable("item.calemicrime.cape.7").getString()),"Preview cape name differs");
                var property=ItemProperties.getProperty(option,ResourceLocation.fromNamespaceAndPath("calemicrime","pattern"));
                require(property!=null&&property.call(option,mc.level,mc.player,0)==7,"Registered cape model property differs");
            }
            evidence.append("Actual play-channel loot opened ScreenLootBox with Pattern 7 and matching cape name/model for all 32 previews.\n");
            mc.setScreen(null);step=11;ticks=0;return;
        }
        if(step==11){
            evidence.append(com.tm.calemicrime.client.render.ProjectorRenderChecks.run(mc));
            AdminGuideClientChecks.start(mc);step=12;ticks=0;return;
        }
        if(step==12){
            if(!AdminGuideClientChecks.run(mc))return;
            evidence.append("Admin guide: real operator item/play packet, all references/routes/chances, About/Help, local bookmarks/comparison, resize, reload/stale-connection rejection and unchanged personal progress/tooltips/quest stats passed.\n");
            Files.writeString(output().resolve("client-passed.txt"),evidence.toString());
            done=true;mc.level.disconnect();mc.disconnect();mc.stop();return;
        }
        if(!(mc.screen instanceof PlotsOverviewScreen s)||((int)field(s,"revision"))!=snapshot(s).revision())return;
        var q=query(s);var v=snapshot(s);
        require(v.rows().size()<=q.pageSize()&&v.counts().size()<=q.pageSize(),"Response exceeds window capacity");
        switch(step){
            case 1->{require(v.total()==65,"Synthetic ledger not used");click(s,"By type");step++;}
            case 2->{require(q.tab()==3&&v.matched()==65,"Wrong type query count");
                if(q.page()<v.pages()-1){click(s,"Next");return;}
                require(v.counts().getLast().type().equals("Type_64"),"Sixty-fifth type unreachable");
                int index=v.counts().size()-1;int height=(int)field(s,"rowHeight");
                require(s.mouseClicked(s.width/2.0,110+index*height+8,0),"Type click missed");step++;ticks=0;}
            case 3->{require(q.tab()==1&&q.type().equals("Type_64")&&v.matched()==1,"Exact type selection after page 64");click(s,"Clear");step++;}
            case 4->{click(s,"By type");step++;}
            case 5->{var old=v;var search=(EditBox)field(s,"search");search.setValue("Type_0");search.setValue("Type_64");
                var typed=query(s);PlotsOverviewScreen.receive(old,mc.getConnection().getConnection());
                require(query(s).equals(typed),"Stale response replaced typed search");
                GLFW.glfwSetWindowSize(mc.getWindow().getWindow(),854,480);mc.resizeDisplay();
                require(query(s).search().equals("Type_64"),"Resize lost type search");step++;ticks=0;}
            case 6->{require(q.tab()==3&&v.matched()==1&&v.pages()==1&&q.page()==0,"Type search or resize paging failed: "+q+" matches="+v.matched());
                require(v.counts().getFirst().type().equals("Type_64"),"Search missed type beyond 64");click(s,"Clear");step++;}
            case 7->{require(v.matched()==65&&q.page()==0,"Clear did not reset types");
                s.mouseScrolled(s.width/2.0,118,0,-1);step++;ticks=0;}
            case 8->{require(q.page()==1,"Type wheel paging failed");s.mouseScrolled(s.width/2.0,118,0,1);step++;ticks=0;}
            case 9->{require(q.page()==0,"Type previous page failed");
                evidence.append("65 plot types: real /plots requests, bounded server pages, last-page selection, exact filter, rapid search/stale response, resize, Clear and wheel navigation passed.\n");
                mc.setScreen(null);var id=mc.player.getUUID();mc.getSingleplayerServer().execute(()->{
                    var p=mc.getSingleplayerServer().getPlayerList().getPlayer(id);var old=LootBoxFile.list;
                    try{LootBoxFile.list=new ArrayList<>(List.of(new LootBoxFile.LootEntry("review2067","cape","calemicrime:cape",1,0,"{Pattern:7}")));
                        require(LootRewardSessions.begin(p,"review2067"),"Loot session rejected");
                    }finally{LootBoxFile.list=old;}
                });step=10;ticks=0;}
        }
    }

    private static void colors(Minecraft mc){
        int checked=0;var catalogue=CannabisCatalog.client();
        for(var strain:catalogue.strains()){
            require(mc.getItemColors().getColor(CannabisStacks.seed(strain.id()),0)==strain.foliageColor(),"Seed color "+strain.id());
            for(int version=0;version<=1;version++)for(boolean byproduct:new boolean[]{false,true}){
                var data=new CannabisProductData(strain.id(),CannabisQuality.Grade.STANDARD,version,byproduct);
                for(var item:List.of(InitItems.CANNABIS_LEAF.get(),InitItems.DRIED_CANNABIS_LEAF.get(),InitItems.FRESH_CANNABIS_BUD.get(),InitItems.KUSH.get())){
                    boolean bud=item==InitItems.KUSH.get()||item==InitItems.FRESH_CANNABIS_BUD.get();
                    int color=mc.getItemColors().getColor(CannabisStacks.product(item,data,1),0);
                    require(color==(bud?strain.budColor():strain.foliageColor()),"Registered product color "+strain.id()+" "+item);checked++;
                }
            }
        }
        evidence.append("Registered client ItemColors: ").append(checked).append(" product cases across ").append(catalogue.strains().size()).append(" strains, both schemas/provenances, plus all seed controls passed.\n");
        int compounds=0;
        for(var pair:List.of(List.of("audit_a","audit_b"),List.of("a:"+"a".repeat(126),"b:"+"b".repeat(126)),List.of("audit_a_x_b","audit_c"))){
            var a=new CannabisStrain(pair.getFirst(),"First",8,8,2,3,4,10,16,"#123456","#234567",0,true,"");
            var b=new CannabisStrain(pair.getLast(),"Second",8,8,2,3,4,10,16,"#345678","#456789",0,true,"");
            var foundation=new CannabisStrain(CannabisGenetics.DEFAULT_STRAIN,"Foundation",8,8,2,3,4,10,16,"#557755","#88AA66",0,true,"");
            var fixture=CannabisCatalog.create(List.of(foundation,a,b),List.of()).getOrThrow();
            try{
                CannabisCatalog.installSynchronizedClient(fixture);
                for(int version=0;version<=1;version++)for(boolean leaf:new boolean[]{false,true}){
                    var data=new CannabisProductData(CannabisProductData.hybridStrainId(b.id(),a.id()),CannabisQuality.Grade.STANDARD,version,leaf);
                    for(var item:List.of(InitItems.CANNABIS_LEAF.get(),InitItems.DRIED_CANNABIS_LEAF.get(),InitItems.FRESH_CANNABIS_BUD.get(),InitItems.KUSH.get())){
                        var stack=CannabisStacks.product(item,data,1);boolean bud=item==InitItems.FRESH_CANNABIS_BUD.get()||item==InitItems.KUSH.get();
                        require(mc.getItemColors().getColor(stack,0)==(bud?b.budColor():a.foliageColor()),"Compound registered color lost anchor");
                        require(stack.getHoverName().getString().contains("First × Second Hybrid Line"),"Compound item display name lost anchors");compounds++;
                    }
                }
            }finally{CannabisCatalog.resetClientToBundled();}
        }
        evidence.append("Compound product client colors/names: ").append(compounds).append(" cases for short legacy, maximum namespaced and separator-containing anchors passed.\n");
    }
}

package com.tm.calemicrime.integration.review;

import com.tm.calemicrime.cannabis.*;
import com.tm.calemicrime.cannabis.knowledge.*;
import com.tm.calemicrime.client.*;
import com.tm.calemicrime.client.screen.CannabisFieldGuideScreen;
import com.tm.calemicrime.init.*;
import com.tm.calemicrime.packet.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import java.util.*;

/** Runs in the disposable integrated client through the actual item and play payload. */
final class AdminGuideClientChecks {
    private static CannabisKnowledgeView personal,presentation;
    private static CompoundTag before;
    private static int stat,phase,ticks;
    private static volatile boolean checked;
    private static volatile Throwable failure;
    static void start(Minecraft mc){
        personal=ClientCannabisKnowledge.view();presentation=CannabisKnowledgePresentation.view();
        mc.getSingleplayerServer().execute(()->{
            try{
                var p=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                before=CannabisKnowledge.get(p.server).save(new CompoundTag(),p.registryAccess());stat=p.getStats().getValue(Stats.CUSTOM.get(InitCannabisStats.STRAINS_DISCOVERED.get()));
                var guide=new ItemStack(InitItems.ADMIN_CANNABIS_FIELD_GUIDE.get());p.setItemInHand(InteractionHand.MAIN_HAND,guide);
                require(guide.use(p.serverLevel(),p,InteractionHand.MAIN_HAND).getResult().consumesAction(),"Actual operator item use failed");
            }catch(Throwable error){failure=error;}
        });
    }
    static boolean run(Minecraft mc)throws Exception{
        if(failure!=null)throw new AssertionError("Admin client server fixture failed",failure);
        if(++ticks<5)return false;ticks=0;
        if(phase==8)return checked;
        if(phase==0 && !(mc.screen instanceof CannabisFieldGuideScreen))return false;
        require(mc.screen instanceof CannabisFieldGuideScreen,"Admin play payload did not open field guide");
        var screen=(CannabisFieldGuideScreen)mc.screen;
        switch(phase){
            case 0->{
                require(field(screen,"adminSnapshot") instanceof PacketCannabisAdminGuide,"Opened personal guide instead of admin reference");
                require(view(screen).acquired().size()==CannabisCatalog.client().strains().size(),"Admin guide still contains locked cultivars");
                require(view(screen).cultivated().equals(view(screen).acquired()),"Canonical references locked");
                require(view(screen).routes().size()==CannabisCatalog.client().mutations().size(),"Admin routes missing");
                require(mc.getItemRenderer().getModel(new ItemStack(InitItems.ADMIN_CANNABIS_FIELD_GUIDE.get()),mc.level,mc.player,0)!=mc.getModelManager().getMissingModel(),"Admin item model missing");
                set(screen,"selected","blue_dream");var text=text(screen);
                require(text.stream().anyMatch(s->s.contains("THC potential"))&&text.stream().anyMatch(s->s.contains("Blueberry × Haze")),"Admin traits or actual breeding route hidden");
                require(text.stream().anyMatch(s->s.contains("Catalogue success chance")),"Catalogue chance missing");
                click(screen,"Bookmark");((Button)field(screen,"compare")).onPress();
                require(view(screen).bookmarks().contains("blue_dream")&&view(screen).comparison().contains("blue_dream"),"Session preferences did not work");
                click(screen,"Bookmarks");phase++;
            }
            case 1->{require(((List<?>)invoke(screen,"entries")).size()==1,"Admin bookmarks did not filter entries");click(screen,"Compare");phase++;}
            case 2->{require(text(screen).stream().anyMatch(s->s.contains("THC potential")),"Comparison did not show unlocked reference");click(screen,"About");phase++;}
            case 3->{require(text(screen).stream().anyMatch(s->s.contains("does not grant")),"Admin mode mislabeled personal progress");click(screen,"Help");phase++;}
            case 4->{require(text(screen).stream().anyMatch(s->s.contains("Operator permission level 2")),"Admin help missing");mc.options.guiScale().set(3);mc.resizeDisplay();click(screen,"Strains");set(screen,"selected","afghani");phase++;}
            case 5->{
                require(text(screen).stream().anyMatch(s->s.contains("Foundation strain")),"Foundation reference misleadingly says undiscovered route");
                require(view(screen).bookmarks().contains("blue_dream"),"Resize lost temporary preferences");
                var packet=(PacketCannabisAdminGuide)field(screen,"adminSnapshot");
                ClientCannabisKnowledge.openAdminFrom(packet,new Connection(PacketFlow.CLIENTBOUND));require(mc.screen==screen,"Stale connection opened admin screen");
                ClientCannabisKnowledge.openAdminFrom(new PacketCannabisAdminGuide(UUID.randomUUID(),packet.fingerprint(),packet.stepSeconds(),packet.view()),mc.getConnection().getConnection());require(mc.screen==screen,"Different reader opened admin snapshot");
                var original=CannabisCatalog.client();
                try{
                    var changed=original.mutations().stream().map(m->new CannabisMutation(m.parentA(),m.parentB(),m.result(),.123F,m.lineageNote())).toList();
                    ClientCannabisCatalogHandler.install(CannabisCatalog.create(original.strains(),changed).getOrThrow());
                    require(view(screen).acquired().isEmpty(),"Stale admin reference survived catalogue change");require(text(screen).getFirst().contains("Reopen"),"Stale view did not explain refresh");
                }finally{ClientCannabisCatalogHandler.install(original);}
                mc.setScreen(new CannabisFieldGuideScreen(packet));phase++;
            }
            case 6->{
                require(view(screen).bookmarks().isEmpty()&&view(screen).comparison().isEmpty(),"Reopening retained previous admin session choices");
                mc.options.guiScale().set(2);mc.resizeDisplay();mc.setScreen(new CannabisFieldGuideScreen("blue_dream"));phase++;
            }
            case 7->{
                require(field(screen,"adminSnapshot")==null,"Normal guide retained admin mode");
                require(view(screen).equals(personal)&&ClientCannabisKnowledge.view().equals(personal)&&CannabisKnowledgePresentation.view().equals(presentation),"Admin reference leaked into personal UI/tooltips");
                mc.setScreen(null);mc.getSingleplayerServer().execute(()->{
                    try{
                        var p=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                        require(CannabisKnowledge.get(p.server).save(new CompoundTag(),p.registryAccess()).equals(before),"Admin UI preferences changed saved discovery ledger");
                        require(p.getStats().getValue(Stats.CUSTOM.get(InitCannabisStats.STRAINS_DISCOVERED.get()))==stat,"Admin reference granted quest statistic");checked=true;
                    }catch(Throwable error){failure=error;}
                });phase++;
            }
        }
        return false;
    }
    private static Object field(Object object,String name)throws Exception{var field=object.getClass().getDeclaredField(name);field.setAccessible(true);return field.get(object);}
    private static void set(Object object,String name,Object value)throws Exception{var field=object.getClass().getDeclaredField(name);field.setAccessible(true);field.set(object,value);}
    private static Object invoke(Object object,String method)throws Exception{var m=object.getClass().getDeclaredMethod(method);m.setAccessible(true);return m.invoke(object);}
    private static CannabisKnowledgeView view(CannabisFieldGuideScreen screen)throws Exception{return (CannabisKnowledgeView)invoke(screen,"knowledge");}
    @SuppressWarnings("unchecked") private static List<String> text(CannabisFieldGuideScreen screen)throws Exception{return (List<String>)invoke(screen,"text");}
    private static void click(CannabisFieldGuideScreen screen,String label){for(var child:screen.children())if(child instanceof Button button&&button.visible&&button.getMessage().getString().equals(label)){button.onPress();return;}throw new AssertionError("Missing admin control: "+label);}
    private static void require(boolean condition,String message){if(!condition)throw new AssertionError(message);}
}

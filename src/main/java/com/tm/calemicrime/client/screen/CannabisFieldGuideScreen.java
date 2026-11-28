package com.tm.calemicrime.client.screen;

import com.tm.calemicrime.cannabis.*;
import com.tm.calemicrime.cannabis.knowledge.*;
import com.tm.calemicrime.client.ClientCannabisKnowledge;
import com.tm.calemicrime.guide.GuideBookLayout;
import com.tm.calemicrime.packet.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.*;

/** A reader's server-backed notebook. All panels wrap and scroll at the current GUI scale. */
public final class CannabisFieldGuideScreen extends Screen {
    private final PacketCannabisAdminGuide adminSnapshot;
    private final net.minecraft.network.Connection adminConnection;
    private CannabisKnowledgeView adminKnowledge;
    private int tab,listScroll,textScroll;
    private String selected="";
    private Button bookmark,compare;
    private int listVisible,listTotal,textVisible,textTotal,textTop;
    private int dragging;
    private Button notebookButton(String label,int x,int y,int w,int page,Button.OnPress press){
        return new Button(x,y,w,20,Component.literal(label),press,supplier->supplier.get()){
            @Override protected void renderWidget(GuiGraphics g,int mx,int my,float delta){
                boolean selectedPage=page>=0&&tab==page;
                boolean highlighted=isHoveredOrFocused();
                int ink=selectedPage?0xF5EED8:0x2F4933;
                int paper=selectedPage?0xFF3A6041:highlighted?0xFFD6DFBA:0xFFE4DCC6;
                g.fill(getX(),getY(),getX()+getWidth(),getY()+getHeight(),paper);
                g.fill(getX(),getY()+getHeight()-2,getX()+getWidth(),getY()+getHeight(),selectedPage?0xFF98BC68:0xFFB5AB8C);
                if(highlighted){g.fill(getX(),getY(),getX()+getWidth(),getY()+1,0xFF78945B);g.fill(getX(),getY(),getX()+1,getY()+getHeight(),0xFF78945B);g.fill(getX()+getWidth()-1,getY(),getX()+getWidth(),getY()+getHeight(),0xFF78945B);}
                String text=font.plainSubstrByWidth(getMessage().getString(),getWidth()-6);
                g.drawString(font,text,getX()+(getWidth()-font.width(text))/2,getY()+6,ink,false);
            }
        };
    }
    public CannabisFieldGuideScreen(){this("");}
    public CannabisFieldGuideScreen(String strain){this(strain,null);}
    public CannabisFieldGuideScreen(PacketCannabisAdminGuide snapshot){this("",java.util.Objects.requireNonNull(snapshot));}
    private CannabisFieldGuideScreen(String strain,PacketCannabisAdminGuide snapshot){
        super(Component.translatable(snapshot==null?"item.calemicrime.cannabis_field_guide":"item.calemicrime.admin_cannabis_field_guide"));
        selected=strain;adminSnapshot=snapshot;adminKnowledge=snapshot==null?null:snapshot.view();
        var connection=net.minecraft.client.Minecraft.getInstance().getConnection();adminConnection=connection==null?null:connection.getConnection();
    }
    private boolean ready(){
        if(adminSnapshot==null)return ClientCannabisKnowledge.ready();
        return ClientCannabisKnowledge.activeConnection(adminConnection) && minecraft!=null && minecraft.player!=null
                && adminSnapshot.player().equals(minecraft.player.getUUID()) && adminSnapshot.fingerprint().equals(CannabisCatalog.client().fingerprint());
    }
    private CannabisKnowledgeView knowledge(){return adminSnapshot==null?ClientCannabisKnowledge.view():ready()?adminKnowledge:CannabisKnowledgeView.EMPTY;}
    private int stepSeconds(){return adminSnapshot==null?ClientCannabisKnowledge.stepSeconds():adminSnapshot.stepSeconds();}
    private int left(){return 12;}
    private int right(){return width-12;}
    private int listWidth(){return Math.min(132,Math.max(82,(width-36)/3));}
    private int contentX(){return tab==0||tab==3?left()+listWidth()+12:left()+10;}
    // Keep a dedicated status row clear of the action buttons.
    private int bottom(){return height-52;}
    private int statusY(){return height-44;}
    private int listBarX(){return left()+listWidth()-4;}
    private int textBarX(){return right()-4;}
    private String visibleRange(int scroll,int visible,int total){
        return total==0?"0 / 0":(scroll+1)+"–"+Math.min(total,scroll+visible)+" / "+total;
    }
    private void scrollbar(GuiGraphics g,int x,int top,int scroll,int visible,int total){
        int track=bottom()-top;
        if(total<=visible||track<=0)return;
        int thumb=Math.min(track,Math.max(10,track*visible/total));
        int y=GuideBookLayout.thumbY(scroll,total-visible,top,track,thumb);
        g.fill(x,top,x+4,bottom(),0xFFD4C6A5);
        g.fill(x,y,x+4,y+thumb,0xFF58754B);
    }
    private void dragScrollbar(double y){
        boolean list=dragging==1;
        int top=list?62:textTop,visible=list?listVisible:textVisible,total=list?listTotal:textTotal;
        int track=bottom()-top;
        if(track<=0||total<=visible)return;
        int thumb=Math.min(track,Math.max(10,track*visible/total));
        int scroll=GuideBookLayout.scrollAt((int)y-thumb/2,total-visible,top,track,thumb);
        if(list)listScroll=scroll;else textScroll=scroll;
    }
    @Override protected void init(){
        String[] tabs={"Strains",adminSnapshot==null?"Journal":"About","Compare","Bookmarks","Help"};int w=(width-24)/tabs.length;
        for(int i=0;i<tabs.length;i++){final int page=i;addRenderableWidget(notebookButton(tabs[i],12+i*w,35,w-2,page,b->{tab=page;listScroll=0;textScroll=0;}));}
        int bx=contentX();bookmark=addRenderableWidget(notebookButton("Bookmark",bx,height-32,Math.max(72,(right()-bx-8)/2),-1,b->action(0)));
        compare=addRenderableWidget(notebookButton("Compare",bx+Math.max(72,(right()-bx-8)/2)+4,height-32,Math.max(72,(right()-bx-8)/2),-1,b->action(1)));
    }
    private void action(int action){
        if(!knowledge().acquired().contains(selected))return;
        if(adminSnapshot==null){CCPacketHandler.INSTANCE.sendToServer(new PacketCannabisNotebookAction(action,selected));return;}
        // Reference preferences belong only to this open screen, never to personal progress.
        var marks=new LinkedHashSet<>(adminKnowledge.bookmarks());var comparisons=new ArrayList<>(adminKnowledge.comparison());
        if(action==0){if(!marks.remove(selected)&&marks.size()<CannabisKnowledgeView.MAX_BOOKMARKS)marks.add(selected);}
        else{if(!comparisons.remove(selected)&&comparisons.size()<CannabisKnowledgeView.MAX_COMPARISON)comparisons.add(selected);}
        adminKnowledge=new CannabisKnowledgeView(adminKnowledge.acquired(),adminKnowledge.cultivated(),adminKnowledge.routes(),List.of(),marks,comparisons);
    }
    private List<CannabisStrain> entries(){return CannabisCatalog.client().strains().stream().filter(s->tab!=3||knowledge().bookmarks().contains(s.id())).sorted(Comparator.comparing(CannabisStrain::id)).toList();}
    private String name(String id){return CannabisCatalog.client().find(id).map(CannabisStrain::displayName).orElse("Unavailable cultivar");}
    private String duration(int steps){int seconds=steps*stepSeconds();return seconds/60+"m "+seconds%60+"s";}
    private List<String> reference(CannabisStrain s){
        var lines=new ArrayList<String>();lines.add(s.displayName());
        if(!knowledge().cultivated().contains(s.id())){lines.add("Seed discovered. Not yet cultivated.");lines.add("Grow this strain until flowering completes to unlock its canonical reference.");}
        else{lines.add(adminSnapshot==null?"Cultivated — canonical reference":"Admin reference — all traits visible");lines.add("THC potential: "+String.format(java.util.Locale.ROOT,"%.1f–%.1f%%",s.minThc(),s.maxThc()));lines.add("Yield: "+s.yield()+" buds");lines.add("Height: "+s.minHeight()+"–"+s.maxHeight()+" plant sections");lines.add("Growth: "+duration(s.growTime()));lines.add("Flowering: "+duration(s.flowerTime()));lines.add("These are catalogue reference values. Your seed's inherited traits and harvested potency grade can differ.");}
        return lines;
    }
    private List<String> text(){
        var view=knowledge();var lines=new ArrayList<String>();
        if(!ready()){lines.add(adminSnapshot==null?"Waiting for this server's discovery record…":"Catalogue or connection changed. Reopen the admin field guide to refresh it.");return lines;}
        if(tab==0||tab==3){
            if(tab==3&&entries().isEmpty()){lines.add("No bookmarked strains yet.");lines.add("Choose a known strain and press Bookmark.");return lines;}
            if(!view.acquired().contains(selected)){lines.add("???");lines.add("Unknown cultivar");lines.add("Obtain a seed by finding, buying or receiving one. A finished bag does not reveal a breeding route.");return lines;}
            CannabisCatalog.client().find(selected).ifPresent(s->lines.addAll(reference(s)));
            lines.add("");lines.add(adminSnapshot==null?"Learned breeding routes":"All breeding routes");
            var routes=CannabisCatalog.client().mutations().stream().filter(m->m.result().equals(selected)&&view.knows(m)).toList();
            if(routes.isEmpty())lines.add(adminSnapshot==null?"No route learned. Growing or receiving this strain does not reveal its parents.":"Foundation strain — no breeding recipe.");
            for(var m:routes){lines.add(name(m.parentA())+" × "+name(m.parentB())+" → "+name(m.result()));lines.add(String.format(java.util.Locale.ROOT,adminSnapshot==null?"Recorded success chance: %.0f%%":"Catalogue success chance: %.0f%%",view.routes().get(CannabisAttempt.routeKey(m.parentA(),m.parentB(),m.result()))*100));}
        }else if(tab==1){
            if(adminSnapshot!=null){lines.add("Administrator reference");lines.add("Every current cultivar, canonical trait reference and breeding route is visible, including catalogue success chances.");lines.add("This view does not grant seed discoveries, cultivation credit, journal attempts or quest statistics.");lines.add("Bookmarks and comparison choices last only until this admin guide is closed. Reopen it after a catalogue reload to refresh its contents.");return lines;}
            lines.add("Completed breeding attempts (latest 64)");lines.add("A locked or interrupted cycle is recorded only after flowering finishes.");
            var journal=view.journal();if(journal.isEmpty())lines.add("No completed pair attempts yet.");
            for(int i=journal.size()-1;i>=0;i--){var a=journal.get(i);lines.add("");lines.add(name(a.parentA())+" × "+name(a.parentB()));if(a.successful()){lines.add("Discovered: "+name(a.result()));lines.add(String.format(java.util.Locale.ROOT,"Chance at this attempt: %.0f%%",a.chance()*100));}else{lines.add("No new named strain this attempt.");lines.add("A failed roll does not rule this pair out.");}}
        }else if(tab==2){lines.add("Compare up to three known strains");lines.add("Use Compare on a known strain to add or remove it.");for(String id:view.comparison()){lines.add("");CannabisCatalog.client().find(id).ifPresent(s->lines.addAll(reference(s)));}}
        else{
            lines.add(adminSnapshot==null?"Your field guide":"Admin field guide");
            if(adminSnapshot==null){lines.add("Progress belongs to your UUID on this server, survives death and logout, and is never stored in the book. Giving a book away shares no discoveries.");lines.add("Seed → name and appearance. Flowering completed → canonical reference. Successful breeding → only the actual parent pair and result you discovered.");}
            else lines.add("All current references are visible for this session. Your personal discovery record and quest statistics are unchanged. Operator permission level 2 is required each time this guide is opened.");
            lines.add("Growing");lines.add("Plant on farmland with light and enough height. Growth uses loaded, lit time; unloading or darkness pauses it. Allow 3–5 blocks including farmland, depending on your seed's height.");
            lines.add("Poor conditions never kill an existing plant. Low light, missing farmland or blocked required headroom pause growth. Accumulated loaded time in poor conditions can lower the harvest grade, down to Standard; inherited seed traits are unchanged. Stress grace and each grade interval scale with this plant's full inherited growth and flowering time, so slower plants tolerate longer exposure. Good conditions pause stress without erasing it. Unloaded time does not count.");
            lines.add("Breeding");lines.add("Roots one horizontal block apart pair automatically once both are flowering or ready to harvest. An unpaired ready plant can wait for a slower neighbour. Each plant pairs only once per growing cycle; discovery chances are unchanged. Leave an empty root space between plants to isolate them. Both siblings keep the same locked roll; breaking and replanting an unfinished recovery seed does not reroll or unlock it early.");
            lines.add("Credit");lines.add("The planter earns cultivation when flowering completes. A stationary deployer credits its recorded human owner, even offline. Bystanders and harvesters earn no cultivation credit.");
            lines.add("Processing");lines.add("Harvest ready plants using shears. Dry fresh buds and leaves on a drying rack. Jade can show its contents and progress. Grind dried buds in Create crushing wheels; leaves cannot become buds. Bagging and blunt recipes keep the input identity.");
            lines.add("Quality");lines.add("Seed traits describe your plant. The field guide gives canonical reference values only after cultivation. Finished products keep strain and potency grade. Discovery changes no yield, growth rate, money or breeding chance.");
            lines.add(adminSnapshot==null?"Bookmarks and comparison are server saved. JEI is optional: the field guide works without it.":"Admin bookmarks and comparison last for this open guide only. JEI is optional.");
        }return lines;
    }
    @Override public void render(GuiGraphics g,int mouseX,int mouseY,float delta){
        renderBackground(g,mouseX,mouseY,delta);
        // Pack screen decorators (including FancyMenu blur) run in Screen.render. Finish
        // that background pass before drawing our notebook, then draw its controls on top.
        super.render(g,mouseX,mouseY,delta);
        g.fill(8,8,width-8,height-8,0xFF203B2A);
        g.fill(12,32,width-12,height-12,0xFFF0E8D2);
        g.fill(12,32,17,height-12,0xFFB7A77F);
        g.fill(18,57,width-18,58,0xFFD4C6A5);
        g.renderItem(new net.minecraft.world.item.ItemStack(adminSnapshot==null?com.tm.calemicrime.init.InitItems.CANNABIS_FIELD_GUIDE.get():com.tm.calemicrime.init.InitItems.ADMIN_CANNABIS_FIELD_GUIDE.get()),16,13);
        g.drawString(font,title,36,18,0xF1E8C9,false);String progress=knowledge().acquired().size()+" / "+CannabisCatalog.client().strains().size();g.drawString(font,progress,right()-font.width(progress)-4,18,0xD2DEA9,false);
        var entries=entries();if((tab==0||tab==3)&&selected.isEmpty()&&!entries.isEmpty())selected=entries.getFirst().id();
        boolean showActions=(tab==0||tab==3)&&knowledge().acquired().contains(selected);bookmark.visible=compare.visible=showActions;
        int bx=contentX(),bw=Math.max(72,(right()-bx-8)/2);bookmark.setX(bx);bookmark.setWidth(bw);compare.setX(bx+bw+4);compare.setWidth(bw);
        bookmark.setMessage(Component.literal(knowledge().bookmarks().contains(selected)?"Unbookmark":"Bookmark"));compare.setMessage(Component.literal(knowledge().comparison().contains(selected)?"Remove compare":"Compare"));
        if(tab==0||tab==3){int rows=Math.max(1,(bottom()-62)/20);listVisible=rows;listTotal=entries.size();listScroll=Math.max(0,Math.min(listScroll,Math.max(0,entries.size()-rows)));g.enableScissor(left(),60,left()+listWidth()-8,bottom());
            for(int i=listScroll;i<Math.min(entries.size(),listScroll+rows);i++){var s=entries.get(i);int y=62+(i-listScroll)*20;boolean known=knowledge().acquired().contains(s.id());g.fill(left(),y,left()+listWidth()-8,y+18,s.id().equals(selected)?0xFFCBD7AD:0xFFE4DCC6);String label=known?s.displayName():"???";g.drawString(font,font.plainSubstrByWidth(label,listWidth()-16),left()+4,y+5,0x30372D,false);}g.disableScissor();g.fill(left()+listWidth()+4,60,left()+listWidth()+5,bottom(),0xFFC7B994);
            scrollbar(g,listBarX(),62,listScroll,rows,entries.size());
            if(entries.size()>rows)g.drawString(font,visibleRange(listScroll,rows,entries.size()),left()+4,statusY(),0x505446,false);
        }
        int x=contentX(),top=63;
        if((tab==0||tab==3)&&knowledge().acquired().contains(selected)){g.renderItem(CannabisStacks.seed(selected),x,top);top+=22;}
        else if((tab==0||tab==3)&&ready()){g.fill(x+4,top+1,x+12,top+15,0xFF555A48);g.fill(x+1,top+5,x+15,top+11,0xFF555A48);top+=22;}
        var wrapped=new ArrayList<net.minecraft.util.FormattedCharSequence>();for(String line:text()){if(line.isEmpty())wrapped.add(Component.literal(" ").getVisualOrderText());else wrapped.addAll(font.split(Component.literal(line),Math.max(32,right()-x-12)));wrapped.add(Component.literal(" ").getVisualOrderText());}
        int visible=Math.max(1,(bottom()-top)/11);textTop=top;textVisible=visible;textTotal=wrapped.size();textScroll=Math.max(0,Math.min(textScroll,Math.max(0,wrapped.size()-visible)));g.enableScissor(x,top,right()-8,bottom());
        for(int i=textScroll;i<Math.min(wrapped.size(),textScroll+visible);i++)g.drawString(font,wrapped.get(i),x,top+(i-textScroll)*11,0x30372D,false);g.disableScissor();
        scrollbar(g,textBarX(),top,textScroll,visible,wrapped.size());
        if(wrapped.size()>visible){String range="Lines "+visibleRange(textScroll,visible,wrapped.size());g.drawString(font,range,right()-font.width(range)-4,statusY(),0x505446,false);}
        for(var control:renderables)control.render(g,mouseX,mouseY,delta);
    }
    @Override public boolean mouseClicked(double x,double y,int button){
        if(button==0&&y<bottom()){
            if((tab==0||tab==3)&&listTotal>listVisible&&x>=listBarX()-2&&x<listBarX()+6&&y>=62){dragging=1;dragScrollbar(y);return true;}
            if(textTotal>textVisible&&x>=textBarX()-2&&x<textBarX()+6&&y>=textTop){dragging=2;dragScrollbar(y);return true;}
            if((tab==0||tab==3)&&x>=left()&&x<left()+listWidth()-8&&y>=62&&y<62+listVisible*20){int i=listScroll+(int)(y-62)/20;var entries=entries();if(i<entries.size()){selected=entries.get(i).id();textScroll=0;return true;}}
        }
        return super.mouseClicked(x,y,button);
    }
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy){if(button==0&&dragging!=0){dragScrollbar(y);return true;}return super.mouseDragged(x,y,button,dx,dy);}
    @Override public boolean mouseReleased(double x,double y,int button){if(button==0&&dragging!=0){dragging=0;return true;}return super.mouseReleased(x,y,button);}
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical){
        if(y<60||y>=bottom()||x<left()||x>=right())return super.mouseScrolled(x,y,horizontal,vertical);
        if((tab==0||tab==3)&&x<left()+listWidth())listScroll=Math.clamp(listScroll-(int)Math.signum(vertical)*3,0,Math.max(0,listTotal-listVisible));
        else textScroll=Math.clamp(textScroll-(int)Math.signum(vertical)*3,0,Math.max(0,textTotal-textVisible));
        return true;
    }
    @Override public boolean isPauseScreen(){return false;}
}


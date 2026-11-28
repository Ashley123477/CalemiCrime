package com.tm.calemicrime.client.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.tm.calemicrime.client.PlotWorldOverlay;
import com.tm.calemicrime.client.PlotOverlayRenderType;
import com.tm.calemicrime.packet.*;
import com.tm.calemicrime.plots.PlotsOverview.Row;
import java.util.UUID;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.*;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import org.joml.Quaternionf;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;

public final class PlotPreviewScreen extends Screen {
    private static final org.slf4j.Logger LOGGER=com.mojang.logging.LogUtils.getLogger();
    private final PlotsOverviewScreen parent;
    private final UUID session;
    private final Row row;
    private UUID request;
    private PacketPlotPreview snapshot;
    private PlotPreviewScene scene;
    private Button cutaway,overlay,lower,raise,retry;
    private float yaw=35,pitch=30,zoom=1,panX,panY;
    private int slice,buildDelay;
    private boolean cut=true,rebuild,returningToBrowser;
    private String message="Loading building and plot space...";
    private long requested;
    private PlotPreviewTransfer.Assembly assembly;
    private final ByteBufferBuilder outlineMemory=new ByteBufferBuilder(16384);
    private final MultiBufferSource.BufferSource outlines=MultiBufferSource.immediate(outlineMemory);

    PlotPreviewScreen(PlotsOverviewScreen parent,UUID session,Row row) {
        super(Component.literal(row.name().replace('_',' ')));
        this.parent=parent;this.session=session;this.row=row;
    }
    public static void receive(PacketPlotPreview value,Connection connection) {
        var mc=Minecraft.getInstance();
        if(mc.getConnection()==null || mc.getConnection().getConnection()!=connection
                || !(mc.screen instanceof PlotPreviewScreen screen) || !screen.session.equals(value.session()) || !screen.request.equals(value.request()))return;
        if(screen.scene!=null)screen.scene.close();screen.scene=null;
        screen.snapshot=value;screen.message=value.message();
        if(value.cells().length>0) {
            try {
                screen.scene=new PlotPreviewScene(value);
                screen.slice=Math.min(value.scene().endY(),value.regions().stream().mapToInt(b -> b.endY()).max().orElse(value.scene().endY()));
                screen.rebuild=true;
            }catch(RuntimeException failure){LOGGER.warn("Could not restore plot preview materials",failure);screen.message="A plot material could not be restored. Use Refresh to retry.";}
        }
        screen.controls();
    }
    public static void receivePart(PacketPlotPreviewPart value,Connection connection) {
        var mc=Minecraft.getInstance();
        if(mc.getConnection()==null || mc.getConnection().getConnection()!=connection || !(mc.screen instanceof PlotPreviewScreen screen)
                || !screen.session.equals(value.session()) || !value.request().equals(screen.request) || screen.snapshot!=null)return;
        try {
            if(screen.assembly==null)screen.assembly=new PlotPreviewTransfer.Assembly(value);
            var packet=screen.assembly.accept(value);
            if(packet!=null){screen.assembly=null;receive(packet,connection);}
        }catch(RuntimeException failure){screen.assembly=null;screen.message="The preview transfer was incomplete. Use Refresh to retry.";}
    }
    private void load() {
        request=UUID.randomUUID();snapshot=null;assembly=null;requested=Util.getMillis();message="Loading building and plot space...";
        if(scene!=null)scene.close();scene=null;
        CCPacketHandler.INSTANCE.sendToServer(new PacketPlotPreviewRequest(session,request,row.dimension(),row.x(),row.y(),row.z()));
        controls();
    }
    @Override protected void init() {
        int gap=4,buttonWidth=(width-24-3*gap)/4;
        addRenderableWidget(Button.builder(Component.literal("< Plots"),b -> onClose()).bounds(12,10,64,20).build());
        retry=addRenderableWidget(Button.builder(Component.literal("Refresh"),b -> load()).bounds(width-76,10,64,20).build());
        cutaway=addRenderableWidget(Button.builder(Component.empty(),b -> { cut=!cut;rebuild=true;controls(); }).bounds(12,height-58,buttonWidth,20)
                .tooltip(Tooltip.create(Component.literal("Hide blocks above the selected height to inspect the rental interior."))).build());
        lower=addRenderableWidget(Button.builder(Component.literal("Height -"),b -> height(-1)).bounds(12+buttonWidth+gap,height-58,buttonWidth,20).build());
        raise=addRenderableWidget(Button.builder(Component.literal("Height +"),b -> height(1)).bounds(12+2*(buttonWidth+gap),height-58,buttonWidth,20).build());
        addRenderableWidget(Button.builder(Component.literal("Reset view"),b -> {yaw=35;pitch=30;zoom=1;panX=panY=0;}).bounds(12+3*(buttonWidth+gap),height-58,buttonWidth,20).build());
        overlay=addRenderableWidget(Button.builder(Component.literal("Show in world"),b -> {
            PlotWorldOverlay.show(snapshot,row.name(),row.state()==0);minecraft.setScreen(null);
        }).bounds(12,height-34,Math.max(80,width/2-16),20).tooltip(Tooltip.create(Component.literal("Close the browser and highlight the exact plot volume in its dimension for two minutes."))).build());
        addRenderableWidget(Button.builder(Component.literal("-"),b -> zoom(.8f)).bounds(width-80,height-34,30,20).build());
        addRenderableWidget(Button.builder(Component.literal("+"),b -> zoom(1.25f)).bounds(width-46,height-34,30,20).build());
        if(request==null)load();controls();
    }
    private void controls() {
        if(cutaway==null)return;
        boolean ready=scene!=null;
        cutaway.active=ready;cutaway.setMessage(Component.literal(cut?"Cutaway: Y "+slice:"Full building"));
        lower.active=ready && slice>snapshot.scene().y()+1;
        raise.active=ready && slice<snapshot.scene().endY();
        overlay.active=ready;
        retry.active=Util.getMillis()-requested>=2200;
    }
    private void height(int direction) {
        if(scene==null)return;cut=true;slice=Mth.clamp(slice+direction,snapshot.scene().y()+1,snapshot.scene().endY());rebuild=true;buildDelay=3;controls();
    }
    private void zoom(float factor) { zoom=Mth.clamp(zoom*factor,.2f,8); }
    private void zoomAt(float factor,double x,double y) {
        float before=zoom;zoom(factor);float ratio=zoom/before;
        float cx=width/2f,cy=(64+height-86)/2f;
        panX=Mth.clamp((float)(x-cx)-(float)(x-cx-panX)*ratio,-width*2,width*2);
        panY=Mth.clamp((float)(y-cy)-(float)(y-cy-panY)*ratio,-height*2,height*2);
    }
    private boolean viewport(double x,double y) { return x>=12 && x<width-12 && y>=64 && y<height-86; }
    @Override public void tick() {
        parent.tick();if(buildDelay>0)buildDelay--;
        if(snapshot==null && Util.getMillis()-requested>15000) message="Preview timed out. Use Refresh to retry.";
        controls();
    }
    @Override public void render(GuiGraphics g,int mx,int my,float delta) {
        renderBackground(g,mx,my,delta);super.render(g,mx,my,delta);
        g.fill(6,5,width-6,height-6,0xF216221C);
        g.drawCenteredString(font,font.plainSubstrByWidth(title.getString(),Math.max(20,width-170)),width/2,16,0xF0E9CE);
        String status=row.state()==0?"Available space":row.state()==1?"Rented space":"Unavailable plot";
        String subtitle=status+"  |  "+row.dimension()+"  |  "+row.x()+", "+row.y()+", "+row.z();
        g.drawCenteredString(font,font.plainSubstrByWidth(subtitle,width-28),width/2,38,0xB9D7B3);
        g.fill(12,62,width-12,height-84,0xFF101B19);
        if(scene!=null) {
            if(rebuild && buildDelay==0) {
                try { scene.build(cut?slice:snapshot.scene().endY());rebuild=false; }
                catch(RuntimeException failure) { LOGGER.warn("Could not render plot preview",failure);scene.close();scene=null;message="A block model could not be rendered. Refresh to retry.";controls(); }
            }
            if(scene!=null) renderScene(g);
        }
        if(scene==null)g.drawCenteredString(font,font.plainSubstrByWidth(message,width-40),width/2,(height-20)/2,0xD8D2B9);
        String hint="Drag: rotate | Right/middle drag: pan | Wheel: zoom at cursor";
        g.drawCenteredString(font,font.plainSubstrByWidth(hint,width-28),width/2,height-78,0xABB9AE);
        if(scene!=null) {
            String note=snapshot.missingChunks()>0?"Partial view: "+snapshot.missingChunks()+" chunks unavailable"
                    :snapshot.cropped()?"The scene does not contain the complete rental volume"
                    :"Highlighted volume = rental space; surrounding blocks = building context";
            if(scene.unsupported>0 && snapshot.missingChunks()==0 && !snapshot.cropped())note="Static block models only; some special blocks are omitted";
            g.drawCenteredString(font,font.plainSubstrByWidth(note,width-28),width/2,51,0xD8D2B9);
        }
        for(var control:renderables)control.render(g,mx,my,delta);
    }
    private void renderScene(GuiGraphics g) {
        g.flush();g.enableScissor(12,64,width-12,height-86);
        // The scissor also restricts depth clearing to this preview's viewport.
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT,Minecraft.ON_OSX);
        var pose=g.pose();pose.pushPose();
        try {
            var box=snapshot.scene();
            int minX=snapshot.regions().stream().mapToInt(v -> v.x()).min().orElse(box.x());
            int minY=snapshot.regions().stream().mapToInt(v -> v.y()).min().orElse(box.y());
            int minZ=snapshot.regions().stream().mapToInt(v -> v.z()).min().orElse(box.z());
            int maxX=snapshot.regions().stream().mapToInt(v -> v.endX()).max().orElse(box.endX());
            int maxY=snapshot.regions().stream().mapToInt(v -> v.endY()).max().orElse(box.endY());
            int maxZ=snapshot.regions().stream().mapToInt(v -> v.endZ()).max().orElse(box.endZ());
            float spanX=Math.min(box.sizeX(),maxX-minX+12),spanY=Math.min(box.sizeY(),maxY-minY+12),spanZ=Math.min(box.sizeZ(),maxZ-minZ+12);
            float scale=Math.min((width-36)/(spanX+spanZ)*1.2f,(height-160)/(spanY+Math.max(spanX,spanZ)*.55f))*zoom;
            scale=Math.max(.1f,scale);
            // Keep even tall towers inside the GUI depth range while fitting the complete bounds.
            pose.translate(width/2f+panX,(64+height-86)/2f+panY,600);
            pose.scale(scale,-scale,scale);
            pose.mulPose(new Quaternionf().rotationXYZ((float)Math.toRadians(pitch),(float)Math.toRadians(yaw),0));
            pose.translate(-Mth.clamp((minX+maxX)/2f-box.x(),0,box.sizeX()),-Mth.clamp((minY+maxY)/2f-box.y(),0,box.sizeY()),
                    -Mth.clamp((minZ+maxZ)/2f-box.z(),0,box.sizeZ()));
            scene.draw(pose.last().pose());
            // Draw rental volumes through the shell, so an air-only interior remains visible.
            float r=row.state()==0?.45f:1,gc=row.state()==0?1:.78f,b=.55f;
            var fill=outlines.getBuffer(PlotOverlayRenderType.FILL);
            for(var region:snapshot.regions()) PlotOverlayRenderType.floor(pose,fill,region.x()-box.x(),region.y()-box.y()+.02f,
                    region.z()-box.z(),region.endX()-box.x(),region.endZ()-box.z(),row.state()==0?0x4055FF88:0x40FFCC88);
            outlines.endBatch(PlotOverlayRenderType.FILL);
            var type=PlotOverlayRenderType.LINES;var vertices=outlines.getBuffer(type);
            for(var region:snapshot.regions()) {
                var volume=new AABB(region.x()-box.x(),region.y()-box.y(),region.z()-box.z(),region.endX()-box.x(),region.endY()-box.y(),region.endZ()-box.z());
                LevelRenderer.renderLineBox(pose,vertices,volume,r,gc,b,1);
            }
            outlines.endBatch(type);
        } finally {
            pose.popPose();RenderSystem.enableDepthTest();RenderSystem.depthMask(true);
            g.disableScissor();
            // Clear the first Screen.render pass's depth before redrawing foreground widgets.
            RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT,Minecraft.ON_OSX);
            RenderSystem.disableDepthTest();
        }
    }
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        if(viewport(x,y)) {
            if(button==0) {yaw+=dx*.6f;pitch=Mth.clamp(pitch+(float)dy*.5f,-85,85);return true;}
            if(button==1 || button==2) {panX=Mth.clamp(panX+(float)dx,-width*2,width*2);panY=Mth.clamp(panY+(float)dy,-height*2,height*2);return true;}
        }
        return super.mouseDragged(x,y,button,dx,dy);
    }
    @Override public boolean mouseClicked(double x,double y,int button) {
        if(viewport(x,y)) { setFocused(null);setDragging(button==0);return true; }
        return super.mouseClicked(x,y,button);
    }
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        if(viewport(x,y)) {
            if(vertical!=0) {if(hasShiftDown())height(vertical>0?1:-1);else zoomAt((float)Math.pow(1.15,vertical),x,y);}
            if(horizontal!=0)panX=Mth.clamp(panX+(float)horizontal*12,-width*2,width*2);
            return true;
        }
        return super.mouseScrolled(x,y,horizontal,vertical);
    }
    @Override public boolean keyPressed(int key,int scan,int modifiers) {
        if(key==GLFW.GLFW_KEY_EQUAL || key==GLFW.GLFW_KEY_KP_ADD) {zoom(1.2f);return true;}
        if(key==GLFW.GLFW_KEY_MINUS || key==GLFW.GLFW_KEY_KP_SUBTRACT) {zoom(1/1.2f);return true;}
        return super.keyPressed(key,scan,modifiers);
    }
    @Override public void onClose() { returningToBrowser=true;minecraft.setScreen(parent); }
    @Override public void removed() {
        if(scene!=null)scene.close();outlineMemory.close();
        if(!returningToBrowser)parent.closeSession();
        super.removed();
    }
    @Override public boolean isPauseScreen() { return false; }
}

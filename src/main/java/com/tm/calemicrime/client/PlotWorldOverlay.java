package com.tm.calemicrime.client;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.tm.calemicrime.packet.PacketPlotPreview;
import com.tm.calemicrime.plots.PlotPreview.Box;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;

@EventBusSubscriber(modid="calemicrime",value=Dist.CLIENT)
public final class PlotWorldOverlay {
    private record Target(String dimension,List<Box> regions) {}
    private static Target target;
    private static Connection connection;
    private static String name;
    private static long expires;
    private static boolean available;
    private static final MultiBufferSource.BufferSource BUFFERS=MultiBufferSource.immediate(new ByteBufferBuilder(16384));
    private PlotWorldOverlay() {}
    public static void show(PacketPlotPreview scene,String plotName,boolean vacant) {
        available=vacant;
        target=new Target(scene.dimension(),scene.regions());name=plotName.replace('_',' ');expires=Util.getMillis()+120000;
        var mc=Minecraft.getInstance();connection=mc.getConnection().getConnection();
        mc.player.displayClientMessage(Component.literal("Plot outline: "+name+" (2 minutes). Shift + Escape to clear."),false);
    }
    private static boolean active() {
        var mc=Minecraft.getInstance();
        if(target==null)return false;
        if(mc.level==null || mc.getConnection()==null || mc.getConnection().getConnection()!=connection || Util.getMillis()>expires) {
            target=null;connection=null;return false;
        }
        return mc.level.dimension().location().toString().equals(target.dimension());
    }
    @SubscribeEvent public static void key(InputEvent.Key e) {
        if(target!=null && e.getKey()==org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE && e.getAction()==org.lwjgl.glfw.GLFW.GLFW_PRESS
                && (e.getModifiers() & org.lwjgl.glfw.GLFW.GLFW_MOD_SHIFT)!=0) {target=null;connection=null;}
    }
    @SubscribeEvent public static void render(RenderLevelStageEvent e) {
        if(e.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || !active())return;
        var camera=e.getCamera().getPosition();var pose=e.getPoseStack();pose.pushPose();
        try {
            var vertices=BUFFERS.getBuffer(PlotOverlayRenderType.LINES);
            for(var b:target.regions()) {
                var volume=new AABB(b.x(),b.y(),b.z(),b.endX(),b.endY(),b.endZ());
                if(volume.distanceToSqr(camera)>256*256)continue;
                LevelRenderer.renderLineBox(pose,vertices,volume.move(-camera.x,-camera.y,-camera.z),available?.45f:1,available?1:.78f,.55f,.85f);
            }
            // Vanilla's NO_DEPTH_TEST shard leaves the existing depth state untouched.
            RenderSystem.disableDepthTest();
            BUFFERS.endBatch();
        } finally {RenderSystem.enableDepthTest();pose.popPose();}
    }
    @SubscribeEvent public static void hud(RenderGuiEvent.Post e) {
        if(!active() || Minecraft.getInstance().options.hideGui)return;
        var mc=Minecraft.getInstance();var g=e.getGuiGraphics();
        var b=target.regions().getFirst();
        String value=name+" | "+b.x()+", "+b.y()+", "+b.z()+" | outline "+Math.max(0,(expires-Util.getMillis())/1000)+"s";
        value=mc.font.plainSubstrByWidth(value,g.guiWidth()-20);
        g.drawCenteredString(mc.font,value,g.guiWidth()/2,Math.max(5,g.guiHeight()-65),0xB9F5B5);
    }
}

package com.tm.calemicrime.client;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.tm.calemicrime.init.InitMobEffects;
import com.tm.calemicrime.main.CCConfig;
import com.tm.calemicrime.main.CCReference;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import java.util.ArrayList;
import java.util.List;

/** Translucent, depth-tested arches at fixed world positions, rather than a screen overlay. */
@EventBusSubscriber(modid=CCReference.MOD_ID,value=Dist.CLIENT)
public final class MushroomRainbows {
    private static final class Arc {
        final Vec3 centre, across;
        final float radius;
        final int lifetime;
        int age;
        Arc(Vec3 centre, Vec3 across, float radius, int lifetime) {
            this.centre=centre; this.across=across; this.radius=radius; this.lifetime=lifetime;
        }
    }
    private static final List<Arc> ARCS=new ArrayList<>();
    private static final RandomSource RANDOM=RandomSource.create();
    private static final MultiBufferSource.BufferSource BUFFERS=MultiBufferSource.immediate(new ByteBufferBuilder(262144));

    private MushroomRainbows() {}
    static void clear() { ARCS.clear(); }
    public static int count() { return ARCS.size(); }

    static void tick(Minecraft mc, boolean bad, int tripAge) {
        if (bad) { clear(); return; }
        ARCS.removeIf(arc -> ++arc.age>=arc.lifetime || arc.centre.distanceToSqr(mc.player.position())>16384);
        if ((tripAge==1 || tripAge%240==0) && ARCS.size()<3) {
            double bearing=Math.toRadians(mc.player.getYRot()+RANDOM.nextDouble()*80-40);
            Vec3 forward=new Vec3(-Math.sin(bearing),0,Math.cos(bearing));
            Vec3 centre=mc.player.position().add(forward.scale(35+RANDOM.nextDouble()*30))
                    .add(0,3+RANDOM.nextDouble()*8,0);
            ARCS.add(new Arc(centre,new Vec3(forward.z,0,-forward.x),24+RANDOM.nextFloat()*12,650+RANDOM.nextInt(250)));
        }
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage()!=RenderLevelStageEvent.Stage.AFTER_ENTITIES || ARCS.isEmpty()) return;
        Minecraft mc=Minecraft.getInstance();
        var high=mc.player==null?null:mc.player.getEffect(InitMobEffects.MUSHROOM_HIGH);
        if (mc.level==null || high==null || high.getAmplifier()>0 || !mc.player.isAlive()
                || !CCConfig.drugHallucinations.get() || CCConfig.drugVisualIntensity.get()==0) return;
        Vec3 camera=event.getCamera().getPosition();
        float partial=event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Matrix4f matrix=event.getPoseStack().last().pose();
        // This render type keeps normal world depth testing, doesn't write depth, and draws both sides.
        VertexConsumer vertices=BUFFERS.getBuffer(RenderType.debugStructureQuads());
        for (Arc arc:ARCS) {
            float fade=Math.min(1,Math.min((arc.age+partial)/60f,(arc.lifetime-arc.age-partial)/80f));
            float opacity=fade*CCConfig.drugVisualIntensity.get().floatValue()*.46f;
            Vec3 origin=arc.centre.subtract(camera);
            // Smooth colour transitions and soft inner/outer edges across a 3-block ribbon.
            for (int band=0;band<28;band++) {
                float fraction=(band+.5f)/28f;
                int colour=Mth.hsvToRgb(fraction*.76f,.8f,1f);
                float feather=Math.min(1,Math.min((band+1)/3f,(28-band)/3f));
                int alpha=(int)(255*opacity*feather);
                float outer=arc.radius-band*3f/28, inner=arc.radius-(band+1)*3f/28;
                for (int segment=0;segment<96;segment++) {
                    double a=segment*Math.PI/96, b=(segment+1)*Math.PI/96;
                    float endFade=(float)Math.min(1,Math.min(a/.18,(Math.PI-b)/.18));
                    int segmentAlpha=(int)(alpha*Math.max(0,endFade));
                    vertex(vertices,matrix,origin,arc.across,a,outer,colour,segmentAlpha);
                    vertex(vertices,matrix,origin,arc.across,b,outer,colour,segmentAlpha);
                    vertex(vertices,matrix,origin,arc.across,b,inner,colour,segmentAlpha);
                    vertex(vertices,matrix,origin,arc.across,a,inner,colour,segmentAlpha);
                }
            }
        }
        BUFFERS.endBatch();
    }

    private static void vertex(VertexConsumer vertices, Matrix4f matrix, Vec3 origin, Vec3 across,
                               double angle, float radius, int colour, int alpha) {
        double horizontal=Math.cos(angle)*radius;
        vertices.addVertex(matrix,(float)(origin.x+across.x*horizontal),
                (float)(origin.y+Math.sin(angle)*radius),(float)(origin.z+across.z*horizontal))
                .setColor(colour>>16&255,colour>>8&255,colour&255,alpha);
    }
}

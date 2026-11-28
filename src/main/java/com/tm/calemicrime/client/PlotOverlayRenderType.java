package com.tm.calemicrime.client;

import com.mojang.blaze3d.vertex.*;
import java.util.OptionalDouble;
import net.minecraft.client.renderer.RenderType;

/** Coloured boundaries remain legible through the surrounding building. */
public final class PlotOverlayRenderType extends RenderType {
    private PlotOverlayRenderType() { super("plot_overlay",DefaultVertexFormat.POSITION_COLOR_NORMAL,VertexFormat.Mode.LINES,256,false,false,()->{},()->{}); }
    public static final RenderType LINES = create("calemicrime_plot_outline",DefaultVertexFormat.POSITION_COLOR_NORMAL,
            VertexFormat.Mode.LINES,16384,false,false,CompositeState.builder()
                    .setShaderState(RENDERTYPE_LINES_SHADER).setLineState(new LineStateShard(OptionalDouble.of(2)))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY).setDepthTestState(NO_DEPTH_TEST)
                    .setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE).createCompositeState(false));
    public static final RenderType FILL = create("calemicrime_plot_volume",DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,16384,false,false,CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER).setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setDepthTestState(NO_DEPTH_TEST).setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE).createCompositeState(false));

    public static void floor(PoseStack pose,VertexConsumer vertices,float x,float y,float z,float endX,float endZ,int color) {
        var m=pose.last().pose();
        vertices.addVertex(m,x,y,z).setColor(color);
        vertices.addVertex(m,endX,y,z).setColor(color);
        vertices.addVertex(m,endX,y,endZ).setColor(color);
        vertices.addVertex(m,x,y,endZ).setColor(color);
    }
}

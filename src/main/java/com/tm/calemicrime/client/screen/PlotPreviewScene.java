package com.tm.calemicrime.client.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.tm.calemicrime.packet.PacketPlotPreview;
import com.tm.calemicrime.plots.PlotPreviewTerrain;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Matrix4f;

/** Static block models in an isolated read-only view, never a replacement client level. */
final class PlotPreviewScene implements BlockAndTintGetter, AutoCloseable {
    private record Layer(RenderType type, VertexBuffer vertices) {}
    final PacketPlotPreview data;
    private final BlockState[] palette;
    private final short[] visibleCells;
    private final List<Layer> layers = new ArrayList<>();
    private final Map<BlockPos,BlockEntity> framedEntities=new HashMap<>();
    private final PlotPreviewLevel visualLevel;
    private int cutoff;
    int unsupported;

    PlotPreviewScene(PacketPlotPreview data) {
        this.data=data;
        palette=Arrays.stream(data.palette()).mapToObj(Block::stateById).toArray(BlockState[]::new);
        boolean[] air=new boolean[palette.length],terrain=new boolean[palette.length],architecture=new boolean[palette.length];
        for(int i=0;i<palette.length;i++) {
            var state=palette[i];var block=state.getBlock();
            air[i]=state.isAir();
            terrain[i]=state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.DIRT) || state.is(BlockTags.SAND)
                    || block==Blocks.GRAVEL || block==Blocks.CLAY || block==Blocks.SANDSTONE || block==Blocks.RED_SANDSTONE
                    || block==Blocks.BEDROCK || block==Blocks.SNOW_BLOCK || block==Blocks.TERRACOTTA
                    || net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block).getPath().endsWith("_ore");
            architecture[i]=!air[i] && !terrain[i] && !state.is(BlockTags.LEAVES)
                    && (state.canOcclude() || net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block).getPath().endsWith("glass")
                        || net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals("framedblocks"));
        }
        visibleCells=PlotPreviewTerrain.solidify(data.scene(),data.regions(),data.cells(),air,terrain,architecture);
        cutoff=data.scene().endY();
        visualLevel=new PlotPreviewLevel(this);
        var box=data.scene();
        for(var entry:data.materials().entrySet()) {
            int index=entry.getKey(),x=index%box.sizeX(),z=index/box.sizeX()%box.sizeZ(),y=index/(box.sizeX()*box.sizeZ());
            var pos=new BlockPos(box.x()+x,box.y()+y,box.z()+z);var state=getBlockState(pos);
            if(!net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().equals("framedblocks") || !(state.getBlock() instanceof EntityBlock block))continue;
            var entity=block.newBlockEntity(pos,state);
            if(entity!=null) {
                // Detached from gameplay: only a read-only scene level, never onLoad/ticking/world insertion.
                entity.loadWithComponents(entry.getValue().copy(),Minecraft.getInstance().level.registryAccess());
                entity.setLevel(visualLevel);
                framedEntities.put(pos,entity);
            }
        }
    }

    void build(int height) {
        close(); cutoff=height; unsupported=0;
        var mc=Minecraft.getInstance();var dispatcher=mc.getBlockRenderer();
        Map<RenderType,ByteBufferBuilder> memory=new LinkedHashMap<>();
        Map<RenderType,BufferBuilder> builders=new LinkedHashMap<>();
        var random=RandomSource.create();var pose=new PoseStack();var box=data.scene();
        try {
            for(int y=box.y();y<Math.min(cutoff,box.endY());y++) for(int z=box.z();z<box.endZ();z++) for(int x=box.x();x<box.endX();x++) {
                var pos=new BlockPos(x,y,z);var state=getBlockState(pos);
                if(state.isAir()) continue;
                if(state.getRenderShape()!=RenderShape.MODEL) { unsupported++; continue; }
                var model=dispatcher.getBlockModel(state);
                var entity=framedEntities.get(pos);
                ModelData modelData=model.getModelData(this,pos,state,entity==null?ModelData.EMPTY:entity.getModelData());
                random.setSeed(state.getSeed(pos));
                pose.pushPose();pose.translate(x-box.x(),y-box.y(),z-box.z());
                try {
                    for(var type:model.getRenderTypes(state,random,modelData)) {
                        var builder=builders.computeIfAbsent(type,t -> {
                            var bytes=new ByteBufferBuilder(262144);memory.put(t,bytes);
                            return new BufferBuilder(bytes,t.mode(),t.format());
                        });
                        dispatcher.renderBatched(state,pos,this,pose,builder,true,random,modelData,type);
                    }
                } finally { pose.popPose(); }
            }
            for(var entry:builders.entrySet()) {
                var mesh=entry.getValue().build();
                if(mesh!=null) {
                    var vertices=new VertexBuffer(VertexBuffer.Usage.STATIC);
                    vertices.bind();vertices.upload(mesh);layers.add(new Layer(entry.getKey(),vertices));
                }
            }
        } finally {
            VertexBuffer.unbind();memory.values().forEach(ByteBufferBuilder::close);
        }
    }

    void draw(Matrix4f transform) {
        var mc=Minecraft.getInstance();
        mc.gameRenderer.lightTexture().turnOnLightLayer();
        float fogStart=RenderSystem.getShaderFogStart(),fogEnd=RenderSystem.getShaderFogEnd();
        RenderSystem.setShaderFogStart(Float.MAX_VALUE);RenderSystem.setShaderFogEnd(Float.MAX_VALUE);
        try {
            for(var layer:layers) {
                layer.type.setupRenderState();
                try {
                    layer.vertices.bind();
                    layer.vertices.drawWithShader(new Matrix4f(RenderSystem.getModelViewMatrix()).mul(transform),RenderSystem.getProjectionMatrix(),RenderSystem.getShader());
                } finally { layer.type.clearRenderState(); }
            }
        } finally {
            VertexBuffer.unbind();RenderSystem.setShaderFogStart(fogStart);RenderSystem.setShaderFogEnd(fogEnd);
            mc.gameRenderer.lightTexture().turnOffLightLayer();
        }
    }
    @Override public BlockState getBlockState(BlockPos p) {
        var b=data.scene();
        if(p.getY()>=cutoff || !b.contains(p.getX(),p.getY(),p.getZ())) return Blocks.AIR.defaultBlockState();
        return palette[visibleCells[((p.getY()-b.y())*b.sizeZ()+p.getZ()-b.z())*b.sizeX()+p.getX()-b.x()]];
    }
    @Override public BlockEntity getBlockEntity(BlockPos pos) { return pos.getY()>=cutoff?null:framedEntities.get(pos); }
    @Override public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
    @Override public int getHeight() { return data.scene().sizeY(); }
    @Override public int getMinBuildHeight() { return data.scene().y(); }
    @Override public float getShade(Direction d,boolean shade) { return !shade?1:switch(d) { case DOWN -> .5f; case UP -> 1; case NORTH,SOUTH -> .8f; default -> .6f; }; }
    @Override public LevelLightEngine getLightEngine() { return Minecraft.getInstance().level.getLightEngine(); }
    @Override public int getBrightness(LightLayer layer,BlockPos pos) { return 15; }
    @Override public int getRawBrightness(BlockPos pos,int amount) { return 15; }
    @Override public int getBlockTint(BlockPos pos,ColorResolver resolver) { return 0xA5C77A; }
    @Override public void close() { layers.forEach(l -> l.vertices.close());layers.clear(); }
}

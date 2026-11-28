package com.tm.calemicrime.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.tm.calemicrime.blockentity.BlockEntityRadiationProjector;
import com.tm.calemicrime.init.InitItems;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;

/** Client-only checks run in the disposable integrated regression world. */
public final class ProjectorRenderChecks {
    public static String run(Minecraft mc) {
        for(float invalid:new float[]{Float.NaN,Float.POSITIVE_INFINITY,Float.NEGATIVE_INFINITY,-1,0,1001})
            require(RenderRadiationProjector.particleAttempts(invalid)==0,"Invalid strength produced particle attempts");
        require(RenderRadiationProjector.particleAttempts(.25F)==1,"Fractional radiation no longer renders");
        require(RenderRadiationProjector.particleAttempts(1.5F)==2,"Fractional particle count changed");
        require(RenderRadiationProjector.particleAttempts(1000)==1000,"Maximum valid radiation rejected");
        var renderer=new RenderRadiationProjector(null);
        for(float invalid:new float[]{Float.POSITIVE_INFINITY,Float.NaN,-1,1001}){
            var projector=new BlockEntityRadiationProjector(mc.player.blockPosition(),InitItems.RADIATION_PROJECTOR.get().defaultBlockState());
            projector.setLevel(mc.level);
            var saved=projector.saveWithoutMetadata(mc.level.registryAccess());saved.putFloat("RadiationStrength",invalid);
            projector.loadWithComponents(saved,mc.level.registryAccess());
            require(projector.getRadiationStrength()==0,"Client NBT retained invalid radiation");
            renderer.render(projector,0,new PoseStack(),mc.renderBuffers().bufferSource(),0,0);
        }
        var partial=new BlockEntityRadiationProjector(mc.player.blockPosition(),InitItems.RADIATION_PROJECTOR.get().defaultBlockState());
        partial.setLevel(mc.level);partial.loadWithComponents(new CompoundTag(),mc.level.registryAccess());
        renderer.render(partial,0,new PoseStack(),mc.renderBuffers().bufferSource(),0,0);
        return "Projector client rendering: bounded finite particle attempts, sanitized invalid NBT and partial-NBT rendering passed.\n";
    }
    private static void require(boolean condition,String message){if(!condition)throw new AssertionError(message);}
}

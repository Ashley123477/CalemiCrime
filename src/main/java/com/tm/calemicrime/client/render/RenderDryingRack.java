package com.tm.calemicrime.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.tm.calemicrime.api.render.RenderedItemStack;
import com.tm.calemicrime.block.BlockDryingRack;
import com.tm.calemicrime.blockentity.BlockEntityDryingRack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class RenderDryingRack implements BlockEntityRenderer<BlockEntityDryingRack> {

    private final RenderedItemStack renderedItemStack = new RenderedItemStack();

    public RenderDryingRack(BlockEntityRendererProvider.Context pContext) {}

    @Override
    public void render(BlockEntityDryingRack rack, float partialTicks, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay) {

        if (!(Minecraft.getInstance().player.distanceToSqr(rack.getLocation().getVector()) > 500.0D)) {

            this.renderedItemStack.setStack(rack.getDryingStack());

            if (!rack.getDryingStack().isEmpty() && rack.getLocation().getBlockState().hasProperty(BlockDryingRack.FACING)) {

                poseStack.pushPose();


                Direction facing = rack.getLocation().getBlockState().getValue(BlockDryingRack.FACING);

                float rotation = 0;

                switch (facing) {
                    default -> poseStack.translate(0.5D, 0.25D, 0.95D);
                    case EAST -> {
                        poseStack.translate(0.05D, 0.25D, 0.5D);
                        poseStack.mulPose(Axis.YP.rotationDegrees(90));
                    }
                    case SOUTH -> {
                        poseStack.translate(0.5D, 0.25D, 0.05D);
                        poseStack.mulPose(Axis.YP.rotationDegrees(180));
                    }
                    case WEST -> {
                        poseStack.translate(0.95D, 0.25D, 0.5D);
                        poseStack.mulPose(Axis.YP.rotationDegrees(270));
                    }
                }

                poseStack.scale(1.5F, 1.5F, 1.5F);

                this.renderedItemStack.render(poseStack, buffer, packedLight, packedOverlay);

                poseStack.popPose();
            }

        }
    }
}

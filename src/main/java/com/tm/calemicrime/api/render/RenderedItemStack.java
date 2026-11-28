package com.tm.calemicrime.api.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public class RenderedItemStack {

    private ItemStack stack = ItemStack.EMPTY;

    public ItemStack getStack() {
        return stack;
    }

    public void setStack(ItemStack stack) {
        this.stack = stack;
    }

    public void render(PoseStack poseStack, MultiBufferSource buffers, Level level, BlockPos lightPos, int light, int overlay) {
        if (!stack.isEmpty()) {
            Minecraft.getInstance().getItemRenderer().renderStatic(
                    stack, ItemDisplayContext.GROUND, light, OverlayTexture.NO_OVERLAY,
                    poseStack, buffers, level, 0
            );
        }
    }

    public void render(PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        Level level = Minecraft.getInstance().level;
        if (level != null) {
            render(poseStack, buffers, level, BlockPos.ZERO, light, overlay);
        }
    }
}

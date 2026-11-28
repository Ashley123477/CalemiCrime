package com.tm.calemicrime.api.screen;

import com.mojang.blaze3d.vertex.PoseStack;
import com.tm.calemicrime.api.menu.MenuBlockBase;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/** Local replacement for CalemiCore's textured container screen base. */
public abstract class ScreenContainerBase<T extends MenuBlockBase> extends AbstractContainerScreen<T> {

    protected ResourceLocation textureLocation;
    private GuiGraphics activeGraphics;

    protected ScreenContainerBase(T menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
    }

    public T getMenu() {
        return menu;
    }

    protected final int getScreenX() {
        return leftPos;
    }

    protected final int getScreenY() {
        return topPos;
    }

    public final int getXSize() {
        return imageWidth;
    }

    public final int getYSize() {
        return imageHeight;
    }

    protected final GuiGraphics getGraphics() {
        return activeGraphics;
    }

    @Override
    public final void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        activeGraphics = guiGraphics;
        ScreenRenderContext.begin(guiGraphics, textureLocation);
        try {
            render(guiGraphics.pose(), mouseX, mouseY, partialTick);
        } finally {
            ScreenRenderContext.end();
            activeGraphics = null;
        }
    }

    /** Compatibility entry point retained while the original screens are migrated. */
    public void render(PoseStack poseStack, int mouseX, int mouseY, float partialTick) {
        super.render(activeGraphics, mouseX, mouseY, partialTick);
        renderTooltip(activeGraphics, mouseX, mouseY);
    }

    @Override
    protected final void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        activeGraphics = guiGraphics;
        renderBg(guiGraphics.pose(), partialTick, mouseX, mouseY);
    }

    /** Compatibility entry point retained while the original screens are migrated. */
    protected void renderBg(PoseStack poseStack, float partialTick, int mouseX, int mouseY) {
        if (textureLocation != null) {
            activeGraphics.blit(textureLocation, leftPos, topPos, 0, 0,
                    imageWidth, imageHeight, 256, 256);
        }
    }
}

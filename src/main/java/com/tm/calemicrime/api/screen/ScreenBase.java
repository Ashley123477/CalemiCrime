package com.tm.calemicrime.api.screen;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;

/** Local replacement for the lightweight CalemiCore item screen base. */
public abstract class ScreenBase extends Screen {

    protected final Player player;
    protected final InteractionHand hand;

    protected ScreenBase(Player player, InteractionHand hand) {
        super(Component.empty());
        this.player = player;
        this.hand = hand;
    }

    protected abstract void drawGuiBackground(PoseStack poseStack, int mouseX, int mouseY);

    protected abstract void drawGuiForeground(PoseStack poseStack, int mouseX, int mouseY);

    protected abstract int getGuiSizeX();

    protected abstract int getGuiSizeY();

    protected abstract boolean canCloseWithInvKey();

    protected final GuiGraphics getGraphics() {
        return ScreenRenderContext.graphics();
    }

    protected final int getScreenX() {
        return (width - getGuiSizeX()) / 2;
    }

    protected final int getScreenY() {
        return (height - getGuiSizeY()) / 2;
    }

    protected final int getXSize() {
        return getGuiSizeX();
    }

    protected final int getYSize() {
        return getGuiSizeY();
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        ScreenRenderContext.begin(guiGraphics, null);
        try {
            renderScreenBackground(guiGraphics, mouseX, mouseY, partialTick);
            drawGuiBackground(guiGraphics.pose(), mouseX, mouseY);
            super.render(guiGraphics, mouseX, mouseY, partialTick);
            drawGuiForeground(guiGraphics.pose(), mouseX, mouseY);
        } finally {
            ScreenRenderContext.end();
        }
    }

    /**
     * Renders whatever stands behind this screen. The default is the vanilla in-world screen
     * background (blurred world + darkening). Screens that behave as in-world overlays — for
     * example a manual the player reads while looking at the world — override this to skip the
     * vanilla blur entirely, leaving the world fully visible behind their own panel.
     */
    protected void renderScreenBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(guiGraphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // A focused text box must receive the inventory key as a typed letter instead of closing the screen.
        boolean typing = getFocused() instanceof net.minecraft.client.gui.components.EditBox box && box.canConsumeInput();
        if (!typing && minecraft != null && minecraft.options.keyInventory.matches(keyCode, scanCode) && canCloseWithInvKey()) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}

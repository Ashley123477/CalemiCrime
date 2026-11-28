package com.tm.calemicrime.api.screen.widget;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/**
 * A compact flat button for the guide's bottom control row: a thin dark fill with a subtle top
 * highlight and bottom shadow instead of the bulky vanilla button texture. Keeps the standard
 * button behaviour (click, focus, narration) while matching the guide's manual styling.
 */
public class FlatButton extends Button {

    public FlatButton(int x, int y, int width, int height, Component message, OnPress onPress) {
        super(x, y, width, height, message, onPress, DEFAULT_NARRATION);
    }

    @Override
    protected void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        boolean hovered = isMouseOver(mouseX, mouseY);
        int x = this.getX();
        int y = this.getY();
        int right = x + this.getWidth();
        int bottom = y + this.getHeight();
        guiGraphics.fill(x, y, right, bottom, hovered ? 0xFF34343F : 0xFF26262F);
        guiGraphics.fill(x, y, right, y + 1, 0xFF45454F);
        guiGraphics.fill(x, bottom - 1, right, bottom, 0xFF3A3A44);
        Font font = Minecraft.getInstance().font;
        int color = hovered ? 0xFFE0E0E8 : 0xFFC4C4CE;
        guiGraphics.drawString(font, this.getMessage(), x + (this.getWidth() - font.width(this.getMessage())) / 2,
                y + (this.getHeight() - 9) / 2, color);
    }
}

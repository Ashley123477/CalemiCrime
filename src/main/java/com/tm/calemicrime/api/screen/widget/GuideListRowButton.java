package com.tm.calemicrime.api.screen.widget;

import com.tm.calemicrime.guide.GuideBookLayout;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;

/**
 * A compact, custom-rendered row for the guide table of contents. It replaces the bulky vanilla
 * button look with a slim guidebook row: quiet by default, a subtle hover fill, and a clear
 * active state (accent bar, filled background, brighter text).
 *
 * <p>Each row clips itself to the guide's scroll viewport while rendering, so partially
 * scrolled rows never draw over the title bar or the fixed bottom row. Mouse hit-testing is
 * restricted to the same visible region, so hover and clicks always match what is drawn.
 */
public class GuideListRowButton extends Button {

    private final int clipMinX;
    private final int clipMinY;
    private final int clipMaxX;
    private final int clipMaxY;
    private final boolean selected;

    public GuideListRowButton(int x, int y, int width, Component message, @Nullable Tooltip tooltip,
                              boolean selected, OnPress onPress,
                              int clipMinX, int clipMinY, int clipMaxX, int clipMaxY) {
        super(x, y, width, GuideBookLayout.LIST_ROW_HEIGHT, message, onPress, DEFAULT_NARRATION);
        setTooltip(tooltip);
        this.selected = selected;
        this.clipMinX = clipMinX;
        this.clipMinY = clipMinY;
        this.clipMaxX = clipMaxX;
        this.clipMaxY = clipMaxY;
    }

    @Override
    protected void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        int minX = Math.max(this.getX(), clipMinX);
        int minY = Math.max(this.getY(), clipMinY);
        int maxX = Math.min(this.getX() + this.getWidth(), clipMaxX);
        int maxY = Math.min(this.getY() + this.getHeight(), clipMaxY);
        if (minX >= maxX || minY >= maxY) {
            return;
        }
        guiGraphics.enableScissor(minX, minY, maxX, maxY);
        try {
            int x = this.getX();
            int y = this.getY();
            int right = x + this.getWidth();
            int bottom = y + this.getHeight();
            boolean hovered = isMouseOver(mouseX, mouseY);
            if (selected) {
                guiGraphics.fill(x, y, right, bottom, 0xFF34344E);
                guiGraphics.fill(x, y, x + 2, bottom, 0xFFE8C16A);
            } else if (hovered) {
                guiGraphics.fill(x, y, right, bottom, 0xFF2E2E3C);
            }
            Font font = Minecraft.getInstance().font;
            int color = selected ? 0xFFF0E2BC : hovered ? 0xFFE8E8F0 : 0xFFC9C9D2;
            int maxWidth = this.getWidth() - 12;
            Component text = this.getMessage();
            if (font.width(text) > maxWidth) {
                String plain = text.getString();
                String truncated = font.plainSubstrByWidth(plain, Math.max(0, maxWidth - font.width("…"))) + "…";
                text = Component.literal(truncated);
            }
            guiGraphics.drawString(font, text, x + 6, y + 2, color);
        } finally {
            guiGraphics.disableScissor();
        }
    }

    @Override
    public boolean isMouseOver(double mouseX, double mouseY) {
        return super.isMouseOver(mouseX, mouseY)
                && mouseX >= clipMinX && mouseY >= clipMinY
                && mouseX < clipMaxX && mouseY < clipMaxY;
    }
}

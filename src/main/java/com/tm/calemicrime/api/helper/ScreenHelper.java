package com.tm.calemicrime.api.helper;

import com.mojang.blaze3d.vertex.PoseStack;
import com.tm.calemicrime.api.screen.ScreenRect;
import com.tm.calemicrime.api.screen.ScreenRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.Arrays;

public final class ScreenHelper {

    private ScreenHelper() {
    }

    public static void drawRect(int textureX, int textureY, ScreenRect rect, int z) {
        GuiGraphics graphics = ScreenRenderContext.graphics();
        ResourceLocation texture = ScreenRenderContext.texture();
        if (texture != null && rect.width > 0 && rect.height > 0) {
            graphics.blit(texture, rect.x, rect.y, textureX, textureY,
                    rect.width, rect.height, 256, 256);
        }
    }

    public static void drawExpandableRect(int textureX, int textureY, ScreenRect rect,
                                          int sourceWidth, int sourceHeight, int z) {
        GuiGraphics graphics = ScreenRenderContext.graphics();
        ResourceLocation texture = ScreenRenderContext.texture();
        if (texture != null && rect.width > 0 && rect.height > 0) {
            graphics.blit(texture, rect.x, rect.y, rect.width, rect.height,
                    textureX, textureY, sourceWidth, sourceHeight, 256, 256);
        }
    }

    public static void drawCenteredString(PoseStack poseStack, int x, int y, int z, int color, Component text) {
        ScreenRenderContext.graphics().drawCenteredString(Minecraft.getInstance().font, text, x, y, color);
    }

    public static void drawHoveringTextBox(PoseStack poseStack, ScreenRect rect, int z,
                                           int mouseX, int mouseY, int color, Component... lines) {
        if (rect.contains(mouseX, mouseY)) {
            ScreenRenderContext.graphics().renderComponentTooltip(
                    Minecraft.getInstance().font, Arrays.asList(lines), mouseX, mouseY);
        }
    }
}

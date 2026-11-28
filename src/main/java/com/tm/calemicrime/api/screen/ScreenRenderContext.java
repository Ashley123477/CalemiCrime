package com.tm.calemicrime.api.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** Rendering state shared by the small local compatibility screen API. */
public final class ScreenRenderContext {

    private static GuiGraphics graphics;
    private static ResourceLocation texture;

    private ScreenRenderContext() {
    }

    public static GuiGraphics graphics() {
        if (graphics == null) {
            throw new IllegalStateException("No GUI is currently being rendered");
        }
        return graphics;
    }

    static void begin(GuiGraphics guiGraphics, ResourceLocation screenTexture) {
        graphics = guiGraphics;
        texture = screenTexture;
    }

    static void end() {
        graphics = null;
        texture = null;
    }

    public static ResourceLocation texture() {
        return texture;
    }
}

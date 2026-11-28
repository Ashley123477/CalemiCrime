package com.tm.calemicrime.api.screen.widget;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;

public class SmoothButton extends Button {

    public int x;
    public int y;

    public SmoothButton(int x, int y, int width, String translationKey, OnPress onPress) {
        super(x, y, width, 20, Component.translatable(translationKey), onPress, DEFAULT_NARRATION);
        this.x = x;
        this.y = y;
    }

    /**
     * Variant for buttons whose label is not a plain translation key — for instance a title that
     * was truncated for the button width. The tooltip (typically the full, untruncated text) is
     * shown while hovering.
     */
    public SmoothButton(int x, int y, int width, Component message, @Nullable Tooltip tooltip, OnPress onPress) {
        super(x, y, width, 20, message, onPress, DEFAULT_NARRATION);
        setTooltip(tooltip);
        this.x = x;
        this.y = y;
    }
}

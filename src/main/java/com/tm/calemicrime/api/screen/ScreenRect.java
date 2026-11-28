package com.tm.calemicrime.api.screen;

public class ScreenRect {
    public final int width;
    public final int height;
    public int x;
    public int y;

    public ScreenRect(int x, int y, int width, int height) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
    }

    public boolean contains(double px, double py) {
        return px >= x && px <= x + width && py >= y && py <= y + height;
    }
}

package com.tm.calemicrime.plots;

import java.util.List;

/** Exact, exclusive-end rental volumes and a separately bounded scene around them. */
public final class PlotPreview {
    public static final int MAX_SIDE = 256, MAX_CELLS = 8 * 1024 * 1024, MAX_REGIONS = 64;
    public static long volume(Box b) { return (long)b.sizeX()*b.sizeY()*b.sizeZ(); }
    public static boolean supported(Box b) { return b.sizeX()<=MAX_SIDE && b.sizeY()<=MAX_SIDE && b.sizeZ()<=MAX_SIDE && volume(b)<=MAX_CELLS; }
    private PlotPreview() {}

    public record Box(int x, int y, int z, int endX, int endY, int endZ) {
        public Box {
            if (x >= endX || y >= endY || z >= endZ
                    || Math.abs((long)x) > 30_000_000 || Math.abs((long)endX) > 30_000_001
                    || Math.abs((long)z) > 30_000_000 || Math.abs((long)endZ) > 30_000_001
                    || y < -2048 || endY > 2048) throw new IllegalArgumentException("Invalid preview bounds");
        }
        public int sizeX() { return endX - x; }
        public int sizeY() { return endY - y; }
        public int sizeZ() { return endZ - z; }
        public boolean contains(int px, int py, int pz) {
            return px >= x && px < endX && py >= y && py < endY && pz >= z && pz < endZ;
        }
        public boolean encloses(Box b) {
            return x <= b.x && y <= b.y && z <= b.z && endX >= b.endX && endY >= b.endY && endZ >= b.endZ;
        }
    }

    public static Box scene(List<Box> regions, int floor, int ceiling) {
        if (regions.isEmpty() || regions.size() > MAX_REGIONS || ceiling <= floor) throw new IllegalArgumentException("Invalid scene");
        int x = regions.stream().mapToInt(Box::x).min().orElseThrow();
        int y = regions.stream().mapToInt(Box::y).min().orElseThrow();
        int z = regions.stream().mapToInt(Box::z).min().orElseThrow();
        int ex = regions.stream().mapToInt(Box::endX).max().orElseThrow();
        int ey = regions.stream().mapToInt(Box::endY).max().orElseThrow();
        int ez = regions.stream().mapToInt(Box::endZ).max().orElseThrow();
        // Include lower floors as well as surrounding walls/street and roof context.
        int sx = ex - x + 32, sz = ez - z + 32;
        int ox = Math.max(-30_000_000, Math.min(30_000_001 - sx, (x + ex - sx) / 2));
        int oz = Math.max(-30_000_000, Math.min(30_000_001 - sz, (z + ez - sz) / 2));
        int sy = Math.min(ceiling - floor, ey - y + 40);
        int oy = Math.max(floor, Math.min(ceiling - sy, y - 8));
        Box scene=new Box(ox, oy, oz, ox + sx, oy + sy, oz + sz);
        if(!supported(scene) || regions.stream().anyMatch(b -> !scene.encloses(b)))
            throw new IllegalArgumentException("This plot exceeds the preview budget (256 blocks per axis / 8 million blocks).");
        return scene;
    }
}

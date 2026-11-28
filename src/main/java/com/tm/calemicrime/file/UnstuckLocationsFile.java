package com.tm.calemicrime.file;

import com.google.gson.reflect.TypeToken;
import com.tm.calemicrime.team.RegionTeam;
import com.tm.calemicrime.util.FileHelper;

import java.util.ArrayList;
import java.util.List;

public class UnstuckLocationsFile {

    public static ArrayList<UnstuckLocation> list;

    public static void init() { reload(); }

    public static boolean reload() {
        try {
            list = FileHelper.readFileOrCreate("UnstuckLocations", new ArrayList<>(), new TypeToken<ArrayList<UnstuckLocation>>(){},
                    entries -> entries.stream().allMatch(entry -> entry != null && entry.worldName != null
                            && net.minecraft.resources.ResourceLocation.tryParse(entry.worldName) != null
                            && entry.x != null && entry.y != null && entry.z != null
                            && Math.abs((long) entry.x) <= 30_000_000 && Math.abs((long) entry.z) <= 30_000_000));
            return true;
        } catch (RuntimeException failure) {
            if (list == null) throw failure;
            com.mojang.logging.LogUtils.getLogger().error("UnstuckLocations reload rejected; keeping previous values", failure);
            return false;
        }
    }

    public static void save() {
        FileHelper.saveToFile("UnstuckLocations", list);
    }

    public static final class UnstuckLocation {

        private final String worldName;
        // Boxed fields distinguish missing JSON coordinates from valid zero coordinates.
        private final Integer x;
        private final Integer y;
        private final Integer z;

        public UnstuckLocation(String worldName, int x, int y, int z) {
            this.worldName = worldName;
            this.x = x;
            this.y = y;
            this.z = z;
        }

        public String getWorldName() {
            return worldName;
        }

        public int getX() {
            return x;
        }

        public int getY() {
            return y;
        }

        public int getZ() {
            return z;
        }
    }
}

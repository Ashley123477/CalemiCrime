package com.tm.calemicrime.util;

import com.tm.calemicrime.main.CCReference;
import java.nio.file.Files;
import java.nio.file.Path;

public final class WorldConfigMigration {
    private WorldConfigMigration() {}

    public static void migrate(Path serverConfigDirectory) {
        if (!Files.isDirectory(serverConfigDirectory)) return;
        String name = CCReference.MOD_ID + "-server.toml";
        ConfigFileMigration.migrateLayout(serverConfigDirectory, name);
    }
}

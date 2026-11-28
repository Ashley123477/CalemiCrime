package com.tm.calemicrime.util;

import com.tm.calemicrime.main.CCReference;
import java.nio.file.Files;
import java.nio.file.Path;

/** Migrates only the world being opened, before NeoForge selects its server config override. */
public final class WorldConfigMigration {
    private WorldConfigMigration() {}

    public static void migrate(Path serverConfigDirectory) {
        // Worlds without overrides must continue to use the instance-wide config.
        if (!Files.isDirectory(serverConfigDirectory)) return;
        String name = CCReference.MOD_ID + "-server.toml";
        ConfigFileMigration.migrateLayout(serverConfigDirectory, name);
    }
}

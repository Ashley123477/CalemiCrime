package com.tm.calemicrime.util;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class ConfigFileMigrationTest {
    @TempDir Path directory;

    @Test
    void movesNumberedTomlBackupsEvenWhenTheirOriginalConfigIsMissing() throws Exception {
        Path old = directory.resolve("config/crime/calemicrime-server.toml");
        Path first = write("config/crime/calemicrime-server-1.toml.bak", "first backup");
        Path tenth = write("config/crime/calemicrime-server-10.toml.bak", "tenth backup");
        Path unrelated = write("config/crime/other-server-1.toml.bak", "other mod");
        Path nonBackup = write("config/crime/calemicrime-server-preview.toml.bak", "not a numbered backup");
        Path target = directory.resolve("config/crime/calemicrime/calemicrime-server.toml");

        ConfigFileMigration.migrate(target, old);

        assertFalse(Files.exists(target));
        assertFalse(Files.exists(first));
        assertFalse(Files.exists(tenth));
        assertEquals("first backup", Files.readString(target.resolveSibling("calemicrime-server-1.toml.bak")));
        assertEquals("tenth backup", Files.readString(target.resolveSibling("calemicrime-server-10.toml.bak")));
        assertEquals("other mod", Files.readString(unrelated));
        assertEquals("not a numbered backup", Files.readString(nonBackup));
    }

    @Test
    void numberedBackupConflictsAreArchivedAndCanonicalBackupsSurviveRepeatRuns() throws Exception {
        Path target = directory.resolve("world/serverconfig/crime/calemicrime/calemicrime-server.toml");
        Path current = write("world/serverconfig/crime/calemicrime/calemicrime-server-1.toml.bak", "canonical backup");
        Path previous = write("world/serverconfig/crime/calemicrime-server-1.toml.bak", "legacy backup");
        Path oldest = write("world/serverconfig/calemicrime-server-1.toml.bak", "oldest backup");

        ConfigFileMigration.migrateLayout(directory.resolve("world/serverconfig"), "calemicrime-server.toml");
        ConfigFileMigration.migrateLayout(directory.resolve("world/serverconfig"), "calemicrime-server.toml");

        assertEquals("canonical backup", Files.readString(current));
        assertEquals("legacy backup", Files.readString(target.resolveSibling("calemicrime-server-1.toml.bak.legacy-1.bak")));
        assertEquals("oldest backup", Files.readString(target.resolveSibling("calemicrime-server-1.toml.bak.legacy-2.bak")));
        assertFalse(Files.exists(previous));
        assertFalse(Files.exists(oldest));
        assertFalse(Files.exists(target.resolveSibling("calemicrime-server-1.toml.bak.legacy-3.bak")));
    }

    @Test
    void migratesBothDefaultTemplatesInsideACustomDefaultsDirectoryWithoutTouchingLiveSettings() throws Exception {
        Path templates = directory.resolve("pack-custom-defaults");
        for (String name : new String[] {"calemicrime-server.toml", "calemicrime-client.toml"}) {
            Path source = write("pack-custom-defaults/crime/" + name, "pack template");
            Path older = write("pack-custom-defaults/" + name, "old template");
            Path live = write("config/crime/calemicrime/" + name, "live settings");

            ConfigFileMigration.migrateLayout(templates, name);

            assertEquals("pack template", Files.readString(templates.resolve("crime/calemicrime/" + name)));
            assertEquals("old template", Files.readString(templates.resolve("crime/calemicrime/" + name + ".legacy-1.bak")));
            assertEquals("live settings", Files.readString(live));
            assertFalse(Files.exists(source));
            assertFalse(Files.exists(older));
        }
    }

    @Test
    void currentDefaultTemplateTakesPrecedenceOverOlderPackTemplates() throws Exception {
        Path root = directory.resolve("defaultconfigs");
        Path current = write("defaultconfigs/crime/calemicrime/calemicrime-server.toml", "current pack template");
        write("defaultconfigs/calemicrime-server.toml", "old template");

        ConfigFileMigration.migrateLayout(root, "calemicrime-server.toml");

        assertEquals("current pack template", Files.readString(current));
        assertEquals("old template", Files.readString(current.resolveSibling("calemicrime-server.toml.legacy-1.bak")));
    }

    @Test
    void movesAllFiveConfigsAndTheirBackupsFromThePreviousLayouts() throws Exception {
        for (String name : new String[] {"LootBoxLoot.json", "RegionTeams.json", "UnstuckLocations.json",
                "calemicrime-server.toml", "calemicrime-client.toml"}) {
            Path old = write((name.endsWith(".json") ? "config/calemicrime/" : "config/") + name, "custom settings");
            Path backup = write(directory.relativize(old) + ".bak", "previous settings");
            Path target = directory.resolve("config/crime/calemicrime/" + name);

            ConfigFileMigration.migrate(target, directory.resolve("config/crime/" + name), old);

            assertEquals("custom settings", Files.readString(target));
            assertEquals("previous settings", Files.readString(target.resolveSibling(name + ".bak")));
            assertFalse(Files.exists(old));
            assertFalse(Files.exists(backup));
        }
    }

    @Test
    void previousCrimeLayoutWinsAndOlderDuplicateIsArchived() throws Exception {
        Path recent = write("config/crime/LootBoxLoot.json", "current loot");
        Path oldest = write("config/calemicrime/LootBoxLoot.json", "old loot");
        Path target = directory.resolve("config/crime/calemicrime/LootBoxLoot.json");

        ConfigFileMigration.migrate(target, recent, oldest);

        assertEquals("current loot", Files.readString(target));
        assertEquals("old loot", Files.readString(target.resolveSibling("LootBoxLoot.json.legacy-1.bak")));
        assertFalse(Files.exists(recent));
        assertFalse(Files.exists(oldest));
    }

    @Test
    void canonicalFileAndExistingArchivesAreNeverOverwrittenAndMigrationIsRepeatable() throws Exception {
        Path target = write("config/crime/calemicrime/calemicrime-server.toml", "canonical");
        Path archive = write("config/crime/calemicrime/calemicrime-server.toml.legacy-1.bak", "earlier archive");
        Path legacy = write("config/crime/calemicrime-server.toml", "recent");
        Path oldest = write("config/calemicrime-server.toml", "original");
        Path unrelated = write("config/crime/other-mod.json", "unrelated");

        ConfigFileMigration.migrate(target, legacy, oldest);
        ConfigFileMigration.migrate(target, legacy, oldest);

        assertEquals("canonical", Files.readString(target));
        assertEquals("earlier archive", Files.readString(archive));
        assertEquals("recent", Files.readString(target.resolveSibling("calemicrime-server.toml.legacy-2.bak")));
        assertEquals("original", Files.readString(target.resolveSibling("calemicrime-server.toml.legacy-3.bak")));
        assertEquals("unrelated", Files.readString(unrelated));
        assertFalse(Files.exists(target.resolveSibling("calemicrime-server.toml.legacy-4.bak")));
    }

    @Test
    void rejectedJsonIsMovedVerbatimForValidationRatherThanReplacedWithDefaults() throws Exception {
        Path legacy = write("config/calemicrime/LootBoxLoot.json", "{malformed α");
        Path target = directory.resolve("config/crime/calemicrime/LootBoxLoot.json");

        ConfigFileMigration.migrate(target, legacy);

        assertEquals("{malformed α", Files.readString(target));
        assertFalse(Files.exists(legacy));
    }

    @Test
    void missingSourcesDoNotCreateConfigsAndDestinationCannotArchiveItself() throws Exception {
        Path target = directory.resolve("config/crime/calemicrime/RegionTeams.json");
        ConfigFileMigration.migrate(target, directory.resolve("config/calemicrime/RegionTeams.json"));
        assertFalse(Files.exists(target));
        Files.writeString(target, "[]");
        ConfigFileMigration.migrate(target, target);
        assertEquals("[]", Files.readString(target));
        assertFalse(Files.exists(target.resolveSibling("RegionTeams.json.legacy-1.bak")));
    }

    private Path write(String relative, String contents) throws Exception {
        Path path = directory.resolve(relative);
        Files.createDirectories(path.getParent());
        return Files.writeString(path, contents);
    }
}

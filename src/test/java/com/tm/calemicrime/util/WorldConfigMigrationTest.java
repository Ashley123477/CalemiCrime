package com.tm.calemicrime.util;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class WorldConfigMigrationTest {
    private static final String NAME = "calemicrime-server.toml";
    @TempDir Path directory;

    @Test
    void migratesEachPreviousWorldLayoutAndItsBackup() throws Exception {
        for (String folder : new String[] {"crime", "calemicrime", ""}) {
            Path root = directory.resolve("world-" + folder).resolve("serverconfig");
            Path source = write(root.resolve(folder).resolve(NAME), "custom gameplay settings");
            Path backup = write(source.resolveSibling(NAME + ".bak"), "previous gameplay settings");

            WorldConfigMigration.migrate(root);

            Path target = root.resolve("crime/calemicrime").resolve(NAME);
            assertEquals("custom gameplay settings", Files.readString(target));
            assertEquals("previous gameplay settings", Files.readString(target.resolveSibling(NAME + ".bak")));
            assertFalse(Files.exists(source));
            assertFalse(Files.exists(backup));
        }
    }

    @Test
    void keepsCanonicalOverrideAndArchivesAllConflictingCopiesWithoutOverwriting() throws Exception {
        Path root = directory.resolve("custom-universe/custom-world/serverconfig");
        Path target = write(root.resolve("crime/calemicrime").resolve(NAME), "canonical");
        write(root.resolve("crime").resolve(NAME), "recent");
        write(root.resolve("calemicrime").resolve(NAME), "older");
        write(root.resolve(NAME), "oldest");
        Path unrelated = write(root.resolve("other-mod-server.toml"), "unrelated");

        WorldConfigMigration.migrate(root);
        WorldConfigMigration.migrate(root);

        assertEquals("canonical", Files.readString(target));
        assertEquals("recent", Files.readString(target.resolveSibling(NAME + ".legacy-1.bak")));
        assertEquals("older", Files.readString(target.resolveSibling(NAME + ".legacy-2.bak")));
        assertEquals("oldest", Files.readString(target.resolveSibling(NAME + ".legacy-3.bak")));
        assertEquals("unrelated", Files.readString(unrelated));
        assertFalse(Files.exists(target.resolveSibling(NAME + ".legacy-4.bak")));
        assertFalse(Files.exists(root.resolve(NAME)));
        assertFalse(Files.exists(root.resolve("crime").resolve(NAME)));
        assertFalse(Files.exists(root.resolve("calemicrime").resolve(NAME)));
    }

    @Test
    void keepsWorldsSeparateAndDoesNotImportGlobalSettings() throws Exception {
        Path first = directory.resolve("saves/first/serverconfig");
        Path second = directory.resolve("saves/second/serverconfig");
        Path global = write(directory.resolve("config/crime/calemicrime").resolve(NAME), "global");
        write(first.resolve(NAME), "first");
        write(second.resolve(NAME), "second");

        WorldConfigMigration.migrate(first);
        assertEquals("first", Files.readString(first.resolve("crime/calemicrime").resolve(NAME)));
        assertEquals("second", Files.readString(second.resolve(NAME)));
        WorldConfigMigration.migrate(second);
        assertEquals("second", Files.readString(second.resolve("crime/calemicrime").resolve(NAME)));
        assertEquals("global", Files.readString(global));
    }

    @Test
    void missingOverridesDoNotGenerateWorldSettings() throws Exception {
        Path root = directory.resolve("world/serverconfig");
        WorldConfigMigration.migrate(root);
        assertFalse(Files.exists(root));
        Files.createDirectories(root);
        WorldConfigMigration.migrate(root);
        assertFalse(Files.exists(root.resolve("crime/calemicrime").resolve(NAME)));
    }

    private Path write(Path path, String contents) throws Exception {
        Files.createDirectories(path.getParent());
        return Files.writeString(path, contents);
    }
}

package com.tm.calemicrime.util;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;
import com.tm.calemicrime.main.CCReference;

/** Consolidates old config files without overwriting settings or discarding duplicate copies. */
public final class ConfigFileMigration {
    private ConfigFileMigration() {}

    /** Shared layout for instance settings, default templates, and world overrides. */
    public static void migrateLayout(Path root, String fileName) {
        migrate(root.resolve(CCReference.CONFIG_FOLDER).resolve(fileName),
                root.resolve("crime").resolve(fileName),
                root.resolve(CCReference.MOD_ID).resolve(fileName), root.resolve(fileName));
    }

    /** The destination wins, followed by the legacy paths in the order supplied. */
    public static void migrate(Path destination, Path... legacyFiles) {
        try {
            Files.createDirectories(destination.getParent());
            for (Path legacyFile : legacyFiles) {
                if (legacyFile.toAbsolutePath().normalize().equals(destination.toAbsolutePath().normalize())) continue;
                relocate(legacyFile, destination);
                relocate(legacyFile.resolveSibling(legacyFile.getFileName() + ".bak"),
                        destination.resolveSibling(destination.getFileName() + ".bak"));
                migrateNumberedTomlBackups(legacyFile, destination);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Could not migrate config to " + destination + "; remaining source files preserved", e);
        }
    }

    private static void migrateNumberedTomlBackups(Path source, Path destination) throws IOException {
        String sourceName = source.getFileName().toString();
        String destinationName = destination.getFileName().toString();
        if (!sourceName.endsWith(".toml") || !destinationName.endsWith(".toml")
                || !Files.isDirectory(source.getParent())) return;
        String sourceStem = sourceName.substring(0, sourceName.length() - 5);
        String destinationStem = destinationName.substring(0, destinationName.length() - 5);
        Pattern numberedBackup = Pattern.compile(Pattern.quote(sourceStem) + "-([1-9][0-9]*)\\.toml\\.bak");
        java.util.List<Path> backups;
        try (var entries = Files.list(source.getParent())) {
            backups = entries.filter(path -> numberedBackup.matcher(path.getFileName().toString()).matches())
                    .sorted().toList();
        }
        for (Path backup : backups) {
            var match = numberedBackup.matcher(backup.getFileName().toString());
            if (match.matches()) {
                relocate(backup, destination.resolveSibling(destinationStem + "-" + match.group(1) + ".toml.bak"));
            }
        }
    }

    private static void relocate(Path source, Path destination) throws IOException {
        if (!Files.isRegularFile(source)) return;
        Path target = destination;
        // Keep every duplicate as an inactive backup beside the canonical file.
        for (int suffix = 1; Files.exists(target); suffix++) {
            target = destination.resolveSibling(destination.getFileName() + ".legacy-" + suffix + ".bak");
        }
        Files.move(source, target);
    }
}

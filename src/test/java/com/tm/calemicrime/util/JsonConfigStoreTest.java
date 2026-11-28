package com.tm.calemicrime.util;

import com.google.gson.reflect.TypeToken;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class JsonConfigStoreTest {
    @TempDir Path directory;
    private final JsonConfigStore store = new JsonConfigStore();
    private final TypeToken<List<String>> type = new TypeToken<>() {};

    private List<String> read(Path file) {
        return store.read(file, List.of("default"), type, values -> values.stream().allMatch(v -> v != null && !v.isBlank()));
    }

    @Test void createsMissingConfigAndRoundTripsUnicode() throws Exception {
        Path file = directory.resolve("nested/config.json");
        assertEquals(List.of("default"), read(file));
        store.write(file, List.of("Crème brûlée", "日本語"));
        assertEquals(List.of("Crème brûlée", "日本語"), read(file));
        assertEquals(List.of("default"), new com.google.gson.Gson().fromJson(Files.readString(file.resolveSibling("config.json.bak")), type));
        try (var files = Files.list(file.getParent())) { assertEquals(2, files.count()); }
    }

    @Test void rejectsMalformedEmptyNullAndInvalidShapesWithoutChangingBytes() throws Exception {
        for (String contents : List.of("", "null", "[", "{}", "[null]", "[\"\"]", "[\"ok\"] []", "['lenient']", "/*comment*/ []")) {
            Path file = directory.resolve("config" + Math.abs(contents.hashCode()) + ".json");
            Files.writeString(file, contents);
            assertThrows(IllegalStateException.class, () -> read(file), contents);
            assertEquals(contents, Files.readString(file));
            assertThrows(IllegalStateException.class, () -> store.write(file, List.of("replacement")));
            assertFalse(Files.exists(file.resolveSibling(file.getFileName() + ".bak")));
        }
    }

    @Test void repairAndReloadUnblocksSaves() throws Exception {
        Path file = directory.resolve("config.json");
        Files.writeString(file, "invalid");
        assertThrows(IllegalStateException.class, () -> read(file));
        Files.delete(file);
        assertThrows(IllegalStateException.class, () -> read(file));
        assertFalse(Files.exists(file), "A rejected config must not be replaced with defaults");
        Files.writeString(file, "[\"repaired\"]");
        assertEquals(List.of("repaired"), read(file));
        store.write(file, List.of("saved"));
        assertEquals(List.of("saved"), read(file));
        assertEquals("[\"repaired\"]", Files.readString(directory.resolve("config.json.bak")));
    }

    @Test void failedBackupPreservesOriginalAndCleansTemporaryFiles() throws Exception {
        Path file = directory.resolve("config.json");
        Files.writeString(file, "[\"original\"]");
        Path backup = Files.createDirectory(directory.resolve("config.json.bak"));
        Files.writeString(backup.resolve("keep"), "occupied");
        assertThrows(IllegalStateException.class, () -> store.write(file, List.of("new")));
        assertEquals("[\"original\"]", Files.readString(file));
        try (var files = Files.list(directory)) { assertEquals(2, files.count()); }
    }
}

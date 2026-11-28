package com.tm.calemicrime.util;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;

/** UTF-8 configuration storage. Failed reads block saves until a successful reload. */
public final class JsonConfigStore {
    private final Gson gson = new GsonBuilder().setPrettyPrinting().serializeNulls().disableHtmlEscaping().create();
    private final Set<Path> unreadable = new HashSet<>();

    public synchronized <T> T read(Path file, T defaults, TypeToken<T> type, Predicate<T> valid) {
        Path path = file.toAbsolutePath().normalize();
        try {
            if (!Files.exists(path)) {
                if (unreadable.contains(path)) throw new IOException("Repair the rejected config before reloading");
                if (!valid.test(defaults)) throw new IOException("Invalid configuration defaults");
                write(path, defaults);
            }
            T value;
            try (var reader = new JsonReader(Files.newBufferedReader(path, StandardCharsets.UTF_8))) {
                reader.setLenient(false);
                // Gson.fromJson temporarily enables lenient parsing; use the adapter directly.
                value = gson.getAdapter(type).read(reader);
                if (reader.peek() != JsonToken.END_DOCUMENT) throw new IOException("Trailing JSON content");
            }
            if (value == null || !valid.test(value)) throw new IOException("Invalid or empty configuration");
            unreadable.remove(path);
            return value;
        } catch (IOException | RuntimeException e) {
            unreadable.add(path);
            throw new IllegalStateException("Could not load " + path + "; file preserved. Repair it and reload.", e);
        }
    }

    public synchronized void write(Path file, Object value) {
        Path path = file.toAbsolutePath().normalize();
        if (unreadable.contains(path)) throw new IllegalStateException("Save blocked for rejected config " + path + "; repair and reload first");
        if (value == null) throw new IllegalArgumentException("Cannot save a null configuration");
        Path temporary = null;
        Path backupTemporary = null;
        try {
            Files.createDirectories(path.getParent());
            temporary = Files.createTempFile(path.getParent(), path.getFileName().toString(), ".tmp");
            Files.writeString(temporary, gson.toJson(value), StandardCharsets.UTF_8);
            try (var channel = FileChannel.open(temporary, StandardOpenOption.WRITE)) { channel.force(true); }
            if (Files.exists(path)) {
                backupTemporary = Files.createTempFile(path.getParent(), path.getFileName().toString(), ".backup.tmp");
                Files.copy(path, backupTemporary, StandardCopyOption.REPLACE_EXISTING);
                replace(backupTemporary, path.resolveSibling(path.getFileName() + ".bak"));
            }
            replace(temporary, path);
        } catch (IOException e) {
            throw new IllegalStateException("Could not save " + path + "; previous data retained in the original file or .bak", e);
        } finally {
            cleanup(temporary);
            cleanup(backupTemporary);
        }
    }

    private static void replace(Path source, Path target) throws IOException {
        try { Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
        catch (AtomicMoveNotSupportedException e) { Files.move(source, target, StandardCopyOption.REPLACE_EXISTING); }
    }

    private static void cleanup(Path path) {
        if (path != null) try { Files.deleteIfExists(path); } catch (IOException ignored) { /* Preserve the original failure. */ }
    }
}

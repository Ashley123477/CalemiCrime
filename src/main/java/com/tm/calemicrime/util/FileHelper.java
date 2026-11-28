package com.tm.calemicrime.util;

import com.google.gson.reflect.TypeToken;
import com.tm.calemicrime.main.CCReference;
import java.nio.file.Path;
import java.util.function.Predicate;
import net.neoforged.fml.loading.FMLPaths;

public class FileHelper {
    private static final JsonConfigStore STORE = new JsonConfigStore();

    /** Consolidate earlier layouts; the previous crime/ config takes precedence over older copies. */
    public static void migrateLegacyConfig(String fileName, Path legacyFile) {
        ConfigFileMigration.migrate(Path.of(CCReference.CONFIG_DIR).resolve(fileName),
                FMLPaths.CONFIGDIR.get().resolve("crime").resolve(fileName),
                FMLPaths.CONFIGDIR.get().resolve(CCReference.MOD_ID).resolve(fileName), legacyFile);
    }

    public static <T> T readFileOrCreate(String name, T defaults, TypeToken<T> type, Predicate<T> valid) {
        migrateLegacyConfig(name + ".json", FMLPaths.CONFIGDIR.get().resolve(CCReference.MOD_ID).resolve(name + ".json"));
        return STORE.read(Path.of(CCReference.CONFIG_DIR).resolve(name + ".json"), defaults, type, valid);
    }

    /** Retained for callers outside this mod; configuration owners should supply a validator. */
    @SuppressWarnings("unchecked")
    public static <T> T readFileOrCreate(String name, T defaults, TypeToken<?> type) {
        return readFileOrCreate(name, defaults, (TypeToken<T>) type, value -> true);
    }

    public static <T> void saveToFile(String name, T data) {
        STORE.write(Path.of(CCReference.CONFIG_DIR).resolve(name + ".json"), data);
    }
}

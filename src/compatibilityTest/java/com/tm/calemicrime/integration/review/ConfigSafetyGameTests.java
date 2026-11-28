package com.tm.calemicrime.integration.review;

import com.tm.calemicrime.file.UnstuckLocationsFile;
import com.tm.calemicrime.main.CCReference;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Runs only in the isolated development GameTest server, never from the shipped mod. */
@GameTestHolder("calemicrime")
@PrefixGameTestTemplate(false)
public final class ConfigSafetyGameTests {
    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty", batch = "configSafety")
    public static void worldOverrideIsMigratedBeforeNeoForgeLoadsSettings(GameTestHelper helper) throws Exception {
        Path root = helper.getLevel().getServer().getWorldPath(new net.minecraft.world.level.storage.LevelResource("serverconfig"));
        String name = "calemicrime-server.toml";
        for (Path old : java.util.List.of(root.resolve("crime"), root.resolve("calemicrime"), root)) {
            helper.assertTrue(!Files.exists(old.resolve(name)), "Legacy world override remains: " + old.resolve(name));
        }
        Path override = root.resolve("crime/calemicrime").resolve(name);
        helper.assertTrue(Boolean.getBoolean("calemicrime.configSafetyTests"), "Use the isolated runGameTestServer fixture");
        helper.assertTrue(Files.isRegularFile(override), "Missing migrated world override fixture");
        helper.assertValueEqual(com.tm.calemicrime.main.CCConfig.server.hazmatSuitRadiationDamageChance.get(), 7311,
                "World override was migrated too late to be loaded during startup");
        helper.assertTrue(Files.readString(override).contains("hazmatSuitRadiationDamageChance = 7311"), "Wrong world override won");
        helper.assertTrue(Files.readString(override.resolveSibling(name + ".legacy-1.bak")).contains("7312"), "Conflicting world override lost");
        java.util.List<Path> backups;
        try (var files = Files.list(override.getParent())) {
            backups = files.filter(path -> path.getFileName().toString().matches("calemicrime-server-[1-9][0-9]*\\.toml\\.bak")).toList();
        }
        boolean preservedBackup = false;
        for (Path backup : backups) preservedBackup |= Files.readString(backup).contains("world numbered backup");
        helper.assertTrue(preservedBackup, "Numbered world backup missing after NeoForge config correction");
        Path template = net.neoforged.fml.loading.FMLPaths.GAMEDIR.get()
                .resolve(net.neoforged.fml.loading.FMLConfig.defaultConfigPath()).resolve("crime/calemicrime").resolve(name);
        helper.assertTrue(Files.readString(template).contains("hazmatSuitRadiationDamageChance = 7301"), "Default template was not migrated");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty", batch = "configSafety")
    public static void startupConsolidatesConfigsIntoTheModDirectory(GameTestHelper helper) {
        Path root = net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get();
        Path destination = root.resolve("crime/calemicrime");
        for (String name : java.util.List.of("LootBoxLoot.json", "RegionTeams.json", "UnstuckLocations.json",
                "calemicrime-server.toml", "calemicrime-client.toml")) {
            // SERVER may use a world override; CLIENT configs are generated only by a client process.
            if (name.endsWith(".json")) {
                helper.assertTrue(Files.isRegularFile(destination.resolve(name)), "Missing consolidated config: " + name);
            }
            for (Path old : java.util.List.of(root.resolve("crime"), root.resolve("calemicrime"), root)) {
                helper.assertTrue(!Files.exists(old.resolve(name)), "Active duplicate remains: " + old.resolve(name));
            }
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty", batch = "configSafety")
    public static void rejectedReloadKeepsLiveValuesAndProtectsTheFileUntilRepaired(GameTestHelper helper) throws Exception {
        helper.assertTrue(Boolean.getBoolean("calemicrime.configSafetyTests"), "Use the isolated runGameTestServer task for config file tests");
        Path file = Path.of(CCReference.CONFIG_DIR).resolve("UnstuckLocations.json");
        byte[] original = Files.readAllBytes(file);
        var previous = UnstuckLocationsFile.list;
        try {
            for (String contents : java.util.List.of("null", "[null]", "[", "[{\"worldName\":\"bad dimension!\"}]", "[{\"worldName\":\"minecraft:overworld\"}]")) {
                Files.writeString(file, contents);
                helper.assertTrue(!UnstuckLocationsFile.reload(), "Invalid reload was reported as successful");
                helper.assertTrue(UnstuckLocationsFile.list == previous, "Rejected reload replaced active values");
                boolean rejected = false;
                try { UnstuckLocationsFile.save(); } catch (IllegalStateException expected) { rejected = true; }
                helper.assertTrue(rejected, "Save overwrote a rejected config");
                helper.assertValueEqual(Files.readString(file), contents, "Rejected file was modified");
            }
            Files.write(file, original);
            helper.assertTrue(UnstuckLocationsFile.reload(), "Repaired config did not reload");
            UnstuckLocationsFile.save();
            helper.assertTrue(Files.isRegularFile(file.resolveSibling("UnstuckLocations.json.bak")), "Safe save did not create a backup");
            helper.succeed();
        } finally {
            Files.write(file, original);
            UnstuckLocationsFile.reload();
            UnstuckLocationsFile.list = previous;
        }
    }
}

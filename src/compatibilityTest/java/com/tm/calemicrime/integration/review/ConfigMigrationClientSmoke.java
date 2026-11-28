package com.tm.calemicrime.integration.review;

import com.google.gson.GsonBuilder;
import com.tm.calemicrime.main.CCConfig;
import com.tm.calemicrime.main.CCReference;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Records actual integrated-server values during the isolated, manually operated client smoke test. */
@EventBusSubscriber(modid = CCReference.MOD_ID, value = Dist.CLIENT)
public final class ConfigMigrationClientSmoke {
    private static MinecraftServer observedServer;
    private static int ticks;
    private static int session;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) throws Exception {
        if (!Boolean.getBoolean("calemicrime.configSmokeClient")) return;
        Minecraft client = Minecraft.getInstance();
        MinecraftServer server = client.getSingleplayerServer();
        if (server != observedServer) {
            observedServer = server;
            ticks = 0;
        }
        if (server == null || client.player == null || client.level == null || ++ticks != 100) return;
        var values = new LinkedHashMap<String, Object>();
        values.put("world", server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().toString());
        values.put("hazmatSuitRadiationDamageChance", CCConfig.server.hazmatSuitRadiationDamageChance.get());
        values.put("drugVisualIntensity", CCConfig.drugVisualIntensity.get());
        values.put("clientLevelLoaded", true);
        values.put("clientPlayerPresent", true);
        values.put("integratedServerRunning", server.isRunning());
        Path result = Path.of("config-smoke-session-" + ++session + ".json");
        Files.writeString(result, new GsonBuilder().setPrettyPrinting().create().toJson(values));
        com.mojang.logging.LogUtils.getLogger().info("Config migration smoke values: {}", values);
    }
}

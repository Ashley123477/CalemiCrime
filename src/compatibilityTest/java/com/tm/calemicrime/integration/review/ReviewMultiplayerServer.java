package com.tm.calemicrime.integration.review;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.nio.file.Files;
import java.nio.file.Path;

/** Dev-only fixture; never included in the release or enabled in ordinary runs. */
@EventBusSubscriber(modid = "calemicrime")
public final class ReviewMultiplayerServer {
    @SubscribeEvent
    public static void stopCompletedFixture(ServerTickEvent.Post event) {
        if (!Boolean.getBoolean("calemicrime.reviewMultiplayer")) return;
        Path evidence = Path.of(System.getProperty("calemicrime.reviewEvidence")).toAbsolutePath().normalize();
        if (Files.exists(evidence.resolve("multiplayer-complete.txt")) || Files.exists(evidence.resolve("multiplayer-failure.txt"))) {
            event.getServer().halt(false);
        }
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) throws Exception {
        if (!Boolean.getBoolean("calemicrime.reviewMultiplayer") || !(event.getEntity() instanceof ServerPlayer player)) return;
        Path evidence = Path.of(System.getProperty("calemicrime.reviewEvidence")).toAbsolutePath().normalize();
        Path fixture = evidence.resolve("run-server/review-world/datapacks/guide-review/data/review/guide/probe.json");
        if (!fixture.startsWith(evidence) || !Files.exists(fixture)) throw new IllegalStateException("Missing isolated multiplayer fixture");
        // Initial play synchronization already carries A. The subsequent real /reload must load B.
        Files.writeString(fixture, definition("Server B"));
        player.server.getPlayerList().op(player.getGameProfile());
    }

    public static String definition(String message) {
        return "{\"id\":\"multiplayer_probe\",\"title\":\"Server guide\",\"order\":-100,\"entries\":[{\"id\":\"entry\",\"title\":\"Probe\",\"pages\":[{\"title\":\"Probe\",\"blocks\":[{\"type\":\"paragraph\",\"text\":\"" + message + "\"}]}]}]}";
    }
}

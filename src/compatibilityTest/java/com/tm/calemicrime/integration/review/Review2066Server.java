package com.tm.calemicrime.integration.review;

import com.tm.calemicrime.loot.LootRewardSessions;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/** Isolated dedicated-server fixture, excluded from the release JAR. */
@EventBusSubscriber(modid = "calemicrime")
public final class Review2066Server {
    private static String previous = "";
    private static UUID token;
    private static int before;

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post event) throws Exception {
        if (!Boolean.getBoolean("calemicrime.review2066")) return;
        Path evidence = Path.of(System.getProperty("calemicrime.review2066Evidence"));
        if (Files.exists(evidence.resolve("client-failed.txt")) || Files.exists(evidence.resolve("client-passed.txt"))) {
            event.getServer().halt(false); return;
        }
        Path actionFile = evidence.resolve("action.txt");
        if (!Files.exists(actionFile) || event.getServer().getPlayerList().getPlayers().isEmpty()) return;
        String action = Files.readString(actionFile).trim();
        if (action.equals(previous)) return;
        previous = action;
        ServerPlayer player = event.getServer().getPlayerList().getPlayers().getFirst();
        player.setGameMode(GameType.CREATIVE);
        try {
            if (action.startsWith("open")) {
                before = diamonds(player);
                token = Review2066GameTests.beginBox(player);
            } else if (action.startsWith("verify")) {
                if (diamonds(player) != before + 1) throw new AssertionError("Expected one reward for " + action + "; before=" + before + ", after=" + diamonds(player));
                if (LootRewardSessions.redeem(player, token)) throw new AssertionError("Settled token replayed: " + action);
                LootRewardSessions.settlePending(player);
                if (diamonds(player) != before + 1) throw new AssertionError("Repeated settlement duplicated reward");
            }
            Files.writeString(evidence.resolve("reply.txt"), action);
        } catch (Throwable failure) {
            Files.writeString(evidence.resolve("server-failed.txt"), failure.toString());
            throw failure;
        }
    }

    private static int diamonds(ServerPlayer player) {
        return player.getInventory().countItem(Items.DIAMOND) + player.serverLevel().getEntitiesOfClass(ItemEntity.class,
                player.getBoundingBox().inflate(20), entity -> entity.getItem().is(Items.DIAMOND))
                .stream().mapToInt(entity -> entity.getItem().getCount()).sum();
    }
}

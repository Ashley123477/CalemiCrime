package com.tm.calemicrime.integration.review;

import com.tm.calemicrime.client.screen.ScreenLootBox;
import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.nio.file.Files;
import java.nio.file.Path;

/** Real connections and screen lifecycle; runs only in the reserved review fixture. */
@EventBusSubscriber(modid = "calemicrime", value = Dist.CLIENT)
public final class Review2066Client {
    private static int phase, ticks;
    private static long deadline;
    private static ClientQuestFile firstFile;
    private static final StringBuilder results = new StringBuilder();

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) throws Exception {
        if (!Boolean.getBoolean("calemicrime.review2066")) return;
        var mc = Minecraft.getInstance();
        var evidence = Path.of(System.getProperty("calemicrime.review2066Evidence"));
        try {
            mc.options.pauseOnLostFocus = false;
            if (mc.getOverlay() == null && mc.screen instanceof AccessibilityOnboardingScreen) mc.setScreen(new TitleScreen());
            if (phase == 0 && mc.getOverlay() == null && mc.screen instanceof TitleScreen) {
                deadline = System.currentTimeMillis() + 240000;
                phase = 1; connect(mc);
            }
            if (phase > 0 && phase < 13 && System.currentTimeMillis() > deadline) throw new AssertionError("Client timed out in phase " + phase);
            if (Files.exists(evidence.resolve("server-failed.txt"))) throw new AssertionError(Files.readString(evidence.resolve("server-failed.txt")));
            ticks++;
            if ((phase == 1 || phase == 12) && mc.player != null && mc.level != null && mc.getOverlay() == null
                    && ClientQuestFile.INSTANCE != null && ClientQuestFile.INSTANCE.selfTeamData != null && ticks > 40) {
                if (!ClientQuestFile.INSTANCE.selfTeamData.getTeamId().equals(mc.player.getUUID())) throw new AssertionError("Login did not install personal quest data");
                results.append(phase == 1 ? "Fresh" : "Returning").append(" network login installed full quest file and personal team data.\n");
                if (phase == 12) {
                    if (ClientQuestFile.INSTANCE == firstFile) throw new AssertionError("Reconnect did not replace the full quest file");
                    results.append("Disconnect settled the unclaimed box exactly once; replay and repeated settlement rejected.\n");
                    Files.writeString(evidence.resolve("client-passed.txt"), results.toString());
                    phase = 13; mc.disconnect(new TitleScreen()); mc.stop(); return;
                }
                firstFile = ClientQuestFile.INSTANCE;
                action(evidence, "open-1"); phase = 2; ticks = 0;
            } else if (phase == 2 && mc.screen instanceof ScreenLootBox) {
                // setScreen invokes removed(), without onClose(). Do this before animation or timeout.
                mc.setScreen(new ChatScreen("")); phase = 3; ticks = 0;
            } else if (phase == 3 && ticks == 30) {
                action(evidence, "verify-1");
            } else if (phase == 3 && replied(evidence, "verify-1")) {
                results.append("Screen replacement redeemed exactly once before the server timeout.\n");
                action(evidence, "open-2"); phase = 4; ticks = 0;
            } else if (phase == 4 && mc.screen instanceof ScreenLootBox) {
                phase = 5; ticks = 0;
            } else if (phase == 5 && !(mc.screen instanceof ScreenLootBox) && ticks > 145) {
                action(evidence, "verify-2"); phase = 6;
            } else if (phase == 6 && replied(evidence, "verify-2")) {
                results.append("Normal animation plus screen removal redeemed exactly once.\n");
                action(evidence, "open-3"); phase = 7; ticks = 0;
            } else if (phase == 7 && mc.screen instanceof ScreenLootBox screen) {
                // Simulate a missing client claim; the authoritative server must finish it.
                suppressClaim(screen); mc.setScreen(null); phase = 8; ticks = 0;
            } else if (phase == 8 && ticks == 220) {
                action(evidence, "verify-3");
            } else if (phase == 8 && replied(evidence, "verify-3")) {
                results.append("Missing client claim settled automatically after ten seconds; next box remained usable.\n");
                action(evidence, "open-4"); phase = 9; ticks = 0;
            } else if (phase == 9 && mc.screen instanceof ScreenLootBox screen) {
                suppressClaim(screen); mc.disconnect(new TitleScreen()); phase = 10; ticks = 0;
            } else if (phase == 10 && ticks > 30 && mc.screen instanceof TitleScreen) {
                connect(mc); phase = 11; ticks = 0;
            } else if (phase == 11 && mc.player != null && ticks > 40) {
                action(evidence, "verify-4");
                phase = 12; ticks = 0;
            }
            if (phase == 12 && !replied(evidence, "verify-4")) ticks = 0;
        } catch (Throwable failure) {
            Files.writeString(evidence.resolve("client-failed.txt"), failure.toString());
            phase = 13; mc.stop(); throw failure;
        }
    }

    private static void suppressClaim(ScreenLootBox screen) throws Exception {
        var flag = ScreenLootBox.class.getDeclaredField("redemptionRequested"); flag.setAccessible(true); flag.setBoolean(screen, true);
    }
    private static void action(Path evidence, String value) throws Exception { Files.writeString(evidence.resolve("action.txt"), value); }
    private static boolean replied(Path evidence, String value) throws Exception {
        return Files.exists(evidence.resolve("reply.txt")) && value.equals(Files.readString(evidence.resolve("reply.txt")).trim());
    }
    private static void connect(Minecraft mc) {
        String address = "127.0.0.1:25587";
        ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(address),
                new ServerData("Isolated review 2066", address, ServerData.Type.OTHER), false, null);
    }
}

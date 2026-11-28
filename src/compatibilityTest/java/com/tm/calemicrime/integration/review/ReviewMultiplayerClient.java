package com.tm.calemicrime.integration.review;

import com.tm.calemicrime.client.screen.GuideBookScreen;
import com.tm.calemicrime.guide.GuideBlock;
import com.tm.calemicrime.guide.GuideBookData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.world.InteractionHand;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.nio.file.Files;
import java.nio.file.Path;

/** Two network connections to a separate dedicated server; checks UI and disconnect isolation. */
@EventBusSubscriber(modid = "calemicrime", value = Dist.CLIENT)
public final class ReviewMultiplayerClient {
    private static int phase, ticks;
    private static long deadline;
    private static int reloadTick;
    private static Object initialSegments;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) throws Exception {
        if (!Boolean.getBoolean("calemicrime.reviewMultiplayer")) return;
        Minecraft mc = Minecraft.getInstance();
        mc.options.pauseOnLostFocus = false;
        if (mc.getOverlay() == null && mc.screen instanceof AccessibilityOnboardingScreen) mc.setScreen(new TitleScreen());
        if (phase == 0 && mc.getOverlay() == null && mc.screen instanceof TitleScreen) {
            if (!GuideBookData.clientBook().categories().isEmpty()) throw new AssertionError("Fresh multiplayer client has stale guide");
            deadline = System.currentTimeMillis() + 240000;
            phase = 1;
            connect(mc);
        }
        if (mc.player != null && mc.level != null && mc.getOverlay() == null) {
            ticks++;
            String message = message();
            if (phase == 1 && "Server A".equals(message) && ticks > 30) {
                if (!GuideBookData.book().categories().isEmpty()) throw new AssertionError("Client unexpectedly has integrated/server data");
                if (GuideBookData.clientBook().categories().size() < 2) throw new AssertionError("Bundled categories missing");
                GuideBookScreen screen = new GuideBookScreen(mc.player, InteractionHand.MAIN_HAND);
                mc.setScreen(screen);
                invoke(screen, "openCategory", "multiplayer_probe");
                invoke(screen, "openEntry", "entry");
                var layout = GuideBookScreen.class.getDeclaredMethod("ensureLayout");
                layout.setAccessible(true);
                layout.invoke(screen);
                initialSegments = field(screen, "segments");
                Files.writeString(root().resolve("multiplayer-initial.txt"), "Separate client received server-only A plus bundled categories; guide screen opened.\n");
                mc.player.connection.sendUnsignedCommand("reload");
                reloadTick = ticks;
                phase = 2;
            } else if (phase == 2 && "Server B".equals(message) && ticks > reloadTick + 30) {
                if (!(mc.screen instanceof GuideBookScreen screen) || field(screen, "displayedBook") != GuideBookData.clientBook()
                        || field(screen, "segments") == initialSegments) throw new AssertionError("Open reader retained pre-reload content");
                Files.writeString(root().resolve("multiplayer-reload.txt"), "Real server /reload synchronized server-only B and rebuilt the open reader's cached content.\n");
                phase = 3;
                mc.disconnect(new TitleScreen());
            } else if (phase == 4 && "Server B".equals(message) && ticks > 30) {
                Files.writeString(root().resolve("multiplayer-reconnect.txt"), "Disconnect cleared guide; second network connection installed B.\n");
                phase = 5;
            }
            if (phase == 5 && ReviewClientFeatures.tick(mc, root())) {
                Files.writeString(root().resolve("multiplayer-complete.txt"), "All isolated multiplayer and rendering fixtures passed.\n");
                phase = 6;
                mc.disconnect(new TitleScreen());
                mc.stop();
            }
        }
        if (phase == 3 && mc.player == null && mc.getOverlay() == null && mc.screen instanceof TitleScreen) {
            if (!GuideBookData.clientBook().categories().isEmpty()) throw new AssertionError("Disconnect retained server guide");
            Files.writeString(root().resolve("multiplayer-disconnect.txt"), "Guide client snapshot cleared on disconnect.\n");
            phase = 4;
            ticks = 0;
            connect(mc);
        }
        if (phase > 0 && phase < 6 && System.currentTimeMillis() > deadline) {
            Files.writeString(root().resolve("multiplayer-failure.txt"), "Timed out in phase " + phase + ", guide=" + message() + ", screen=" + mc.screen);
            mc.stop();
        }
    }

    private static String message() {
        var entry = GuideBookData.clientBook().entry("multiplayer_probe", "entry").orElse(null);
        return entry == null ? "missing" : ((GuideBlock.Paragraph) entry.pages().getFirst().blocks().getFirst()).text();
    }

    private static void connect(Minecraft mc) {
        String address = "127.0.0.1:25586";
        ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(address),
                new ServerData("Isolated guide review", address, ServerData.Type.OTHER), false, null);
    }

    private static Path root() { return Path.of(System.getProperty("calemicrime.reviewEvidence")); }

    private static Object field(GuideBookScreen screen, String name) throws Exception {
        var field = GuideBookScreen.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(screen);
    }

    private static void invoke(GuideBookScreen screen, String method, String value) throws Exception {
        var operation = GuideBookScreen.class.getDeclaredMethod(method, String.class);
        operation.setAccessible(true);
        operation.invoke(screen, value);
    }
}

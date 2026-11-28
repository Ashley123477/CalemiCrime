package com.tm.calemicrime.packet;

import com.mojang.authlib.GameProfile;
import com.tm.calemicrime.cannabis.CannabisCatalog;
import com.tm.calemicrime.cannabis.knowledge.CannabisKnowledge;
import com.tm.calemicrime.init.InitItems;
import java.lang.reflect.Proxy;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.handling.IPayloadContext;

@GameTestHolder("calemicrime")
@PrefixGameTestTemplate(false)
public final class NotebookRequestGameTests {
    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void notebookOnlySyncsAuthorizedChangesToTheRequestingPlayer(GameTestHelper helper) {
        var profile = new GameProfile(UUID.randomUUID(), "NotebookTest");
        var player = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(), profile, ClientInformation.createDefault());
        var snapshots = new AtomicInteger();
        player.connection = new ServerGamePacketListenerImpl(player.server, new Connection(PacketFlow.SERVERBOUND), player,
                CommonListenerCookie.createInitial(profile, false)) {
            @Override public void send(Packet<?> packet) {
                if (packet instanceof ClientboundCustomPayloadPacket custom && custom.payload() instanceof PacketCannabisKnowledge) snapshots.incrementAndGet();
            }
            @Override public boolean hasChannel(ResourceLocation id) { return true; }
        };
        var knowledge = CannabisKnowledge.get(player.server);
        knowledge.acquire(player.getUUID(), "blueberry");
        IPayloadContext payloadContext = (IPayloadContext) Proxy.newProxyInstance(IPayloadContext.class.getClassLoader(),
                new Class<?>[]{IPayloadContext.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "player" -> player;
                    case "enqueueWork" -> { ((Runnable) args[0]).run(); yield CompletableFuture.completedFuture(null); }
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        var context = new NetworkEvent.Context(payloadContext);
        try {
            new PacketCannabisNotebookAction(0, "blueberry").handle(() -> context);
            helper.assertTrue(knowledge.view(player.getUUID(), CannabisCatalog.server()).bookmarks().isEmpty(), "Bookless request changed preferences");
            helper.assertValueEqual(snapshots.get(), 0, "Bookless request sent a snapshot");
            player.getInventory().setItem(0, new ItemStack(InitItems.CANNABIS_FIELD_GUIDE.get()));
            RequestLimits.NOTEBOOK.remove(player.getUUID());
            new PacketCannabisNotebookAction(0, "unknown_cultivar").handle(() -> context);
            helper.assertValueEqual(snapshots.get(), 0, "No-op request sent a full knowledge snapshot");
            RequestLimits.NOTEBOOK.remove(player.getUUID());
            new PacketCannabisNotebookAction(0, "blueberry").handle(() -> context);
            helper.assertTrue(knowledge.view(player.getUUID(), CannabisCatalog.server()).bookmarks().contains("blueberry"), "Authorized bookmark was not saved");
            helper.assertValueEqual(snapshots.get(), 1, "Changed bookmark did not send exactly one snapshot");
            helper.succeed();
        } finally { RequestLimits.NOTEBOOK.remove(player.getUUID()); }
    }
}

package com.tm.calemicrime.integration.review;

import com.mojang.authlib.GameProfile;
import com.tm.calemicrime.block.BlockPsilocybinMushroom;
import com.tm.calemicrime.blockentity.BlockEntityRadiationProjector;
import com.tm.calemicrime.blockentity.RadiationProjectorAccess;
import com.tm.calemicrime.effect.PostEffectOwnership;
import com.tm.calemicrime.file.LootBoxFile;
import com.tm.calemicrime.guide.*;
import com.tm.calemicrime.init.InitItems;
import com.tm.calemicrime.item.ItemRegionWand;
import com.tm.calemicrime.main.CCConfig;
import com.tm.calemicrime.packet.PacketGuideBookSync;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

@GameTestHolder("calemicrime")
@PrefixGameTestTemplate(false)
public final class ReviewFixGameTests {
    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void projectorRequiresAuthorizedNearbyLiveEditingSession(GameTestHelper h) {
        BlockEntityRadiationProjector projector = projector(h);
        TestPlayer player = player(h, projector.getBlockPos());
        BlockPos pos = projector.getBlockPos(), offset = BlockPos.ZERO, size = new BlockPos(2, 2, 2);
        h.assertFalse(RadiationProjectorAccess.applyPacket(player, "syncregion", pos, offset, size, 2), "Packet without editor session accepted");
        player.permitted = false;
        h.assertFalse(RadiationProjectorAccess.beginEditing(player, projector), "Non-operator editor accepted");
        player.permitted = true;
        player.setGameMode(GameType.SURVIVAL);
        h.assertFalse(RadiationProjectorAccess.beginEditing(player, projector), "Survival editor accepted");
        player.setGameMode(GameType.CREATIVE);
        h.assertTrue(RadiationProjectorAccess.beginEditing(player, projector), "Authorized editor rejected");
        var before = projector.saveWithoutMetadata(h.getLevel().registryAccess());
        var chunk = h.getLevel().getChunkAt(pos);
        chunk.setUnsaved(false);
        for (float strength : new float[]{Float.NaN, Float.POSITIVE_INFINITY, -1, 1001}) {
            h.assertFalse(RadiationProjectorAccess.applyPacket(player, "syncregion", pos, offset, size, strength), "Invalid strength accepted");
        }
        h.assertFalse(RadiationProjectorAccess.applyPacket(player, "unknown", pos, offset, size, 2), "Unknown command accepted");
        h.assertFalse(RadiationProjectorAccess.applyPacket(player, "syncregion", pos, offset, BlockPos.ZERO, 2), "Zero size accepted");
        h.assertFalse(RadiationProjectorAccess.applyPacket(player, "syncregion", pos, new BlockPos(Integer.MAX_VALUE, 0, 0), size, 2), "Overflow region accepted");
        h.assertFalse(RadiationProjectorAccess.applyPacket(player, "syncregion", pos.above(), offset, size, 2), "Wrong target accepted");
        player.setPos(pos.getX() + 40, pos.getY(), pos.getZ());
        h.assertFalse(RadiationProjectorAccess.applyPacket(player, "syncregion", pos, offset, size, 2), "Distant edit accepted");
        h.assertValueEqual(projector.saveWithoutMetadata(h.getLevel().registryAccess()), before, "Rejected edits mutated state");
        h.assertFalse(chunk.isUnsaved(), "Rejected edits dirtied chunk");
        player.setPos(pos.getX(), pos.getY(), pos.getZ());
        h.assertTrue(RadiationProjectorAccess.applyPacket(player, "syncregion", pos, offset, size, 2), "Valid edit rejected");
        h.assertTrue(chunk.isUnsaved(), "Accepted edit did not persist");
        h.assertValueEqual(projector.getRadiationStrength(), 2F, "Accepted strength lost");
        h.getLevel().removeBlockEntity(pos);
        h.getLevel().setBlockEntity(new BlockEntityRadiationProjector(pos, h.getLevel().getBlockState(pos)));
        h.assertFalse(RadiationProjectorAccess.applyPacket(player, "syncregion", pos, offset, size, 2), "Stale entity session accepted");
        h.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void wandEditsDirtyChunkRoundTripAndProduceClientUpdate(GameTestHelper h) {
        BlockEntityRadiationProjector projector = projector(h);
        TestPlayer player = player(h, projector.getBlockPos());
        ItemStack wand = new ItemStack(InitItems.REGION_WAND.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, wand);
        BlockPos first = projector.getBlockPos().offset(-2, -1, -3), second = projector.getBlockPos().offset(3, 2, 4);
        ItemRegionWand.setPosition(wand, 1, new com.tm.calemicrime.api.Location(h.getLevel(), second));
        ItemRegionWand.setPosition(wand, 2, new com.tm.calemicrime.api.Location(h.getLevel(), first));
        var context = new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(projector.getBlockPos()), Direction.UP, projector.getBlockPos(), false));
        var chunk = h.getLevel().getChunkAt(projector.getBlockPos());
        chunk.setUnsaved(false);
        h.assertTrue(wand.getItem().useOn(context).consumesAction(), "Wand edit rejected");
        h.assertTrue(chunk.isUnsaved(), "Wand edit did not dirty chunk");
        h.assertValueEqual(projector.getRegionSize().getBlockPos(), new BlockPos(6, 4, 8), "Inclusive/reversed corners changed");
        var saved = projector.saveWithoutMetadata(h.getLevel().registryAccess());
        var restored = new BlockEntityRadiationProjector(projector.getBlockPos(), projector.getBlockState());
        restored.loadWithComponents(saved, h.getLevel().registryAccess());
        h.assertValueEqual(restored.getRegionOffset().getBlockPos(), projector.getRegionOffset().getBlockPos(), "Saved offset lost");
        h.assertValueEqual(restored.getRegionSize().getBlockPos(), projector.getRegionSize().getBlockPos(), "Saved size lost");
        var update = projector.getUpdatePacket().getTag();
        restored.loadWithComponents(update, h.getLevel().registryAccess());
        h.assertValueEqual(restored.getRegionSize().getBlockPos(), new BlockPos(6, 4, 8), "Client update lost region");
        chunk.setUnsaved(false);
        player.permitted = false;
        h.assertFalse(wand.getItem().useOn(context).consumesAction(), "Unauthorized wand edit accepted");
        h.assertFalse(chunk.isUnsaved(), "Unauthorized wand dirtied chunk");
        h.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void mushroomConfigAndTickBoundAgree(GameTestHelper h) {
        h.assertFalse(CCConfig.drugs.mushroomGrowTime.getSpec().test(0), "Config accepts zero");
        h.assertFalse(CCConfig.drugs.mushroomGrowTime.getSpec().test(-1), "Config accepts negative bound");
        for (int input : new int[]{Integer.MIN_VALUE, -1, 0, 1, 150, Integer.MAX_VALUE}) {
            int safe = BlockPsilocybinMushroom.safeGrowthBound(input);
            int draw = RandomSource.create(2042).nextInt(safe);
            h.assertTrue(draw >= 0 && draw < safe, "Unsafe runtime growth bound");
        }
        h.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void sparseLootPoolsKeepRarityAndGroupWeighting(GameTestHelper h) {
        var common = new LootBoxFile.LootEntry("sparse", "shared", "minecraft:dirt", 1, 0);
        var rare = new LootBoxFile.LootEntry("sparse", "shared", "minecraft:diamond", 1, 2);
        var bad = new LootBoxFile.LootEntry("sparse", "broken", "missing:item", 1, 4);
        var random = RandomSource.create(2042);
        for (int i = 0; i < 1024; i++) h.assertTrue(LootBoxFile.selectReward(List.of(common, bad), "sparse", random) == common, "Sparse pool failed");
        int rares = 0;
        for (int i = 0; i < 10000; i++) if (LootBoxFile.selectReward(List.of(common, rare, bad), "sparse", random) == rare) rares++;
        h.assertTrue(rares > 2050 && rares < 2550, "50:15 rarity weighting lost: " + rares);
        var secondGroup = new LootBoxFile.LootEntry("sparse", "other", "minecraft:stone", 1, 0);
        var sameGroup = new LootBoxFile.LootEntry("sparse", "shared", "minecraft:cobblestone", 1, 0);
        int others = 0;
        for (int i = 0; i < 10000; i++) if (LootBoxFile.selectReward(List.of(common, sameGroup, secondGroup), "sparse", random) == secondGroup) others++;
        h.assertTrue(others > 4700 && others < 5300, "Uniform group weighting lost: " + others);
        h.assertTrue(LootBoxFile.selectReward(List.of(bad), "sparse", random) == null, "Invalid-only pool selectable");
        h.assertTrue(LootBoxFile.selectReward(List.of(common), "absent", random) == null, "Other pool leaked");
        h.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void guideWirePreservesAllBlocksReloadAndDisconnect(GameTestHelper h) {
        GuideBook a = probe("Server A"), b = probe("Server B");
        GuideBookState state = new GuideBookState();
        state.installServer(a);
        h.assertValueEqual(state.client(), GuideBook.EMPTY, "Server memory leaked into client");
        state.installClient(roundTrip(a));
        h.assertValueEqual(state.client(), a, "Network lost guide blocks");
        state.installServer(b);
        h.assertValueEqual(state.client(), a, "Reload bypassed packet lifecycle");
        state.installClient(roundTrip(b));
        h.assertValueEqual(state.client(), b, "Reload snapshot failed");
        state.resetClient();
        h.assertValueEqual(state.client(), GuideBook.EMPTY, "Disconnect leaked guide");
        state.installClient(roundTrip(a));
        h.assertValueEqual(state.client(), a, "Reconnect failed");
        h.assertValueEqual(roundTrip(GuideBook.EMPTY), GuideBook.EMPTY, "Empty authoritative snapshot lost");
        h.assertTrue(GuideBookNetworkCodec.snapshot(GuideBookData.book()).length > 2, "Bundled guide was rejected/empty");
        FriendlyByteBuf malformed = new FriendlyByteBuf(Unpooled.buffer());
        try {
            FriendlyByteBuf data = new FriendlyByteBuf(Unpooled.buffer());
            try { data.writeVarInt(1); data.writeVarInt(33); byte[] bytes = new byte[data.readableBytes()]; data.readBytes(bytes); malformed.writeByteArray(bytes); }
            finally { data.release(); }
            h.assertTrue(rejected(() -> new PacketGuideBookSync(malformed)), "Oversized category count accepted");
        } finally { malformed.release(); }
        h.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void shaderOwnershipNeverClaimsSpectatorOrReplacementEffects(GameTestHelper h) {
        PostEffectOwnership<Object> owner = new PostEffectOwnership<>();
        Object spectator = new Object(), ours = new Object(), replacement = new Object();
        h.assertFalse(owner.owns(spectator), "Initial spectator shader owned");
        h.assertFalse(owner.needsInstall("drug", spectator), "Spectator shader would be replaced");
        h.assertTrue(owner.needsInstall("drug", null), "Empty renderer cannot install drug");
        owner.installed("drug", ours);
        h.assertFalse(owner.needsInstall("drug", ours), "Unchanged shader rebuilt every tick");
        h.assertTrue(owner.needsInstall("otherDrug", ours), "Drug transition blocked");
        h.assertFalse(owner.owns(replacement), "External replacement would be cleared");
        h.assertFalse(owner.needsInstall("drug", replacement), "External replacement would be overwritten");
        h.assertTrue(owner.owns(ours), "Owned shader cannot be cleaned");
        owner.forget();
        h.assertFalse(owner.owns(ours), "Disconnect retained ownership");
        h.succeed();
    }

    public static GuideBook probe(String message) {
        return GuideBook.of(List.of(new GuideCategory("probe", "Probe", 0, List.of(new GuideEntry("entry", "Entry",
                List.of(new GuidePage(0, "Page", List.of(new GuideBlock.Heading(message), new GuideBlock.Paragraph("paragraph"),
                        new GuideBlock.Bullet("bullet"), new GuideBlock.Callout("warning", "warning"),
                        new GuideBlock.Item("minecraft:diamond", "item"),
                        new GuideBlock.Sequence(List.of("minecraft:dirt", "minecraft:stone"), List.of("A", "B")),
                        new GuideBlock.Sequence(List.of("minecraft:dirt"), List.of())))))))));
    }

    private static GuideBook roundTrip(GuideBook book) {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try { new PacketGuideBookSync(book).toBytes(buffer); return new PacketGuideBookSync(buffer).book(); }
        finally { buffer.release(); }
    }

    private static boolean rejected(Runnable operation) {
        try { operation.run(); return false; } catch (RuntimeException expected) { return true; }
    }

    private static BlockEntityRadiationProjector projector(GameTestHelper h) {
        BlockPos pos = h.absolutePos(new BlockPos(2, 1, 2));
        h.getLevel().setBlock(pos, InitItems.RADIATION_PROJECTOR.get().defaultBlockState(), 3);
        return (BlockEntityRadiationProjector) h.getLevel().getBlockEntity(pos);
    }

    private static TestPlayer player(GameTestHelper h, BlockPos pos) {
        GameProfile profile = new GameProfile(UUID.randomUUID(), "ReviewTest");
        TestPlayer player = new TestPlayer(h, profile);
        player.connection = new ServerGamePacketListenerImpl(h.getLevel().getServer(), new Connection(PacketFlow.SERVERBOUND),
                player, CommonListenerCookie.createInitial(profile, false)) {
            @Override public void send(Packet<?> packet) {}
        };
        player.setGameMode(GameType.CREATIVE);
        player.setPos(pos.getX(), pos.getY(), pos.getZ());
        return player;
    }

    private static final class TestPlayer extends ServerPlayer {
        boolean permitted = true;
        TestPlayer(GameTestHelper h, GameProfile profile) { super(h.getLevel().getServer(), h.getLevel(), profile, ClientInformation.createDefault()); }
        @Override public boolean hasPermissions(int level) { return permitted; }
    }
}

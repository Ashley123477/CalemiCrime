package com.tm.calemicrime.integration.review;

import com.mojang.authlib.GameProfile;
import com.tm.calemicrime.block.BlockPsilocybinMushroom;
import com.tm.calemicrime.file.LootBoxFile;
import com.tm.calemicrime.init.InitItems;
import com.tm.calemicrime.init.InitMobEffects;
import com.tm.calemicrime.loot.LootRewardSessionStore;
import com.tm.calemicrime.loot.LootRewardSessions;
import com.tm.calemicrime.main.CCConfig;
import com.tm.calemicrime.util.HazardHelper;
import dev.ftb.mods.ftbquests.net.SyncTeamDataMessage;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.api.event.PlayerChangedTeamEvent;
import dev.ftb.mods.ftbteams.data.PartyTeam;
import dev.ftb.mods.ftbteams.data.PlayerTeam;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@GameTestHolder("calemicrime")
@PrefixGameTestTemplate(false)
public final class Review2066GameTests {
    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void disabledRadiationHasNoHealthEffectArmourWearOrSound(GameTestHelper h) throws Exception {
        var player = player(h);
        var protection = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
        protection.setAccessible(true); protection.setInt(player, 0);
        int chance = CCConfig.server.hazmatSuitRadiationDamageChance.get();
        try {
            CCConfig.server.hazmatSuitRadiationDamageChance.set(1); // Any accidental wear is deterministic.
            player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(InitItems.HAZMAT_HOOD.get()));
            for (float strength : new float[]{0, -1, Float.NaN, Float.POSITIVE_INFINITY}) {
                float health = player.getHealth();
                HazardHelper.attemptRadiationDamage(player, strength);
                HazardHelper.playGeigerSound(player, strength);
                h.assertTrue(player.getHealth() == health, "Disabled radiation damaged health");
                h.assertFalse(player.hasEffect(InitMobEffects.IRRADIATED), "Disabled radiation irradiated player");
                h.assertValueEqual(player.getItemBySlot(EquipmentSlot.HEAD).getDamageValue(), 0, "Disabled radiation wore armour");
                h.assertValueEqual(player.sounds, 0, "Disabled radiation played geiger audio");
            }
            HazardHelper.attemptRadiationDamage(player, 1);
            HazardHelper.playGeigerSound(player, 1);
            h.assertTrue(player.getHealth() < player.getMaxHealth(), "Positive radiation stopped damaging health");
            h.assertTrue(player.hasEffect(InitMobEffects.IRRADIATED), "Positive radiation stopped applying effect");
            h.assertValueEqual(player.getItemBySlot(EquipmentSlot.HEAD).getDamageValue(), 1, "Positive radiation stopped wearing armour");
            h.assertValueEqual(player.sounds, 1, "Positive radiation stopped geiger audio");
        } finally { CCConfig.server.hazmatSuitRadiationDamageChance.set(chance); }
        h.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void registeredMushroomUsesConfiguredSpreadRate(GameTestHelper h) {
        var block = InitItems.PSILOCYBIN_MUSHROOM.get();
        h.assertTrue(block instanceof BlockPsilocybinMushroom, "Registered mushroom bypasses custom growth");
        int original = CCConfig.drugs.mushroomGrowTime.get();
        BlockPos pos = h.absolutePos(new BlockPos(4, 2, 4));
        try {
            for (BlockPos floor : BlockPos.betweenClosed(pos.offset(-4, -1, -4), pos.offset(4, -1, 4))) {
                h.getLevel().setBlockAndUpdate(floor, Blocks.MYCELIUM.defaultBlockState());
                h.getLevel().setBlockAndUpdate(floor.above(), Blocks.AIR.defaultBlockState());
                h.getLevel().setBlockAndUpdate(floor.above(2), Blocks.AIR.defaultBlockState());
            }
            h.getLevel().setBlockAndUpdate(pos, block.defaultBlockState());
            for (int configured : new int[]{997, 1}) {
                CCConfig.drugs.mushroomGrowTime.set(configured);
                var random = new RecordingRandom();
                block.defaultBlockState().randomTick(h.getLevel(), pos, random);
                h.assertValueEqual(random.firstBound, configured, "World block ignored growth setting");
            }
            h.assertTrue(h.getLevel().getBlockState(pos.east()).is(block), "Rate-one mushroom failed to spread on valid soil");
        } finally { CCConfig.drugs.mushroomGrowTime.set(original); }
        h.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void rewardDeadlineIsInclusiveAndCannotDuplicateClaims(GameTestHelper h) {
        var store = new LootRewardSessionStore();
        UUID owner = UUID.randomUUID(), token = UUID.randomUUID();
        h.assertTrue(store.create(owner, token, new ItemStack(Items.DIAMOND, 3), 200), "Session rejected");
        h.assertTrue(store.takeExpired(owner, 199).isEmpty(), "Reward settled before deadline");
        h.assertTrue(store.claim(owner, UUID.randomUUID()).isEmpty(), "Forged token claimed reward");
        h.assertValueEqual(store.takeExpired(owner, 200).orElseThrow().getCount(), 3, "Deadline lost reward");
        h.assertFalse(store.hasPending(owner), "Expired session still blocks boxes");
        h.assertTrue(store.claim(owner, token).isEmpty(), "Late client claim duplicated settlement");
        h.assertTrue(store.takeExpired(owner, 201).isEmpty(), "Repeated timeout duplicated reward");
        h.assertTrue(store.create(owner, UUID.randomUUID(), new ItemStack(Items.EMERALD), 400), "Replacement box blocked");
        h.assertTrue(store.claim(owner, token).isEmpty(), "Old token redeemed replacement box");
        h.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty", timeoutTicks = 240)
    public static void missingClientClaimSettlesThroughRegisteredServerTick(GameTestHelper h) throws Exception {
        var player = player(h);
        h.getLevel().setBlockAndUpdate(player.blockPosition().below(), Blocks.STONE.defaultBlockState());
        // A full inventory forces the timed-out reward onto the ground, where only the opener may pick it up.
        var main = player.getInventory().items;
        for (int slot = 0; slot < main.size(); slot++) main.set(slot, new ItemStack(Items.STONE, 64));
        UUID token = beginBox(player);
        h.assertFalse(LootRewardSessions.redeem(player, UUID.randomUUID()), "Forged claim accepted");
        long deadline = player.getServer().overworld().getGameTime() + LootRewardSessions.SETTLEMENT_TICKS;
        h.onEachTick(() -> NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player)));
        h.runAtTickTime(LootRewardSessions.SETTLEMENT_TICKS - 1, () -> {
            h.assertTrue(player.getServer().overworld().getGameTime() < deadline, "Fixture deadline changed");
            h.assertTrue(drops(h, player).isEmpty(), "Timeout settled too early");
        });
        h.runAtTickTime(LootRewardSessions.SETTLEMENT_TICKS + 1, () -> {
            h.assertValueEqual(drops(h, player).size(), 1, "Missing client claim did not settle exactly once");
            var saved = drops(h, player).get(0).saveWithoutId(new net.minecraft.nbt.CompoundTag());
            h.assertTrue(saved.hasUUID("Owner") && player.getUUID().equals(saved.getUUID("Owner")),
                    "Overflow reward can be picked up by bystanders");
            h.assertFalse(LootRewardSessions.redeem(player, token), "Late packet duplicated timed-out reward");
            LootRewardSessions.settlePending(player);
            h.assertValueEqual(drops(h, player).size(), 1, "Logout duplicated timed-out reward");
            player.getInventory().clearContent();
            UUID next = beginBox(player);
            h.assertTrue(LootRewardSessions.redeem(player, next), "Next box remained blocked");
            h.assertFalse(LootRewardSessions.redeem(player, next), "Repeated claim duplicated next reward");
            h.assertValueEqual(player.getInventory().countItem(Items.DIAMOND), 1, "Claimed reward did not reach the inventory");
            h.assertValueEqual(drops(h, player).size(), 1, "Claimed reward was dropped despite inventory space");
            drops(h, player).forEach(ItemEntity::discard);
            h.succeed();
        });
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    @SuppressWarnings("unchecked")
    public static void personalPartyChangesNeverSendQuestDataBeforeLogin(GameTestHelper h) throws Exception {
        var player = player(h);
        var manager = (TeamManagerImpl) FTBTeamsAPI.api().getManager();
        var knownField = TeamManagerImpl.class.getDeclaredField("knownPlayers"); knownField.setAccessible(true);
        var known = (Map<UUID, PlayerTeam>) knownField.get(manager);
        var personal = new PlayerTeam(manager, player.getUUID());
        var party = new PartyTeam(manager, UUID.randomUUID());
        known.put(player.getUUID(), personal);
        manager.getTeamMap().put(personal.getId(), personal);
        manager.getTeamMap().put(party.getId(), party);
        var file = ServerQuestFile.getInstance().orElseThrow();
        var data = file.getTeamData(player).orElseThrow();
        var before = data.serializeNBT();
        try {
            for (var change : List.of(new PlayerChangedTeamEvent(personal, null, player.getUUID(), player),
                    new PlayerChangedTeamEvent(party, personal, player.getUUID(), player),
                    new PlayerChangedTeamEvent(personal, party, player.getUUID(), player))) {
                file.playerChangedTeam(change);
                h.assertTrue(player.packets.stream().noneMatch(p -> p instanceof ClientboundCustomPayloadPacket payload
                        && payload.payload() instanceof SyncTeamDataMessage), "Party callback sent quest data before full sync");
                h.assertValueEqual(file.getTeamData(player).orElseThrow().serializeNBT(), before, "Party callback altered personal progress");
            }
        } finally {
            known.remove(player.getUUID()); manager.getTeamMap().remove(personal.getId()); manager.getTeamMap().remove(party.getId());
        }
        h.succeed();
    }

    static UUID beginBox(ServerPlayer player) {
        var previous = LootBoxFile.list;
        try {
            LootBoxFile.list = new ArrayList<>(List.of(new LootBoxFile.LootEntry("review2066", "test", "minecraft:diamond", 1, 0)));
            if (!LootRewardSessions.begin(player, "review2066")) throw new AssertionError("Box session did not start");
            var field = LootRewardSessions.class.getDeclaredField("STORE"); field.setAccessible(true);
            var rewards = LootRewardSessionStore.class.getDeclaredField("rewardsByPlayer"); rewards.setAccessible(true);
            var pending = ((Map<?, ?>) rewards.get(field.get(null))).get(player.getUUID());
            var token = pending.getClass().getDeclaredMethod("sessionId"); token.setAccessible(true);
            return (UUID) token.invoke(pending);
        } catch (ReflectiveOperationException failure) { throw new IllegalStateException(failure); }
        finally { LootBoxFile.list = previous; }
    }

    private static List<ItemEntity> drops(GameTestHelper h, ServerPlayer player) {
        return h.getLevel().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(6),
                drop -> drop.getItem().is(Items.DIAMOND));
    }

    private static ObservedPlayer player(GameTestHelper h) {
        var profile = new GameProfile(UUID.randomUUID(), "Review2066");
        var observed = new ObservedPlayer(h, profile);
        observed.connection = new ServerGamePacketListenerImpl(h.getLevel().getServer(), new Connection(PacketFlow.SERVERBOUND), observed,
                CommonListenerCookie.createInitial(profile, false)) {
            @Override public void send(Packet<?> packet) { observed.packets.add(packet); }
        };
        observed.setGameMode(GameType.SURVIVAL);
        var pos = h.absolutePos(new BlockPos(2, 3, 2)); observed.setPos(pos.getX(), pos.getY(), pos.getZ());
        return observed;
    }

    private static final class ObservedPlayer extends ServerPlayer {
        final List<Packet<?>> packets = new ArrayList<>();
        int sounds;
        ObservedPlayer(GameTestHelper h, GameProfile profile) { super(h.getLevel().getServer(), h.getLevel(), profile, ClientInformation.createDefault()); }
        @Override public void playSound(net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
            if (sound == com.tm.calemicrime.init.InitSounds.GEIGER_LOW.get()
                    || sound == com.tm.calemicrime.init.InitSounds.GEIGER_MEDIUM.get()
                    || sound == com.tm.calemicrime.init.InitSounds.GEIGER_HIGH.get()) sounds++;
        }
    }

    private static final class RecordingRandom extends LegacyRandomSource {
        int firstBound = -1;
        int calls;
        RecordingRandom() { super(2066); }
        @Override public int nextInt(int bound) {
            calls++;
            if (firstBound < 0) { firstBound = bound; return bound - 1; }
            // A reproducible eastward spread on flat soil, with no vertical offset.
            return bound == 3 ? calls == 2 ? 2 : 1 : 0;
        }
    }
}

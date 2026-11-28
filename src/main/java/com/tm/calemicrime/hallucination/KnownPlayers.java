package com.tm.calemicrime.hallucination;

import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import com.tm.calemicrime.init.InitMobEffects;
import com.tm.calemicrime.main.CCReference;
import com.tm.calemicrime.packet.PacketKnownPlayers;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import java.nio.file.Files;
import java.util.*;

@EventBusSubscriber(modid = CCReference.MOD_ID)
public final class KnownPlayers extends SavedData {
    public static final int MAX_SNAPSHOT = 32, MAX_REMEMBERED = 512;
    private final Map<UUID, KnownPlayer> players = new LinkedHashMap<>();
    private boolean imported;
    public static KnownPlayers get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(KnownPlayers::new, KnownPlayers::load),"calemicrime_known_players");
    }
    public void remember(KnownPlayer profile) {
        if (profile.equals(players.get(profile.id()))) return;
        // Preserve recorded skins when a historical cache entry contains only a name.
        KnownPlayer old = players.get(profile.id());
        if (profile.texture().isEmpty() && old != null && !old.texture().isEmpty())
            profile = new KnownPlayer(profile.id(),profile.name(),old.texture(),old.signature());
        players.put(profile.id(),profile);
        while (players.size() > MAX_REMEMBERED) players.remove(players.keySet().iterator().next());
        setDirty();
    }
    private void importHistory(MinecraftServer server) {
        if (imported) return;
        var cache = server.getFile("usercache.json");
        try {
            if (Files.isRegularFile(cache) && Files.size(cache) <= 4 * 1024 * 1024) {
                try (var reader = Files.newBufferedReader(cache)) {
                    var entries = JsonParser.parseReader(reader).getAsJsonArray();
                    for (int i=0;i<Math.min(1000,entries.size());i++) {
                        try {
                            var entry=entries.get(i).getAsJsonObject(); UUID id=UUID.fromString(entry.get("uuid").getAsString());
                            // A cached lookup alone doesn't prove this player joined this world.
                            if (Files.isRegularFile(server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(id+".dat")))
                                remember(new KnownPlayer(id,entry.get("name").getAsString(),"",""));
                        } catch (RuntimeException invalidEntry) { /* Ignore a malformed historical entry. */ }
                    }
                }
            }
            imported=true; setDirty();
        } catch (Exception error) { LogUtils.getLogger().warn("Could not seed hallucination profiles from player history",error); }
    }
    public List<KnownPlayer> snapshot(MinecraftServer server, UUID viewer) {
        importHistory(server);
        for (var player : server.getPlayerList().getPlayers()) remember(KnownPlayer.of(player.getGameProfile()));
        List<KnownPlayer> offline = new ArrayList<>(), online = new ArrayList<>();
        for (KnownPlayer profile : players.values()) {
            if (profile.id().equals(viewer)) continue;
            (server.getPlayerList().getPlayer(profile.id()) == null ? offline : online).add(profile);
        }
        Collections.shuffle(offline); Collections.shuffle(online); offline.addAll(online);
        return List.copyOf(offline.subList(0,Math.min(MAX_SNAPSHOT,offline.size())));
    }
    public static void sendTo(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player,new PacketKnownPlayers(get(player.server).snapshot(player.server,player.getUUID())));
    }
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            get(player.server).remember(KnownPlayer.of(player.getGameProfile()));
            if (player.hasEffect(InitMobEffects.MUSHROOM_HIGH)) sendTo(player);
        }
    }
    public static KnownPlayers load(CompoundTag tag, HolderLookup.Provider registries) {
        KnownPlayers data=new KnownPlayers(); ListTag list=tag.getList("players",Tag.TAG_COMPOUND);
        for (int i=0;i<Math.min(MAX_REMEMBERED,list.size());i++) {
            try { KnownPlayer p=KnownPlayer.load(list.getCompound(i));data.players.put(p.id(),p); }
            catch (RuntimeException invalidEntry) { /* Retain the remaining valid profiles. */ }
        }
        data.imported=tag.getBoolean("imported"); return data;
    }
    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list=new ListTag();players.values().forEach(p->list.add(p.save()));tag.put("players",list);tag.putBoolean("imported",imported);return tag;
    }
}

package com.tm.calemicrime.hallucination;

import com.tm.calemicrime.main.CCReference;
import com.tm.calemicrime.packet.PacketKnownPlayers;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import java.util.List;
import java.util.UUID;

@GameTestHolder(CCReference.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HallucinationGameTests {
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void offlineIdentityAndSkinSurviveWorldReload(GameTestHelper helper) {
        UUID viewer=UUID.randomUUID();
        KnownPlayer offline=new KnownPlayer(UUID.randomUUID(),"FormerPlayer","saved_texture","saved_signature");
        KnownPlayers data=new KnownPlayers();
        data.remember(offline);
        data.remember(new KnownPlayer(offline.id(),offline.name(),"",""));
        data.remember(new KnownPlayer(viewer,"Viewer","",""));
        var restored=KnownPlayers.load(data.save(new CompoundTag(),helper.getLevel().registryAccess()),helper.getLevel().registryAccess());
        var snapshot=restored.snapshot(helper.getLevel().getServer(),viewer);
        helper.assertTrue(snapshot.contains(offline),"Offline identity and its skin survive saving and a name-only cache update");
        helper.assertTrue(snapshot.stream().noneMatch(p->p.id().equals(viewer)),"Viewer is excluded");
        helper.assertTrue(helper.getLevel().getServer().getPlayerList().getPlayer(offline.id())==null,"Remembered player is offline");
        helper.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void profilePacketRoundTripsAndRejectsUnboundedInput(GameTestHelper helper) {
        KnownPlayer profile=new KnownPlayer(UUID.randomUUID(),"FormerPlayer","texture","signature");
        FriendlyByteBuf buffer=new FriendlyByteBuf(Unpooled.buffer());
        try {
            new PacketKnownPlayers(List.of(profile)).toBytes(buffer);
            helper.assertTrue(new PacketKnownPlayers(buffer).players().equals(List.of(profile)),"Wire snapshot retains identity and skin");
            buffer.clear();buffer.writeVarInt(KnownPlayers.MAX_SNAPSHOT+1);
            boolean rejected=false;
            try {new PacketKnownPlayers(buffer);} catch(DecoderException expected){rejected=true;}
            helper.assertTrue(rejected,"Oversized snapshot is rejected before allocation");
        } finally {buffer.release();}
        helper.succeed();
    }
}

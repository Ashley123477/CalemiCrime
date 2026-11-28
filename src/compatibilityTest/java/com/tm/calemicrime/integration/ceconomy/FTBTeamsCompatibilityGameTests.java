package com.tm.calemicrime.integration.ceconomy;

import com.mojang.brigadier.CommandDispatcher;
import com.tm.calemicrime.command.CrimeCommandsBase;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import dev.ftb.mods.ftblibrary.icon.Color4I;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("calemicrime")
@PrefixGameTestTemplate(false)
public final class FTBTeamsCompatibilityGameTests {
    @GameTest(templateNamespace="minecraft", template="bastion/mobs/empty", timeoutTicks=160)
    public static void ftbPartySurvivesLegacyEvictionInterval(GameTestHelper h) throws Exception {
        var profile=new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "TeamCompatTest");
        var player=new net.minecraft.server.level.ServerPlayer(h.getLevel().getServer(),h.getLevel(),profile,net.minecraft.server.level.ClientInformation.createDefault());
        player.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(h.getLevel().getServer(),new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND),player,net.minecraft.server.network.CommonListenerCookie.createInitial(profile,false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {}
        };
        h.getLevel().addNewPlayer(player);
        player.setGameMode(GameType.SURVIVAL);
        var manager=(TeamManagerImpl) FTBTeamsAPI.api().getManager();
        // Seed a real FTB PartyTeam without invoking login synchronization on a headless client.
        var team=new dev.ftb.mods.ftbteams.data.PartyTeam(manager,java.util.UUID.randomUUID());
        team.addMember(player.getUUID(),dev.ftb.mods.ftbteams.api.TeamRank.MEMBER);
        manager.getTeamMap().put(team.getId(),team);
        var commands=new CommandDispatcher<CommandSourceStack>();
        CrimeCommandsBase.register(commands);
        var crime=commands.getRoot().getChild("crime");
        h.assertTrue(crime.getChild("team")==null,"Legacy crime team commands still create a second authority");
        h.assertTrue(crime.getChild("unstuck")!=null && crime.getChild("reload")!=null,"Unrelated crime commands were removed");
        h.runAfterDelay(80, () -> {
            h.assertTrue(manager.getTeamByID(team.getId()).isPresent(),"CalemiCrime removed the FTB party");
            h.assertTrue(team.getMembers().contains(player.getUUID()),"Party membership was lost");
            manager.getTeamMap().remove(team.getId());
            player.discard();
            h.succeed();
        });
    }
}

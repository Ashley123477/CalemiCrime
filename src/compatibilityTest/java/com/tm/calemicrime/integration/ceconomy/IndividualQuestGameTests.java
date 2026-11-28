package com.tm.calemicrime.integration.ceconomy;
import com.tm.calemicrime.main.CCConfig;
import dev.ftb.mods.ftbquests.quest.task.ItemTask;
import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.reward.CustomReward;
import dev.ftb.mods.ftbteams.api.*;
import dev.ftb.mods.ftbteams.api.event.*;
import dev.ftb.mods.ftbteams.data.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.*;
import java.util.*;
@GameTestHolder("calemicrime") @PrefixGameTestTemplate(false)
public final class IndividualQuestGameTests {
 @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
 @SuppressWarnings("unchecked")
 public static void partyMembersKeepPersonalProgressAndRewards(GameTestHelper h) throws Exception {
  h.assertTrue(CCConfig.server.individualQuestProgression.get(),"Personal progression default disabled");
  var manager=(TeamManagerImpl)FTBTeamsAPI.api().getManager();
  var file=ServerQuestFile.getInstance().orElseThrow();
  var a=h.makeMockPlayer(GameType.SURVIVAL);var b=h.makeMockPlayer(GameType.SURVIVAL);
  var field=TeamManagerImpl.class.getDeclaredField("knownPlayers");field.setAccessible(true);
  var known=(Map<UUID,PlayerTeam>)field.get(manager);
  var pa=new PlayerTeam(manager,a.getUUID());var pb=new PlayerTeam(manager,b.getUUID());
  var party=new PartyTeam(manager,UUID.randomUUID());
  party.addMember(a.getUUID(),TeamRank.OWNER);party.addMember(b.getUUID(),TeamRank.MEMBER);
  pa.setEffectiveTeam(party);pb.setEffectiveTeam(party);known.put(a.getUUID(),pa);known.put(b.getUUID(),pb);
  manager.getTeamMap().put(pa.getId(),pa);manager.getTeamMap().put(pb.getId(),pb);manager.getTeamMap().put(party.getId(),party);
  var chapter=new Chapter(0x2345678901L,file,file.getDefaultChapterGroup());
  var quest=new Quest(0x2345678902L,chapter);chapter.addQuest(quest);
  var task=new ItemTask(0x2345678903L,quest);task.readData(TagParser.parseTag("{item:'minecraft:diamond',count:10L}"),h.getLevel().registryAccess());quest.addTask(task);
  var reward=new CustomReward(0x2345678904L,quest);quest.addReward(reward);
  file.getDefaultChapterGroup().addChapter(chapter);
  var refresh=BaseQuestFile.class.getDeclaredMethod("refreshIDMap");refresh.setAccessible(true);refresh.invoke(file);file.clearCachedData();
  try {
   h.assertTrue(manager.arePlayersInSameTeam(a.getUUID(),b.getUUID()),"Native FTB party membership changed");
   var da=file.getTeamData(a).orElseThrow();var db=file.getTeamData(b).orElseThrow();var dp=file.getOrCreateTeamData(party);
   h.assertFalse(da==db || da==dp,"Quest progress still uses party data");
   h.assertValueEqual(da.getTeamId(),a.getUUID(),"Personal data identity changed");
   da.addProgress(task,3);
   db.addProgress(task,7);
   h.assertValueEqual(da.getProgress(task),3L,"Native task did not update personal data");
   da.setCompleted(quest.id,new Date());da.markRewardAsClaimed(a.getUUID(),reward,12345);
   h.assertValueEqual(db.getProgress(task),7L,"Other member progress changed");
   h.assertFalse(db.isCompleted(quest),"Quest completion leaked to teammate");
   h.assertFalse(db.isRewardClaimed(b.getUUID(),reward),"Reward claim leaked to teammate");
   h.assertFalse(file.isPlayerOnTeam(b,da),"Teammate can access another player's quest data");
   h.assertTrue(file.isPlayerOnTeam(a,da),"Owner cannot claim personal rewards");
   var saved=da.serializeNBT();var restored=new TeamData(a.getUUID(),file);restored.deserializeNBT(saved);
   h.assertValueEqual(restored.getProgress(task),3L,"Progress lost through native persistence");
   h.assertTrue(restored.isRewardClaimed(a.getUUID(),reward),"Claim history lost through persistence");
   var screen=new dev.ftb.mods.ftbquests.block.entity.TaskScreenBlockEntity(h.absolutePos(net.minecraft.core.BlockPos.ZERO),dev.ftb.mods.ftbquests.registry.ModBlocks.TASK_SCREEN_1.get().defaultBlockState());
   screen.setLevel(h.getLevel());screen.setTeamId(party.getId());
   h.assertTrue(screen.getCachedTeamData()==null,"Legacy party screen still advances shared quests");
   screen.setTeamId(a.getUUID());
   h.assertTrue(screen.getCachedTeamData()==da,"Personal screen cannot access owner progress");
   var before=dp.serializeNBT();
   file.teamCreated(new TeamCreatedEvent(party,null,a.getUUID()));
   file.playerChangedTeam(new PlayerChangedTeamEvent(party,pa,a.getUUID(),null));
   pa.setEffectiveTeam(pa);file.playerChangedTeam(new PlayerChangedTeamEvent(pa,party,a.getUUID(),null));
   h.assertValueEqual(dp.serializeNBT(),before,"Personal progress was copied or merged into party");
   h.assertValueEqual(file.getTeamData(a).orElseThrow().serializeNBT(),saved,"Join/leave changed personal progress or rewards");
   pa.setEffectiveTeam(party);
   CCConfig.server.individualQuestProgression.set(false);
   // Simulate restart: world-restart values deliberately retain their running cache.
   CCConfig.server.individualQuestProgression.clearCache();
   h.assertFalse(CCConfig.server.individualQuestProgression.get(),"Config toggle did not apply");
   screen.setTeamId(party.getId());
   h.assertTrue(screen.getCachedTeamData()==dp,"Disabled mode changed native party screens");
   h.assertValueEqual(file.getTeamData(a).orElseThrow().getTeamId(),party.getId(),"Disabled owner quest identity; native="+manager.getTeamForPlayerID(a.getUUID()).orElseThrow().getId());
   h.assertValueEqual(file.getTeamData(b).orElseThrow().getTeamId(),party.getId(),"Disabled member quest identity");
  } finally {
   CCConfig.server.individualQuestProgression.set(true);
   CCConfig.server.individualQuestProgression.clearCache();
   known.remove(a.getUUID());known.remove(b.getUUID());manager.getTeamMap().remove(pa.getId());manager.getTeamMap().remove(pb.getId());manager.getTeamMap().remove(party.getId());
  }
  h.succeed();
 }
}

package com.tm.calemicrime.integration.review;

import com.google.gson.*;
import com.mojang.authlib.GameProfile;
import com.tm.calemicrime.blockentity.BlockEntityCannabis;
import com.tm.calemicrime.cannabis.*;
import com.tm.calemicrime.cannabis.knowledge.*;
import com.tm.calemicrime.init.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.stats.Stats;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.*;
import java.util.*;

@GameTestHolder("calemicrime")
@PrefixGameTestTemplate(false)
public final class CannabisBreedingStats2072GameTests {
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void nativeFtbStatTaskWithValueOneRequiresSuccessfulBreeding(GameTestHelper h) throws Exception {
        var player=new ServerPlayer(h.getLevel().getServer(),h.getLevel(),new GameProfile(UUID.randomUUID(),"BreedingQuestTest"),ClientInformation.createDefault());
        var file=dev.ftb.mods.ftbquests.quest.ServerQuestFile.getInstance().orElseThrow();
        var chapter=new dev.ftb.mods.ftbquests.quest.Chapter(0x2072001L,file,file.getDefaultChapterGroup());
        var quest=new dev.ftb.mods.ftbquests.quest.Quest(0x2072002L,chapter);chapter.addQuest(quest);
        var task=new dev.ftb.mods.ftbquests.quest.task.StatTask(0x2072003L,quest);
        task.readData(TagParser.parseTag("{stat:'calemicrime:cannabis_successful_breedings',value:1}"),h.getLevel().registryAccess());quest.addTask(task);
        var data=new dev.ftb.mods.ftbquests.quest.TeamData(player.getUUID(),file);
        var ledger=CannabisKnowledge.get(player.server);ledger.acquire(player.getUUID(),"afghan_kush");
        InitCannabisStats.sync(player,ledger.view(player.getUUID(),CannabisCatalog.server()));
        task.submitTask(data,player,net.minecraft.world.item.ItemStack.EMPTY);
        h.assertValueEqual(data.getProgress(task),0L,"Acquired seed completed native breeding quest");
        ledger.complete(player.getUUID(),"afghani",success(ledger,player.getUUID()));
        InitCannabisStats.sync(player,ledger.view(player.getUUID(),CannabisCatalog.server()));
        task.submitTask(data,player,net.minecraft.world.item.ItemStack.EMPTY);
        h.assertValueEqual(task.getMaxProgress(),1L,"Native stat task did not read Value 1");
        h.assertValueEqual(data.getProgress(task),1L,"Native FTB Stat task failed to read successful breeding statistic");h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void successfulPairsCountOncePerOwnerIncludingRepeatedRoutes(GameTestHelper h) {
        var ledger=new CannabisKnowledge();UUID first=UUID.randomUUID(),second=UUID.randomUUID();
        var attempt=success(ledger,first,second);
        h.assertValueEqual(ledger.successfulBreedings(first),0,"Pair locking credited success early");
        ledger.complete(first,"afghani",attempt);
        ledger.complete(first,"hindu_kush",attempt);
        h.assertValueEqual(ledger.successfulBreedings(first),1,"Two siblings did not count exactly once");
        h.assertValueEqual(ledger.successfulBreedings(second),0,"Other owner earned premature credit");
        ledger.complete(second,"hindu_kush",attempt);
        h.assertValueEqual(ledger.successfulBreedings(second),1,"Second owner missed their completion");
        ledger.complete(first,"afghani",success(ledger,first));
        h.assertValueEqual(ledger.successfulBreedings(first),2,"Another successful pair of a known route was not counted");
        var restored=roundTrip(h,ledger);restored.complete(first,"afghani",attempt);
        h.assertValueEqual(restored.successfulBreedings(first),2,"Restart replayed a spent receipt");h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void acquisitionGrantsFailuresAndForeignReceiptsNeverCount(GameTestHelper h) {
        var ledger=new CannabisKnowledge();UUID owner=UUID.randomUUID(),other=UUID.randomUUID();
        ledger.acquire(owner,"afghan_kush");ledger.cultivate(owner,"afghan_kush");
        ledger.grantRoute(owner,CannabisCatalog.server().findMutation(CannabisGenetics.pure("afghani"),CannabisGenetics.pure("hindu_kush")).orElseThrow());
        ledger.complete(owner,"afghani",ledger.newAttempt("afghani","hindu_kush","",.46F,owner));
        ledger.complete(owner,"afghani",null); // Unpaired/selective maturity has no discovery receipt.
        ledger.complete(owner,"afghani",success(ledger,other));
        ledger.complete(owner,"afghani",success(new CannabisKnowledge(),owner));
        h.assertValueEqual(roundTrip(h,ledger).successfulBreedings(owner),0,"Non-breeding knowledge or invalid receipt granted success");h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void counterOutlivesJournalAndCatalogueAndDoesNotOverflow(GameTestHelper h) {
        var ledger=new CannabisKnowledge();UUID owner=UUID.randomUUID();
        for(int i=0;i<70;i++)ledger.complete(owner,"afghani",success(ledger,owner));
        for(int i=0;i<70;i++)ledger.complete(owner,"afghani",ledger.newAttempt("afghani","hindu_kush","",0,owner));
        h.assertTrue(ledger.view(owner,CannabisCatalog.server()).journal().stream().noneMatch(CannabisAttempt::successful),"Fixture did not evict successful history");
        ledger=roundTrip(h,ledger);h.assertValueEqual(ledger.successfulBreedings(owner),70,"Journal eviction/restart lost count");
        var original=CannabisCatalog.server();
        try {
            install(CannabisCatalog.create(List.of(strain("northern_lights_5",true)),List.of()).getOrThrow());
            ledger=roundTrip(h,ledger);h.assertValueEqual(ledger.successfulBreedings(owner),70,"Catalogue removal lost earned count");
        } finally {install(original);}
        var saved=ledger.save(new CompoundTag(),h.getLevel().registryAccess());
        saved.getList("players",Tag.TAG_COMPOUND).getCompound(0).putInt("successfulBreedings",Integer.MAX_VALUE);
        ledger=CannabisKnowledge.load(saved,h.getLevel().registryAccess());ledger.complete(owner,"afghani",success(ledger,owner));
        h.assertValueEqual(ledger.successfulBreedings(owner),Integer.MAX_VALUE,"Counter overflowed");h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void oldSavesBackfillCompletedEvidenceOnceWithoutCountingGrantsOrPendingPairs(GameTestHelper h) {
        var ledger=new CannabisKnowledge();UUID owner=UUID.randomUUID();
        ledger.complete(owner,"afghani",success(ledger,owner));ledger.complete(owner,"afghani",success(ledger,owner));
        success(ledger,owner); // Pending success must not backfill.
        var saved=ledger.save(new CompoundTag(),h.getLevel().registryAccess());
        var record=saved.getList("players",Tag.TAG_COMPOUND).getCompound(0);record.remove("successfulBreedings");
        record.getList("journal",Tag.TAG_COMPOUND).add(record.getList("journal",Tag.TAG_COMPOUND).getCompound(0).copy());
        var migrated=CannabisKnowledge.load(saved,h.getLevel().registryAccess());
        h.assertValueEqual(migrated.successfulBreedings(owner),2,"Migration counted duplicated or pending attempts");
        h.assertTrue(migrated.isDirty(),"Migrated counter was not marked for saving");
        var checkpoint=migrated.save(new CompoundTag(),h.getLevel().registryAccess());
        h.assertValueEqual(roundTrip(h,migrated).save(new CompoundTag(),h.getLevel().registryAccess()),checkpoint,"Counter backfill repeated on load");
        var granted=new CannabisKnowledge();UUID recipient=UUID.randomUUID();
        granted.grantRoute(recipient,CannabisCatalog.server().findMutation(CannabisGenetics.pure("afghani"),CannabisGenetics.pure("hindu_kush")).orElseThrow());
        var oldGrant=granted.save(new CompoundTag(),h.getLevel().registryAccess());oldGrant.getList("players",Tag.TAG_COMPOUND).getCompound(0).remove("successfulBreedings");
        h.assertValueEqual(CannabisKnowledge.load(oldGrant,h.getLevel().registryAccess()).successfulBreedings(recipient),0,"Old granted route became breeding evidence");h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void vanillaStatisticReconcilesOfflineCreditAndResetWithoutReplayingOldPairs(GameTestHelper h) {
        var player=new ServerPlayer(h.getLevel().getServer(),h.getLevel(),new GameProfile(UUID.randomUUID(),"BreedingStatTest"),ClientInformation.createDefault());
        var ledger=CannabisKnowledge.get(player.server);UUID owner=player.getUUID();
        var attempt=success(ledger,owner);ledger.complete(owner,"afghani",attempt); // Owner is not logged in.
        var stat=Stats.CUSTOM.get(InitCannabisStats.SUCCESSFUL_BREEDINGS.get());
        h.assertValueEqual(stat.getValue().toString(),"calemicrime:cannabis_successful_breedings","Wrong registered stat ID");
        player.getStats().setValue(player,stat,99);
        InitCannabisStats.sync(player,ledger.view(owner,CannabisCatalog.server()));
        h.assertValueEqual(player.getStats().getValue(stat),1,"Stat did not reconcile offline earned count");
        InitCannabisStats.sync(player,ledger.view(owner,CannabisCatalog.server()));
        h.assertValueEqual(player.getStats().getValue(stat),1,"Repeated sync increased statistic");
        ledger.reset(owner);ledger.complete(owner,"afghani",attempt);
        InitCannabisStats.sync(player,ledger.view(owner,CannabisCatalog.server()));
        h.assertValueEqual(player.getStats().getValue(stat),0,"Reset failed or spent pair resurrected count");
        var fake=FakePlayerFactory.get(h.getLevel(),new GameProfile(UUID.randomUUID(),"BreedingStatFake"));
        fake.getStats().setValue(fake,stat,7);InitCannabisStats.sync(fake,CannabisKnowledgeView.EMPTY);
        h.assertValueEqual(fake.getStats().getValue(stat),7,"Fake player was included in stat reconciliation");h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void actualFloweringRecoveryAndBothSiblingsGrantOneSuccessOnlyAtReady(GameTestHelper h) {
        var original=CannabisCatalog.server();UUID owner=UUID.randomUUID();
        try {
            install(CannabisCatalog.create(List.of(strain("northern_lights_5",true),strain("afghani",true),strain("hindu_kush",true),strain("afghan_kush",false)),
                    List.of(new CannabisMutation("afghani","hindu_kush","afghan_kush",1F,""))).getOrThrow());
            var a=plant(h,new BlockPos(2,2,2),"afghani",owner);var b=plant(h,new BlockPos(3,2,2),"hindu_kush",owner);
            a.forceStage(h.getLevel(),CannabisStage.FLOWERING);b.forceStage(h.getLevel(),CannabisStage.FLOWERING);
            var ledger=CannabisKnowledge.get(h.getLevel().getServer());
            h.assertTrue(a.knowledgeAttempt()!=null&&a.knowledgeAttempt().successful(),"Real pair did not commit success");
            h.assertValueEqual(ledger.successfulBreedings(owner),0,"Flowering lock granted credit");
            var recovery=a.recoverySeed().get(InitDataComponents.CANNABIS_RECOVERY.get());
            a.loadWithComponents(a.saveWithoutMetadata(h.getLevel().registryAccess()),h.getLevel().registryAccess());
            a.restoreRecovery(h.getLevel(),recovery);
            h.assertValueEqual(ledger.successfulBreedings(owner),0,"Unfinished recovery granted credit");
            a.forceStage(h.getLevel(),CannabisStage.READY);b.forceStage(h.getLevel(),CannabisStage.READY);
            h.assertValueEqual(ledger.successfulBreedings(owner),1,"Actual recovered pair/siblings counted incorrectly");
            h.assertValueEqual(roundTrip(h,ledger).successfulBreedings(owner),1,"Actual completed pair lost credit on save");
        } finally {install(original);}
        h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void lateReadyPairCreditsPriorCultivatedOwnersExactlyOnce(GameTestHelper h) {
        var original=CannabisCatalog.server();UUID first=UUID.randomUUID(),second=UUID.randomUUID();
        try {
            install(CannabisCatalog.create(List.of(strain("northern_lights_5",true),strain("afghani",true),strain("hindu_kush",true),strain("afghan_kush",false)),
                    List.of(new CannabisMutation("afghani","hindu_kush","afghan_kush",1F,""))).getOrThrow());
            var posA=new BlockPos(2,2,2);var posB=new BlockPos(3,2,2);
            isolatePair(h,posA,posB);
            var a=plant(h,posA,"afghani",first);var b=plant(h,posB,"hindu_kush",second);
            h.setBlock(posB.below(),Blocks.DIRT);
            a.forceStage(h.getLevel(),CannabisStage.READY);b.forceStage(h.getLevel(),CannabisStage.READY);
            var ledger=CannabisKnowledge.get(h.getLevel().getServer());
            h.assertTrue(ledger.cultivated(first,"afghani")&&ledger.cultivated(second,"hindu_kush"),"Parents were not credited before late pairing");
            h.assertValueEqual(ledger.successfulBreedings(first),0,"Unpaired maturity credited discovery");
            h.setBlock(posB.below(),Blocks.FARMLAND);
            h.assertTrue(a.attemptPairing(h.getLevel()),"Already-ready parents could not pair");
            h.assertValueEqual(ledger.successfulBreedings(first),1,"Previously cultivated ready initiator missed late discovery credit");
            h.assertValueEqual(ledger.successfulBreedings(second),1,"Previously cultivated ready candidate missed late discovery credit");
            h.assertTrue(ledger.knows(first,"afghani","hindu_kush","afghan_kush"),"Late discovery route was not learned");
            a.loadWithComponents(a.saveWithoutMetadata(h.getLevel().registryAccess()),h.getLevel().registryAccess());
            for(int i=0;i<40;i++){
                BlockEntityCannabis.tick(h.getLevel(),a.getBlockPos(),a.getBlockState(),a);
                BlockEntityCannabis.tick(h.getLevel(),b.getBlockPos(),b.getBlockState(),b);
            }
            h.assertValueEqual(ledger.successfulBreedings(first),1,"Ready reload/ticks duplicated discovery credit");
            h.assertValueEqual(roundTrip(h,ledger).successfulBreedings(second),1,"Candidate credit was lost or duplicated on save");
        } finally {install(original);}
        h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void failedLateDiscoveryStaysSpentWithReplacementNeighbor(GameTestHelper h) {
        var original=CannabisCatalog.server();UUID owner=UUID.randomUUID();
        try {
            install(CannabisCatalog.create(List.of(strain("northern_lights_5",true),strain("afghani",true),strain("hindu_kush",true),strain("afghan_kush",false)),
                    List.of(new CannabisMutation("afghani","hindu_kush","afghan_kush",.01F,""))).getOrThrow());
            var posA=new BlockPos(2,2,2);var posB=new BlockPos(3,2,2);
            isolatePair(h,posA,posB);
            var a=plant(h,posA,"afghani",owner);var b=plant(h,posB,"hindu_kush",owner);
            a.forceStage(h.getLevel(),CannabisStage.READY);
            h.getLevel().getRandom().setSeed(1L); // First discovery roll exceeds the fixture's 1% chance.
            b.forceStage(h.getLevel(),CannabisStage.FLOWERING);
            var outcome=a.pairOutcome();var attempt=a.knowledgeAttempt();
            h.assertTrue(a.hasPair()&&!outcome.discoverySucceeded(),"Seeded late pair did not commit failure");
            var ledger=CannabisKnowledge.get(h.getLevel().getServer());
            h.assertValueEqual(ledger.view(owner,CannabisCatalog.server()).journal().size(),1,"Failed late attempt was not recorded on its ready parent");
            b.destroyFromExplosion(h.getLevel());
            a.loadWithComponents(a.saveWithoutMetadata(h.getLevel().registryAccess()),h.getLevel().registryAccess());
            var newcomer=plant(h,posB,"hindu_kush",owner);newcomer.forceStage(h.getLevel(),CannabisStage.READY);
            h.assertTrue(!a.attemptPairing(h.getLevel())&&!newcomer.attemptPairing(h.getLevel()),"A failed discovery allowed a second pairing");
            h.assertValueEqual(a.pairOutcome(),outcome,"A failed ready pair rerolled after neighbour replacement");
            h.assertValueEqual(a.knowledgeAttempt(),attempt,"Neighbour replacement issued another attempt receipt");
            h.assertValueEqual(ledger.successfulBreedings(owner),0,"Failed discovery awarded success");
            h.assertValueEqual(ledger.view(owner,CannabisCatalog.server()).journal().size(),1,"Failed pair was recorded more than once");
        } finally {install(original);}
        h.succeed();
    }

    private static void isolatePair(GameTestHelper h,BlockPos a,BlockPos b){
        for(var pos:List.of(a,b))for(var direction:net.minecraft.core.Direction.Plane.HORIZONTAL){
            var neighbour=pos.relative(direction);if(!neighbour.equals(a)&&!neighbour.equals(b))h.setBlock(neighbour,Blocks.AIR);
        }
    }
    private static CannabisAttempt success(CannabisKnowledge ledger,UUID... owners){return ledger.newAttempt("afghani","hindu_kush","afghan_kush",.46F,owners);}
    private static CannabisKnowledge roundTrip(GameTestHelper h,CannabisKnowledge ledger){return CannabisKnowledge.load(ledger.save(new CompoundTag(),h.getLevel().registryAccess()),h.getLevel().registryAccess());}
    private static CannabisStrain strain(String id,boolean foundation){return new CannabisStrain(id,id,8,7,2,3,5,14,20,"#557755","#88AA66",0,foundation,"");}
    private static void install(CannabisCatalog catalog){var gson=new GsonBuilder().setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES).create();var json=new JsonObject();json.add("strains",gson.toJsonTree(catalog.strains()));json.add("mutations",gson.toJsonTree(catalog.mutations()));if(!CannabisCatalog.reload(Map.of(ResourceLocation.parse("calemicrime:breeding_stat_test"),json)))throw new AssertionError("Fixture catalogue rejected");}
    private static BlockEntityCannabis plant(GameTestHelper h,BlockPos pos,String strain,UUID owner){
        h.setBlock(pos.below(),Blocks.FARMLAND);h.setBlock(pos,InitItems.CANNABIS.get());
        var plant=(BlockEntityCannabis)h.getLevel().getBlockEntity(h.absolutePos(pos));plant.initialize(CannabisGenetics.pure(strain),net.minecraft.util.RandomSource.create(17));plant.assignGrower(owner);return plant;
    }
}

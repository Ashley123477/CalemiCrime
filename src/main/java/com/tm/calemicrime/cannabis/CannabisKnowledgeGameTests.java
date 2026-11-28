package com.tm.calemicrime.cannabis;

import com.tm.calemicrime.cannabis.knowledge.*;
import com.tm.calemicrime.blockentity.BlockEntityCannabis;
import com.tm.calemicrime.init.*;
import com.tm.calemicrime.event.CannabisKnowledgeEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.*;
import java.util.*;

@GameTestHolder("calemicrime") @PrefixGameTestTemplate(false)
public final class CannabisKnowledgeGameTests {
    private static CompoundTag savedRecord(CannabisKnowledge k,GameTestHelper h){return k.save(new CompoundTag(),h.getLevel().registryAccess()).getList("players",net.minecraft.nbt.Tag.TAG_COMPOUND).getCompound(0);}
    private static int savedSize(CannabisKnowledge k,GameTestHelper h){try{var bytes=new java.io.ByteArrayOutputStream();net.minecraft.nbt.NbtIo.write(k.save(new CompoundTag(),h.getLevel().registryAccess()),new java.io.DataOutputStream(bytes));return bytes.size();}catch(java.io.IOException e){throw new RuntimeException(e);}}
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void tenThousandCompletionsKeepOnlyOutstandingReceipts(GameTestHelper h){
        var k=new CannabisKnowledge();UUID owner=UUID.randomUUID();var delayed=k.newAttempt("blueberry","haze","",0,owner);CannabisAttempt spent=null;int baseline=0;
        for(int i=0;i<10000;i++){var a=k.newAttempt("blueberry","haze",i==0?"blue_dream":"",.46F,owner);k.complete(owner,"blueberry",a);if(i==0){spent=a;k.bookmark(owner,"blue_dream");k.compare(owner,"blue_dream");}if(i==199)baseline=savedSize(k,h);}
        var tag=savedRecord(k,h);h.assertValueEqual(tag.getLong("issued"),10001L,"Sequence count lost attempts");h.assertValueEqual(tag.getLongArray("pending").length,1,"Completed history accumulated receipts");h.assertTrue(tag.getList("completed",net.minecraft.nbt.Tag.TAG_STRING).isEmpty(),"New attempts accumulated UUID tombstones");h.assertTrue(savedSize(k,h)<=baseline+8,"Saved history grew with 9800 completed attempts");
        var loaded=CannabisKnowledge.load(k.save(new CompoundTag(),h.getLevel().registryAccess()),h.getLevel().registryAccess());var before=loaded.view(owner,CannabisCatalog.server());h.assertValueEqual(before.journal().size(),64,"Journal is not bounded");
        var beforeReplay=savedRecord(loaded,h).copy();h.assertFalse(loaded.complete(owner,"blueberry",spent),"Ancient completed recovery was credited again");h.assertValueEqual(savedRecord(loaded,h),beforeReplay,"Repeated old completion changed notifications, revision or receipts");h.assertValueEqual(loaded.view(owner,CannabisCatalog.server()),before,"Repeated old completion changed progress/preferences");
        h.assertTrue(loaded.complete(owner,"haze",CannabisAttempt.load(delayed.save())),"Delayed second-parent completion was expired");h.assertTrue(loaded.cultivated(owner,"haze"),"Dedup swallowed sibling cultivation");h.assertValueEqual(savedRecord(loaded,h).getLongArray("pending").length,0,"Spent delayed receipt remained pending");h.assertFalse(loaded.complete(owner,"haze",delayed),"Delayed attempt credited twice");h.succeed();
    }
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void legacyHistoryMigratesWithoutEvictingOldProtection(GameTestHelper h){
        var k=new CannabisKnowledge();UUID owner=UUID.randomUUID();var ancient=new CannabisAttempt(UUID.randomUUID(),"blueberry","haze","blue_dream",.46F);k.complete(owner,"blueberry",ancient);k.bookmark(owner,"blue_dream");k.compare(owner,"blue_dream");
        for(int i=0;i<255;i++)k.complete(owner,"blueberry",new CannabisAttempt(UUID.randomUUID(),"blueberry","haze","",0));
        var old=k.save(new CompoundTag(),h.getLevel().registryAccess());var p=old.getList("players",net.minecraft.nbt.Tag.TAG_COMPOUND).getCompound(0);p.remove("issued");p.remove("pending");
        var migrated=CannabisKnowledge.load(old,h.getLevel().registryAccess());for(int i=0;i<256;i++)migrated.complete(owner,"blueberry",migrated.newAttempt("blueberry","haze","",0,owner));
        var before=migrated.view(owner,CannabisCatalog.server());h.assertFalse(migrated.complete(owner,"blueberry",ancient),"Migrated old UUID was evicted");h.assertValueEqual(migrated.view(owner,CannabisCatalog.server()),before,"Old duplicate changed journal or preferences");h.assertValueEqual(savedRecord(migrated,h).getList("completed",net.minecraft.nbt.Tag.TAG_STRING).size(),256,"Migration lost old protection or new history grew it");h.assertTrue(before.bookmarks().contains("blue_dream")&&before.comparison().contains("blue_dream")&&!before.routes().isEmpty(),"Migration discarded progress");h.succeed();
    }
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void independentOfflineOwnerTicketsSurviveRecoveryRestart(GameTestHelper h){
        var k=new CannabisKnowledge();UUID first=UUID.randomUUID(),offline=UUID.randomUUID();var attempt=k.newAttempt("blueberry","haze","blue_dream",.46F,first,offline);k.complete(first,"blueberry",attempt);
        for(int i=0;i<100;i++)k.complete(first,"blueberry",k.newAttempt("blueberry","haze","",0,first));
        var recovery=new CannabisRecovery(CannabisGenetics.pure("haze"),3,2,0,Optional.of(offline),Optional.of(attempt));var tag= CannabisRecovery.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE,recovery).getOrThrow();var restored=CannabisRecovery.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE,tag).getOrThrow();
        var buffer=new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),h.getLevel().registryAccess());try{CannabisRecovery.STREAM_CODEC.encode(buffer,restored);h.assertValueEqual(CannabisRecovery.STREAM_CODEC.decode(buffer),restored,"Recovery wire lost receipts");}finally{buffer.release();}
        var loaded=CannabisKnowledge.load(k.save(new CompoundTag(),h.getLevel().registryAccess()),h.getLevel().registryAccess());h.assertTrue(loaded.complete(offline,"haze",restored.attempt().orElseThrow()),"Offline delayed grower lost receipt across restart");h.assertValueEqual(loaded.view(offline,CannabisCatalog.server()).journal().size(),1,"Offline owner did not receive exactly one journal entry");h.assertFalse(loaded.complete(offline,"haze",attempt),"Recovered sibling duplicated offline credit");h.assertFalse(loaded.complete(first,"blueberry",attempt),"Old first-owner receipt resurrected");h.succeed();
    }
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void actualDeployerSiblingAfterLongHistoryKeepsOneAttempt(GameTestHelper h){
        UUID owner=UUID.randomUUID();var deployer=new com.simibubi.create.content.kinetics.deployer.DeployerFakePlayer(h.getLevel(),owner);var a=plant(h,A,"blueberry",deployer);var b=plant(h,B,"haze",deployer);CannabisGeneticsTestUtil.isolateCluster(h,List.of(A,B));a.forceStage(h.getLevel(),CannabisStage.FLOWERING);b.forceStage(h.getLevel(),CannabisStage.FLOWERING);
        var attempt=a.knowledgeAttempt();h.assertTrue(attempt.receiptScope().isPresent()&&attempt.tickets().size()==1,"Real same-owner pair did not share a ticket");var recovery=b.recoverySeed().get(InitDataComponents.CANNABIS_RECOVERY.get());var blockSave=b.saveWithoutMetadata(h.getLevel().registryAccess());a.forceStage(h.getLevel(),CannabisStage.READY);var k=CannabisKnowledge.get(h.getLevel().getServer());
        for(int i=0;i<100;i++)k.complete(owner,"blueberry",k.newAttempt("blueberry","haze","",0,owner));var before=k.view(owner,CannabisCatalog.server()).journal();
        b.loadWithComponents(blockSave,h.getLevel().registryAccess());b.restoreRecovery(h.getLevel(),recovery);b.forceStage(h.getLevel(),CannabisStage.READY);h.assertValueEqual(k.view(owner,CannabisCatalog.server()).journal(),before,"Delayed restored sibling repeated expired journal entry");h.assertTrue(k.cultivated(owner,"haze"),"Delayed sibling's own cultivation was suppressed");h.succeed();
    }
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void resetAndForeignScopeCannotResurrectSpentTickets(GameTestHelper h){
        var k=new CannabisKnowledge();UUID owner=UUID.randomUUID();var spent=k.newAttempt("blueberry","haze","",0,owner);k.complete(owner,"blueberry",spent);var pending=k.newAttempt("blueberry","haze","",0,owner);k.reset(owner);
        k.complete(owner,"blueberry",spent);h.assertTrue(k.view(owner,CannabisCatalog.server()).journal().isEmpty(),"Reset resurrected spent attempt");h.assertTrue(k.complete(owner,"blueberry",pending),"Reset discarded legitimate outstanding cycle");
        var foreign=new CannabisKnowledge();foreign.newAttempt("blueberry","haze","",0,owner);foreign.complete(owner,"blueberry",pending);h.assertTrue(foreign.view(owner,CannabisCatalog.server()).journal().isEmpty(),"Other world reused an issued sequence");h.succeed();
    }
    private static final BlockPos A=new BlockPos(1,2,1),B=A.east();
    private static ServerPlayer player(GameTestHelper h){return new ServerPlayer(h.getLevel().getServer(),h.getLevel(),new com.mojang.authlib.GameProfile(UUID.randomUUID(),"GuideTest"),ClientInformation.createDefault());}
    private static BlockEntityCannabis plant(GameTestHelper h,BlockPos p,String strain,net.minecraft.world.entity.LivingEntity owner){
        h.setBlock(p.below(),Blocks.FARMLAND);h.setBlock(p,InitItems.CANNABIS.get());var be=(BlockEntityCannabis)h.getLevel().getBlockEntity(h.absolutePos(p));
        ((com.tm.calemicrime.block.BlockCannabis)be.getBlockState().getBlock()).setPlacedBy(h.getLevel(),be.getBlockPos(),be.getBlockState(),owner,CannabisStacks.seed(strain));return be;
    }
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void sameBookNeverTransfersReaderKnowledge(GameTestHelper h){
        var a=player(h);var b=player(h);var book=new ItemStack(InitItems.CANNABIS_FIELD_GUIDE.get());var before=book.getComponentsPatch();
        a.getInventory().setItem(0,book);a.getInventory().setItem(1,CannabisStacks.seed("blueberry"));h.assertTrue(CannabisKnowledgeEvents.scanSeeds(a),"Server seed acquisition was missed");
        var k=CannabisKnowledge.get(a.server);h.assertTrue(k.acquired(a.getUUID(),"blueberry"),"Reader A missed name");h.assertFalse(k.cultivated(a.getUUID(),"blueberry"),"Seed receipt granted cultivation");
        a.getInventory().setItem(0,ItemStack.EMPTY);b.getInventory().setItem(0,book);b.getInventory().setItem(1,CannabisStacks.product(InitItems.TEENTH_OF_KUSH.get(),new CannabisProductData("blue_dream",CannabisQuality.Grade.ELITE),1));
        h.assertFalse(CannabisKnowledgeEvents.scanSeeds(b),"Finished bag/book granted seed discovery");h.assertTrue(k.view(b.getUUID(),CannabisCatalog.server()).equals(CannabisKnowledgeView.EMPTY),"Book recipient inherited another reader's record");h.assertValueEqual(book.getComponentsPatch(),before,"Book stored player knowledge");h.succeed();
    }
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void exactSuccessfulRouteIsSeparateFromCultivation(GameTestHelper h){
        var k=new CannabisKnowledge();UUID owner=UUID.randomUUID();k.acquire(owner,"blue_dream");h.assertTrue(k.view(owner,CannabisCatalog.server()).routes().isEmpty(),"Received result exposed recipes");
        var route=CannabisCatalog.server().findMutation(CannabisGenetics.pure("blueberry"),CannabisGenetics.pure("haze")).orElseThrow();var a=new CannabisAttempt(UUID.randomUUID(),"haze","blueberry","blue_dream",route.chance());
        k.complete(owner,"blueberry",a);var v=k.view(owner,CannabisCatalog.server());h.assertTrue(v.knows(route),"Actual reversed pair route was not learned");h.assertTrue(v.cultivated().contains("blueberry"),"Completed parent did not unlock reference");h.assertFalse(v.cultivated().contains("blue_dream"),"Breeding result granted child reference before growing it");
        h.assertFalse(v.knows(new CannabisMutation("thai","blueberry","blue_dream",.5F,"")),"Known child exposed another route");h.succeed();
    }
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void failureJournalDoesNotRuleOutPairOrGrantRoute(GameTestHelper h){var k=new CannabisKnowledge();UUID id=UUID.randomUUID();var attempt=new CannabisAttempt(UUID.randomUUID(),"blueberry","haze","",0);k.complete(id,"blueberry",attempt);var v=k.view(id,CannabisCatalog.server());h.assertValueEqual(v.journal(),List.of(attempt),"Failed attempt not journalled");h.assertTrue(v.routes().isEmpty(),"Failure taught a breeding route");h.assertFalse(k.acquired(id,"blue_dream"),"Failure acquired result");h.succeed();}
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void savedLedgerKeepsUUIDScopePreferencesAndDeduplication(GameTestHelper h){
        var k=new CannabisKnowledge();UUID id=UUID.randomUUID(),other=UUID.randomUUID();var a=new CannabisAttempt(UUID.randomUUID(),"blueberry","haze","blue_dream",.46F);k.complete(id,"blueberry",a);k.bookmark(id,"blue_dream");k.compare(id,"blue_dream");
        var expected=k.view(id,CannabisCatalog.server());var loaded=CannabisKnowledge.load(k.save(new CompoundTag(),h.getLevel().registryAccess()),h.getLevel().registryAccess());
        h.assertValueEqual(loaded.scope(),k.scope(),"Restart changed server scope");h.assertValueEqual(loaded.view(id,CannabisCatalog.server()),expected,"Save/restart lost journal or preferences");loaded.complete(id,"blueberry",a);h.assertValueEqual(loaded.view(id,CannabisCatalog.server()).journal().size(),1,"Completed sibling/recovered cycle repeated journal entry");h.assertValueEqual(loaded.view(other,CannabisCatalog.server()),CannabisKnowledgeView.EMPTY,"UUID isolation failed");h.succeed();
    }
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void reloadFiltersRemovedIdsAndKeepsHiddenHistory(GameTestHelper h){var k=new CannabisKnowledge();UUID id=UUID.randomUUID();k.cultivate(id,"blueberry");k.bookmark(id,"blueberry");k.compare(id,"blueberry");var reduced=CannabisCatalog.create(List.of(CannabisCatalog.server().find("afghani").orElseThrow(),CannabisCatalog.server().find("thai").orElseThrow(),CannabisCatalog.server().find("northern_lights_5").orElseThrow()),List.of(CannabisCatalog.server().findMutation(CannabisGenetics.pure("afghani"),CannabisGenetics.pure("thai")).orElseThrow())).getOrThrow();h.assertValueEqual(k.view(id,reduced),CannabisKnowledgeView.EMPTY,"Removed cultivar remained exposed after reload");h.assertTrue(k.view(id,CannabisCatalog.server()).cultivated().contains("blueberry"),"Filtering erased saved history");h.assertFalse(k.acquire(id,"not_a_real_cultivar"),"Invalid ID granted knowledge");h.succeed();}
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void planterCreditWaitsForReproductiveMaturityAndSurvivesSave(GameTestHelper h){
        var owner=player(h);var stranger=player(h);var a=plant(h,A,"afghani",owner);var k=CannabisKnowledge.get(owner.server);a.forceStage(h.getLevel(),CannabisStage.MATURE);h.assertFalse(k.cultivated(owner.getUUID(),"afghani"),"Vegetative maturity unlocked guide");
        a.loadWithComponents(a.saveWithoutMetadata(h.getLevel().registryAccess()),h.getLevel().registryAccess());h.assertValueEqual(a.grower(),owner.getUUID(),"Plant save lost grower attribution");a.forceStage(h.getLevel(),CannabisStage.READY);h.assertTrue(k.cultivated(owner.getUUID(),"afghani"),"Offline planter did not earn cultivation");h.assertFalse(k.cultivated(stranger.getUUID(),"afghani"),"Bystander received cultivation");h.succeed();
    }
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void interruptedPairKeepsAttributionAttemptAndSingleCompletion(GameTestHelper h){
        var owner=player(h);var a=plant(h,A,"blueberry",owner);var b=plant(h,B,"haze",owner);CannabisGeneticsTestUtil.isolateCluster(h,List.of(A,B));a.forceStage(h.getLevel(),CannabisStage.FLOWERING);b.forceStage(h.getLevel(),CannabisStage.FLOWERING);
        var attempt=a.knowledgeAttempt();h.assertTrue(attempt!=null,"Real pair lock did not mint journal identity");h.assertValueEqual(b.knowledgeAttempt(),attempt,"Sibling plants did not share attempt identity");var k=CannabisKnowledge.get(owner.server);h.assertTrue(k.view(owner.getUUID(),CannabisCatalog.server()).journal().isEmpty(),"Locked attempt learned too early");
        ItemStack seed=a.recoverySeed();seed=ItemStack.parseOptional(h.getLevel().registryAccess(),(CompoundTag)seed.saveOptional(h.getLevel().registryAccess()));var recovery=seed.get(InitDataComponents.CANNABIS_RECOVERY.get());h.assertValueEqual(recovery.grower().orElseThrow(),owner.getUUID(),"Recovery dropped owner");h.assertValueEqual(recovery.attempt().orElseThrow(),attempt,"Recovery rerolled journal identity");
        a.restoreRecovery(h.getLevel(),recovery);h.assertTrue(k.view(owner.getUUID(),CannabisCatalog.server()).journal().isEmpty(),"Recovery placement unlocked attempt");for(int i=0;i<recovery.remainingFlowerSteps();i++)a.advance(h.getLevel());b.forceStage(h.getLevel(),CannabisStage.READY);
        h.assertValueEqual(k.view(owner.getUUID(),CannabisCatalog.server()).journal().size(),1,"Paired/recovered siblings duplicated credit");h.assertTrue(k.cultivated(owner.getUUID(),"blueberry")&&k.cultivated(owner.getUUID(),"haze"),"Sibling dedup swallowed one parent's cultivation");h.succeed();
    }
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void stationaryDeployerCreditsRecordedOfflineHumanOnly(GameTestHelper h){
        UUID owner=UUID.randomUUID();var deployer=new com.simibubi.create.content.kinetics.deployer.DeployerFakePlayer(h.getLevel(),owner);var a=plant(h,A,"afghani",deployer);a.forceStage(h.getLevel(),CannabisStage.READY);var k=CannabisKnowledge.get(h.getLevel().getServer());h.assertTrue(k.cultivated(owner,"afghani"),"Stationary deployer owner not credited offline");
        deployer.onMinecartContraption=true;var b=plant(h,B,"thai",deployer);b.forceStage(h.getLevel(),CannabisStage.READY);h.assertTrue(b.grower()==null,"Moving deployer captured human attribution");h.assertFalse(k.cultivated(owner,"thai"),"Moving deployer granted knowledge");h.succeed();
    }
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void legacyRecoveryDoesNotInventOwner(GameTestHelper h){var owner=player(h);var a=plant(h,A,"afghani",owner);a.restoreRecovery(h.getLevel(),new CannabisRecovery(CannabisGenetics.pure("thai"),3,2,0));h.assertTrue(a.grower()==null,"Legacy recovery attributed old cycle to new holder");a.forceStage(h.getLevel(),CannabisStage.READY);h.assertFalse(CannabisKnowledge.get(owner.server).cultivated(owner.getUUID(),"afghani"),"Legacy cycle granted maturity to holder");h.succeed();}
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void twoGrowersEarnOnlyTheirOwnCompletedCycles(GameTestHelper h){
        var first=player(h);var second=player(h);var a=plant(h,A,"blueberry",first);var b=plant(h,B,"haze",second);CannabisGeneticsTestUtil.isolateCluster(h,List.of(A,B));a.forceStage(h.getLevel(),CannabisStage.FLOWERING);b.forceStage(h.getLevel(),CannabisStage.FLOWERING);var k=CannabisKnowledge.get(first.server);
        a.forceStage(h.getLevel(),CannabisStage.READY);h.assertValueEqual(k.view(first.getUUID(),CannabisCatalog.server()).journal().size(),1,"First grower missed own completed pair");h.assertTrue(k.view(second.getUUID(),CannabisCatalog.server()).journal().isEmpty(),"First root prematurely credited second grower");h.assertFalse(k.cultivated(first.getUUID(),"haze"),"First owner gained neighbour cultivation");
        b.forceStage(h.getLevel(),CannabisStage.READY);h.assertValueEqual(k.view(second.getUUID(),CannabisCatalog.server()).journal().size(),1,"Second grower missed separately completed root");h.assertFalse(k.cultivated(second.getUUID(),"blueberry"),"Second owner gained neighbour cultivation");h.succeed();
    }
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void operatorKnowledgeToolsRejectOrdinaryPlayers(GameTestHelper h){
        var p=player(h);var source=p.createCommandSourceStack().withPermission(0);var dispatcher=p.server.getCommands().getDispatcher();var k=CannabisKnowledge.get(p.server);k.acquire(p.getUUID(),"blueberry");
        for(String command:List.of("cannabis knowledge @s reset","cannabis knowledge @s grant_seed haze","cannabis knowledge @s grant_route blueberry haze blue_dream","cannabis assign_grower @s")){
            boolean rejected=false;try{dispatcher.execute(command,source);}catch(com.mojang.brigadier.exceptions.CommandSyntaxException denied){rejected=true;}h.assertTrue(rejected,"Non-operator accessed "+command);
        }h.assertTrue(k.acquired(p.getUUID(),"blueberry")&&!k.acquired(p.getUUID(),"haze"),"Denied operator command mutated knowledge");h.succeed();
    }
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void knowledgePacketAndLegacyRecoveryCodecsRoundTrip(GameTestHelper h){
        var k=new CannabisKnowledge();UUID id=UUID.randomUUID();k.acquire(id,"blueberry");var before=new com.tm.calemicrime.packet.PacketCannabisKnowledge(k.scope(),id,7,CannabisCatalog.server().fingerprint(),60,k.view(id,CannabisCatalog.server()),false);
        var bytes=new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());try{before.toBytes(bytes);h.assertValueEqual(new com.tm.calemicrime.packet.PacketCannabisKnowledge(bytes),before,"Knowledge wire codec lost UUID scope/milestones");}finally{bytes.release();}
        var old=new CannabisRecovery(CannabisGenetics.pure("thai"),3,2,10);var tag=CannabisRecovery.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE,old).getOrThrow();h.assertValueEqual(CannabisRecovery.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE,tag).getOrThrow(),old,"Legacy recovery codec no longer accepts missing attribution");h.succeed();
    }
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void giftedLineageStaysHiddenUntilReaderLearnsExactRoute(GameTestHelper h){
        var genetics=CannabisBreedingGameTests.forcedSuccessOutcome(CannabisGenetics.pure("blueberry"),CannabisGenetics.pure("haze"),91).sibling0();var seed=CannabisStacks.seed(genetics);var before=CannabisKnowledgePresentation.view();
        try{CannabisKnowledgePresentation.install(CannabisKnowledgeView.EMPTY);com.tm.calemicrime.item.ItemCannabisSeed.setShiftHeldForTests(true);com.tm.calemicrime.item.ItemCannabisSeed.setCtrlHeldForTests(true);var lines=new ArrayList<net.minecraft.network.chat.Component>();seed.getItem().appendHoverText(seed,null,lines,TooltipFlag.NORMAL);h.assertTrue(lines.stream().anyMatch(s->s.getString().contains("Undiscovered breeding route")),"Gift disclosed lineage");h.assertFalse(lines.stream().anyMatch(s->s.getString().contains("Blueberry × Haze")),"Hidden exact route leaked through tooltip");}
        finally{CannabisKnowledgePresentation.install(before);com.tm.calemicrime.item.ItemCannabisSeed.setShiftHeldForTests(null);com.tm.calemicrime.item.ItemCannabisSeed.setCtrlHeldForTests(null);}h.succeed();
    }
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void dynamicBagNamesPreserveCommercialComponentsAndStacking(GameTestHelper h){
        for(String id:List.of("blue_cheese","northern_lights_5")){var bag=CannabisStacks.product(InitItems.TEENTH_OF_KUSH.get(),new CannabisProductData(id,CannabisQuality.Grade.ELITE),7);var before=bag.getComponentsPatch();String expected="Teenth of "+CannabisCatalog.server().find(id).orElseThrow().displayName()+" cannabis";h.assertValueEqual(bag.getHoverName().getString(),expected,"Wrong strain name in filled bag");h.assertValueEqual(bag.getComponentsPatch(),before,"Naming mutated product identity");h.assertTrue(ItemStack.isSameItemSameComponents(bag,bag.copy()),"Dynamic name broke stacking");h.assertFalse(bag.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME),"Bag received custom name component");}
        var invalid=CannabisStacks.product(InitItems.TEENTH_OF_KUSH.get(),new CannabisProductData("unknown_test",CannabisQuality.Grade.STANDARD),1);h.assertTrue(invalid.getHoverName().getString().contains("Unknown cannabis strain"),"Unknown identity invented a cultivar");h.succeed();
    }
}

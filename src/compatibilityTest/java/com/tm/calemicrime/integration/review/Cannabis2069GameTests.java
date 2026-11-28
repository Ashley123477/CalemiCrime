package com.tm.calemicrime.integration.review;

import com.google.gson.*;
import com.tm.calemicrime.blockentity.BlockEntityCannabis;
import com.tm.calemicrime.cannabis.*;
import com.tm.calemicrime.cannabis.knowledge.*;
import com.tm.calemicrime.init.*;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.neoforged.neoforge.gametest.*;
import java.util.*;

@GameTestHolder("calemicrime")
@PrefixGameTestTemplate(false)
public final class Cannabis2069GameTests {
    private static final BlockPos ROOT=new BlockPos(2,2,2);

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void lockedPairKeepsDiscoveryWhenRecipeChangesBeforeMaturity(GameTestHelper h) {
        var original=CannabisCatalog.server();UUID owner=UUID.randomUUID();
        var ledger=CannabisKnowledge.get(h.getLevel().getServer());
        try {
            install(CannabisCatalog.create(List.of(foundation("northern_lights_5"),foundation("blueberry"),foundation("haze"),derived("blue_dream")),
                    List.of(new CannabisMutation("blueberry","haze","blue_dream",1F,""))).getOrThrow());
            var a=plant(h,ROOT,CannabisGenetics.pure("blueberry"));var b=plant(h,ROOT.east(),CannabisGenetics.pure("haze"));
            a.assignGrower(owner);b.assignGrower(owner);
            a.forceStage(h.getLevel(),CannabisStage.FLOWERING);b.forceStage(h.getLevel(),CannabisStage.FLOWERING);
            var attempt=a.knowledgeAttempt();h.assertTrue(attempt!=null&&attempt.successful(),"Fixture must lock a successful actual pair");
            h.assertTrue(ledger.view(owner,CannabisCatalog.server()).journal().isEmpty(),"Locked roll earned credit early");
            install(CannabisCatalog.create(List.of(foundation("northern_lights_5"),foundation("blueberry"),foundation("haze"),foundation("blue_dream")),List.of()).getOrThrow());
            a.forceStage(h.getLevel(),CannabisStage.READY);b.forceStage(h.getLevel(),CannabisStage.READY);
            h.assertTrue(ledger.knows(owner,"blueberry","haze","blue_dream"),"Recipe change discarded completed route");
            h.assertTrue(ledger.acquired(owner,"blue_dream"),"Existing result was not discovered");
            h.assertTrue(ledger.view(owner,CannabisCatalog.server()).routes().isEmpty(),"Inactive route leaked into the field guide");
            var restored=roundTripLedger(h,ledger);
            h.assertFalse(restored.complete(owner,"blueberry",attempt),"Sibling receipt was credited twice after restart");
            h.assertValueEqual(restored.view(owner,CannabisCatalog.server()).journal().size(),1,"Sibling completed journal twice");
            install(original);
            h.assertTrue(restored.view(owner,original).knows(original.findMutation(CannabisGenetics.pure("blueberry"),CannabisGenetics.pure("haze")).orElseThrow()),"Restored recipe did not reveal historical route");
            h.assertValueEqual(restored.view(owner,original).routes().get(attempt.routeKey()),1F,"Reload replaced actual roll chance");
        } finally { install(original); }
        h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void removedResultIsRetainedHiddenAcrossRestartAndReceiptReplay(GameTestHelper h) {
        var original=CannabisCatalog.server();var ledger=new CannabisKnowledge();UUID owner=UUID.randomUUID();
        var attempt=ledger.newAttempt("blueberry","haze","blue_dream",.46F,owner);
        try {
            install(CannabisCatalog.create(List.of(foundation("northern_lights_5"),foundation("blueberry"),foundation("haze")),List.of()).getOrThrow());
            h.assertTrue(ledger.complete(owner,"blueberry",attempt),"Committed completion was rejected");
            ledger=roundTripLedger(h,ledger);
            h.assertTrue(ledger.acquired(owner,"blue_dream"),"Missing result was erased from history");
            h.assertFalse(ledger.view(owner,CannabisCatalog.server()).acquired().contains("blue_dream"),"Removed result remained visible");
            h.assertTrue(ledger.view(owner,CannabisCatalog.server()).routes().isEmpty(),"Removed route remained visible");
            h.assertFalse(ledger.complete(owner,"blueberry",attempt),"Spent receipt resurrected while result was absent");
        } finally { install(original); }
        var view=ledger.view(owner,original);
        h.assertTrue(view.acquired().contains("blue_dream")&&view.routes().containsKey(attempt.routeKey()),"Restored catalogue did not recover result and route");
        h.assertFalse(view.cultivated().contains("blue_dream"),"Breeding unlocked the child's cultivation reference");h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void unsuccessfulAndUnissuedAttemptsCannotGrantHistoricalRoutes(GameTestHelper h) {
        var ledger=new CannabisKnowledge();UUID owner=UUID.randomUUID(),other=UUID.randomUUID();
        var failure=ledger.newAttempt("blueberry","haze","",0,owner);ledger.complete(owner,"blueberry",failure);
        var successful=ledger.newAttempt("blueberry","haze","blue_dream",.46F,other);
        ledger.complete(owner,"blueberry",successful);ledger=roundTripLedger(h,ledger);
        h.assertTrue(ledger.view(owner,CannabisCatalog.server()).routes().isEmpty(),"Failure or another grower's receipt granted route");
        h.assertFalse(ledger.acquired(owner,"blue_dream"),"Failure or foreign receipt acquired result");
        h.assertValueEqual(ledger.view(owner,CannabisCatalog.server()).journal().size(),1,"Unissued receipt entered completed journal");h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void oldCompletedJournalRepairsLostDiscoveryWithoutReplayingReceipt(GameTestHelper h) {
        var ledger=new CannabisKnowledge();UUID owner=UUID.randomUUID();var attempt=ledger.newAttempt("blueberry","haze","blue_dream",.46F,owner);
        ledger.complete(owner,"blueberry",attempt);var saved=ledger.save(new CompoundTag(),h.getLevel().registryAccess());
        var record=saved.getList("players",Tag.TAG_COMPOUND).getCompound(0);
        record.put("routes",new ListTag());var acquired=new ListTag();acquired.add(StringTag.valueOf("blueberry"));record.put("acquired",acquired);
        var repaired=CannabisKnowledge.load(saved,h.getLevel().registryAccess());
        h.assertTrue(repaired.acquired(owner,"blue_dream")&&repaired.knows(owner,"blueberry","haze","blue_dream"),"Completed journal did not repair old missing credit");
        h.assertFalse(repaired.complete(owner,"blueberry",attempt),"Repair resurrected spent receipt");
        var checkpoint=repaired.save(new CompoundTag(),h.getLevel().registryAccess());
        h.assertValueEqual(roundTripLedger(h,repaired).save(new CompoundTag(),h.getLevel().registryAccess()),checkpoint,"Journal repair is not idempotent");h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void invalidParentAllelesMigrateThroughNativeLoading(GameTestHelper h) { verifyInvalidAlleles(h,"Genetics");h.succeed(); }
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void invalidFirstSiblingAllelesMigrateThroughNativeLoading(GameTestHelper h) { verifyInvalidAlleles(h,"Sibling0");h.succeed(); }
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void invalidSecondSiblingAllelesMigrateThroughNativeLoading(GameTestHelper h) { verifyInvalidAlleles(h,"Sibling1");h.succeed(); }
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void invalidRecoveredAllelesMigrateThroughNativeLoading(GameTestHelper h) { verifyInvalidAlleles(h,"RecoveredOffspring");h.succeed(); }

    private static void verifyInvalidAlleles(GameTestHelper h,String key) {
        var genetics=withHistory(CannabisGenetics.pure("blueberry").withBreedingAttempts(7),history(3));
        var plant=plant(h,ROOT,genetics);var pristine=plant.saveWithFullMetadata(h.getLevel().registryAccess());
        var parent=pristine.getCompound("Genetics");var pair=new CompoundTag();pair.putString("Kind","Discovery");pair.putString("DiscoveredStrainId","blueberry");
        pair.put("Sibling0",parent.copy());pair.put("Sibling1",parent.copy());pristine.put("PairOutcome",pair);
        pristine.putString("PairPartner",plant.getBlockPos().east().toShortString());
        pristine.put("RecoveredOffspring",parent.copy());pristine.putInt("RecoveredRemaining",3);
        UUID owner=UUID.randomUUID();pristine.putUUID("Grower",owner);pristine.putLong("PoorConditionTicks",123L);
        for(var trait:CannabisTrait.values())for(int allele=0;allele<2;allele++)for(int invalid:new int[]{trait.min()-1,trait.max()+1}) {
            var tag=pristine.copy();var target=key.startsWith("Sibling")?tag.getCompound("PairOutcome").getCompound(key):tag.getCompound(key);
            var values=target.getIntArray("Genome");values[trait.ordinal()*2+allele]=invalid;target.putIntArray("Genome",values);
            var loaded=BlockEntity.loadStatic(plant.getBlockPos(),plant.getBlockState(),tag,h.getLevel().registryAccess());
            h.assertTrue(loaded instanceof BlockEntityCannabis,"Native loader skipped plant for "+key+" "+trait+"="+invalid);
            var restored=(BlockEntityCannabis)loaded;
            CannabisGenetics actual=switch(key) {case "Genetics"->restored.genetics();case "Sibling0"->restored.pairOutcome().sibling0();case "Sibling1"->restored.pairOutcome().sibling1();default->restored.committedSeed();};
            h.assertValueEqual(actual,genetics,"Migration discarded identity, attempts or actual lineage for "+key);
            h.assertValueEqual(restored.grower(),owner,"Genome fallback erased grower");
            h.assertValueEqual(restored.poorConditionTicks(),123L,"Genome fallback erased stress");
            var again=BlockEntity.loadStatic(plant.getBlockPos(),plant.getBlockState(),restored.saveWithFullMetadata(h.getLevel().registryAccess()),h.getLevel().registryAccess());
            h.assertTrue(again instanceof BlockEntityCannabis,"Migrated plant cannot be saved/reloaded");
        }
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void unknownIdentityGenomeFallbackDoesNotInventCultivar(GameTestHelper h) {
        var plant=plant(h,ROOT,CannabisGenetics.pure("removed_cultivar"));var tag=plant.saveWithFullMetadata(h.getLevel().registryAccess());
        tag.getCompound("Genetics").putIntArray("Genome",new int[]{-1,20,2,3,4,4,8,8,8,8});
        var loaded=(BlockEntityCannabis)BlockEntity.loadStatic(plant.getBlockPos(),plant.getBlockState(),tag,h.getLevel().registryAccess());
        h.assertTrue(loaded!=null,"Unknown identity fallback skipped plant");
        h.assertValueEqual(loaded.genetics(),CannabisGenetics.pure("removed_cultivar"),"Fallback invented or changed cultivar identity");h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void natural257StepOffspringSurvivesSeedRecoveryWireAndPlantSaves(GameTestHelper h) {
        var child=longNaturalLine();h.assertValueEqual(child.lineage().size(),257,"Fixture did not cross old 256-step limit");
        verifyGeneticsRoundTrips(h,child);
        var plant=plant(h,ROOT,child);var restored=(BlockEntityCannabis)BlockEntity.loadStatic(plant.getBlockPos(),plant.getBlockState(),plant.saveWithFullMetadata(h.getLevel().registryAccess()),h.getLevel().registryAccess());
        h.assertTrue(restored!=null,"Extended plant lineage cannot load");h.assertValueEqual(restored.genetics(),child,"Plant persistence truncated actual lineage");h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void lineageBoundariesHaveIdenticalItemAndWireLimits(GameTestHelper h) {
        for(int size:new int[]{255,256,257,CannabisLineageStep.MAX_STEPS})verifyGeneticsRoundTrips(h,withHistory(CannabisGenetics.pure("blueberry"),history(size)));
        boolean rejected=false;try {withHistory(CannabisGenetics.pure("blueberry"),history(CannabisLineageStep.MAX_STEPS+1));}catch(IllegalArgumentException expected){rejected=true;}
        h.assertTrue(rejected,"Constructor accepted genetics its codecs cannot store");
        var tag=(CompoundTag)CannabisGenetics.CODEC.encodeStart(NbtOps.INSTANCE,CannabisGenetics.pure("blueberry")).getOrThrow();
        var list=new ListTag();for(var step:history(CannabisLineageStep.MAX_STEPS+1)){var entry=new CompoundTag();entry.putString("parent_a",step.parentA());entry.putString("parent_b",step.parentB());entry.putString("result",step.result());list.add(entry);}tag.put("lineage",list);
        h.assertTrue(CannabisGenetics.CODEC.parse(NbtOps.INSTANCE,tag).isError(),"NBT codec accepted oversized lineage");
        for(int size:new int[]{-1,CannabisLineageStep.MAX_STEPS+1}) {
            var buffer=Unpooled.buffer();try {
                CannabisGenetics.STREAM_CODEC.encode(buffer,CannabisGenetics.pure("blueberry"));buffer.writerIndex(buffer.writerIndex()-1);net.minecraft.network.codec.ByteBufCodecs.VAR_INT.encode(buffer,size);
                rejected=false;try {CannabisGenetics.STREAM_CODEC.decode(buffer);}catch(io.netty.handler.codec.DecoderException expected){rejected=true;}
                h.assertTrue(rejected,"Wire decoder accepted invalid lineage count "+size);
            } finally {buffer.release();}
        }
        h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void discoveryCapacityChecksBeforeRandomnessAndPreservesExactLimit(GameTestHelper h) {
        var catalog=CannabisCatalog.server();var second=CannabisGenetics.pure("haze");
        var first=withHistory(CannabisGenetics.pure("blueberry"),history(CannabisLineageStep.MAX_STEPS-1));
        h.assertTrue(CannabisBreeding.canPreserveLineage(catalog,first,second),"Exact-fit discovery was blocked");
        var child=CannabisBreeding.generatePairOutcome(new LegacyRandomSource(0){@Override public double nextDouble(){return 0D;}},catalog,first,second).sibling0();
        h.assertValueEqual(child.lineage().size(),CannabisLineageStep.MAX_STEPS,"Exact-fit history was truncated");verifyGeneticsRoundTrips(h,child);
        first=withHistory(first,history(CannabisLineageStep.MAX_STEPS));
        h.assertFalse(CannabisBreeding.canPreserveLineage(catalog,first,second),"Unsaveable discovery was eligible");
        var random=RandomSource.create(77);var control=RandomSource.create(77);boolean rejected=false;
        try {CannabisBreeding.generatePairOutcome(random,catalog,first,second);}catch(IllegalArgumentException expected){rejected=true;}
        h.assertTrue(rejected,"Direct engine call generated oversized offspring");h.assertValueEqual(random.nextLong(),control.nextLong(),"Capacity rejection consumed a roll");h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void automaticPairingSkipsUnsafeHistoryAndStillFindsSafePartner(GameTestHelper h) {
        var full=withHistory(CannabisGenetics.pure("blueberry"),history(CannabisLineageStep.MAX_STEPS));
        var a=plant(h,ROOT,full);var b=plant(h,ROOT.west(),CannabisGenetics.pure("haze"));
        a.forceStage(h.getLevel(),CannabisStage.FLOWERING);b.forceStage(h.getLevel(),CannabisStage.FLOWERING);
        h.assertFalse(a.hasCommitment()||b.hasCommitment(),"Over-capacity pair locked an unsafe outcome");
        h.assertTrue(a.knowledgeAttempt()==null&&b.knowledgeAttempt()==null,"Rejected pair minted an attempt receipt");
        var c=plant(h,ROOT.east(),CannabisGenetics.pure("afghani"));c.forceStage(h.getLevel(),CannabisStage.FLOWERING);
        h.assertTrue(a.hasPair()&&c.hasPair()&&!b.hasPair(),"Unsafe neighbour prevented a safe no-recipe pair");
        h.assertValueEqual(a.committedSeed().lineage(),full.lineage(),"Safe parental cross truncated history");verifyGeneticsRoundTrips(h,a.committedSeed());h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void clientUpdateTagOmitsPairOutcomeAndGenome(GameTestHelper h) {
        var a=plant(h,ROOT,CannabisGenetics.pure("blueberry"));var b=plant(h,ROOT.west(),CannabisGenetics.pure("haze"));
        a.forceStage(h.getLevel(),CannabisStage.FLOWERING);b.forceStage(h.getLevel(),CannabisStage.FLOWERING);
        h.assertTrue(a.hasPair(),"Fixture plants did not pair");
        var registries=h.getLevel().registryAccess();
        h.assertTrue(a.saveWithoutMetadata(registries).contains("PairOutcome"),"Server save lost the pair outcome");
        var sync=a.getUpdateTag(registries);
        for(String key:List.of("PairPartner","PairOutcome","RecoveredOffspring","KnowledgeAttempt","Grower"))
            h.assertFalse(sync.contains(key),"Client update tag leaked "+key);
        var genetics=sync.getCompound("Genetics");
        h.assertFalse(genetics.contains("Genome")||genetics.contains("Lineage"),"Client update tag leaked genome/lineage");
        h.assertValueEqual(genetics.getString("StrainId"),"blueberry","Client lost the strain id needed for colours");
        h.assertTrue(sync.contains("Stage")&&sync.contains("CurrentHeight"),"Client lost render state");h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void capacityUsesCanonicalOrderWhenTheLargerRootInitiates(GameTestHelper h) {
        var step=new CannabisLineageStep("old_a","old_b","old_result");
        var shortHistory=withHistory(CannabisGenetics.pure("blueberry"),List.of(step));
        var fullHistory=withHistory(CannabisGenetics.pure("haze"),Collections.nCopies(CannabisLineageStep.MAX_STEPS,step));
        var a=plant(h,ROOT,shortHistory);var b=plant(h,ROOT.west(),fullHistory);
        h.assertTrue(b.getBlockPos().compareTo(a.getBlockPos())<0,"Fixture must put long history first in canonical order");
        a.forceStage(h.getLevel(),CannabisStage.FLOWERING);b.forceStage(h.getLevel(),CannabisStage.FLOWERING);
        h.assertFalse(a.attemptPairing(h.getLevel()),"Larger initiator bypassed the canonical capacity check");
        h.assertFalse(b.attemptPairing(h.getLevel()),"Smaller initiator bypassed the canonical capacity check");
        h.assertFalse(a.hasCommitment()||b.hasCommitment(),"Rejected pair retained a partial commitment");
        h.assertTrue(a.knowledgeAttempt()==null&&b.knowledgeAttempt()==null,"Rejected pair minted a receipt");
        verifyGeneticsRoundTrips(h,b.genetics());h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void selectiveBreedingAtHistoryLimitKeepsActualHistory(GameTestHelper h) {
        var parent=withHistory(CannabisGenetics.pure("blueberry"),history(CannabisLineageStep.MAX_STEPS));
        h.assertTrue(CannabisBreeding.canPreserveLineage(CannabisCatalog.server(),parent,parent),"Selective breeding unnecessarily blocked full history");
        var outcome=CannabisBreeding.generatePairOutcome(RandomSource.create(3),CannabisCatalog.server(),parent,parent);
        h.assertValueEqual(outcome.sibling0().lineage(),parent.lineage(),"Selective cross changed recorded history");
        h.assertValueEqual(outcome.sibling0().breedingAttempts(),1,"Selective breeding stopped progressing");verifyGeneticsRoundTrips(h,outcome.sibling0());h.succeed();
    }

    private static void verifyGeneticsRoundTrips(GameTestHelper h,CannabisGenetics genetics) {
        h.assertValueEqual(CannabisGenetics.CODEC.parse(NbtOps.INSTANCE,CannabisGenetics.CODEC.encodeStart(NbtOps.INSTANCE,genetics).getOrThrow()).getOrThrow(),genetics,"Genetics NBT lost history");
        var seed=CannabisStacks.seed(genetics);var recovery=new CannabisRecovery(genetics,3,2,7);seed.set(InitDataComponents.CANNABIS_RECOVERY.get(),recovery);
        var saved=ItemStack.parseOptional(h.getLevel().registryAccess(),(CompoundTag)seed.save(h.getLevel().registryAccess()));
        h.assertValueEqual(CannabisStacks.genetics(saved),genetics,"Seed NBT lost history");h.assertValueEqual(saved.get(InitDataComponents.CANNABIS_RECOVERY.get()),recovery,"Recovery NBT lost committed history");
        var buffer=new RegistryFriendlyByteBuf(Unpooled.buffer(),h.getLevel().registryAccess());
        try {ItemStack.STREAM_CODEC.encode(buffer,seed);var wire=ItemStack.STREAM_CODEC.decode(buffer);h.assertValueEqual(CannabisStacks.genetics(wire),genetics,"Seed wire lost history");h.assertValueEqual(wire.get(InitDataComponents.CANNABIS_RECOVERY.get()),recovery,"Recovery wire lost history");}finally{buffer.release();}
    }
    private static CannabisGenetics longNaturalLine() {
        var strains=new ArrayList<CannabisStrain>();var mutations=new ArrayList<CannabisMutation>();strains.add(foundation("northern_lights_5"));strains.add(foundation("audit_anchor"));String parent="northern_lights_5";
        for(int i=1;i<=127;i++){String id="audit_child_"+i;strains.add(derived(id));mutations.add(new CannabisMutation(parent,"audit_anchor",id,1F,""));parent=id;}
        for(String id:List.of("audit_branch_x","audit_branch_y","audit_merge"))strains.add(derived(id));
        mutations.add(new CannabisMutation(parent,"audit_anchor","audit_branch_x",1F,""));mutations.add(new CannabisMutation(parent,"northern_lights_5","audit_branch_y",1F,""));mutations.add(new CannabisMutation("audit_branch_x","audit_branch_y","audit_merge",1F,""));
        var catalog=CannabisCatalog.create(strains,mutations).getOrThrow();var line=CannabisGenetics.pure("northern_lights_5");var reverse=line;var anchor=CannabisGenetics.pure("audit_anchor");var random=RandomSource.create(7);
        for(int i=1;i<=127;i++){line=CannabisBreeding.generatePairOutcome(random,catalog,line,anchor).sibling0();reverse=CannabisBreeding.generatePairOutcome(random,catalog,anchor,reverse).sibling0();}
        var x=CannabisBreeding.generatePairOutcome(random,catalog,line,anchor).sibling0();var y=CannabisBreeding.generatePairOutcome(random,catalog,reverse,CannabisGenetics.pure("northern_lights_5")).sibling0();return CannabisBreeding.generatePairOutcome(random,catalog,x,y).sibling0();
    }
    private static List<CannabisLineageStep> history(int count){var list=new ArrayList<CannabisLineageStep>();for(int i=0;i<count;i++)list.add(new CannabisLineageStep("historic_a_"+i,"historic_b_"+i,"historic_result_"+i));return list;}
    private static CannabisGenetics withHistory(CannabisGenetics base,List<CannabisLineageStep> history){return new CannabisGenetics(base.strainId(),base.primary(),base.secondary(),base.stability(),base.breedingAttempts(),base.contributors(),base.genome(),history);}
    private static CannabisKnowledge roundTripLedger(GameTestHelper h,CannabisKnowledge ledger){return CannabisKnowledge.load(ledger.save(new CompoundTag(),h.getLevel().registryAccess()),h.getLevel().registryAccess());}
    private static BlockEntityCannabis plant(GameTestHelper h,BlockPos pos,CannabisGenetics genetics){h.setBlock(pos.below(),Blocks.FARMLAND);h.setBlock(pos.above(5),Blocks.GLOWSTONE);h.setBlock(pos,InitItems.CANNABIS.get());BlockEntityCannabis plant=h.getBlockEntity(pos);plant.initialize(genetics,h.getLevel().getRandom());return plant;}
    private static CannabisStrain foundation(String id){return new CannabisStrain(id,id,8,8,2,3,4,10,16,"#557755","#88AA66",0,true,"");}
    private static CannabisStrain derived(String id){return new CannabisStrain(id,id,8,8,2,3,4,10,16,"#557755","#88AA66",0,false,"");}
    private static void install(CannabisCatalog catalog){var gson=new GsonBuilder().setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES).create();var json=new JsonObject();json.add("strains",gson.toJsonTree(catalog.strains()));json.add("mutations",gson.toJsonTree(catalog.mutations()));if(!CannabisCatalog.reload(Map.of(ResourceLocation.parse("calemicrime:regression2069"),json)))throw new AssertionError("Fixture catalogue rejected");}
}

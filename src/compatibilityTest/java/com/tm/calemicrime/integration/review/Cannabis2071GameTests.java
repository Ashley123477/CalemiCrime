package com.tm.calemicrime.integration.review;

import com.ashley.ceconomy.api.trade.*;
import com.google.gson.*;
import com.tm.calemicrime.blockentity.BlockEntityCannabis;
import com.tm.calemicrime.cannabis.*;
import com.tm.calemicrime.init.*;
import com.tm.calemicrime.integration.ceconomy.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.*;
import java.util.*;

@GameTestHolder("calemicrime")
@PrefixGameTestTemplate(false)
public final class Cannabis2071GameTests {
    private static final BlockPos ROOT=new BlockPos(2,2,2);

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void shearingUnknownReadyParentMustKeepCommittedOffspring(GameTestHelper h){unknownParent(h,true);h.succeed();}
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void breakingUnknownReadyParentControl(GameTestHelper h){unknownParent(h,false);h.succeed();}
    private static void unknownParent(GameTestHelper h,boolean shears){
        var original=CannabisCatalog.server();
        try{
            install(CannabisCatalog.create(List.of(strain("northern_lights_5",true),strain("blueberry",true),strain("haze",true),strain("blue_dream",false)),List.of(new CannabisMutation("blueberry","haze","blue_dream",1F,""))).getOrThrow());
            var a=plant(h,ROOT,CannabisGenetics.pure("blueberry"));var b=plant(h,ROOT.east(),CannabisGenetics.pure("haze"));
            a.forceStage(h.getLevel(),CannabisStage.FLOWERING);b.forceStage(h.getLevel(),CannabisStage.FLOWERING);a.forceStage(h.getLevel(),CannabisStage.READY);
            var committed=a.committedSeed();h.assertValueEqual(committed.strainId(),"blue_dream","Fixture did not commit discovery");
            install(CannabisCatalog.create(List.of(strain("northern_lights_5",true),strain("haze",true),strain("blue_dream",true)),List.of()).getOrThrow());
            var before=tracked(h);var player=h.makeMockPlayer(GameType.SURVIVAL);
            if(shears)h.assertTrue(a.harvest(h.getLevel(),player,new ItemStack(Items.SHEARS),InteractionHand.MAIN_HAND),"Ready harvest refused");
            else h.assertTrue(a.destroyByPlayer(h.getLevel(),player),"Ready destruction refused");
            var seeds=drops(h,before).stream().map(ItemEntity::getItem).filter(s->s.is(InitItems.CANNABIS_SEEDS.get())).toList();
            h.assertValueEqual(seeds.size(),1,"Removal did not return one seed");
            h.assertValueEqual(CannabisStacks.genetics(seeds.getFirst()),committed,"Shearing discarded the locked offspring when only its parent disappeared from the catalogue");
        }finally{install(original);}
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void stalePriceProviderMustRejectCultivarRemovedByValidCatalogueReload(GameTestHelper h)throws Exception{stalePrice(h,"blueberry",false);h.succeed();}
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void stalePriceProviderStillPricesRetainedCultivarControl(GameTestHelper h)throws Exception{stalePrice(h,"haze",true);h.succeed();}
    private static void stalePrice(GameTestHelper h,String stockId,boolean eligible)throws Exception{
        var original=CannabisCatalog.server();var registered=TradeMatchRegistry.get(CannabisTradeProvider.ID);
        try{
            install(CannabisCatalog.create(List.of(strain("northern_lights_5",true),strain("haze",true)),List.of()).getOrThrow());
            JsonObject prices;try(var input=Cannabis2071GameTests.class.getResourceAsStream("/data/calemicrime/cannabis_prices/prices.json")){
                prices=JsonParser.parseReader(new java.io.InputStreamReader(java.util.Objects.requireNonNull(input),java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            }
            var apply=CannabisPriceReloadListener.class.getDeclaredMethod("apply",Map.class,ResourceManager.class,ProfilerFiller.class);apply.setAccessible(true);
            apply.invoke(new CannabisPriceReloadListener(),Map.of(ResourceLocation.parse("calemicrime:prices"),prices),h.getLevel().getServer().getResourceManager(),InactiveProfiler.INSTANCE);
            h.assertValueEqual(TradeMatchRegistry.get(CannabisTradeProvider.ID),registered,"Invalid price reload did not retain provider control");
            var template=new ItemStack(InitItems.TEENTH_OF_KUSH.get());
            var context=new TradeMatchProvider.Context(UUID.randomUUID(),h.getLevel().dimension().location(),h.absolutePos(ROOT),"",template,1,1L,true,new CompoundTag());
            var stock=CannabisStacks.product(InitItems.TEENTH_OF_KUSH.get(),new CannabisProductData(stockId,CannabisQuality.Grade.ELITE),1);
            var offer=TradeMatchRegistry.get(CannabisTradeProvider.ID).provider().quote(context,List.of(new TradeMatchProvider.Candidate(9,stock)),1);
            h.assertValueEqual(!offer.selections().isEmpty(),eligible,"Retained provider still offers payment for a cultivar absent from the active catalogue");
        }finally{install(original);TradeMatchRegistry.reload(CannabisTradeProvider.ID,()->registered.provider());}
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void acceptedZeroThcBaselineMustHaveFiniteStandardBreederScore(GameTestHelper h){
        var hemp=new CannabisStrain("audit_hemp","Hemp",8,8,2,3,4,0,0,"#557755","#88AA66",0,true,"");
        var catalog=CannabisCatalog.create(List.of(strain("northern_lights_5",true),hemp),List.of()).getOrThrow();
        var genetics=new CannabisGenetics("audit_hemp","audit_hemp","",100,null,CannabisGenome.of(hemp));var score=CannabisQuality.assess(genetics,catalog);
        h.assertTrue(Float.isFinite(score.relativeScorePercent()),"Accepted 0% THC cultivar has breeder score "+score.relativeScorePercent()+" and grade "+score.grade());
        h.assertValueEqual(score.relativeScorePercent(),0F,"Canonical baseline did not score zero");h.assertValueEqual(score.grade(),CannabisQuality.Grade.STANDARD,"Canonical baseline gained premium breeder grade");h.succeed();
    }
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void ordinaryBaselineScoreControl(GameTestHelper h){
        var score=CannabisQuality.assess(CannabisGenetics.pure("blueberry"),CannabisCatalog.server());
        h.assertTrue(Float.isFinite(score.relativeScorePercent()),"Ordinary baseline is not finite");h.assertValueEqual(score.relativeScorePercent(),0F,"Ordinary baseline did not score zero");h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void validLongLegacyHybridMustNotLoseCropDuringProductConstruction(GameTestHelper h){hybridHarvest(h,"a".repeat(64),"b".repeat(64));h.succeed();}
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void validNamespacedLegacyHybridMustNotLoseCropDuringProductConstruction(GameTestHelper h){hybridHarvest(h,"audit:parent_a","audit:parent_b");h.succeed();}
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void ordinaryLegacyHybridHarvestControl(GameTestHelper h){hybridHarvest(h,"audit_a","audit_b");h.succeed();}
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void maximumLengthNamespacedAnchorsHarvestAndProcess(GameTestHelper h){hybridHarvest(h,"a:"+"a".repeat(126),"b:"+"b".repeat(126));h.succeed();}
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void separatorContainingAnchorsRemainDistinct(GameTestHelper h){hybridHarvest(h,"audit_x_a","audit_b");h.succeed();}
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void rewardPreparationFailureKeepsOrganismAndCommittedSeed(GameTestHelper h){
        var initial=recovered(h);for(int i=0;i<4;i++)initial.advance(h.getLevel());
        var saved=initial.saveWithoutMetadata(h.getLevel().registryAccess());var child=initial.committedSeed();
        class FailingRewards extends BlockEntityCannabis {
            boolean fail;
            FailingRewards(){super(h.absolutePos(ROOT),h.getBlockState(ROOT));}
            @Override public int harvestGradePenalty(){if(fail)throw new IllegalArgumentException("Injected reward preparation failure");return super.harvestGradePenalty();}
        }
        var p=new FailingRewards();h.getLevel().setBlockEntity(p);p.loadWithComponents(saved,h.getLevel().registryAccess());p.fail=true;
        var before=tracked(h);var shears=new ItemStack(Items.SHEARS);boolean failed=false;
        try{p.harvest(h.getLevel(),h.makeMockPlayer(GameType.SURVIVAL),shears,InteractionHand.MAIN_HAND);}
        catch(IllegalArgumentException expected){failed=true;}
        h.assertTrue(failed,"Reward failure injection did not run");
        h.assertTrue(h.getLevel().getBlockEntity(h.absolutePos(ROOT))==p,"Reward failure removed plant");
        h.assertValueEqual(p.stage(),CannabisStage.READY,"Reward failure changed maturity");
        h.assertValueEqual(p.committedSeed(),child,"Reward failure lost committed offspring");
        h.assertValueEqual(drops(h,before).size(),0,"Reward failure partially emitted rewards");
        h.assertValueEqual(shears.getDamageValue(),0,"Reward failure damaged shears");
        p.fail=false;
        h.assertTrue(p.harvest(h.getLevel(),h.makeMockPlayer(GameType.SURVIVAL),shears,InteractionHand.MAIN_HAND),"Plant cannot be harvested after reward failure");
        var seeds=drops(h,before).stream().map(ItemEntity::getItem).filter(s->s.is(InitItems.CANNABIS_SEEDS.get())).toList();
        h.assertValueEqual(seeds.size(),1,"Retry duplicated or lost replacement seed");
        h.assertValueEqual(CannabisStacks.genetics(seeds.getFirst()),child,"Retry changed committed offspring");h.succeed();
    }
    private static void hybridHarvest(GameTestHelper h,String a,String b){
        var original=CannabisCatalog.server();
        try{
            install(CannabisCatalog.create(List.of(strain("northern_lights_5",true),strain(a,true),strain(b,true)),List.of()).getOrThrow());
            var genetics=new CannabisGenetics("",a,b,CannabisGenetics.FRESH_CROSS_CONSISTENCY,null,null);var p=plant(h,ROOT,genetics);
            h.assertTrue(p.forceStage(h.getLevel(),CannabisStage.READY),"Valid legacy plant could not mature");var before=tracked(h);
            try{h.assertTrue(p.harvest(h.getLevel(),h.makeMockPlayer(GameType.SURVIVAL),new ItemStack(Items.SHEARS),InteractionHand.MAIN_HAND),"Hybrid harvest refused");}
            catch(IllegalArgumentException invalid){throw new AssertionError("Accepted legacy hybrid failed after removal="+h.getBlockState(ROOT).isAir()+", new drops="+drops(h,before).size()+": "+invalid.getMessage());}
            h.assertTrue(drops(h,before).stream().anyMatch(e->e.getItem().is(InitItems.CANNABIS_SEEDS.get())),"Hybrid harvest lost replacement seed");
            var emitted=drops(h,before).stream().map(ItemEntity::getItem).toList();
            var seeds=emitted.stream().filter(s->s.is(InitItems.CANNABIS_SEEDS.get())).toList();
            h.assertValueEqual(seeds.size(),1,"Harvest duplicated seed");
            h.assertValueEqual(CannabisStacks.genetics(seeds.getFirst()),genetics,"Replacement seed changed genetics");
            h.assertFalse(p.harvest(h.getLevel(),h.makeMockPlayer(GameType.SURVIVAL),new ItemStack(Items.SHEARS),InteractionHand.MAIN_HAND),"Repeated harvest succeeded");
            h.assertValueEqual(drops(h,before).size(),emitted.size(),"Repeated harvest duplicated rewards");
            var bud=emitted.stream().filter(s->s.is(InitItems.FRESH_CANNABIS_BUD.get())).findFirst().orElseThrow();
            var data=CannabisStacks.product(bud);var catalog=CannabisCatalog.server();
            h.assertValueEqual(data.strainId(),CannabisProductData.hybridStrainId(b,a),"Parent order split product stacks");
            h.assertTrue(data.knownIn(catalog,true),"Valid anchors not recognized");
            h.assertTrue(data.displayName(catalog).contains("Hybrid Line"),"Hybrid display name lost anchors");
            h.assertValueEqual(data.color(catalog,false),strain(a,true).foliageColor(),"Hybrid foliage color lost");
            h.assertValueEqual(data.color(catalog,true),strain(b,true).budColor(),"Hybrid bud color lost");
            checkProductRoundTrips(h,bud);
            var dried=dry(h,bud);h.assertTrue(dried.is(InitItems.KUSH.get()),"Bud did not dry into Kush");
            h.assertValueEqual(CannabisStacks.product(dried),data,"Drying lost compound identity");
            var input=net.minecraft.world.item.crafting.CraftingInput.of(2,1,List.of(dried,new ItemStack(InitItems.BAG.get())));
            var recipe=new com.tm.calemicrime.recipe.CannabisProcessingRecipe(net.minecraft.world.item.crafting.CraftingBookCategory.MISC,com.tm.calemicrime.recipe.CannabisProcessingRecipe.Kind.BAG);
            h.assertTrue(recipe.matches(input,h.getLevel()),"Hybrid Kush cannot be bagged");
            var bagged=recipe.assemble(input,h.getLevel().registryAccess());
            h.assertTrue(bagged.is(InitItems.TEENTH_OF_KUSH.get()),"Bagging result wrong");
            h.assertValueEqual(CannabisStacks.product(bagged),data,"Bagging changed compound identity");checkProductRoundTrips(h,bagged);
            var leaf=emitted.stream().filter(s->s.is(InitItems.CANNABIS_LEAF.get())).findFirst().orElseThrow();
            var leafData=CannabisStacks.product(leaf);
            h.assertValueEqual(leafData,new CannabisProductData(data.strainId(),CannabisQuality.Grade.STANDARD,1,true),"Leaf provenance lost");
            h.assertValueEqual(CannabisStacks.product(dry(h,leaf)),leafData,"Leaf drying changed identity");checkProductRoundTrips(h,leaf);
        }finally{install(original);}
    }

    private static ItemStack dry(GameTestHelper h,ItemStack input){
        return com.tm.calemicrime.recipe.DryingRecipe.findUnique(h.getLevel(),input).orElseThrow().value()
                .assemble(new net.minecraft.world.item.crafting.SingleRecipeInput(input),h.getLevel().registryAccess());
    }
    private static void checkProductRoundTrips(GameTestHelper h,ItemStack stack){
        var data=CannabisStacks.product(stack);
        var tag=CannabisProductData.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE,data).getOrThrow();
        h.assertValueEqual(CannabisProductData.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE,tag).getOrThrow(),data,"Persistent product codec changed identity");
        h.assertTrue(ItemStack.matches(ItemStack.parseOptional(h.getLevel().registryAccess(),(CompoundTag)stack.save(h.getLevel().registryAccess())),stack),"Item save lost compound identity");
        var buffer=new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),h.getLevel().registryAccess());
        try{
            CannabisProductData.STREAM_CODEC.encode(buffer,data);
            h.assertValueEqual(CannabisProductData.STREAM_CODEC.decode(buffer),data,"Product network codec changed identity");
            ItemStack.STREAM_CODEC.encode(buffer,stack);
            h.assertTrue(ItemStack.matches(ItemStack.STREAM_CODEC.decode(buffer),stack),"Item network codec changed identity");
        }finally{buffer.release();}
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void compoundIdentityValidationAndLegacyCompatibility(GameTestHelper h){
        h.assertValueEqual(CannabisProductData.hybridStrainId("haze","blueberry"),"blueberry_x_haze","Existing short stock identity changed");
        h.assertFalse(CannabisProductData.hybridStrainId("a_x_b","c").equals(CannabisProductData.hybridStrainId("a","b_x_c")),"Separator-containing anchor pairs collided");
        for(String invalid:List.of("@blueberry|haze","@audit:a|audit:b|audit:c","@audit:b|audit:a","@|audit:b","@bad id|audit:b","a".repeat(129),"@"+"a".repeat(129)+"|b")){
            var tag=new CompoundTag();tag.putString("strain_id",invalid);tag.putString("grade","STANDARD");
            h.assertTrue(CannabisProductData.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE,tag).isError(),"Accepted malformed compound: "+invalid);
            var buffer=new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),h.getLevel().registryAccess());
            try{
                buffer.writeUtf(invalid);buffer.writeUtf("STANDARD");buffer.writeByte(1);buffer.writeBoolean(false);
                boolean rejected=false;try{CannabisProductData.STREAM_CODEC.decode(buffer);}catch(io.netty.handler.codec.DecoderException expected){rejected=true;}
                h.assertTrue(rejected,"Wire accepted malformed compound: "+invalid);
            }finally{buffer.release();}
        }
        var catalog=CannabisCatalog.create(List.of(strain("northern_lights_5",true),strain("audit:a",true),strain("audit:b",true)),List.of()).getOrThrow();
        var defaults=new EnumMap<CannabisQuality.Grade,Long>(CannabisQuality.Grade.class);for(var grade:CannabisQuality.Grade.values())defaults.put(grade,40L);
        var prices=new CannabisPriceTable(catalog,defaults,Map.of(),2500);
        var legacy=new CannabisProductData(CannabisProductData.hybridStrainId("audit:a","audit:b"),CannabisQuality.Grade.STANDARD,0);
        h.assertValueEqual(prices.price(legacy).orElseThrow(),40L,"Encoded legacy anchors lost legacy price eligibility");
        h.assertTrue(prices.price(new CannabisProductData(legacy.strainId(),legacy.grade())).isEmpty(),"Current hybrid bypassed named-cultivar price policy");
        var missing=CannabisCatalog.create(List.of(strain("northern_lights_5",true),strain("audit:a",true)),List.of()).getOrThrow();
        h.assertTrue(prices.price(legacy,missing).isEmpty(),"Missing encoded anchor still eligible");h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void zeroThcDescendantsAndEnvelopeHaveFiniteBreederScores(GameTestHelper h){
        var hemp=new CannabisStrain("audit_hemp","Hemp",8,8,2,3,4,0,0,"#557755","#88AA66",0,true,"");
        var baseline=CannabisGenome.of(hemp);
        for(int thc:new int[]{0,1,2,40}){
            float score=CannabisQuality.relativeScorePercent(CannabisGenome.with(baseline,CannabisTrait.THC,thc,thc),baseline);
            h.assertTrue(Float.isFinite(score)&&score>=0&&score<7,"Invalid zero-baseline THC contribution: "+score);
            h.assertValueEqual(thc==0,score==0,"Positive THC did not improve breeder score");
        }
        var envelope=CannabisEnvelope.of(hemp);
        h.assertTrue(Float.isFinite(envelope.cornerScore(hemp))&&envelope.cornerScore(hemp)>=CannabisEnvelope.TARGET_CORNER_SCORE-0.0001F,"Zero-baseline envelope failed to reach target");
        for(float invalid:new float[]{Float.NaN,Float.POSITIVE_INFINITY,Float.NEGATIVE_INFINITY})h.assertValueEqual(CannabisQuality.Grade.of(invalid),CannabisQuality.Grade.STANDARD,"Nonfinite score granted premium grade");
        var normal=CannabisGenome.of(CannabisCatalog.server().find("blueberry").orElseThrow());
        var alleles=normal.alleles(CannabisTrait.THC);float base=(alleles[0]+alleles[1])/2F;
        double relative=1.0/base;float expected=(float)(20*relative/(1+3*Math.abs(relative)));
        float actual=CannabisQuality.relativeScorePercent(CannabisGenome.with(normal,CannabisTrait.THC,alleles[0]+1,alleles[1]+1),normal);
        h.assertTrue(Math.abs(actual-expected)<0.00001F,"Nonzero-baseline scoring changed");h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void malformedRecoveryTimersStayLockedUntilFullFallback(GameTestHelper h){
        for(int variant=0;variant<8;variant++){
            var p=recovered(h);var original=p.committedSeed();var saved=p.saveWithoutMetadata(h.getLevel().registryAccess());
            switch(variant){
                case 0->saved.remove("RecoveredRemaining");case 1->saved.putString("RecoveredRemaining","4");
                case 2->saved.putInt("RecoveredRemaining",-1);case 3->saved.putInt("RecoveredRemaining",0);
                case 4->saved.putInt("RecoveredRemaining",CannabisCatalog.MAX_GROWTH_TIME+1);
                case 5->saved.putLong("RecoveredRemaining",Long.MAX_VALUE);case 6->saved.putDouble("RecoveredRemaining",4.5);
                default->saved.putByte("RecoveredRemaining",(byte)4);
            }
            p.loadWithComponents(saved,h.getLevel().registryAccess());
            var repaired=p.saveWithoutMetadata(h.getLevel().registryAccess());
            int expected=CannabisGenetics.pure("blueberry").phenotype().flowerTime();
            h.assertValueEqual(repaired.getInt("RecoveredRemaining"),expected,"Malformed timer not reset conservatively");
            p.loadWithComponents(repaired,h.getLevel().registryAccess());
            for(int step=1;step<=expected;step++){
                p.advance(h.getLevel());h.assertValueEqual(p.stage()==CannabisStage.READY,step==expected,"Recovery released child at wrong step, variant "+variant);
            }
            h.assertValueEqual(p.committedSeed(),original,"Timer repair changed committed offspring");
        }h.succeed();
    }
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void recoveryTimerBoundsAndCompletedStateRoundTrip(GameTestHelper h){
        for(int remaining:new int[]{1,4,CannabisCatalog.MAX_GROWTH_TIME}){
            var p=recovered(h);var saved=p.saveWithoutMetadata(h.getLevel().registryAccess());saved.putInt("RecoveredRemaining",remaining);
            p.loadWithComponents(saved,h.getLevel().registryAccess());
            for(int step=1;step<=remaining;step++){p.advance(h.getLevel());h.assertValueEqual(p.stage()==CannabisStage.READY,step==remaining,"Valid recovery timer changed");}
            var completed=p.saveWithoutMetadata(h.getLevel().registryAccess());h.assertValueEqual(completed.getInt("RecoveredRemaining"),0,"Completed timer not zero");
            p.loadWithComponents(completed,h.getLevel().registryAccess());p.advance(h.getLevel());
            h.assertValueEqual(p.stage(),CannabisStage.READY,"Completed child relocked");
            h.assertValueEqual(p.committedSeed().strainId(),"blue_dream","Completed child changed");
        }h.succeed();
    }
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void recoveredUnknownReadyParentReturnsExactChildWithoutBuds(GameTestHelper h){
        var original=CannabisCatalog.server();
        try{
            var p=recovered(h);for(int i=0;i<4;i++)p.advance(h.getLevel());
            var child=p.committedSeed();
            install(CannabisCatalog.create(List.of(strain("northern_lights_5",true),strain("blue_dream",true)),List.of()).getOrThrow());
            var before=tracked(h);
            h.assertTrue(p.harvest(h.getLevel(),h.makeMockPlayer(GameType.SURVIVAL),new ItemStack(Items.SHEARS),InteractionHand.MAIN_HAND),"Recovered unknown parent cannot harvest");
            var emitted=drops(h,before);h.assertValueEqual(emitted.size(),1,"Unknown parent emitted buds or duplicated seed");
            h.assertTrue(emitted.getFirst().getItem().is(InitItems.CANNABIS_SEEDS.get()),"Unknown parent lost seed");
            h.assertValueEqual(CannabisStacks.genetics(emitted.getFirst().getItem()),child,"Unknown parent lost recovered offspring");
        }finally{install(original);}h.succeed();
    }
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void repairedRecoverySurvivesItemWireAndRegrowth(GameTestHelper h){
        var p=recovered(h);var saved=p.saveWithoutMetadata(h.getLevel().registryAccess());
        saved.putString("Stage","growing");saved.remove("RecoveredRemaining");var grower=UUID.randomUUID();saved.putUUID("Grower",grower);saved.putLong("PoorConditionTicks",123);
        p.loadWithComponents(saved,h.getLevel().registryAccess());
        var seed=p.recoverySeed();var recovery=seed.get(InitDataComponents.CANNABIS_RECOVERY.get());
        h.assertValueEqual(recovery.grower().orElseThrow(),grower,"Repair lost grower");
        h.assertValueEqual(recovery.poorConditionTicks(),123L,"Repair lost exposure");
        h.assertValueEqual(CannabisStacks.genetics(seed).strainId(),"blueberry","Unfinished child released as plantable genetics");
        var buffer=new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),h.getLevel().registryAccess());
        try{
            ItemStack.STREAM_CODEC.encode(buffer,seed);var received=ItemStack.STREAM_CODEC.decode(buffer);
            h.assertTrue(ItemStack.matches(received,seed),"Repaired recovery changed on wire");
            var replanted=plant(h,ROOT.east(3),CannabisStacks.genetics(received));
            replanted.restoreRecovery(h.getLevel(),received.get(InitDataComponents.CANNABIS_RECOVERY.get()));
            int remaining=recovery.remainingFlowerSteps();
            for(int step=1;step<=remaining;step++){replanted.advance(h.getLevel());h.assertValueEqual(replanted.stage()==CannabisStage.READY,step==remaining,"Replanted recovery skipped locked interval");}
            h.assertValueEqual(replanted.committedSeed(),recovery.offspring(),"Replant changed commitment");
        }finally{buffer.release();}h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void missingRecoveryRemainingMustNotUnlockOffspringAfterOneStep(GameTestHelper h){
        var p=recovered(h);var saved=p.saveWithoutMetadata(h.getLevel().registryAccess());saved.remove("RecoveredRemaining");p.loadWithComponents(saved,h.getLevel().registryAccess());p.advance(h.getLevel());
        h.assertFalse(p.stage()==CannabisStage.READY,"Missing remaining-time field unlocked a four-step recovery after just one step");h.succeed();
    }
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void intactRecoveryStillNeedsAllFourStepsControl(GameTestHelper h){
        var p=recovered(h);p.loadWithComponents(p.saveWithoutMetadata(h.getLevel().registryAccess()),h.getLevel().registryAccess());
        for(int step=1;step<=4;step++){p.advance(h.getLevel());h.assertValueEqual(p.stage()==CannabisStage.READY,step==4,"Intact recovery skipped or lost a flowering step");}h.succeed();
    }
    private static BlockEntityCannabis recovered(GameTestHelper h){var p=plant(h,ROOT,CannabisGenetics.pure("blueberry"));p.restoreRecovery(h.getLevel(),new CannabisRecovery(CannabisGenetics.pure("blue_dream"),4,2,0));return p;}
    private static Set<UUID> tracked(GameTestHelper h){var ids=new HashSet<UUID>();h.getLevel().getEntities(EntityType.ITEM,e->true).forEach(e->ids.add(e.getUUID()));return ids;}
    private static List<ItemEntity> drops(GameTestHelper h,Set<UUID> before){return new ArrayList<>(h.getLevel().getEntities(EntityType.ITEM,e->!before.contains(e.getUUID())));}
    private static BlockEntityCannabis plant(GameTestHelper h,BlockPos pos,CannabisGenetics genetics){h.setBlock(pos,Blocks.AIR);h.setBlock(pos.below(),Blocks.FARMLAND);h.setBlock(pos.above(5),Blocks.GLOWSTONE);h.setBlock(pos,InitItems.CANNABIS.get());BlockEntityCannabis plant=h.getBlockEntity(pos);plant.initialize(genetics,h.getLevel().getRandom());return plant;}
    private static CannabisStrain strain(String id,boolean foundation){return new CannabisStrain(id,id.substring(0,Math.min(64,id.length())),8,8,2,3,4,10,16,"#557755","#88AA66",0,foundation,"");}
    private static void install(CannabisCatalog catalog){var gson=new GsonBuilder().setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES).create();var json=new JsonObject();json.add("strains",gson.toJsonTree(catalog.strains()));json.add("mutations",gson.toJsonTree(catalog.mutations()));if(!CannabisCatalog.reload(Map.of(ResourceLocation.parse("cannabis_remaining_audit:fixture"),json)))throw new AssertionError("Fixture catalogue rejected");}
}

package com.tm.calemicrime.integration.review;

import com.google.gson.*;
import com.mojang.authlib.GameProfile;
import com.tm.calemicrime.api.Location;
import com.tm.calemicrime.blockentity.*;
import com.tm.calemicrime.cannabis.*;
import com.tm.calemicrime.cannabis.knowledge.*;
import com.tm.calemicrime.init.InitItems;
import com.tm.calemicrime.main.CCConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.server.network.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.*;
import java.util.*;

@GameTestHolder("calemicrime")
@PrefixGameTestTemplate(false)
public final class Review2068GameTests {
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void historicalIdBoundariesPreservePlayerAndAttemptReceipts(GameTestHelper h){
        var k=new CannabisKnowledge();UUID owner=UUID.randomUUID();k.cultivate(owner,"blueberry");k.bookmark(owner,"blueberry");k.compare(owner,"blueberry");
        var spent=k.newAttempt("blueberry","haze","",0,owner);k.complete(owner,"blueberry",spent);
        var pending=k.newAttempt("blueberry","haze","",0,owner);
        for(int count:new int[]{768,769,956}){
            var saved=k.save(new CompoundTag(),h.getLevel().registryAccess());var record=saved.getList("players",Tag.TAG_COMPOUND).getCompound(0);
            var acquired=record.getList("acquired",Tag.TAG_STRING);
            for(int i=acquired.size();i<count;i++)acquired.add(StringTag.valueOf("historical_"+i));
            record.put("cultivated",acquired.copy());
            var loaded=CannabisKnowledge.load(saved,h.getLevel().registryAccess());
            h.assertValueEqual(loaded.view(owner,CannabisCatalog.server()),k.view(owner,CannabisCatalog.server()),"Historical count erased active knowledge at "+count);
            h.assertValueEqual(loaded.save(new CompoundTag(),h.getLevel().registryAccess()),saved,"Historical IDs, scope, revision or receipt state changed at "+count);
            loaded=CannabisKnowledge.load(loaded.save(new CompoundTag(),h.getLevel().registryAccess()),h.getLevel().registryAccess());
            h.assertFalse(loaded.complete(owner,"blueberry",spent),"Spent receipt resurrected after large-history restart");
            h.assertTrue(loaded.complete(owner,"blueberry",pending),"Outstanding receipt was lost");
            h.assertFalse(loaded.complete(owner,"blueberry",pending),"Receipt completed twice");
        }
        h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void acceptedCatalogueChangesPreserveAll956AcquiredCultivars(GameTestHelper h){
        var original=CannabisCatalog.server();var k=new CannabisKnowledge();UUID owner=UUID.randomUUID();
        try{
            for(int batch=0;batch<5;batch++){
                var strains=new ArrayList<CannabisStrain>();strains.add(foundation(CannabisGenetics.DEFAULT_STRAIN));
                for(int i=0;i<191;i++)strains.add(foundation("history_"+batch+"_"+i));
                install(CannabisCatalog.create(strains,List.of()).getOrThrow());
                for(var strain:strains)k.acquire(owner,strain.id());
            }
            k.cultivate(owner,"history_4_0");k.bookmark(owner,"history_4_0");
            var expected=k.view(owner,CannabisCatalog.server());var saved=k.save(new CompoundTag(),h.getLevel().registryAccess());
            var loaded=CannabisKnowledge.load(saved,h.getLevel().registryAccess());
            h.assertValueEqual(loaded.view(owner,CannabisCatalog.server()),expected,"Catalogue churn lost active player record");
            h.assertValueEqual(loaded.save(new CompoundTag(),h.getLevel().registryAccess()).getList("players",Tag.TAG_COMPOUND).getCompound(0).getList("acquired",Tag.TAG_STRING).size(),956,"Historical discoveries truncated");
            // The same large history must still produce a bounded client snapshot.
            h.assertValueEqual(CannabisKnowledgeView.load(expected.save()),expected,"Filtered snapshot exceeded wire bounds");
        }finally{install(original);}
        h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void historicalRoutesSurviveBeyondOld1536Limit(GameTestHelper h){
        var k=new CannabisKnowledge();UUID owner=UUID.randomUUID();k.cultivate(owner,"blueberry");
        var saved=k.save(new CompoundTag(),h.getLevel().registryAccess());var record=saved.getList("players",Tag.TAG_COMPOUND).getCompound(0);
        var routes=new ListTag();
        for(int i=0;i<1537;i++){var r=new CompoundTag();r.putString("key",CannabisAttempt.routeKey("historic_a_"+i,"historic_b_"+i,"historic_result_"+i));r.putFloat("chance",.25F);routes.add(r);}
        record.put("routes",routes);
        var loaded=CannabisKnowledge.load(saved,h.getLevel().registryAccess());
        h.assertValueEqual(loaded.save(new CompoundTag(),h.getLevel().registryAccess()),saved,"Historical route limit silently truncated saved history");
        h.assertTrue(loaded.view(owner,CannabisCatalog.server()).routes().isEmpty(),"Removed routes leaked into bounded snapshot");
        h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void malformedHistoricalIdsCannotDiscardValidPlayerFields(GameTestHelper h){
        var k=new CannabisKnowledge();UUID owner=UUID.randomUUID();k.cultivate(owner,"blueberry");k.bookmark(owner,"blueberry");
        var pending=k.newAttempt("blueberry","haze","",0,owner);
        var saved=k.save(new CompoundTag(),h.getLevel().registryAccess());var record=saved.getList("players",Tag.TAG_COMPOUND).getCompound(0);
        for(String key:List.of("acquired","cultivated")){
            var ids=record.getList(key,Tag.TAG_STRING);ids.add(StringTag.valueOf("not a valid id"));ids.add(StringTag.valueOf("x".repeat(129)));
        }
        var loaded=CannabisKnowledge.load(saved,h.getLevel().registryAccess());
        h.assertValueEqual(loaded.view(owner,CannabisCatalog.server()),k.view(owner,CannabisCatalog.server()),"One bad historical id erased valid progress");
        h.assertTrue(loaded.complete(owner,"blueberry",pending),"Bad historical id erased receipts");h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void removedPreferencesCanBeClearedAndReplacedWithoutLosingHistory(GameTestHelper h){
        var original=CannabisCatalog.server();var k=new CannabisKnowledge();UUID owner=UUID.randomUUID();
        var removed=original.strains().stream().filter(s->!Set.of("afghani","thai","northern_lights_5").contains(s.id())).limit(16).toList();
        for(int i=0;i<removed.size();i++){String id=removed.get(i).id();k.cultivate(owner,id);k.bookmark(owner,id);if(i<3)k.compare(owner,id);}
        try{
            installReduced(original);
            h.assertTrue(k.view(owner,CannabisCatalog.server()).bookmarks().isEmpty(),"Removed bookmarks visible");
            h.assertTrue(k.view(owner,CannabisCatalog.server()).comparison().isEmpty(),"Removed comparison visible");
            h.assertTrue(k.bookmark(owner,removed.getFirst().id()),"Could not clear unavailable bookmark");
            h.assertTrue(k.compare(owner,removed.getFirst().id()),"Could not clear unavailable comparison");
            h.assertFalse(k.bookmark(owner,removed.getFirst().id()),"Unknown id was added again");
            h.assertFalse(k.compare(owner,removed.getFirst().id()),"Unknown comparison was added again");
            k.acquire(owner,"afghani");
            h.assertTrue(k.bookmark(owner,"afghani"),"Hidden bookmarks occupied visible capacity");
            h.assertTrue(k.compare(owner,"afghani"),"Hidden comparisons occupied visible capacity");
            var loaded=CannabisKnowledge.load(k.save(new CompoundTag(),h.getLevel().registryAccess()),h.getLevel().registryAccess());
            h.assertValueEqual(loaded.view(owner,CannabisCatalog.server()).bookmarks(),Set.of("afghani"),"Replacement bookmark lost");
            h.assertValueEqual(loaded.view(owner,CannabisCatalog.server()).comparison(),List.of("afghani"),"Replacement comparison lost");
            for(var strain:removed)h.assertTrue(loaded.cultivated(owner,strain.id()),"Pruning preferences erased cultivation history");
        }finally{install(original);}
        h.assertValueEqual(k.view(owner,original).bookmarks(),Set.of("afghani"),"Returning catalogue resurrected stale capacity");h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void visiblePreferenceLimitsAndNoOpRevisionsRemainEnforced(GameTestHelper h){
        var k=new CannabisKnowledge();UUID owner=UUID.randomUUID();var strains=CannabisCatalog.server().strains().stream().limit(17).toList();
        for(var s:strains)k.acquire(owner,s.id());
        for(int i=0;i<16;i++)h.assertTrue(k.bookmark(owner,strains.get(i).id()),"Visible bookmark rejected");
        for(int i=0;i<3;i++)h.assertTrue(k.compare(owner,strains.get(i).id()),"Visible comparison rejected");
        var before=k.save(new CompoundTag(),h.getLevel().registryAccess());
        h.assertFalse(k.bookmark(owner,strains.get(16).id()),"Bookmark cap bypassed");
        h.assertFalse(k.compare(owner,strains.get(3).id()),"Comparison cap bypassed");
        h.assertFalse(k.bookmark(owner,"missing_cultivar"),"Unknown bookmark added");
        h.assertValueEqual(k.save(new CompoundTag(),h.getLevel().registryAccess()),before,"Rejected preference mutated saved state or revision");h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void partialProjectorNbtKeepsSafeDefaultsAndValidFields(GameTestHelper h){
        var p=projector(h);p.loadWithComponents(new CompoundTag(),h.getLevel().registryAccess());safeProjector(h,p);
        h.assertValueEqual(p.getRegionSize().getBlockPos(),new BlockPos(16,16,16),"Missing region default changed");
        h.assertTrue(p.getRadiationStrength()==1,"Missing strength default changed");
        var partial=new CompoundTag();var offset=new CompoundTag();new Location(h.getLevel(),-2,3,-4).writeToNBT(offset);partial.put("RegionOffset",offset);
        p.loadWithComponents(partial,h.getLevel().registryAccess());safeProjector(h,p);
        h.assertValueEqual(p.getRegionOffset().getBlockPos(),new BlockPos(-2,3,-4),"Valid partial offset lost");
        partial.putString("RegionOffset","wrong type");partial.put("RegionEdge",new CompoundTag());partial.putString("RadiationStrength","wrong type");
        p.loadWithComponents(partial,h.getLevel().registryAccess());safeProjector(h,p);h.assertTrue(p.getRadiationStrength()==0,"Malformed strength activated radiation");h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void projectorLoadRejectsInvalidStrengthAndRegionBounds(GameTestHelper h){
        for(float strength:new float[]{Float.NaN,Float.POSITIVE_INFINITY,Float.NEGATIVE_INFINITY,-1,1001}){
            var p=projector(h);var tag=p.saveWithoutMetadata(h.getLevel().registryAccess());tag.putFloat("RadiationStrength",strength);
            p.loadWithComponents(tag,h.getLevel().registryAccess());safeProjector(h,p);h.assertTrue(p.getRadiationStrength()==0,"Invalid NBT strength retained");
        }
        for(int size:new int[]{0,-1,Integer.MIN_VALUE,30_000_001}){
            var p=projector(h);var tag=p.saveWithoutMetadata(h.getLevel().registryAccess());tag.getCompound("RegionEdge").putInt("locX",size);
            p.loadWithComponents(tag,h.getLevel().registryAccess());safeProjector(h,p);
        }
        for(int offset:new int[]{Integer.MAX_VALUE,Integer.MIN_VALUE,30_000_001}){
            var p=projector(h);var tag=p.saveWithoutMetadata(h.getLevel().registryAccess());tag.getCompound("RegionOffset").putInt("locZ",offset);
            p.loadWithComponents(tag,h.getLevel().registryAccess());safeProjector(h,p);
        }
        h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void projectorDefaultsRemainValidAtWorldCoordinateBoundary(GameTestHelper h){
        for(int coordinate:new int[]{29_999_999,-29_999_999}){
            var p=new BlockEntityRadiationProjector(new BlockPos(coordinate,80,coordinate),InitItems.RADIATION_PROJECTOR.get().defaultBlockState());
            p.setLevel(h.getLevel());p.loadWithComponents(new CompoundTag(),h.getLevel().registryAccess());safeProjector(h,p);
            h.assertTrue(p.getRegion().maxX<=30_000_000&&p.getRegion().minX>=-30_000_000,"Default crosses world coordinate bound");
        }
        h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void validProjectorConfigurationsRoundTripIncludingDisabledAndMaximum(GameTestHelper h){
        var p=projector(h);p.setRegionOffset(new Location(h.getLevel(),-8,4,-6));p.setRegionSize(new Location(h.getLevel(),24,12,16));
        for(float strength:new float[]{0,.25F,3.5F,1000}){
            p.setRadiationStrength(strength);var expected=p.saveWithoutMetadata(h.getLevel().registryAccess());var region=p.getRegion();
            p.loadWithComponents(expected,h.getLevel().registryAccess());safeProjector(h,p);
            h.assertValueEqual(p.getRegion(),region,"Valid region changed during load");
            h.assertTrue(p.getRadiationStrength()==strength,"Valid strength changed");
            h.assertValueEqual(p.saveWithoutMetadata(h.getLevel().registryAccess()),expected,"Projector NBT round trip changed");
        }
        h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void washingConsumesInteractionBeforeOffhandBucketCanPickUpLava(GameTestHelper h){
        var player=player(h);var pos=player.blockPosition().below();h.getLevel().setBlockAndUpdate(pos,Blocks.LAVA.defaultBlockState());
        player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(InitItems.TANIUN_SOAKED_SEEDS.get(),2));player.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.BUCKET));
        dispatchHands(h,player);
        h.assertTrue(player.isUsingItem()&&player.getUsedItemHand()==InteractionHand.MAIN_HAND,"Processing did not start in main hand");
        h.assertTrue(h.getLevel().getBlockState(pos).is(Blocks.LAVA),"Offhand bucket consumed lava");
        h.assertTrue(player.getItemInHand(InteractionHand.OFF_HAND).is(Items.BUCKET),"Offhand activated after processing started");h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void invalidWashingStartStillAllowsOffhandBucketUse(GameTestHelper h){
        var player=player(h);var pos=player.blockPosition().below();h.getLevel().setBlockAndUpdate(pos,Blocks.WATER.defaultBlockState());
        player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(InitItems.TANIUN_SOAKED_SEEDS.get(),2));player.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.BUCKET));
        dispatchHands(h,player);
        h.assertFalse(player.isUsingItem(),"Wrong liquid started processing");
        h.assertTrue(player.getItemInHand(InteractionHand.OFF_HAND).is(Items.WATER_BUCKET),"Invalid start swallowed valid offhand use");h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void washingCompletesExactlyOnceAtZeroOneAndDefaultDuration(GameTestHelper h)throws Exception{
        int original=CCConfig.drugs.taniunSoakedSeedsCrackTimeTicks.get();
        try{
            for(int duration:new int[]{0,1,50}){
                CCConfig.drugs.taniunSoakedSeedsCrackTimeTicks.set(duration);var player=player(h);var pos=player.blockPosition().below();h.getLevel().setBlockAndUpdate(pos,Blocks.LAVA.defaultBlockState());
                var seeds=new ItemStack(InitItems.TANIUN_SOAKED_SEEDS.get(),2);player.setItemInHand(InteractionHand.MAIN_HAND,seeds);seeds.use(h.getLevel(),player,InteractionHand.MAIN_HAND);
                for(int i=0;i<Math.max(1,duration);i++)updateUse(player);
                h.assertValueEqual(seeds.getCount(),1,"Valid processing input count at duration "+duration);
                h.assertValueEqual(drops(h,player).size(),1,"Valid processing output count at duration "+duration);
                updateUse(player);h.assertValueEqual(drops(h,player).size(),1,"Completed use replayed output");
                h.assertTrue(h.getLevel().getBlockState(pos).is(Blocks.LAVA),"Taniun processing consumed lava");drops(h,player).forEach(ItemEntity::discard);
            }
        }finally{CCConfig.drugs.taniunSoakedSeedsCrackTimeTicks.set(original);}
        h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void washingRechecksLiquidAtActualZeroAndFinalTickCompletion(GameTestHelper h)throws Exception{
        int original=CCConfig.drugs.taniunSoakedSeedsCrackTimeTicks.get();
        try{
            for(int duration:new int[]{0,1,50})for(var replacement:List.of(Blocks.STONE,Blocks.WATER,Blocks.AIR)){
                CCConfig.drugs.taniunSoakedSeedsCrackTimeTicks.set(duration);var player=player(h);var pos=player.blockPosition().below();h.getLevel().setBlockAndUpdate(pos,Blocks.LAVA.defaultBlockState());
                var seeds=new ItemStack(InitItems.TANIUN_SOAKED_SEEDS.get(),2);player.setItemInHand(InteractionHand.MAIN_HAND,seeds);seeds.use(h.getLevel(),player,InteractionHand.MAIN_HAND);
                for(int i=1;i<duration;i++)updateUse(player);
                h.getLevel().setBlockAndUpdate(pos,replacement.defaultBlockState());updateUse(player);
                h.assertValueEqual(seeds.getCount(),2,"Invalidated liquid consumed input at duration "+duration);
                h.assertTrue(drops(h,player).isEmpty(),"Invalidated liquid produced output");
            }
        }finally{CCConfig.drugs.taniunSoakedSeedsCrackTimeTicks.set(original);}
        h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void fakePlayerCannotBypassWashingTargetGuard(GameTestHelper h){
        var player=FakePlayerFactory.get(h.getLevel(),new GameProfile(UUID.randomUUID(),"WashFake"));var pos=h.absolutePos(new BlockPos(2,3,2));player.setPos(pos.getX()+.5,pos.getY(),pos.getZ()+.5);player.setXRot(90);
        h.getLevel().setBlockAndUpdate(pos.below(),Blocks.LAVA.defaultBlockState());var seeds=new ItemStack(InitItems.TANIUN_SOAKED_SEEDS.get(),2);player.setItemInHand(InteractionHand.MAIN_HAND,seeds);
        h.assertFalse(seeds.use(h.getLevel(),player,InteractionHand.MAIN_HAND).getResult().consumesAction(),"Fake player started washing");
        seeds.getItem().finishUsingItem(seeds,h.getLevel(),player);h.assertValueEqual(seeds.getCount(),2,"Fake finish bypassed target guard");h.succeed();
    }

    private static void safeProjector(GameTestHelper h,BlockEntityRadiationProjector p){
        h.assertTrue(p.getRegionOffset()!=null&&p.getRegionSize()!=null,"Null persisted region");
        h.assertTrue(RadiationProjectorAccess.validConfiguration(p.getBlockPos(),p.getRegionOffset().getBlockPos(),p.getRegionSize().getBlockPos(),p.getRadiationStrength()),"Invalid persisted configuration");
        h.assertTrue(Double.isFinite(p.getRegion().getSize())&&p.getRegion().getSize()>0,"Invalid region geometry");
        p.isInRegion(h.makeMockPlayer(GameType.SURVIVAL));p.saveWithoutMetadata(h.getLevel().registryAccess());
    }
    private static BlockEntityRadiationProjector projector(GameTestHelper h){var p=new BlockEntityRadiationProjector(h.absolutePos(new BlockPos(1,2,1)),InitItems.RADIATION_PROJECTOR.get().defaultBlockState());p.setLevel(h.getLevel());return p;}
    private static ServerPlayer player(GameTestHelper h){
        var profile=new GameProfile(UUID.randomUUID(),"Review2068");var player=new ServerPlayer(h.getLevel().getServer(),h.getLevel(),profile,ClientInformation.createDefault());
        player.connection=new ServerGamePacketListenerImpl(h.getLevel().getServer(),new Connection(PacketFlow.SERVERBOUND),player,CommonListenerCookie.createInitial(profile,false)){
            @Override public void send(Packet<?> packet){}
        };
        player.setGameMode(GameType.SURVIVAL);var pos=h.absolutePos(new BlockPos(2,3,2));player.setPos(pos.getX()+.5,pos.getY(),pos.getZ()+.5);player.setXRot(90);return player;
    }
    private static void dispatchHands(GameTestHelper h,ServerPlayer player){for(var hand:InteractionHand.values()){var held=player.getItemInHand(hand);var result=held.use(h.getLevel(),player,hand);player.setItemInHand(hand,result.getObject());if(result.getResult().consumesAction())break;}}
    private static void updateUse(LivingEntity player)throws Exception{var method=LivingEntity.class.getDeclaredMethod("updatingUsingItem");method.setAccessible(true);method.invoke(player);}
    private static List<ItemEntity> drops(GameTestHelper h,ServerPlayer player){return h.getLevel().getEntitiesOfClass(ItemEntity.class,player.getBoundingBox().inflate(3),e->e.getItem().is(InitItems.CRACKED_TANIUN.get()));}
    private static CannabisStrain foundation(String id){return new CannabisStrain(id,id,8,8,2,3,4,10,16,"#557755","#88AA66",0,true,"");}
    private static void installReduced(CannabisCatalog original){install(CannabisCatalog.create(List.of(original.find("afghani").orElseThrow(),original.find("thai").orElseThrow(),original.find("northern_lights_5").orElseThrow()),List.of(original.findMutation(CannabisGenetics.pure("afghani"),CannabisGenetics.pure("thai")).orElseThrow())).getOrThrow());}
    private static void install(CannabisCatalog catalog){var gson=new GsonBuilder().setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES).create();var json=new JsonObject();json.add("strains",gson.toJsonTree(catalog.strains()));json.add("mutations",gson.toJsonTree(catalog.mutations()));if(!CannabisCatalog.reload(Map.of(ResourceLocation.fromNamespaceAndPath("calemicrime","review2068"),json)))throw new AssertionError("Valid test catalogue rejected");}
}

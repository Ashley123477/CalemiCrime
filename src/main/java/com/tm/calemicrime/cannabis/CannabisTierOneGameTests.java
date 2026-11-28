package com.tm.calemicrime.cannabis;

import com.tm.calemicrime.blockentity.BlockEntityCannabis;
import com.tm.calemicrime.init.*;
import com.tm.calemicrime.main.*;
import com.tm.calemicrime.recipe.CannabisProcessingRecipe;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.*;
import java.util.*;

@GameTestHolder(CCReference.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CannabisTierOneGameTests {
    private static final BlockPos A=new BlockPos(1,2,1), B=A.east();

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void repeatedRealRecoveryPlacementConservesLockedOffspring(GameTestHelper helper) {
        var a=plant(helper,A,"blueberry");var b=plant(helper,B,"haze");
        CannabisGeneticsTestUtil.isolateCluster(helper,List.of(A,B));
        a.forceStage(helper.getLevel(),CannabisStage.FLOWERING);b.forceStage(helper.getLevel(),CannabisStage.FLOWERING);
        a.advance(helper.getLevel());
        var assigned=a.committedSeed();var parent=a.genetics();var sibling=b.committedSeed();
        var player=helper.makeMockPlayer(GameType.SURVIVAL);
        int remaining=a.recoverySeed().get(InitDataComponents.CANNABIS_RECOVERY.get()).remainingFlowerSteps();
        for(int interrupt=0;interrupt<3;interrupt++) {
            var before=CannabisGeneticsTestUtil.trackedItemUuids(helper);
            if(interrupt==0)a.destroyByPlayer(helper.getLevel(),player);
            else if(interrupt==1)a.destroyFromSupportLoss(helper.getLevel());else a.destroyFromExplosion(helper.getLevel());
            var drops=CannabisGeneticsTestUtil.newTrackedItems(helper,before);
            helper.assertValueEqual(drops.size(),1,"Interrupted recovery duplicated reward");
            var seed=drops.getFirst().getItem().copy();drops.getFirst().discard();
            helper.assertValueEqual(seed.getCount(),1,"Recovery seed count changed");
            helper.assertValueEqual(CannabisStacks.genetics(seed),parent,"Immature offspring escaped through repeated recovery");
            helper.assertValueEqual(seed.get(InitDataComponents.CANNABIS_RECOVERY.get()).remainingFlowerSteps(),remaining,"Interruption shortened flowering");
            seed=ItemStack.parseOptional(helper.getLevel().registryAccess(),(net.minecraft.nbt.CompoundTag)seed.saveOptional(helper.getLevel().registryAccess()));
            player.setItemInHand(InteractionHand.MAIN_HAND,seed);
            var soil=helper.absolutePos(A.below());
            var placed=seed.useOn(new net.minecraft.world.item.context.UseOnContext(player,InteractionHand.MAIN_HAND,
                    new net.minecraft.world.phys.BlockHitResult(soil.getCenter(),net.minecraft.core.Direction.UP,soil,false)));
            helper.assertTrue(placed.consumesAction(),"Actual recovery seed placement failed");
            helper.assertTrue(seed.isEmpty(),"Survival replant did not consume recovery seed");
            a=helper.getBlockEntity(A);
            a.loadWithComponents(a.saveWithoutMetadata(helper.getLevel().registryAccess()),helper.getLevel().registryAccess());
            helper.assertValueEqual(a.committedSeed(),assigned,"Repeated placement/restart rerolled offspring");
            helper.assertValueEqual(b.committedSeed(),sibling,"Partial recovery changed surviving sibling");
            helper.assertFalse(a.attemptPairing(helper.getLevel()),"Recovery paired anew");
            a.advance(helper.getLevel());remaining--;
            helper.assertTrue(a.stage()!=CannabisStage.READY,"Repeated replant matured early");
        }
        for(int step=0;step<remaining;step++)a.advance(helper.getLevel());
        helper.assertValueEqual(a.stage(),CannabisStage.READY,"Remaining flowering failed to finish");
        helper.assertValueEqual(CannabisStacks.genetics(a.recoverySeed()),assigned,"Completed recovery lost assigned offspring");
        helper.assertFalse(a.recoverySeed().has(InitDataComponents.CANNABIS_RECOVERY.get()),"Completed offspring remains locked");
        helper.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void stationaryCreateDeployerHarvestsThroughItsRealTick(GameTestHelper helper) {
        var plant=plant(helper,A,"afghani");
        helper.assertTrue(plant.forceStage(helper.getLevel(),CannabisStage.READY),"Fixture could not mature");
        BlockPos position=A.south(2);
        helper.setBlock(position,net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.parse("create:deployer")).defaultBlockState()
                .setValue(com.simibubi.create.content.kinetics.base.DirectionalKineticBlock.FACING,net.minecraft.core.Direction.NORTH));
        com.simibubi.create.content.kinetics.deployer.DeployerBlockEntity deployer=helper.getBlockEntity(position);
        deployer.initialize();
        helper.assertTrue(deployer.getPlayer()!=null,"Stationary deployer failed to create its player");
        deployer.getPlayer().setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.SHEARS));
        BlockPos motorPos=position.south();
        helper.setBlock(motorPos,net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.parse("create:creative_motor")).defaultBlockState()
                .setValue(com.simibubi.create.content.kinetics.base.DirectionalKineticBlock.FACING,net.minecraft.core.Direction.NORTH));
        com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity motor=helper.getBlockEntity(motorPos);
        motor.initialize();motor.generatedSpeed.setValue(64);motor.attachKinetics();
        deployer.setSource(helper.absolutePos(motorPos));deployer.setSpeed(64);
        var before=CannabisGeneticsTestUtil.trackedItemUuids(helper);
        helper.runAfterDelay(80,()->{
        helper.assertTrue(deployer.getSpeed()!=0,"Real world ticks stopped powered deployer");
        helper.assertTrue(helper.getBlockState(A).isAir(),"Actual powered stationary deployer failed to harvest: "+deployer.saveWithoutMetadata(helper.getLevel().registryAccess())+" speed="+deployer.getSpeed());
        var drops=CannabisGeneticsTestUtil.newTrackedItems(helper,before).stream()
                .filter(drop->drop.position().distanceToSqr(helper.absolutePos(A).getCenter())<9).toList();
        int seeds=0,buds=0;
        var harvestStacks=new ArrayList<ItemStack>();
        drops.forEach(drop->harvestStacks.add(drop.getItem()));
        // Create captures Block.popResource drops into its hand inventory during use.
        harvestStacks.addAll(deployer.getPlayer().getInventory().items);
        var overflow=deployer.saveWithoutMetadata(helper.getLevel().registryAccess()).getList("Overflow",net.minecraft.nbt.Tag.TAG_COMPOUND);
        for(var tag:overflow)harvestStacks.add(ItemStack.parseOptional(helper.getLevel().registryAccess(),(net.minecraft.nbt.CompoundTag)tag));
        for(var stack:harvestStacks) {
            if(stack.is(InitItems.CANNABIS_SEEDS.get()))seeds+=stack.getCount();
            if(stack.is(InitItems.FRESH_CANNABIS_BUD.get())) {
                buds+=stack.getCount();helper.assertTrue(CannabisStacks.product(stack)!=null,"Deployer erased product identity");
            }
        }
        helper.assertValueEqual(seeds,1,"Deployer broke seed conservation");
        helper.assertTrue(buds>=2,"Deployer failed to emit harvest");
        helper.assertValueEqual(deployer.getPlayer().getMainHandItem().getDamageValue(),1,"Deployer did not use legitimate shears durability");
        helper.succeed();
        });
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void productivityCannotUpgradeCommercialPotency(GameTestHelper helper) {
        var first=CannabisGenetics.pure("afghani");
        var genome=first.genome();
        genome=CannabisGenome.with(genome,CannabisTrait.YIELD,8,8);
        genome=CannabisGenome.with(genome,CannabisTrait.GROWTH,3,3);
        genome=CannabisGenome.with(genome,CannabisTrait.FLOWERING,3,3);
        var faster=new CannabisGenetics(first.strainId(),first.strainId(),"",100,null,genome);
        helper.assertValueEqual(CannabisProductData.of(first,CannabisCatalog.server()),
                CannabisProductData.of(faster,CannabisCatalog.server()),"Throughput changed commercial grade");
        float[] boundaries={0,15.99f,16,19.99f,20,24.99f,25,29.99f,30,40};
        for(int i=0;i<boundaries.length;i++)helper.assertValueEqual(CannabisPotencyGrades.of(boundaries[i]).ordinal(),i/2,"Incorrect THC band boundary");
        helper.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void everyNamedBreedingPathObeysItsIdentityEnvelope(GameTestHelper helper) {
        var catalogue=CannabisCatalog.server();
        var random=net.minecraft.util.RandomSource.create(98765);
        EnumSet<CannabisBreeding.OutcomeKind> seen=EnumSet.noneOf(CannabisBreeding.OutcomeKind.class);
        var strains=new ArrayList<>(catalogue.strains());
        for(int sample=0;sample<600;sample++) {
            var first=CannabisGenetics.pure(strains.get(sample%strains.size()).id());
            var second=sample%3==0?first:CannabisGenetics.pure(strains.get((sample*7+11)%strains.size()).id());
            var outcome=CannabisBreeding.generatePairOutcome(random,catalogue,first,second);
            seen.add(outcome.kind());
            for(var child:List.of(outcome.sibling0(),outcome.sibling1())) {
                helper.assertTrue(catalogue.envelopeOf(child.strainId()).orElseThrow().contains(child.genome()),"Named offspring bypassed envelope");
                var tag=CannabisGenetics.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE,child).result().orElseThrow();
                helper.assertValueEqual(CannabisGenetics.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE,tag).result().orElseThrow(),child,"Serialization rewrote offspring");
            }
        }
        for(var recipe:catalogue.mutations()) {
            var outcome=CannabisBreeding.generatePairOutcome(random,catalogue,
                    CannabisGenetics.pure(recipe.parentA()),CannabisGenetics.pure(recipe.parentB()));
            seen.add(outcome.kind());
            for(var child:List.of(outcome.sibling0(),outcome.sibling1()))
                helper.assertTrue(catalogue.envelopeOf(child.strainId()).orElseThrow().contains(child.genome()),"Discovery/failed recipe bypassed envelope");
        }
        helper.assertTrue(seen.containsAll(EnumSet.allOf(CannabisBreeding.OutcomeKind.class)),"Coverage missed a breeding path");
        helper.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void destructionSupportAndExplosionRecoverTheUnfinishedCycle(GameTestHelper helper) {
        for(int path=0;path<3;path++) {
            var a=plant(helper,A,"blueberry");var b=plant(helper,B,"haze");
            CannabisGeneticsTestUtil.isolateCluster(helper,List.of(A,B));
            a.forceStage(helper.getLevel(),CannabisStage.FLOWERING);b.forceStage(helper.getLevel(),CannabisStage.FLOWERING);
            a.advance(helper.getLevel());
            var assigned=a.committedSeed();var other=b.committedSeed();
            var before=CannabisGeneticsTestUtil.trackedItemUuids(helper);
            if(path==0)a.destroyByPlayer(helper.getLevel(),helper.makeMockPlayer(GameType.SURVIVAL));
            else if(path==1)a.destroyFromSupportLoss(helper.getLevel());else a.destroyFromExplosion(helper.getLevel());
            var drops=CannabisGeneticsTestUtil.newTrackedItems(helper,before);
            helper.assertValueEqual(drops.size(),1,"Immature removal returned multiple rewards");
            var seed=drops.getFirst().getItem();
            helper.assertValueEqual(seed.getCount(),1,"Removal multiplied seeds");
            helper.assertValueEqual(CannabisStacks.genetics(seed),a.genetics(),"Usable immature offspring escaped");
            var recovery=seed.get(InitDataComponents.CANNABIS_RECOVERY.get());
            helper.assertValueEqual(recovery.offspring(),assigned,"Commitment rerolled");
            helper.assertValueEqual(b.committedSeed(),other,"Partial pair changed surviving sibling");
            seed=ItemStack.parseOptional(helper.getLevel().registryAccess(),(net.minecraft.nbt.CompoundTag)seed.saveOptional(helper.getLevel().registryAccess()));
            drops.getFirst().discard();
            var resumed=plant(helper,A,CannabisStacks.genetics(seed).strainId());
            resumed.restoreRecovery(helper.getLevel(),seed.get(InitDataComponents.CANNABIS_RECOVERY.get()));
            helper.assertFalse(resumed.attemptPairing(helper.getLevel()),"Recovered cycle rolled a new pair");
            var saved=resumed.saveWithoutMetadata(helper.getLevel().registryAccess());
            resumed.loadWithComponents(saved,helper.getLevel().registryAccess());
            var again=resumed.recoverySeed().get(InitDataComponents.CANNABIS_RECOVERY.get());
            helper.assertValueEqual(again,recovery,"Recovery/restart lost remaining flowering or outcome");
            for(int step=1;step<recovery.remainingFlowerSteps();step++) {
                helper.assertTrue(resumed.stage()!=CannabisStage.READY,"Offspring matured early");resumed.advance(helper.getLevel());
            }
            helper.assertTrue(resumed.stage()!=CannabisStage.READY,"Cycle skipped its last flowering step");
            resumed.advance(helper.getLevel());
            helper.assertValueEqual(resumed.stage(),CannabisStage.READY,"Recovered cycle never completed");
            helper.assertFalse(resumed.recoverySeed().has(InitDataComponents.CANNABIS_RECOVERY.get()),"Mature offspring stayed locked");
            helper.assertValueEqual(CannabisStacks.genetics(resumed.recoverySeed()),assigned,"Mature offspring changed");
            helper.setBlock(A,Blocks.AIR);helper.setBlock(B,Blocks.AIR);
        }
        helper.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void loadedGrowthClockPreservesPartialTimeAcrossRestart(GameTestHelper helper) {
        int old=CCConfig.cannabis.growthStepSeconds.get();
        try {
            CCConfig.cannabis.growthStepSeconds.set(1);var plant=plant(helper,A,"afghani");
            helper.setBlock(A.north(),Blocks.GLOWSTONE);
            for(int tick=0;tick<15;tick++)BlockEntityCannabis.tick(helper.getLevel(),plant.getBlockPos(),plant.getBlockState(),plant);
            var save=plant.saveWithoutMetadata(helper.getLevel().registryAccess());
            helper.assertValueEqual(save.getInt("StepTicks"),15,"Partial clock not persisted");
            plant.loadWithComponents(save,helper.getLevel().registryAccess());
            for(int tick=15;tick<19;tick++)BlockEntityCannabis.tick(helper.getLevel(),plant.getBlockPos(),plant.getBlockState(),plant);
            helper.assertValueEqual(plant.stage(),CannabisStage.SEEDLING,"Restart advanced too early");
            BlockEntityCannabis.tick(helper.getLevel(),plant.getBlockPos(),plant.getBlockState(),plant);
            helper.assertValueEqual(plant.stage(),CannabisStage.GROWING,"Loaded interval did not advance exactly once");
        } finally {CCConfig.cannabis.growthStepSeconds.set(old);}
        helper.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void baggingShiftCraftConsumesExactInputsAndKeepsComponents(GameTestHelper helper) {
        var profile=new com.mojang.authlib.GameProfile(UUID.randomUUID(),"craft-test");
        var player=new net.minecraft.server.level.ServerPlayer(helper.getLevel().getServer(),helper.getLevel(),profile,
                net.minecraft.server.level.ClientInformation.createDefault());
        player.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(helper.getLevel().getServer(),
                new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND),player,
                net.minecraft.server.network.CommonListenerCookie.createInitial(profile,false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {}
        };
        helper.setBlock(A,Blocks.CRAFTING_TABLE);
        var menu=new CraftingMenu(1,player.getInventory(),ContainerLevelAccess.create(helper.getLevel(),helper.absolutePos(A)));
        var data=new CannabisProductData("blueberry",CannabisQuality.Grade.ELITE);
        menu.getSlot(1).set(CannabisStacks.product(InitItems.KUSH.get(),data,3));
        menu.getSlot(2).set(new ItemStack(InitItems.BAG.get(),2));
        menu.clicked(0,0,ClickType.QUICK_MOVE,player);
        int output=0;
        for(var stack:player.getInventory().items)if(stack.is(InitItems.TEENTH_OF_KUSH.get())) {
            output+=stack.getCount();helper.assertValueEqual(CannabisStacks.product(stack),data,"Shift craft erased identity");
        }
        helper.assertValueEqual(output,2,"Shift craft output count changed");
        helper.assertValueEqual(menu.getSlot(1).getItem().getCount(),1,"Craft consumed too much cannabis");
        helper.assertTrue(menu.getSlot(2).getItem().isEmpty(),"Craft didn't consume bags");
        for(var item:List.of(InitItems.KUSH.get(),InitItems.DRIED_CANNABIS_LEAF.get())) {
            var input=CraftingInput.of(1,1,List.of(new ItemStack(item)));
            helper.assertTrue(helper.getLevel().getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING,input,helper.getLevel()).isEmpty(),"A single bud/leaf still has an unwanted crafting conversion");
        }
        helper.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void staticPackBagRecipeCannotOfferAnotherStrain(GameTestHelper h){
        var manager=h.getLevel().getRecipeManager();var before=List.copyOf(manager.getRecipes());
        try{
            var ingredients=net.minecraft.core.NonNullList.of(net.minecraft.world.item.crafting.Ingredient.EMPTY,
                net.minecraft.world.item.crafting.Ingredient.of(InitItems.KUSH.get()),net.minecraft.world.item.crafting.Ingredient.of(InitItems.BAG.get()));
            var unsafe=new net.minecraft.world.item.crafting.ShapelessRecipe("",net.minecraft.world.item.crafting.CraftingBookCategory.MISC,new ItemStack(InitItems.TEENTH_OF_KUSH.get()),ingredients);
            var id=net.minecraft.resources.ResourceLocation.parse("ckpack:legacy/recipe_0060");var added=new java.util.ArrayList<net.minecraft.world.item.crafting.RecipeHolder<?>>(before);added.add(new net.minecraft.world.item.crafting.RecipeHolder<>(id,unsafe));manager.replaceRecipes(added);
            h.assertTrue(manager.byKey(id).isEmpty(),"Static pack recipe survived recipe replacement/Polymorph list");
            for(String strain:List.of("blue_cheese","blueberry","haze"))for(var grade:CannabisQuality.Grade.values()){
                var data=new CannabisProductData(strain,grade);var input=net.minecraft.world.item.crafting.CraftingInput.of(2,1,List.of(CannabisStacks.product(InitItems.KUSH.get(),data,7),new ItemStack(InitItems.BAG.get(),64)));
                var matches=manager.getRecipesFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING,input,h.getLevel());h.assertValueEqual(matches.size(),1,"Bagging still offers alternate outputs");h.assertValueEqual(CannabisStacks.product(matches.getFirst().value().assemble(input,h.getLevel().registryAccess())),data,"Bagging changed strain/grade");
            }
        }finally{manager.replaceRecipes(before);}h.succeed();
    }

    private static BlockEntityCannabis plant(GameTestHelper helper,BlockPos root,String strain) {
        helper.setBlock(root.below(),Blocks.FARMLAND);helper.setBlock(root,InitItems.CANNABIS.get());
        BlockEntityCannabis plant=helper.getBlockEntity(root);plant.initialize(CannabisGenetics.pure(strain),helper.getLevel().getRandom());plant.syncSections(helper.getLevel());return plant;
    }
}

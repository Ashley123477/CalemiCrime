package com.tm.calemicrime.integration.review;

import com.tm.calemicrime.api.helper.ItemStackData;
import com.tm.calemicrime.block.BlockBushPlant;
import com.tm.calemicrime.cannabis.*;
import com.tm.calemicrime.init.*;
import com.tm.calemicrime.item.drug.*;
import com.tm.calemicrime.main.CCConfig;
import com.tm.calemicrime.packet.*;
import com.tm.calemicrime.plots.*;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import java.util.*;

@GameTestHolder("calemicrime")
@PrefixGameTestTemplate(false)
public final class Review2067GameTests {
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty",skyAccess=true)
    public static void cocaBonemealModeStopsNaturalGrowthOnEverySection(GameTestHelper h) {
        boolean original = CCConfig.drugs.cocaPlantRequireBonemeal.get();
        try {
            CCConfig.drugs.cocaPlantRequireBonemeal.set(true);
            var pos = coca(h);
            for (int section = 0; section < 3; section++) {
                var here = pos.above(section);
                var state = h.getLevel().getBlockState(here);
                state.randomTick(h.getLevel(), here, new ZeroRandom());
                h.assertValueEqual(h.getLevel().getBlockState(here), state, "Natural growth in bonemeal mode");
                h.assertTrue(h.getLevel().isEmptyBlock(here.above()), "Natural stalk growth in bonemeal mode");
                h.assertTrue(BoneMealItem.growCrop(new ItemStack(Items.BONE_MEAL), h.getLevel(), here), "Bonemeal rejected");
                if (section < 2) h.assertTrue(h.getLevel().getBlockState(here.above()).is(InitItems.COCA.get()), "Bonemeal did not extend stalk");
            }
            var top = pos.above(2);
            for (int i=0; i<4; i++) BoneMealItem.growCrop(new ItemStack(Items.BONE_MEAL), h.getLevel(), top);
            h.assertValueEqual(h.getLevel().getBlockState(top).getValue(CropBlock.AGE), 7, "Bonemeal did not mature top");
            h.assertFalse(BoneMealItem.growCrop(new ItemStack(Items.BONE_MEAL), h.getLevel(), top), "Mature coca consumed bonemeal");
        } finally { CCConfig.drugs.cocaPlantRequireBonemeal.set(original); }
        h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty",skyAccess=true)
    public static void defaultCocaGrowsNaturallyAndRejectsBonemeal(GameTestHelper h) {
        boolean original = CCConfig.drugs.cocaPlantRequireBonemeal.get();
        try {
            CCConfig.drugs.cocaPlantRequireBonemeal.set(false);
            var pos = coca(h);
            h.assertFalse(BoneMealItem.growCrop(new ItemStack(Items.BONE_MEAL), h.getLevel(), pos), "Default coca accepted bonemeal");
            for (int section=0; section<3; section++) {
                var here = pos.above(section);
                h.getLevel().getBlockState(here).randomTick(h.getLevel(), here, new ZeroRandom());
                if (section<2) h.assertTrue(h.getLevel().getBlockState(here.above()).is(InitItems.COCA.get()), "Default coca failed to extend");
            }
            for (int i=0;i<7;i++) for (int section=0;section<3;section++) {
                var here=pos.above(section);
                h.getLevel().getBlockState(here).randomTick(h.getLevel(),here,new ZeroRandom());
            }
            for (int section=0;section<3;section++) h.assertValueEqual(h.getLevel().getBlockState(pos.above(section)).getValue(CropBlock.AGE),7,"Natural maturity");
        } finally { CCConfig.drugs.cocaPlantRequireBonemeal.set(original); }
        h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty",skyAccess=true)
    public static void maximumCocaGrowthConfigUsesPositiveBoundForRootAndUpper(GameTestHelper h) {
        int original = CCConfig.drugs.cocaPlantGrowTime.get();
        boolean mode = CCConfig.drugs.cocaPlantRequireBonemeal.get();
        try {
            CCConfig.drugs.cocaPlantRequireBonemeal.set(false);
            CCConfig.drugs.cocaPlantGrowTime.set(Integer.MAX_VALUE);
            var pos=coca(h);
            var random=new ZeroRandom();
            for(int section=0;section<3;section++) {
                var here=pos.above(section);
                h.getLevel().getBlockState(here).randomTick(h.getLevel(),here,random);
                h.assertTrue(random.bound>0,"Overflowed random bound");
                if(section>0) h.assertValueEqual(random.bound,Integer.MAX_VALUE,"Upper-section bound did not saturate");
            }
        } finally { CCConfig.drugs.cocaPlantGrowTime.set(original); CCConfig.drugs.cocaPlantRequireBonemeal.set(mode); }
        h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void lootCodecPreservesComponentsAndDefensivelyCopiesOptions(GameTestHelper h) {
        var cape=new ItemStack(InitItems.CAPE.get());
        var tag=new CompoundTag(); tag.putInt("Pattern",7); ItemStackData.set(cape,tag);
        cape.set(DataComponents.CUSTOM_NAME,Component.literal("Regression Cape"));
        var product=CannabisStacks.product(InitItems.KUSH.get(),new CannabisProductData("northern_lights_5",CannabisQuality.Grade.ELITE),3);
        var seed=CannabisStacks.seed("northern_lights_5");
        var options=new ItemStack[32]; var rarities=new int[32];
        for(int i=0;i<32;i++){options[i]=switch(i%3){case 0->cape.copy();case 1->product.copy();default->seed.copy();};rarities[i]=i%5;}
        var expected=Arrays.stream(options).map(ItemStack::copy).toList();
        UUID token=UUID.randomUUID();
        var packet=new PacketSendClientLoot(token,options,rarities,h.getLevel().registryAccess());
        options[0].setCount(0);rarities[0]=4;
        var b=new RegistryFriendlyByteBuf(Unpooled.buffer(),h.getLevel().registryAccess());
        try {
            packet.toBytes(b);var decoded=new PacketSendClientLoot(b);
            h.assertValueEqual(decoded.sessionId(),token,"Session id changed");
            h.assertFalse(b.isReadable(),"Trailing packet bytes");
            for(int i=0;i<32;i++) {
                h.assertTrue(ItemStack.matches(expected.get(i),decoded.option(i)),"Lost components or count at "+i);
                h.assertValueEqual(decoded.rarity(i),i%5,"Rarity changed");
            }
            decoded.option(0).setCount(0);
            h.assertValueEqual(decoded.option(0).getCount(),1,"Preview leaked mutable stack");
            h.assertValueEqual(ItemStackData.get(decoded.option(0)).getInt("Pattern"),7,"Cape pattern lost");
        } finally {b.release();}
        h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void lootCodecRejectsInvalidAndOversizedOptions(GameTestHelper h) {
        var options=new ItemStack[32];Arrays.fill(options,new ItemStack(Items.DIAMOND));
        var rarities=new int[32];
        options[0]=ItemStack.EMPTY;
        rejects(h,()->new PacketSendClientLoot(UUID.randomUUID(),options,rarities,h.getLevel().registryAccess()));
        options[0]=new ItemStack(Items.DIAMOND,65);
        rejects(h,()->new PacketSendClientLoot(UUID.randomUUID(),options,rarities,h.getLevel().registryAccess()));
        options[0]=new ItemStack(Items.DIAMOND);rarities[0]=5;
        rejects(h,()->new PacketSendClientLoot(UUID.randomUUID(),options,rarities,h.getLevel().registryAccess()));
        rarities[0]=0;
        var tag=new CompoundTag();tag.putString("Oversized","x".repeat(PacketSendClientLoot.MAX_STACK_BYTES));ItemStackData.set(options[0],tag);
        rejects(h,()->new PacketSendClientLoot(UUID.randomUUID(),options,rarities,h.getLevel().registryAccess()));
        for(int length:new int[]{-1,PacketSendClientLoot.MAX_STACK_BYTES+1}) {
            var b=new RegistryFriendlyByteBuf(Unpooled.buffer(),h.getLevel().registryAccess());
            try {b.writeUUID(UUID.randomUUID());b.writeVarInt(length);rejects(h,()->new PacketSendClientLoot(b));}finally{b.release();}
        }
        var b=new RegistryFriendlyByteBuf(Unpooled.buffer(),h.getLevel().registryAccess());
        try {b.writeUUID(UUID.randomUUID());b.writeVarInt(0);rejects(h,()->new PacketSendClientLoot(b));}finally{b.release();}
        h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void oversizedPreviewLeavesBoxUnconsumedAndNoPendingReward(GameTestHelper h) {
        var profile=new com.mojang.authlib.GameProfile(UUID.randomUUID(),"Preview2067");
        var player=new net.minecraft.server.level.ServerPlayer(h.getLevel().getServer(),h.getLevel(),profile,net.minecraft.server.level.ClientInformation.createDefault());
        player.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(h.getLevel().getServer(),
                new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND),player,
                net.minecraft.server.network.CommonListenerCookie.createInitial(profile,false)){
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet){}
        };
        var original=com.tm.calemicrime.file.LootBoxFile.list;
        var box=new ItemStack(InitItems.LOOT_BOX.get());
        var pool=new CompoundTag();pool.putString("Pool","oversized2067");ItemStackData.set(box,pool);
        try {
            com.tm.calemicrime.file.LootBoxFile.list=new ArrayList<>(List.of(new com.tm.calemicrime.file.LootBoxFile.LootEntry(
                    "oversized2067","test","minecraft:diamond",1,0,"{Oversized:\""+"x".repeat(PacketSendClientLoot.MAX_STACK_BYTES)+"\"}")));
            box.getItem().finishUsingItem(box,h.getLevel(),player);
            h.assertValueEqual(box.getCount(),1,"Failed preview consumed box");
            // Starting a valid box proves the rejected preview left no blocking or free reward session.
            UUID token=Review2066GameTests.beginBox(player);
            h.assertTrue(com.tm.calemicrime.loot.LootRewardSessions.redeem(player,token),"Rejected preview left pending reward");
            h.assertFalse(com.tm.calemicrime.loot.LootRewardSessions.redeem(player,token),"Duplicate reward");
        } finally {com.tm.calemicrime.file.LootBoxFile.list=original;com.tm.calemicrime.loot.LootRewardSessions.settlePending(player);}
        h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void allDrugItemsSaturateConfigAndEdibleScalingWithoutOverflow(GameTestHelper h) {
        List<ModConfigSpec.ConfigValue<Integer>> configs=List.of(CCConfig.drugs.taniunEffectDuration,CCConfig.drugs.kushEffectDuration,
                CCConfig.drugs.lsdEffectDuration,CCConfig.drugs.mushroomEffectDuration,CCConfig.drugs.methEffectDuration,
                CCConfig.drugs.bikerMethEffectDuration,CCConfig.drugs.ketamineEffectDuration,CCConfig.drugs.cocaineEffectDuration,
                CCConfig.drugs.heroinEffectDuration,CCConfig.drugs.blackTarHeroinEffectDuration,CCConfig.drugs.timeToConsumeDrug);
        var originals=configs.stream().map(ModConfigSpec.ConfigValue::get).toList();
        var drugs=net.minecraft.core.registries.BuiltInRegistries.ITEM.stream().filter(item->item instanceof IItemDrug).toList();
        h.assertTrue(drugs.size()>=10,"Missing registered drugs in fixture");
        var player=h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        try {
            for(int seconds:new int[]{Integer.MAX_VALUE/20+1,Integer.MAX_VALUE}) {
                configs.forEach(c->c.set(seconds));
                for(var item:drugs) {
                    var stack=new ItemStack(item); var drug=(IItemDrug)item;
                    h.assertValueEqual(drug.getDuration(),DrugTiming.MAX_TICKS,"Config overflow on "+item);
                    h.assertValueEqual(item.getUseDuration(stack,player),DrugTiming.MAX_TICKS,"Consumption overflow on "+item);
                    for(var grade:CannabisQuality.Grade.values()) {
                        if(item instanceof ItemKush)stack.set(InitDataComponents.CANNABIS_PRODUCT.get(),new CannabisProductData("northern_lights_5",grade));
                        for(var effect:drug.getEffects(DrugUseContext.previewFood(stack,new ItemStack(Items.BREAD),9,DrugUseContext.MAX_ADDITIVE_DURATION)))
                            h.assertTrue(effect.getDuration()>0 && effect.getDuration()<=DrugTiming.MAX_TICKS,"Effect duration overflow on "+item+" "+grade);
                    }
                }
            }
            CCConfig.drugs.mushroomEffectDuration.set(0);
            var mushroom=new ItemStack(InitItems.PSILOCYBIN_MUSHROOM_ITEM.get());
            mushroom.getItem().finishUsingItem(mushroom,h.getLevel(),player);
            h.assertFalse(player.getCooldowns().isOnCooldown(InitItems.PSILOCYBIN_MUSHROOM_ITEM.get()),"Negative short mushroom cooldown");
        } finally {for(int i=0;i<configs.size();i++) configs.get(i).set(originals.get(i));}
        h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void productColorsCoverCatalogueHybridUnknownAndLegacyStacks(GameTestHelper h) {
        var catalog=CannabisCatalog.server();
        for(var strain:catalog.strains()) for(int version=0;version<=1;version++) for(boolean leafSource:new boolean[]{false,true}) {
            var data=new CannabisProductData(strain.id(),CannabisQuality.Grade.STANDARD,version,leafSource);
            for(var item:List.of(InitItems.CANNABIS_LEAF.get(),InitItems.DRIED_CANNABIS_LEAF.get(),InitItems.FRESH_CANNABIS_BUD.get(),InitItems.KUSH.get())) {
                var stack=CannabisStacks.product(item,data,1);boolean bud=item==InitItems.KUSH.get()||item==InitItems.FRESH_CANNABIS_BUD.get();
                h.assertFalse(stack.has(InitDataComponents.CANNABIS_GENETICS.get()),"Fixture has full genetics");
                h.assertValueEqual(CannabisStacks.productColor(stack,catalog,bud),bud?strain.budColor():strain.foliageColor(),"Wrong product color "+strain.id());
            }
        }
        var anchors=catalog.strains().stream().sorted(Comparator.comparing(CannabisStrain::id)).limit(2).toList();
        var hybrid=new CannabisProductData(CannabisProductData.hybridStrainId(anchors.get(1).id(),anchors.get(0).id()),CannabisQuality.Grade.STANDARD);
        h.assertValueEqual(hybrid.color(catalog,false),anchors.get(0).foliageColor(),"Hybrid foliage anchor");
        h.assertValueEqual(hybrid.color(catalog,true),anchors.get(1).budColor(),"Hybrid bud anchor");
        var legacy=new ItemStack(InitItems.KUSH.get());legacy.set(InitDataComponents.CANNABIS_GENETICS.get(),CannabisGenetics.pure(anchors.get(1).id()));
        h.assertValueEqual(CannabisStacks.productColor(legacy,catalog,true),anchors.get(1).budColor(),"Legacy genetics color");
        legacy.set(InitDataComponents.CANNABIS_PRODUCT.get(),new CannabisProductData("missing_strain",CannabisQuality.Grade.STANDARD));
        h.assertValueEqual(CannabisStacks.productColor(legacy,catalog,true),0xFFB8D38B,"Unknown compact identity fell through to genetics");
        h.assertValueEqual(new CannabisProductData("missing_x_strain",CannabisQuality.Grade.STANDARD).color(catalog,false),0xFF77A85A,"Unknown hybrid fallback");
        h.assertValueEqual(CannabisStacks.productColor(new ItemStack(InitItems.KUSH.get()),catalog,true),catalog.find(CannabisGenetics.DEFAULT_STRAIN).orElseThrow().budColor(),"Untagged legacy fallback");
        h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void plotsTypePagesRoundTripAndRejectOversizedArrays(GameTestHelper h) {
        var rows=new ArrayList<PlotsOverview.Row>();
        for(int i=0;i<65;i++)rows.add(new PlotsOverview.Row("Plot "+i,String.format("Type %02d",i),"minecraft:overworld",i,64,0,"",0,1,1,0,false));
        Set<String> seen=new HashSet<>();
        for(int page=0;page<5;page++) {
            var q=new PlotsQuery(page,16,3,"","",0);var result=PlotsBrowser.select(rows,q,"minecraft:overworld",0,0);
            var p=new PacketPlotsOverview(UUID.randomUUID(),UUID.randomUUID(),false,false,page,q,result.pages(),result.matched(),65,0,65,result.rows(),result.counts());
            var b=new FriendlyByteBuf(Unpooled.buffer());
            try {p.toBytes(b);var decoded=new PacketPlotsOverview(b);h.assertValueEqual(decoded,p,"Type page round trip");
                decoded.counts().forEach(c->h.assertTrue(seen.add(c.type()),"Duplicate type"));}finally{b.release();}
        }
        h.assertValueEqual(seen.size(),65,"Sixty-fifth type lost");
        var q=new PlotsQuery(0,1,3,"","",0);var c=new PlotsOverview.Count("Type",1,0,1);
        rejects(h,()->new PacketPlotsOverview(UUID.randomUUID(),UUID.randomUUID(),false,false,0,q,1,2,2,0,2,List.of(),List.of(c,c)));
        h.succeed();
    }

    private static void rejects(GameTestHelper h,Runnable action) {
        boolean rejected=false;try{action.run();}catch(RuntimeException expected){rejected=true;}
        h.assertTrue(rejected,"Invalid input accepted");
    }
    private static BlockPos coca(GameTestHelper h) {
        var pos=h.absolutePos(new BlockPos(2,2,2));
        h.getLevel().setBlockAndUpdate(pos.below(),Blocks.FARMLAND.defaultBlockState());
        h.getLevel().setBlockAndUpdate(pos,InitItems.COCA.get().defaultBlockState());
        for(int i=1;i<=3;i++)h.getLevel().setBlockAndUpdate(pos.above(i),Blocks.AIR.defaultBlockState());
        return pos;
    }
    private static final class ZeroRandom extends LegacyRandomSource {
        int bound;
        ZeroRandom(){super(2067);}
        @Override public int nextInt(int value){if(value<=0)throw new IllegalArgumentException("Invalid random bound");bound=value;return 0;}
    }
}

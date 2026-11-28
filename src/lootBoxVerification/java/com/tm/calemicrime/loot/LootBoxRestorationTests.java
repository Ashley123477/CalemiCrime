package com.tm.calemicrime.loot;

import com.mojang.authlib.GameProfile;
import com.tm.calemicrime.api.helper.ItemStackData;
import com.tm.calemicrime.file.LootBoxFile;
import com.tm.calemicrime.init.InitItems;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.*;
import java.util.*;

@GameTestHolder("calemicrime_lootboxes")
@PrefixGameTestTemplate(false)
public final class LootBoxRestorationTests {
    @GameTest(templateNamespace="calemicrime_lootboxes",template="empty")
    public static void namedBoxesOpenAndSettleExactlyOneNativeReward(GameTestHelper h) {
        for(String pool:List.of("cosmetic","cape","hat")) {
            var player=new ObservedPlayer(h.getLevel());var pos=h.absolutePos(new net.minecraft.core.BlockPos(2,2,2));player.setPos(pos.getX(),pos.getY(),pos.getZ());
            LootRewardSessions.clear();var stack=new ItemStack(InitItems.LOOT_BOX.get(),2);var data=new CompoundTag();data.putString("Pool",pool);
            stack.set(DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.of(data));
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,stack);
            var box=(com.tm.calemicrime.item.ItemLootBox)stack.getItem();
            box.finishUsingItem(stack,h.getLevel(),player);
            h.assertValueEqual(stack.getCount(),1,"Successful "+pool+" opening consumes exactly one box");
            LootRewardSessions.settlePending(player);LootRewardSessions.settlePending(player);
            var drops=h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,player.getBoundingBox().inflate(3));
            h.assertValueEqual(drops.size(),1,"Repeated settlement cannot duplicate "+pool+" reward");
            h.assertValueEqual(drops.getFirst().getItem().getCount(),1,"One cosmetic item awarded");
            drops.forEach(net.minecraft.world.entity.Entity::discard);
        }
        h.succeed();
    }
    @GameTest(templateNamespace="calemicrime_lootboxes",template="empty")
    public static void restoredPoolsResolveAndGenerateNativeRewards(GameTestHelper h) {
        h.assertTrue(LootBoxFile.reload(),"Converted reward file loads");
        h.assertValueEqual(LootBoxFile.list.size(),389,"Original five generic plus 384 restored rewards");
        var invalid=new ArrayList<String>();
        for(var entry:LootBoxFile.list) if(entry.getStack().isEmpty())invalid.add(entry.itemArg());
        h.assertTrue(invalid.isEmpty(),"Restored reward IDs resolve against installed mods: "+invalid);
        for(String pool:List.of("generic","cosmetic","cape","hat")) {
            var random=RandomSource.create(58);
            for(int i=0;i<1024;i++) {
                var entry=LootBoxFile.selectReward(LootBoxFile.list,pool,random);
                h.assertTrue(entry!=null&&!entry.getStack().isEmpty(),"Real reward available for "+pool);
            }
        }
        long patterns=LootBoxFile.list.stream().filter(e->e.pool().equals("cape")).map(e->ItemStackData.get(e.getStack()).getInt("Pattern")).distinct().count();
        h.assertValueEqual(patterns,28L,"All 28 distinct original patterns retained (29 weighted entries)");h.succeed();
    }

    @GameTest(templateNamespace="calemicrime_lootboxes",template="empty")
    public static void modernAndLegacyCapePatternsSurviveNativeSerialization(GameTestHelper h) {
        for(var entry:List.of(new LootBoxFile.LootEntry("cape","test","calemicrime:cape",1,0,"{Pattern:7}"),
                new LootBoxFile.LootEntry("cape","test","calemicrime:cape{Pattern:7}",1,0))) {
            var stack=entry.getStack();h.assertTrue(!stack.isEmpty(),"Pattern-bearing cape resolves");
            h.assertValueEqual(ItemStackData.get(stack).getInt("Pattern"),7,"Native custom_data pattern");
            var saved=stack.save(h.getLevel().registryAccess());
            var decoded=ItemStack.parseOptional(h.getLevel().registryAccess(),(CompoundTag)saved);
            h.assertTrue(ItemStack.isSameItemSameComponents(stack,decoded),"Cape count/components persist");
            h.assertValueEqual(decoded.getCount(),1,"One cape retained");
        }
        h.succeed();
    }

    @GameTest(templateNamespace="calemicrime_lootboxes",template="empty")
    public static void malformedAndUnavailableRewardsCannotBeSelected(GameTestHelper h) {
        var invalid=List.of(new LootBoxFile.LootEntry("cape","test","calemicrime:cape",1,0,"{Pattern:"),
                new LootBoxFile.LootEntry("cape","test","calemicrime:cape{Pattern:2}",1,0,"{Pattern:3}"),
                new LootBoxFile.LootEntry("cape","test","not_installed:missing",1,0));
        h.assertTrue(LootBoxFile.selectReward(invalid,"cape",RandomSource.create(1))==null,"Malformed/unknown candidates do not grant a reward");h.succeed();
    }

    @GameTest(templateNamespace="calemicrime_lootboxes",template="empty")
    public static void missingPoolReportsFailureAndPreservesBox(GameTestHelper h) {
        var player=new ObservedPlayer(h.getLevel());LootRewardSessions.clear();
        var stack=new ItemStack(InitItems.LOOT_BOX.get(),2);var data=new CompoundTag();data.putString("Pool","missing_test_pool");
        stack.set(DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.of(data));
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,stack);
        var box=(com.tm.calemicrime.item.ItemLootBox)stack.getItem();
        h.assertValueEqual(box.getUseDuration(stack,player),40,"Lootboxes require holding use for two seconds");
        var after=box.finishUsingItem(stack,h.getLevel(),player);
        h.assertValueEqual(after.getCount(),2,"Failed opening cannot consume a lootbox");
        h.assertTrue(player.messages.stream().anyMatch(s->s.contains("no rewards available")),"Player receives actionable failure feedback");h.succeed();
    }

    @GameTest(templateNamespace="calemicrime_lootboxes",template="empty")
    public static void existingRewardSessionsRemainOneTime(GameTestHelper h) {
        LootRewardSessionGameTests.rewardsRequireTheOwningPlayersCurrentOneTimeSession(h);
    }

    private static final class ObservedPlayer extends FakePlayer {
        final List<String> messages=new ArrayList<>();
        ObservedPlayer(ServerLevel level) {super(level,new GameProfile(UUID.randomUUID(),"LootBoxCheck"));}
        @Override public void displayClientMessage(Component component,boolean actionBar) {messages.add(component.getString());}
    }
}

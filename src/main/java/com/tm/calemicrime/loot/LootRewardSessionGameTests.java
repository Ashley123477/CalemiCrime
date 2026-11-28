package com.tm.calemicrime.loot;

import com.tm.calemicrime.main.CCReference;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

@GameTestHolder(CCReference.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LootRewardSessionGameTests {

    private LootRewardSessionGameTests() {
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void rewardsRequireTheOwningPlayersCurrentOneTimeSession(GameTestHelper helper) {
        LootRewardSessionStore store = new LootRewardSessionStore();
        UUID player = UUID.randomUUID();
        UUID otherPlayer = UUID.randomUUID();
        UUID session = UUID.randomUUID();
        UUID forgedSession = UUID.randomUUID();

        ItemStack configuredReward = new ItemStack(Items.DIAMOND, 3);
        helper.assertTrue(store.create(player, session, configuredReward, 1000), "A valid pending reward was not created");
        configuredReward.setCount(64);

        helper.assertTrue(store.claim(player, forgedSession).isEmpty(), "A forged session token released a reward");
        helper.assertTrue(store.claim(otherPlayer, session).isEmpty(), "Another player claimed the pending reward");

        ItemStack claimed = store.claim(player, session).orElseThrow();
        helper.assertTrue(claimed.is(Items.DIAMOND), "The server-held reward item changed");
        helper.assertValueEqual(claimed.getCount(), 3, "The server-held reward count changed with the caller's stack");
        helper.assertTrue(store.claim(player, session).isEmpty(), "A redeemed session token could be replayed");

        UUID replacementSession = UUID.randomUUID();
        helper.assertTrue(store.create(player, replacementSession, new ItemStack(Items.EMERALD, 2), 2000),
                "A new reward could not be created after redemption");
        helper.assertTrue(store.claim(player, session).isEmpty(), "A stale token claimed a newer pending reward");
        ItemStack replacement = store.claim(player, replacementSession).orElseThrow();
        helper.assertTrue(replacement.is(Items.EMERALD), "The current session returned the wrong reward");
        helper.assertValueEqual(replacement.getCount(), 2, "The current session returned the wrong count");
        helper.succeed();
    }
}

package com.tm.calemicrime.integration.ceconomy;

import com.ashley.ceconomy.api.currency.CurrencyHelper;
import com.ashley.ceconomy.api.general.TradeHelper;
import com.ashley.ceconomy.block.entity.BankBlockEntity;
import com.ashley.ceconomy.block.entity.TradingPostBlockEntity;
import com.ashley.ceconomy.item.WalletItem;
import com.ashley.ceconomy.registry.BlockRegistry;
import com.ashley.ceconomy.registry.ItemRegistry;
import com.ashley.ceconomy.trades.*;
import com.tm.calemicrime.api.helper.ItemStackData;
import com.ashley.cplots.block.entity.RentAcceptorBlockEntity;
import com.tm.calemicrime.init.InitItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;

@GameTestHolder("calemicrime")
@PrefixGameTestTemplate(false)
public final class LootBoxTradeGameTests {
    private LootBoxTradeGameTests() {}

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void sixAuditedLootBoxesSurviveConversionAndPersistence(GameTestHelper helper) throws Exception {
        var registries = helper.getLevel().registryAccess();
        try (var reader = new BufferedReader(new InputStreamReader(Objects.requireNonNull(
                LootBoxTradeGameTests.class.getResourceAsStream("/trades/loot-boxes.tsv")), StandardCharsets.UTF_8))) {
            int count = 0;
            for (String line : reader.lines().toList()) {
                String[] fields = line.split("\t", -1);
                ItemStack stack = LegacyTradeItem.parse(fields[0], fields[1], registries);
                helper.assertTrue(stack.is(InitItems.LOOT_BOX.get()), "Loot-box item ID changed");
                helper.assertTrue(ItemStackData.get(stack).equals(TagParser.parseTag(fields[2])),
                        "Verified custom_data changed: " + fields[0]);
                ItemStack restored = LegacyTradeItem.parse(fields[0], stack.save(registries).toString(), registries);
                helper.assertTrue(ItemStack.matches(stack, restored), "Saved loot-box data changed: " + fields[0]);
                ItemStack serializedLegacy = LegacyTradeItem.parse(fields[0],
                        "{id:\"calemicrime:loot_box\",Count:1b,tag:" + fields[2] + "}", registries);
                helper.assertTrue(ItemStack.matches(stack, serializedLegacy), "Legacy stack wrapper changed payload");
                count++;
            }
            helper.assertValueEqual(count, 6, "Missing audited loot-box fixtures");
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void malformedAndUnsupportedLootBoxDataRejectWithContext(GameTestHelper helper) {
        for (String payload : List.of("{Pool:1}", "{Pool:{}}", "{Pool:[]}",
                "{Pool:\"cape\",Contents:[{id:\"minecraft:diamond\",Count:1b}]}",
                "{Pool:\"hat\",Unknown:99}", "{Pool:\"cape\",display:{Mystery:1}}")) {
            rejected(helper, () -> LegacyTradeItem.parse("invalid_lootbox", "calemicrime:loot_box" + payload,
                    helper.getLevel().registryAccess()), "invalid_lootbox");
        }
        rejected(helper, () -> LegacyTradeItem.parse("wrong_item", "calemicrime:cape{Pool:\"hat\"}",
                helper.getLevel().registryAccess()), "Pool");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void modernContentsAndOtherCustomDataRemainExact(GameTestHelper helper) throws Exception {
        var registries = helper.getLevel().registryAccess();
        String custom = "{Pool:\"custom_pool\",Contents:[{id:\"minecraft:diamond\",count:3}],Extra:{value:42},Flags:[I;1,2]}";
        ItemStack modern = LegacyTradeItem.parse("modern_lootbox",
                "calemicrime:loot_box[minecraft:custom_data=" + custom + "]", registries);
        helper.assertTrue(ItemStackData.get(modern).equals(TagParser.parseTag(custom)), "Modern custom_data stripped");
        ItemStack saved = LegacyTradeItem.parse("modern_saved", modern.save(registries).toString(), registries);
        helper.assertTrue(ItemStack.matches(modern, saved), "Modern saved components changed");
        ItemStack empty = LegacyTradeItem.parse("generic", "calemicrime:loot_box{Pool:\"\"}", registries);
        helper.assertTrue(ItemStackData.get(empty).contains("Pool"), "Empty generic-pool fallback was stripped");
        ItemStack arbitrary = LegacyTradeItem.parse("custom_pool", "calemicrime:loot_box{Pool:\"user_defined\"}", registries);
        helper.assertValueEqual(ItemStackData.get(arbitrary).getString("Pool"), "user_defined", "Pool restricted to sheet values");
        // Vanilla display data must be converted alongside Pool, rather than discarded.
        ItemStack named = LegacyTradeItem.parse("named", "calemicrime:loot_box{Pool:\"cape\",display:{Name:'{\"text\":\"Named box\"}'}}", registries);
        helper.assertValueEqual(named.getHoverName().getString(), "Named box", "Vanilla name lost");
        helper.assertValueEqual(ItemStackData.get(named).getString("Pool"), "cape", "Pool lost beside name");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void converterNeverOverwritesExistingCustomData(GameTestHelper helper) throws Exception {
        var id = ResourceLocation.parse("calemicrime:loot_box");
        CompoundTag legacy = TagParser.parseTag("{Pool:\"hat\",Unsupported:123}");
        CompoundTag components = TagParser.parseTag("{\"minecraft:custom_data\":{Contents:[1,2],Extra:3}}");
        LootBoxTradeConverter.convert(id, legacy, components, 0);
        helper.assertTrue(components.getCompound("minecraft:custom_data").equals(
                TagParser.parseTag("{Contents:[1,2],Extra:3,Pool:\"hat\"}")), "Existing custom_data lost during merge");
        helper.assertTrue(legacy.contains("Unsupported") && !legacy.contains("Pool"), "Consumed unrecognized fields");
        CompoundTag conflict = TagParser.parseTag("{\"minecraft:custom_data\":{Pool:\"cape\",Contents:[1]}}");
        CompoundTag before = conflict.copy();
        CompoundTag source = TagParser.parseTag("{Pool:\"hat\"}");
        rejected(helper, () -> LootBoxTradeConverter.convert(id, source, conflict, 0), "conflicting");
        helper.assertTrue(conflict.equals(before) && source.contains("Pool"), "Conflict mutated payload");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void realLootBoxPurchaseSaleWalletAndBankNetwork(GameTestHelper helper) {
        helper.setBlock(new BlockPos(1, 1, 1), BlockRegistry.TRADING_POST.get());
        TradingPostBlockEntity post = helper.getBlockEntity(new BlockPos(1, 1, 1));
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        // Mock players start near world origin; ordinary trades enforce the post's use range.
        player.setPos(post.getBlockPos().getCenter());
        ItemStack wallet = new ItemStack(ItemRegistry.WALLET.get());
        player.getInventory().setItem(0, wallet);
        var balance = ((WalletItem) wallet.getItem()).getCurrencyInventory(wallet);
        balance.setCurrency(1000);
        helper.assertTrue(CurrencyHelper.getCurrentWallet(player) == wallet, "Wallet lookup failed");
        TradeRow sell = new TradeRow("test_loot_sale", false, true, "calemicrime:loot_box{Pool:\"hat\"}", 1, false, 100, 100, 0, 0);
        post.setFileKey(sell.tradeName());
        post.applyDefinition(TradeCatalog.validate(List.of(sell), helper.getLevel().registryAccess()).get(sell.tradeName()));
        TradeHelper.handleTrade(post, 0, 1, helper.getLevel(), player);
        helper.assertValueEqual(balance.getCurrency(), 900L, "Purchase did not debit wallet");
        helper.assertTrue(CurrencyHelper.getCurrentWallet(player) == wallet, "Purchase detached the payment wallet");
        ItemStack bought = player.getInventory().getItem(1);
        helper.assertTrue(bought.is(InitItems.LOOT_BOX.get()), "Purchased wrong item");
        helper.assertValueEqual(ItemStackData.get(bought).getString("Pool"), "hat", "Trade stripped Pool");
        TradeRow buy = new TradeRow("test_loot_buy", true, true, sell.stackForSale(), 1, false, 50, 50, 0, 0);
        post.setFileKey(buy.tradeName());
        post.applyDefinition(TradeCatalog.validate(List.of(buy), helper.getLevel().registryAccess()).get(buy.tradeName()));
        TradeHelper.handleTrade(post, 0, 1, helper.getLevel(), player);
        helper.assertValueEqual(balance.getCurrency(), 950L, "Sale did not credit wallet");
        helper.assertTrue(CurrencyHelper.getCurrentWallet(player) == wallet, "Sale detached the payment wallet");
        helper.assertTrue(player.getInventory().getItem(1).isEmpty(), "Sold box not consumed");
        // Exercise CPlots' replacement CEconomy network interface and native currency persistence.
        helper.setBlock(new BlockPos(3, 1, 1), com.ashley.cplots.registry.BlockRegistry.RENT_ACCEPTOR.get());
        helper.setBlock(new BlockPos(4, 1, 1), BlockRegistry.BANK.get());
        RentAcceptorBlockEntity rent = helper.getBlockEntity(new BlockPos(3, 1, 1));
        BankBlockEntity bank = helper.getBlockEntity(new BlockPos(4, 1, 1));
        helper.assertTrue(rent.getBank() == bank, "Rent acceptor cannot discover standalone bank");
        bank.getCurrencyInventory().setCurrency(321);
        CompoundTag saved = bank.saveWithoutMetadata(helper.getLevel().registryAccess());
        BankBlockEntity restored = new BankBlockEntity(bank.getBlockPos(), bank.getBlockState());
        restored.loadWithComponents(saved, helper.getLevel().registryAccess());
        helper.assertValueEqual(restored.getCurrencyInventory().getCurrency(), 321L, "Bank balance did not persist");
        ItemStack restoredWallet = ItemStack.parseOptional(helper.getLevel().registryAccess(),
                (CompoundTag) wallet.save(helper.getLevel().registryAccess()));
        helper.assertValueEqual(((WalletItem) restoredWallet.getItem()).getCurrencyInventory(restoredWallet).getCurrency(),
                950L, "Wallet balance did not persist");
        helper.succeed();
    }

    private static void rejected(GameTestHelper helper, Runnable action, String message) {
        IllegalArgumentException error = null;
        try { action.run(); } catch (IllegalArgumentException expected) { error = expected; }
        helper.assertTrue(error != null, "Malformed/unsupported payload silently accepted");
        helper.assertTrue(error.getMessage().contains(message), "Unhelpful error: " + error.getMessage());
    }
}

package com.tm.calemicrime.integration.ceconomy;

import com.ashley.ceconomy.api.trade.*;
import com.ashley.ceconomy.api.helper.InventoryHelper;
import com.ashley.ceconomy.api.general.TradeHelper;
import com.ashley.ceconomy.block.entity.*;
import com.ashley.ceconomy.registry.*;
import com.ashley.ceconomy.item.WalletItem;
import com.tm.calemicrime.cannabis.*;
import com.tm.calemicrime.init.InitItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.*;
import net.minecraft.network.protocol.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.server.network.*;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.gametest.*;
import java.util.*;

@GameTestHolder("calemicrime")
@PrefixGameTestTemplate(false)
public final class CannabisTradeGameTests {
    private record Fixture(ServerPlayer player,TradingPostBlockEntity post,BankBlockEntity bank) {
        com.ashley.ceconomy.api.currency.inventory.ItemCurrencyInventory wallet() {
            var stack=player.getInventory().getItem(0);return ((WalletItem)stack.getItem()).getCurrencyInventory(stack);
        }
    }
    private static Fixture fixture(GameTestHelper helper,boolean admin) {
        var profile=new GameProfile(UUID.randomUUID(),"cannabis-test");
        var player=new ServerPlayer(helper.getLevel().getServer(),helper.getLevel(),profile,ClientInformation.createDefault());
        player.connection=new ServerGamePacketListenerImpl(player.server,new Connection(PacketFlow.SERVERBOUND),player,
                CommonListenerCookie.createInitial(profile,false)) {
            @Override public void send(Packet<?> packet) {}
            @Override public boolean hasChannel(ResourceLocation id) {return false;}
        };
        helper.setBlock(new BlockPos(1,1,1),BlockRegistry.TRADING_POST.get());
        helper.setBlock(new BlockPos(2,1,1),BlockRegistry.BANK.get());
        TradingPostBlockEntity post=helper.getBlockEntity(new BlockPos(1,1,1));
        BankBlockEntity bank=helper.getBlockEntity(new BlockPos(2,1,1));
        post.setSecurityOwner(player.getUUID(),"cannabis-test");bank.setSecurityOwner(player.getUUID(),"cannabis-test");
        post.setTradeStack(new ItemStack(InitItems.TEENTH_OF_KUSH.get()));post.setTradeAmount(1);post.setTradePrice(1);
        post.setBuyMode(true);post.setAdminMode(admin);bank.getCurrencyInventory().setCurrency(10000);
        post.setMatchBinding(new TradeMatchBinding(CannabisTradeProvider.ID,TradeMatchBinding.PartialPolicy.ALL_OR_NOTHING,new CompoundTag()));
        player.setPos(post.getBlockPos().getCenter());
        player.getInventory().setItem(0,new ItemStack(ItemRegistry.WALLET.get()));
        player.getInventory().setItem(9,stock("blueberry",CannabisQuality.Grade.ELITE,2,false));
        player.getInventory().setItem(10,stock("haze",CannabisQuality.Grade.SELECTED,3,false));
        player.getInventory().setItem(11,stock("gmo",CannabisQuality.Grade.EXCEPTIONAL,2,false));
        player.getInventory().setItem(12,stock("blueberry",CannabisQuality.Grade.STANDARD,1,true));
        player.getInventory().setItem(13,stock("unlisted_fake_strain",CannabisQuality.Grade.EXCEPTIONAL,1,false));
        return new Fixture(player,post,bank);
    }
    private static ItemStack stock(String strain,CannabisQuality.Grade grade,int count,boolean leaf) {
        return CannabisStacks.product(InitItems.TEENTH_OF_KUSH.get(),new CannabisProductData(strain,grade,1,leaf),count);
    }
    private static void rejects(GameTestHelper helper,Runnable transaction) {
        boolean failed=false;try{transaction.run();}catch(IllegalArgumentException|ArithmeticException expected){failed=true;}
        helper.assertTrue(failed,"Invalid trade was accepted");
    }
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void rejectedPriceReloadCannotCommitRemovedCultivar(GameTestHelper h)throws Exception{catalogueChangeTrade(h,false);h.succeed();}
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void rejectedPriceReloadCannotCommitRemovedLegacyAnchor(GameTestHelper h)throws Exception{catalogueChangeTrade(h,true);h.succeed();}
    private static void catalogueChangeTrade(GameTestHelper h,boolean hybrid)throws Exception{
        var original=CannabisCatalog.server();var registration=TradeMatchRegistry.get(CannabisTradeProvider.ID);
        var f=fixture(h,false);
        for(int slot=9;slot<=13;slot++)f.player.getInventory().setItem(slot,ItemStack.EMPTY);
        var data=hybrid?new CannabisProductData(CannabisProductData.hybridStrainId("blueberry","haze"),CannabisQuality.Grade.ELITE,0)
                :new CannabisProductData("blueberry",CannabisQuality.Grade.ELITE);
        var stack=CannabisStacks.product(InitItems.TEENTH_OF_KUSH.get(),data,2);f.player.getInventory().setItem(9,stack.copy());
        var stale=TradeQuoteService.quote(f.post,f.player,2);
        try{
            var foundation=new CannabisStrain(CannabisGenetics.DEFAULT_STRAIN,"Foundation",8,8,2,3,4,10,16,"#557755","#88AA66",0,true,"");
            var remaining=CannabisCatalog.create(List.of(foundation,original.find("haze").orElseThrow()),List.of()).getOrThrow();
            var gson=new com.google.gson.GsonBuilder().setFieldNamingPolicy(com.google.gson.FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES).create();
            var json=new com.google.gson.JsonObject();json.add("strains",gson.toJsonTree(remaining.strains()));json.add("mutations",gson.toJsonTree(remaining.mutations()));
            h.assertTrue(CannabisCatalog.reload(Map.of(ResourceLocation.parse("calemicrime:regression"),json)),"Valid catalogue removal rejected");
            com.google.gson.JsonObject prices;try(var input=CannabisTradeGameTests.class.getResourceAsStream("/data/calemicrime/cannabis_prices/prices.json")){
                prices=com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(Objects.requireNonNull(input),java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            }
            var apply=CannabisPriceReloadListener.class.getDeclaredMethod("apply",Map.class,net.minecraft.server.packs.resources.ResourceManager.class,net.minecraft.util.profiling.ProfilerFiller.class);apply.setAccessible(true);
            apply.invoke(new CannabisPriceReloadListener(),Map.of(ResourceLocation.parse("calemicrime:prices"),prices),h.getLevel().getServer().getResourceManager(),net.minecraft.util.profiling.InactiveProfiler.INSTANCE);
            h.assertValueEqual(TradeMatchRegistry.get(CannabisTradeProvider.ID),registration,"Rejected prices changed retained provider");
            h.assertFalse(TradeQuoteService.commit(stale,f.post,f.player),"Removed cultivar or anchor paid stale quote");
            h.assertValueEqual(f.wallet().getCurrency(),0L,"Stale quote paid wallet");
            h.assertValueEqual(f.bank.getCurrencyInventory().getCurrency(),10000L,"Stale quote debited bank");
            h.assertTrue(ItemStack.matches(f.player.getInventory().getItem(9),stack),"Stale quote consumed inventory");
            h.assertTrue(f.post.isEmpty(),"Stale quote changed buyer stock");
            rejects(h,()->TradeQuoteService.quote(f.post,f.player,2));
            f.player.getInventory().setItem(9,stock("haze",CannabisQuality.Grade.SELECTED,2,false));
            var survivor=TradeQuoteService.quote(f.post,f.player,2);
            h.assertValueEqual(survivor.display().price(),110L,"Surviving stock lost retained override");
            h.assertTrue(TradeQuoteService.commit(survivor,f.post,f.player),"Surviving cultivar cannot trade");
            h.assertValueEqual(f.wallet().getCurrency(),110L,"Surviving stock paid wrong amount");
            h.assertValueEqual(f.bank.getCurrencyInventory().getCurrency(),9890L,"Surviving trade bank mismatch");
        }finally{
            var gson=new com.google.gson.GsonBuilder().setFieldNamingPolicy(com.google.gson.FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES).create();
            var json=new com.google.gson.JsonObject();json.add("strains",gson.toJsonTree(original.strains()));json.add("mutations",gson.toJsonTree(original.mutations()));
            if(!CannabisCatalog.reload(Map.of(ResourceLocation.parse("calemicrime:regression"),json)))throw new AssertionError("Cannot restore catalogue");
            TradeMatchRegistry.reload(CannabisTradeProvider.ID,()->registration.provider());
        }
    }
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void priceValidationAndReloadKeepQuotesAuthoritative(GameTestHelper helper) throws Exception {
        var json=com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(java.nio.file.Path.of("../src/main/resources/data/calemicrime/cannabis_prices/prices.json"))).getAsJsonObject();
        for(String invalid:List.of("0","-1","1.5","1000000000001")) {
            var bad=json.deepCopy();bad.getAsJsonObject("defaults").add("STANDARD",com.google.gson.JsonParser.parseString(invalid));
            rejects(helper,()->CannabisPriceTable.parse(bad,CannabisCatalog.server()));
        }
        var registration=TradeMatchRegistry.get(CannabisTradeProvider.ID);
        var listener=new CannabisPriceReloadListener();
        var apply=CannabisPriceReloadListener.class.getDeclaredMethod("apply",Map.class,net.minecraft.server.packs.resources.ResourceManager.class,net.minecraft.util.profiling.ProfilerFiller.class);
        apply.setAccessible(true);
        var bad=json.deepCopy();bad.getAsJsonObject("defaults").addProperty("ELITE",0);
        apply.invoke(listener,Map.of(ResourceLocation.parse("calemicrime:prices"),bad),helper.getLevel().getServer().getResourceManager(),net.minecraft.util.profiling.InactiveProfiler.INSTANCE);
        helper.assertValueEqual(TradeMatchRegistry.get(CannabisTradeProvider.ID),registration,"Invalid reload replaced valid prices");
        var f=fixture(helper,true);var quote=TradeQuoteService.quote(f.post,f.player,4);
        try {
            apply.invoke(listener,Map.of(ResourceLocation.parse("calemicrime:prices"),json),helper.getLevel().getServer().getResourceManager(),net.minecraft.util.profiling.InactiveProfiler.INSTANCE);
            helper.assertFalse(TradeQuoteService.commit(quote,f.post,f.player),"Successful price reload did not invalidate quote");
            helper.assertValueEqual(f.wallet().getCurrency(),0L,"Reloaded quote paid stale funds");
            helper.assertValueEqual(f.player.getInventory().getItem(9).getCount(),2,"Reloaded quote consumed stale stock");
        } finally {TradeMatchRegistry.reload(CannabisTradeProvider.ID,()->registration.provider());}
        helper.succeed();
    }
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void actualProviderSellsMixedStrainsThroughOnePost(GameTestHelper helper) {
        var f=fixture(helper,false);
        helper.assertTrue(TradeMatchRegistry.get(CannabisTradeProvider.ID).provider() instanceof CannabisTradeProvider,"Actual cannabis provider not registered");
        var quote=TradeQuoteService.quote(f.post,f.player,4);
        helper.assertValueEqual(quote.display().quantity(),4,"Mixed quote quantity");
        helper.assertValueEqual(quote.display().price(),260L,"Quote ignored actual strain/grade prices");
        helper.assertTrue(quote.display().label().contains("blueberry") && quote.display().label().contains("haze"),"Client-facing quote omitted actual variants");
        helper.assertTrue(TradeQuoteService.commit(quote,f.post,f.player),"Actual mixed transaction failed");
        helper.assertFalse(TradeQuoteService.commit(quote,f.post,f.player),"Quote duplicated payment");
        helper.assertValueEqual(f.wallet().getCurrency(),260L,"Wallet payment mismatch");
        helper.assertValueEqual(f.bank.getCurrencyInventory().getCurrency(),9740L,"Finite bank debit mismatch");
        helper.assertValueEqual(InventoryHelper.countItems(f.post,stock("blueberry",CannabisQuality.Grade.ELITE,1,false)),2,"Stock lost blueberry components");
        helper.assertValueEqual(InventoryHelper.countItems(f.post,stock("haze",CannabisQuality.Grade.SELECTED,1,false)),2,"Stock lost haze components");
        helper.assertTrue(ItemStack.matches(f.player.getInventory().getItem(10),stock("haze",CannabisQuality.Grade.SELECTED,1,false)),"Partial stack consumption incorrect");
        var restored=new TradingPostBlockEntity(f.post.getBlockPos(),f.post.getBlockState());
        restored.loadWithComponents(f.post.saveWithFullMetadata(helper.getLevel().registryAccess()),helper.getLevel().registryAccess());
        helper.assertValueEqual(InventoryHelper.countItems(restored,stock("blueberry",CannabisQuality.Grade.ELITE,1,false)),2,"Restart lost stock identity");
        helper.succeed();
    }
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void serverBuyerPartialSalesRejectUnknownStockAndDiscountLeaves(GameTestHelper helper) {
        var f=fixture(helper,true);
        rejects(helper,()->TradeQuoteService.quote(f.post,f.player,10));
        f.post.setMatchBinding(new TradeMatchBinding(CannabisTradeProvider.ID,TradeMatchBinding.PartialPolicy.ALLOW_PARTIAL,new CompoundTag()));
        var quote=TradeQuoteService.quote(f.post,f.player,10);
        helper.assertValueEqual(quote.display().quantity(),8,"Partial sale counted unknown identities");
        helper.assertValueEqual(quote.display().price(),535L,"Leaf provenance or mixed grade price lost");
        helper.assertTrue(TradeQuoteService.commit(quote,f.post,f.player),"Server buyer failed partial sale");
        helper.assertValueEqual(f.wallet().getCurrency(),535L,"Partial sale payment incorrect");
        helper.assertValueEqual(f.player.getInventory().getItem(13).getCount(),1,"Rejected strain consumed");
        helper.assertValueEqual(f.bank.getCurrencyInventory().getCurrency(),10000L,"Admin buyer debited bank");
        helper.assertTrue(f.post.isEmpty(),"Admin buyer stored discarded stock");
        helper.succeed();
    }
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void capacityFundingAndChangedComponentsDoNotLoseAnything(GameTestHelper helper) {
        var f=fixture(helper,false);
        f.bank.getCurrencyInventory().setCurrency(1);rejects(helper,()->TradeQuoteService.quote(f.post,f.player,4));
        f.bank.getCurrencyInventory().setCurrency(10000);f.wallet().setCurrency(f.wallet().getCurrencyCapacity());
        rejects(helper,()->TradeQuoteService.quote(f.post,f.player,4));f.wallet().setCurrency(0);
        for(int slot=0;slot<f.post.getContainerSize();slot++)f.post.setItem(slot,new ItemStack(Items.STONE,64));
        rejects(helper,()->TradeQuoteService.quote(f.post,f.player,4));
        for(int slot=0;slot<f.post.getContainerSize();slot++)f.post.setItem(slot,ItemStack.EMPTY);
        var quote=TradeQuoteService.quote(f.post,f.player,4);
        f.player.getInventory().setItem(9,stock("blueberry",CannabisQuality.Grade.STANDARD,2,false));
        helper.assertFalse(TradeQuoteService.commit(quote,f.post,f.player),"Stale grade quote committed");
        helper.assertValueEqual(f.wallet().getCurrency(),0L,"Rejected sale changed wallet");
        helper.assertValueEqual(f.bank.getCurrencyInventory().getCurrency(),10000L,"Rejected sale changed bank");
        helper.assertValueEqual(f.player.getInventory().getItem(9).getCount(),2,"Rejected sale lost stock");
        helper.succeed();
    }
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void ordinaryCannabisPostsKeepExactComponentAndFixedPriceRules(GameTestHelper helper) {
        var f=fixture(helper,true);f.post.setMatchBinding(null);
        f.post.setTradeStack(stock("haze",CannabisQuality.Grade.SELECTED,1,false));f.post.setTradePrice(7);
        TradeHelper.handleTrade(f.post,999,2,helper.getLevel(),f.player);
        helper.assertValueEqual(f.wallet().getCurrency(),14L,"Ordinary post used cannabis price table or client price");
        helper.assertValueEqual(f.player.getInventory().getItem(9).getCount(),2,"Ordinary post consumed different components");
        helper.assertValueEqual(f.player.getInventory().getItem(10).getCount(),1,"Ordinary sale quantity wrong");
        helper.succeed();
    }
}

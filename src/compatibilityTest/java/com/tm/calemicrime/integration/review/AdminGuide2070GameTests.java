package com.tm.calemicrime.integration.review;

import com.google.gson.*;
import com.mojang.authlib.GameProfile;
import com.tm.calemicrime.cannabis.*;
import com.tm.calemicrime.cannabis.knowledge.*;
import com.tm.calemicrime.init.*;
import com.tm.calemicrime.packet.*;
import io.netty.buffer.Unpooled;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.*;
import net.minecraft.network.protocol.*;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.server.network.*;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.*;
import java.util.*;

@GameTestHolder("calemicrime")
@PrefixGameTestTemplate(false)
public final class AdminGuide2070GameTests {
    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void adminItemOpensAllCurrentReferencesWithoutPersonalProgressOrStats(GameTestHelper h) {
        var player=new Reader(h,2);var ledger=CannabisKnowledge.get(player.server);ledger.cultivate(player.getUUID(),"blueberry");InitCannabisStats.sync(player,ledger.view(player.getUUID(),CannabisCatalog.server()));
        var before=ledger.save(new CompoundTag(),h.getLevel().registryAccess());int stat=player.getStats().getValue(Stats.CUSTOM.get(InitCannabisStats.STRAINS_DISCOVERED.get()));
        var guide=new ItemStack(InitItems.ADMIN_CANNABIS_FIELD_GUIDE.get());player.setItemInHand(InteractionHand.MAIN_HAND,guide);player.sent.clear();
        var result=guide.use(h.getLevel(),player,InteractionHand.MAIN_HAND);
        h.assertTrue(result.getResult().consumesAction(),"Operator item use did not open guide");
        var packets=player.payloads(PacketCannabisAdminGuide.class);h.assertValueEqual(packets.size(),1,"Admin item did not send exactly one separate reference snapshot");
        assertComplete(h,packets.getFirst());h.assertTrue(player.payloads(PacketCannabisKnowledge.class).isEmpty(),"Admin item sent personal unlock sync");
        h.assertValueEqual(ledger.save(new CompoundTag(),h.getLevel().registryAccess()),before,"Admin use mutated personal saved knowledge");
        h.assertValueEqual(player.getStats().getValue(Stats.CUSTOM.get(InitCannabisStats.STRAINS_DISCOVERED.get())),stat,"Admin use granted quest statistic");
        h.assertValueEqual(guide.getCount(),1,"Guide was consumed");h.assertTrue(guide.getComponentsPatch().isEmpty(),"Guide stored reader knowledge");h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void adminItemDeniesUnprivilegedReadersAndRechecksRevokedPermission(GameTestHelper h) {
        var player=new Reader(h,0);var ledger=CannabisKnowledge.get(player.server);var before=ledger.save(new CompoundTag(),h.getLevel().registryAccess());
        var guide=new ItemStack(InitItems.ADMIN_CANNABIS_FIELD_GUIDE.get());
        for(int level:new int[]{0,1})for(var hand:InteractionHand.values()){
            player.permission=level;player.setItemInHand(hand,guide);player.sent.clear();
            h.assertFalse(guide.use(h.getLevel(),player,hand).getResult().consumesAction(),"Unauthorized reader opened guide at level "+level);
            h.assertTrue(player.payloads(PacketCannabisAdminGuide.class).isEmpty(),"Denied reader received unlocked data");
        }
        player.permission=2;player.sent.clear();h.assertTrue(CannabisAdminGuide.open(player),"Level 2 operator was rejected");
        player.permission=0;player.sent.clear();h.assertFalse(CannabisAdminGuide.open(player),"Revoked permission was cached");
        h.assertTrue(player.payloads(PacketCannabisAdminGuide.class).isEmpty(),"Revoked operator received another snapshot");
        var recipient=new Reader(h,0);recipient.setItemInHand(InteractionHand.MAIN_HAND,guide);
        h.assertFalse(guide.use(h.getLevel(),recipient,InteractionHand.MAIN_HAND).getResult().consumesAction(),"Transferring item transferred permission");
        h.assertValueEqual(ledger.save(new CompoundTag(),h.getLevel().registryAccess()),before,"Denied/transferred use changed personal records");h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void adminGuideCommandIsOperatorOnlyAndOrdinaryGuideRemainsPersonal(GameTestHelper h)throws Exception {
        var player=new Reader(h,0);var dispatcher=player.server.getCommands().getDispatcher();boolean rejected=false;
        try{dispatcher.execute("cannabis give_admin_guide",player.createCommandSourceStack());}catch(com.mojang.brigadier.exceptions.CommandSyntaxException expected){rejected=true;}
        h.assertTrue(rejected,"Ordinary player used admin guide command");
        player.permission=2;h.assertValueEqual(dispatcher.execute("cannabis give_admin_guide",player.createCommandSourceStack()),1,"Admin give command failed");
        h.assertTrue(player.getInventory().items.stream().anyMatch(s->s.is(InitItems.ADMIN_CANNABIS_FIELD_GUIDE.get())),"Command did not give distinct admin item");
        var ledger=CannabisKnowledge.get(player.server);ledger.acquire(player.getUUID(),"blueberry");CannabisAdminGuide.open(player);player.sent.clear();
        var ordinary=new ItemStack(InitItems.CANNABIS_FIELD_GUIDE.get());player.setItemInHand(InteractionHand.MAIN_HAND,ordinary);ordinary.use(h.getLevel(),player,InteractionHand.MAIN_HAND);
        var personal=player.payloads(PacketCannabisKnowledge.class);h.assertValueEqual(personal.size(),1,"Normal guide did not send personal snapshot");
        h.assertValueEqual(personal.getFirst().view().acquired(),Set.of("blueberry"),"Admin reference contaminated normal guide");
        h.assertTrue(personal.getFirst().view().cultivated().isEmpty()&&personal.getFirst().view().routes().isEmpty(),"Normal guide gained cultivation/routes");h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void automatedReadersCannotOpenAdminGuide(GameTestHelper h) {
        var fake=FakePlayerFactory.get(h.getLevel(),new GameProfile(UUID.randomUUID(),"AdminGuideFake"));
        h.assertTrue(CannabisAdminGuide.snapshot(fake).isEmpty(),"Automation received operator reference");h.succeed();
    }

    @GameTest(templateNamespace="minecraft",template="bastion/mobs/empty")
    public static void adminSnapshotReflectsReloadsAndRoundTripsAtCatalogueCapacity(GameTestHelper h) {
        var original=CannabisCatalog.server();var player=new Reader(h,4);var before=CannabisAdminGuide.snapshot(player).orElseThrow();
        try {
            var strains=new ArrayList<CannabisStrain>();var routes=new ArrayList<CannabisMutation>();strains.add(strain(CannabisGenetics.DEFAULT_STRAIN,true));strains.add(strain("admin_anchor",true));String previous=CannabisGenetics.DEFAULT_STRAIN;
            for(int i=2;i<CannabisCatalog.MAX_STRAINS;i++){String id="admin_reference_"+i;strains.add(strain(id,false));routes.add(new CannabisMutation(previous,"admin_anchor",id,.25F,""));previous=id;}
            install(CannabisCatalog.create(strains,routes).getOrThrow());var packet=CannabisAdminGuide.snapshot(player).orElseThrow();assertComplete(h,packet);
            h.assertValueEqual(packet.view().acquired().size(),CannabisCatalog.MAX_STRAINS,"Admin reference truncated catalogue");
            h.assertFalse(packet.fingerprint().equals(before.fingerprint()),"Reopening reused stale reference snapshot");
            var buffer=new FriendlyByteBuf(Unpooled.buffer());try{packet.toBytes(buffer);h.assertValueEqual(new PacketCannabisAdminGuide(buffer),packet,"Admin snapshot wire lost current data");}finally{buffer.release();}
        }finally{install(original);}
        h.succeed();
    }

    private static void assertComplete(GameTestHelper h,PacketCannabisAdminGuide packet){
        var catalog=CannabisCatalog.server();var ids=new HashSet<String>();catalog.strains().forEach(s->ids.add(s.id()));
        h.assertValueEqual(packet.view().acquired(),ids,"Admin view missed cultivar");h.assertValueEqual(packet.view().cultivated(),ids,"Admin view missed canonical traits");
        h.assertValueEqual(packet.view().routes().size(),catalog.mutations().size(),"Admin view missed route");
        for(var route:catalog.mutations())h.assertValueEqual(packet.view().routes().get(CannabisAttempt.routeKey(route.parentA(),route.parentB(),route.result())),route.chance(),"Admin chance differs from active recipe");
        h.assertTrue(packet.view().journal().isEmpty()&&packet.view().bookmarks().isEmpty()&&packet.view().comparison().isEmpty(),"Admin reference invented personal history/preferences");
    }
    private static final class Reader extends ServerPlayer {
        int permission;final List<Packet<?>> sent=new ArrayList<>();
        Reader(GameTestHelper h,int permission){
            super(h.getLevel().getServer(),h.getLevel(),new GameProfile(UUID.randomUUID(),"AdminGuideTest"),ClientInformation.createDefault());this.permission=permission;
            connection=new ServerGamePacketListenerImpl(server,new Connection(PacketFlow.SERVERBOUND),this,CommonListenerCookie.createInitial(getGameProfile(),false)){
                @Override public void send(Packet<?> packet){sent.add(packet);}
            };
        }
        @Override public CommandSourceStack createCommandSourceStack(){return super.createCommandSourceStack().withPermission(permission);}
        <T> List<T> payloads(Class<T> type){return sent.stream().filter(p->p instanceof ClientboundCustomPayloadPacket).map(p->((ClientboundCustomPayloadPacket)p).payload()).filter(type::isInstance).map(type::cast).toList();}
    }
    private static CannabisStrain strain(String id,boolean foundation){return new CannabisStrain(id,id,8,8,2,3,4,10,16,"#557755","#88AA66",0,foundation,"");}
    private static void install(CannabisCatalog catalog){var gson=new GsonBuilder().setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES).create();var json=new JsonObject();json.add("strains",gson.toJsonTree(catalog.strains()));json.add("mutations",gson.toJsonTree(catalog.mutations()));if(!CannabisCatalog.reload(Map.of(ResourceLocation.parse("calemicrime:admin_reference_test"),json)))throw new AssertionError("Fixture catalogue rejected");}
}

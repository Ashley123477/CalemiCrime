package com.tm.calemicrime.integration.review;

import com.google.gson.*;
import com.tm.calemicrime.cannabis.*;
import com.tm.calemicrime.cannabis.knowledge.*;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import java.nio.file.*;
import java.util.*;

/** Fresh-JVM persistence acceptance, enabled only for the reserved disposable server. */
@EventBusSubscriber(modid="calemicrime")
public final class KnowledgeRestart2068 {
    private static final UUID OWNER=UUID.fromString("20680000-0000-4000-8000-000000000001");
    @SubscribeEvent public static void started(ServerStartedEvent event)throws Exception{
        if(!Boolean.getBoolean("calemicrime.knowledgeRestart2068"))return;
        var server=event.getServer();var folder=Path.of(System.getProperty("calemicrime.knowledgeRestartEvidence"));
        String phase=System.getProperty("calemicrime.knowledgeRestartPhase");
        try{
            var k=CannabisKnowledge.get(server);var original=CannabisCatalog.server();
            if(phase.equals("seed")){
                try{
                    for(int batch=0;batch<5;batch++){
                        var strains=new ArrayList<CannabisStrain>();strains.add(foundation(CannabisGenetics.DEFAULT_STRAIN));
                        for(int i=0;i<191;i++)strains.add(foundation("persist_"+batch+"_"+i));
                        install(CannabisCatalog.create(strains,List.of()).getOrThrow());
                        for(var strain:strains)k.cultivate(OWNER,strain.id());
                    }
                }finally{install(original);}
                k.grantRoute(OWNER,original.findMutation(CannabisGenetics.pure("blueberry"),CannabisGenetics.pure("haze")).orElseThrow());
                k.cultivate(OWNER,"blueberry");k.bookmark(OWNER,"blueberry");k.compare(OWNER,"blueberry");
                var spent=k.newAttempt("blueberry","haze","",0,OWNER);k.complete(OWNER,"blueberry",spent);
                var legacy=new CannabisAttempt(UUID.randomUUID(),"blueberry","haze","",0);k.complete(OWNER,"blueberry",legacy);
                var pending=k.newAttempt("blueberry","haze","",0,OWNER);
                var receipts=new CompoundTag();receipts.put("spent",spent.save());receipts.put("legacy",legacy.save());receipts.put("pending",pending.save());
                Files.writeString(folder.resolve("receipts.snbt"),receipts.toString());
            }else{
                var expected=TagParser.parseTag(Files.readString(folder.resolve("expected.snbt")));
                require(k.save(new CompoundTag(),server.registryAccess()).equals(expected),"Fresh JVM changed historical knowledge, scope, preferences or receipts");
                var receipts=TagParser.parseTag(Files.readString(folder.resolve("receipts.snbt")));
                require(!k.complete(OWNER,"blueberry",CannabisAttempt.load(receipts.getCompound("spent"))),"Spent receipt resurrected");
                require(!k.complete(OWNER,"blueberry",CannabisAttempt.load(receipts.getCompound("legacy"))),"Legacy duplicate protection lost");
                var pending=CannabisAttempt.load(receipts.getCompound("pending"));
                if(phase.equals("complete"))require(k.complete(OWNER,"blueberry",pending),"Pending receipt lost across restart");
                require(!k.complete(OWNER,"blueberry",pending),"Pending receipt credited twice");
                var view=k.view(OWNER,original);
                require(view.cultivated().contains("blueberry")&&view.bookmarks().contains("blueberry")&&view.comparison().contains("blueberry")&&!view.routes().isEmpty(),"Current field-guide progress lost");
            }
            var saved=k.save(new CompoundTag(),server.registryAccess());var record=saved.getList("players",Tag.TAG_COMPOUND).getCompound(0);
            require(record.getList("acquired",Tag.TAG_STRING).size()>956&&record.getList("cultivated",Tag.TAG_STRING).size()>956,"Large historical record lost");
            Files.writeString(folder.resolve("expected.snbt"),saved.toString());
            server.saveEverything(true,true,true);
            Files.writeString(folder.resolve("restart-"+phase+"-passed.txt"),"Fresh JVM "+phase+": "+record.getList("acquired",Tag.TAG_STRING).size()+" acquired, "+record.getList("cultivated",Tag.TAG_STRING).size()+" cultivated; exact saved ledger and receipt checks passed.\n");
        }catch(Throwable failure){Files.writeString(folder.resolve("restart-"+phase+"-failed.txt"),failure.toString());throw failure;}
        finally{server.halt(false);}
    }
    private static void require(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    private static CannabisStrain foundation(String id){return new CannabisStrain(id,id,8,8,2,3,4,10,16,"#557755","#88AA66",0,true,"");}
    private static void install(CannabisCatalog catalog){var gson=new GsonBuilder().setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES).create();var json=new JsonObject();json.add("strains",gson.toJsonTree(catalog.strains()));json.add("mutations",gson.toJsonTree(catalog.mutations()));if(!CannabisCatalog.reload(Map.of(ResourceLocation.fromNamespaceAndPath("calemicrime","restart2068"),json)))throw new AssertionError("Valid restart catalogue rejected");}
}

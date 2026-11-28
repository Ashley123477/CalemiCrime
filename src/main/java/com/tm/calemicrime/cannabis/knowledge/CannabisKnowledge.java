package com.tm.calemicrime.cannabis.knowledge;

import com.tm.calemicrime.cannabis.*;
import com.tm.calemicrime.main.CCConfig;
import com.tm.calemicrime.packet.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import java.util.*;

/** World/server-scoped UUID ledger. Books are only readers and carry no knowledge. */
public final class CannabisKnowledge extends SavedData {
    private UUID scope=UUID.randomUUID();
    private final Map<UUID,Record> players=new HashMap<>();
    public static CannabisKnowledge get(MinecraftServer server){return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(CannabisKnowledge::new,CannabisKnowledge::load),"calemicrime_cannabis_knowledge");}
    public static final class Record {
        final Set<String> acquired=new LinkedHashSet<>(),cultivated=new LinkedHashSet<>(),bookmarks=new LinkedHashSet<>();
        final Map<String,Float> routes=new LinkedHashMap<>();
        final List<CannabisAttempt> journal=new ArrayList<>();
        final List<String> comparison=new ArrayList<>(),notifications=new ArrayList<>();
        final Set<UUID> legacyCompleted=new HashSet<>();
        // Legacy UUID tombstones cannot be expired safely. New attempts grow only the
        // outstanding set; absent issued tickets are permanently spent without tombstones.
        long issued;
        // Completed successful pairs, independent of catalogue visibility and the bounded journal.
        int successfulBreedings;
        final Set<Long> pending=new HashSet<>();
        long revision;
        private CannabisKnowledgeView view(CannabisCatalog catalog){
            Set<String> known=new LinkedHashSet<>(),grown=new LinkedHashSet<>(),marks=new LinkedHashSet<>();
            acquired.stream().filter(id->catalog.find(id).isPresent()).limit(CannabisCatalog.MAX_STRAINS).forEach(known::add);
            cultivated.stream().filter(known::contains).forEach(grown::add);bookmarks.stream().filter(known::contains).forEach(marks::add);
            var learned=new LinkedHashMap<String,Float>();catalog.mutations().forEach(m->{String k=CannabisAttempt.routeKey(m.parentA(),m.parentB(),m.result());if(routes.containsKey(k))learned.put(k,routes.get(k));});
            var visible=journal.stream().map(a->new CannabisAttempt(a.id(),a.parentA(),a.parentB(),a.result(),a.chance())).toList();
            return new CannabisKnowledgeView(known,grown,learned,visible,marks,comparison.stream().filter(known::contains).toList());
        }
    }
    private Record record(UUID id){return players.computeIfAbsent(id,key->new Record());}
    public CannabisKnowledgeView view(UUID id,CannabisCatalog catalog){return record(id).view(catalog);}
    public UUID scope(){return scope;}
    public int successfulBreedings(UUID owner){return record(owner).successfulBreedings;}
    public boolean acquired(UUID id,String strain){return record(id).acquired.contains(strain);}
    public boolean cultivated(UUID id,String strain){return record(id).cultivated.contains(strain);}
    public boolean knows(UUID id,String a,String b,String result){return record(id).routes.containsKey(CannabisAttempt.routeKey(a,b,result));}
    public CannabisAttempt newAttempt(String a,String b,String result,float chance,UUID... owners){
        var template=new CannabisAttempt(UUID.randomUUID(),a,b,result,chance); // Validate before reserving any tickets.
        var growers=Arrays.stream(owners).filter(Objects::nonNull).distinct().toList();
        if(growers.size()>2)throw new IllegalArgumentException("A pair has at most two growers");
        if(growers.stream().anyMatch(owner->players.containsKey(owner)&&players.get(owner).issued==Long.MAX_VALUE))throw new IllegalStateException("Attempt receipt sequence exhausted");
        var tickets=new ArrayList<CannabisAttempt.OwnerTicket>();
        growers.forEach(owner->{
            var r=record(owner);long sequence=Math.incrementExact(r.issued);r.issued=sequence;r.pending.add(sequence);
            tickets.add(new CannabisAttempt.OwnerTicket(owner,sequence));
        });
        setDirty();return new CannabisAttempt(template.id(),a,b,result,chance,Optional.of(scope),tickets);
    }
    private boolean consume(Record r,UUID owner,CannabisAttempt attempt){
        if(attempt.receiptScope().isEmpty())return r.legacyCompleted.add(attempt.id());
        if(!attempt.receiptScope().get().equals(scope))return false;
        return attempt.tickets().stream().filter(t->t.owner().equals(owner)&&t.sequence()<=r.issued)
            .findFirst().map(t->r.pending.remove(t.sequence())).orElse(false);
    }
    public boolean acquire(UUID owner,String strain){
        if(CannabisCatalog.server().find(strain).isEmpty())return false;
        var r=record(owner);if(!r.acquired.add(strain))return false;notify(r,"Seed discovered: "+name(strain));changed(r);return true;
    }
    public boolean cultivate(UUID owner,String strain){
        if(CannabisCatalog.server().find(strain).isEmpty())return false;
        acquire(owner,strain);var r=record(owner);if(!r.cultivated.add(strain))return false;
        notify(r,"Cultivated: "+name(strain)+" — reference unlocked");changed(r);return true;
    }
    /** Credit only a completed, server-generated cycle; pair UUID deduplicates both siblings. */
    public boolean complete(UUID owner,String parentStrain,CannabisAttempt attempt){
        boolean changed=cultivate(owner,parentStrain);var r=record(owner);
        if(attempt==null || !consume(r,owner,attempt))return changed;
        r.journal.add(attempt);while(r.journal.size()>CannabisKnowledgeView.MAX_JOURNAL)r.journal.removeFirst();
        if(attempt.successful()){
            if(r.successfulBreedings<Integer.MAX_VALUE)r.successfulBreedings++;
            // The receipt commits the actual roll, even if a reload has removed its recipe
            // or result. Retain history now; Record.view filters current visibility.
            boolean discovered=r.acquired.add(attempt.result());
            if(discovered&&CannabisCatalog.server().find(attempt.result()).isPresent())notify(r,"Seed discovered: "+name(attempt.result()));
            boolean learned=r.routes.putIfAbsent(attempt.routeKey(),attempt.chance())==null;
            var matching=CannabisCatalog.server().mutations().stream().anyMatch(m->m.parentA().equals(attempt.parentA())&&m.parentB().equals(attempt.parentB())&&m.result().equals(attempt.result())
                || m.parentA().equals(attempt.parentB())&&m.parentB().equals(attempt.parentA())&&m.result().equals(attempt.result()));
            if(learned&&matching)notify(r,"Breeding discovery: "+name(attempt.parentA())+" × "+name(attempt.parentB())+" → "+name(attempt.result()));
        }
        changed(r);return true;
    }
    public boolean bookmark(UUID owner,String id){
        var r=record(owner);
        if(r.bookmarks.remove(id)){changed(r);return true;}
        var catalog=CannabisCatalog.server();
        if(!r.acquired.contains(id)||catalog.find(id).isEmpty())return false;
        // Preserve hidden preferences until the player chooses a replacement. They must
        // never prevent a current cultivar from occupying an available visible slot.
        r.bookmarks.removeIf(saved->catalog.find(saved).isEmpty());
        if(r.bookmarks.size()>=CannabisKnowledgeView.MAX_BOOKMARKS)return false;
        r.bookmarks.add(id);changed(r);return true;
    }
    public boolean compare(UUID owner,String id){
        var r=record(owner);
        if(r.comparison.remove(id)){changed(r);return true;}
        var catalog=CannabisCatalog.server();
        if(!r.acquired.contains(id)||catalog.find(id).isEmpty())return false;
        r.comparison.removeIf(saved->catalog.find(saved).isEmpty());
        if(r.comparison.size()>=CannabisKnowledgeView.MAX_COMPARISON)return false;
        r.comparison.add(id);changed(r);return true;
    }
    public void reset(UUID owner){var prior=record(owner);var replacement=new Record();replacement.revision=prior.revision+1;
        replacement.issued=prior.issued;replacement.pending.addAll(prior.pending);replacement.legacyCompleted.addAll(prior.legacyCompleted);
        players.put(owner,replacement);setDirty();}
    public void grantRoute(UUID owner,CannabisMutation route){acquire(owner,route.parentA());acquire(owner,route.parentB());acquire(owner,route.result());var r=record(owner);r.routes.put(CannabisAttempt.routeKey(route.parentA(),route.parentB(),route.result()),route.chance());changed(r);}
    private void changed(Record r){r.revision++;setDirty();}
    private static String name(String id){return CannabisCatalog.server().find(id).map(CannabisStrain::displayName).orElse("Unavailable cultivar");}
    private static void notify(Record r,String message){r.notifications.add(message);while(r.notifications.size()>12)r.notifications.removeFirst();}
    public void sync(ServerPlayer player,boolean open){
        var r=record(player.getUUID());var view=r.view(CannabisCatalog.server());
        com.tm.calemicrime.init.InitCannabisStats.sync(player,view);
        CCPacketHandler.INSTANCE.sendTo(new PacketCannabisKnowledge(scope,player.getUUID(),r.revision,CannabisCatalog.server().fingerprint(),
                CCConfig.cannabis.growthStepSeconds.get(),view,open),player,null);
        if(!r.notifications.isEmpty()){for(String message:r.notifications)player.sendSystemMessage(Component.literal(message));r.notifications.clear();setDirty();}
    }
    public void syncOnline(MinecraftServer server,UUID owner){var p=server.getPlayerList().getPlayer(owner);if(p!=null)sync(p,false);}
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider registries){
        tag.putUUID("scope",scope);var entries=new ListTag();players.forEach((id,r)->{
            var p=new CompoundTag();p.putUUID("id",id);p.putLong("revision",r.revision);
            // Saved history retains removed IDs; filtered views hide them until they return.
            p.put("acquired",CannabisKnowledgeView.strings(r.acquired));p.put("cultivated",CannabisKnowledgeView.strings(r.cultivated));
            p.put("bookmarks",CannabisKnowledgeView.strings(r.bookmarks));p.put("comparison",CannabisKnowledgeView.strings(r.comparison));
            var routes=new ListTag();r.routes.forEach((k,c)->{var v=new CompoundTag();v.putString("key",k);v.putFloat("chance",c);routes.add(v);});p.put("routes",routes);
            var journal=new ListTag();r.journal.forEach(a->journal.add(a.save()));p.put("journal",journal);
            var completed=new ListTag();r.legacyCompleted.forEach(uuid->completed.add(StringTag.valueOf(uuid.toString())));p.put("completed",completed);
            p.putLong("issued",r.issued);p.putLongArray("pending",r.pending.stream().mapToLong(Long::longValue).sorted().toArray());
            p.putInt("successfulBreedings",r.successfulBreedings);
            p.put("notifications",CannabisKnowledgeView.strings(r.notifications));entries.add(p);
        });tag.put("players",entries);return tag;
    }
    public static CannabisKnowledge load(CompoundTag tag,HolderLookup.Provider registries){
        var data=new CannabisKnowledge();if(tag.hasUUID("scope"))data.scope=tag.getUUID("scope");
        for(var value:tag.getList("players",Tag.TAG_COMPOUND)){
            var p=(CompoundTag)value;if(!p.hasUUID("id"))continue;var r=new Record();r.revision=Math.max(0,p.getLong("revision"));
            try{
                r.acquired.addAll(readHistoricalIds(p,"acquired"));
                r.cultivated.addAll(readHistoricalIds(p,"cultivated"));
                r.bookmarks.addAll(CannabisKnowledgeView.readStrings(p,"bookmarks",CannabisKnowledgeView.MAX_BOOKMARKS));
                r.comparison.addAll(CannabisKnowledgeView.readStrings(p,"comparison",CannabisKnowledgeView.MAX_COMPARISON));
                for(var t:p.getList("routes",Tag.TAG_COMPOUND)){var route=(CompoundTag)t;String k=route.getString("key");float c=route.getFloat("chance");if(k.length()<=390&&Float.isFinite(c)&&c>=0&&c<=1)r.routes.put(k,c);}
                for(var t:p.getList("journal",Tag.TAG_COMPOUND)){var a=CannabisAttempt.load((CompoundTag)t);if(a!=null)r.journal.add(a);if(r.journal.size()>=CannabisKnowledgeView.MAX_JOURNAL)break;}
                // Repair discoveries lost by older versions during catalogue changes.
                // Only completed journal entries are evidence; pending tickets grant nothing.
                // Older saves can prove only the successes still in their completed journal.
                // Grants and acquired seeds are not evidence of a completed breeding cycle.
                int retainedSuccesses=(int)r.journal.stream().filter(CannabisAttempt::successful).map(CannabisAttempt::id).distinct().count();
                int savedSuccesses=Math.max(0,p.getInt("successfulBreedings"));
                r.successfulBreedings=Math.max(savedSuccesses,retainedSuccesses);
                boolean repaired=!p.contains("successfulBreedings",Tag.TAG_INT)||r.successfulBreedings!=savedSuccesses;
                for(var attempt:r.journal)if(attempt.successful()){
                    repaired|=r.acquired.add(attempt.result());
                    repaired|=r.routes.putIfAbsent(attempt.routeKey(),attempt.chance())==null;
                }
                if(repaired){r.revision++;data.setDirty();}
                for(var t:p.getList("completed",Tag.TAG_STRING)){try{r.legacyCompleted.add(UUID.fromString(t.getAsString()));}catch(IllegalArgumentException ignored){}}
                r.issued=Math.max(0,p.getLong("issued"));
                for(long sequence:p.getLongArray("pending"))if(sequence>0&&sequence<=r.issued)r.pending.add(sequence);
                for(var t:p.getList("notifications",Tag.TAG_STRING)){if(r.notifications.size()<12 && t.getAsString().length()<=512)r.notifications.add(t.getAsString());}
                data.players.put(p.getUUID("id"),r);
            }catch(IllegalArgumentException malformed){com.mojang.logging.LogUtils.getLogger().warn("Skipped malformed cannabis knowledge record {}",p.getUUID("id"));}
        }return data;
    }

    /** Server-owned history can outlive many bounded catalogues. Wire snapshots remain
     * bounded by the active catalogue; malformed individual IDs cannot erase the record. */
    private static Set<String> readHistoricalIds(CompoundTag tag,String key){
        var result=new LinkedHashSet<String>();
        for(var value:tag.getList(key,Tag.TAG_STRING)){
            String id=value.getAsString();
            if(CannabisAttempt.validId(id))result.add(id);
        }
        return result;
    }
}

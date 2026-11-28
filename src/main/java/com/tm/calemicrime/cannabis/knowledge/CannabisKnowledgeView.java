package com.tm.calemicrime.cannabis.knowledge;

import com.tm.calemicrime.cannabis.*;
import net.minecraft.nbt.*;
import java.util.*;

/** Bounded reader-only snapshot. It deliberately contains no other player's progress. */
public record CannabisKnowledgeView(Set<String> acquired,Set<String> cultivated,Map<String,Float> routes,
        List<CannabisAttempt> journal,Set<String> bookmarks,List<String> comparison) {
    public static final int MAX_JOURNAL=64,MAX_BOOKMARKS=16,MAX_COMPARISON=3;
    public static final CannabisKnowledgeView EMPTY=new CannabisKnowledgeView(Set.of(),Set.of(),Map.of(),List.of(),Set.of(),List.of());
    public CannabisKnowledgeView {
        acquired=Set.copyOf(acquired);cultivated=Set.copyOf(cultivated);routes=Map.copyOf(routes);
        journal=List.copyOf(journal);bookmarks=Set.copyOf(bookmarks);comparison=List.copyOf(comparison);
        if(acquired.size()>CannabisCatalog.MAX_STRAINS || cultivated.size()>CannabisCatalog.MAX_STRAINS
                || routes.size()>CannabisCatalog.MAX_MUTATIONS || journal.size()>MAX_JOURNAL
                || bookmarks.size()>MAX_BOOKMARKS || comparison.size()>MAX_COMPARISON)throw new IllegalArgumentException("Knowledge snapshot exceeds bounds");
    }
    public boolean knows(CannabisMutation route){return routes.containsKey(CannabisAttempt.routeKey(route.parentA(),route.parentB(),route.result()));}
    public CompoundTag save(){
        var tag=new CompoundTag();tag.put("acquired",strings(acquired));tag.put("cultivated",strings(cultivated));
        tag.put("bookmarks",strings(bookmarks));tag.put("comparison",strings(comparison));
        var learned=new ListTag();routes.forEach((key,chance)->{var r=new CompoundTag();r.putString("key",key);r.putFloat("chance",chance);learned.add(r);});tag.put("routes",learned);
        var attempts=new ListTag();journal.forEach(a->attempts.add(a.save()));tag.put("journal",attempts);return tag;
    }
    public static CannabisKnowledgeView load(CompoundTag tag){
        var routes=new LinkedHashMap<String,Float>();var list=tag.getList("routes",Tag.TAG_COMPOUND);
        if(list.size()>CannabisCatalog.MAX_MUTATIONS)throw new IllegalArgumentException("Too many learned routes");
        for(var t:list){var r=(CompoundTag)t;String k=r.getString("key");float c=r.getFloat("chance");if(k.length()>390 || !Float.isFinite(c)||c<0||c>1)throw new IllegalArgumentException("Invalid route");routes.put(k,c);}
        var journal=new ArrayList<CannabisAttempt>();var attempts=tag.getList("journal",Tag.TAG_COMPOUND);
        if(attempts.size()>MAX_JOURNAL)throw new IllegalArgumentException("Too many journal records");
        for(var t:attempts){var a=CannabisAttempt.load((CompoundTag)t);if(a==null)throw new IllegalArgumentException("Invalid journal entry");journal.add(a);}
        return new CannabisKnowledgeView(readStrings(tag,"acquired",CannabisCatalog.MAX_STRAINS),readStrings(tag,"cultivated",CannabisCatalog.MAX_STRAINS),routes,journal,
                readStrings(tag,"bookmarks",MAX_BOOKMARKS),new ArrayList<>(readStrings(tag,"comparison",MAX_COMPARISON)));
    }
    public static ListTag strings(Collection<String> values){var list=new ListTag();values.forEach(v->list.add(StringTag.valueOf(v)));return list;}
    public static Set<String> readStrings(CompoundTag tag,String key,int limit){
        var values=tag.getList(key,Tag.TAG_STRING);if(values.size()>limit)throw new IllegalArgumentException("Too many "+key);
        var result=new LinkedHashSet<String>();for(var value:values){String id=value.getAsString();if(!CannabisAttempt.validId(id))throw new IllegalArgumentException("Invalid strain ID");result.add(id);}return result;
    }
}

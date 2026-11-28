package com.tm.calemicrime.cannabis.knowledge;

import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.tm.calemicrime.cannabis.CannabisMutation;
import net.minecraft.nbt.*;
import java.util.*;

/** Server-generated identity of one pair roll; completion, not locking, earns knowledge. */
public record CannabisAttempt(UUID id,String parentA,String parentB,String result,float chance,Optional<UUID> receiptScope,List<OwnerTicket> tickets) {
    public CannabisAttempt(UUID id,String parentA,String parentB,String result,float chance){this(id,parentA,parentB,result,chance,Optional.empty(),List.of());}
    public static final Codec<UUID> UUID_CODEC=Codec.STRING.comapFlatMap(value->{
        try{return DataResult.success(UUID.fromString(value));}catch(IllegalArgumentException bad){return DataResult.error(()->"Invalid UUID");}
    },UUID::toString);
    public record OwnerTicket(UUID owner,long sequence){
        public static final Codec<OwnerTicket> CODEC=RecordCodecBuilder.create(i->i.group(
            UUID_CODEC.fieldOf("owner").forGetter(OwnerTicket::owner),
            Codec.LONG.validate(value->value>0?DataResult.success(value):DataResult.error(()->"Invalid receipt sequence")).fieldOf("sequence").forGetter(OwnerTicket::sequence)
        ).apply(i,OwnerTicket::new));
    }
    public static final Codec<CannabisAttempt> CODEC=RecordCodecBuilder.create(i->i.group(
        UUID_CODEC.fieldOf("id").forGetter(CannabisAttempt::id),
        Codec.STRING.fieldOf("parent_a").forGetter(CannabisAttempt::parentA),
        Codec.STRING.fieldOf("parent_b").forGetter(CannabisAttempt::parentB),
        Codec.STRING.optionalFieldOf("result","").forGetter(CannabisAttempt::result),
        Codec.floatRange(0,1).optionalFieldOf("chance",0F).forGetter(CannabisAttempt::chance),
        UUID_CODEC.optionalFieldOf("receipt_scope").forGetter(CannabisAttempt::receiptScope),
        OwnerTicket.CODEC.listOf(0,2).optionalFieldOf("tickets",List.of()).forGetter(CannabisAttempt::tickets)
    ).apply(i,CannabisAttempt::new));
    public CannabisAttempt {
        tickets=List.copyOf(tickets);
        if(tickets.size()>2 || tickets.stream().map(OwnerTicket::owner).distinct().count()!=tickets.size()
                || tickets.stream().anyMatch(t->t.owner()==null||t.sequence()<1) || (receiptScope.isEmpty()&&!tickets.isEmpty()))throw new IllegalArgumentException("Invalid attempt receipts");
        if(id==null || !validId(parentA) || !validId(parentB) || (!result.isEmpty()&&!validId(result))
                || !Float.isFinite(chance) || chance<0 || chance>1)throw new IllegalArgumentException("Invalid cannabis attempt");
    }
    public boolean successful(){return !result.isEmpty();}
    public String routeKey(){return routeKey(parentA,parentB,result);}
    public static String routeKey(String a,String b,String result){return CannabisMutation.pairKey(a,b)+"->"+result;}
    public static boolean validId(String id){return id!=null && id.length()<=128 && net.minecraft.resources.ResourceLocation.tryParse(id)!=null;}
    public CompoundTag save(){return (CompoundTag)CODEC.encodeStart(NbtOps.INSTANCE,this).getOrThrow();}
    public static CannabisAttempt load(CompoundTag tag){try{return CODEC.parse(NbtOps.INSTANCE,tag).result().orElse(null);}catch(IllegalArgumentException malformed){return null;}}
}


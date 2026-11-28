package com.tm.calemicrime.cannabis;

import com.tm.calemicrime.cannabis.knowledge.CannabisAttempt;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/** An interrupted reproductive cycle. The item keeps parent genetics until flowering finishes. */
public record CannabisRecovery(CannabisGenetics offspring, int remainingFlowerSteps, int height, int stepTicks,
        java.util.Optional<java.util.UUID> grower, java.util.Optional<com.tm.calemicrime.cannabis.knowledge.CannabisAttempt> attempt,long poorConditionTicks) {
    // Safety bound covers the slowest supported genome/speed with 100% grace and
    // four 100% grade intervals. It is not a gameplay stress timer.
    public static final long MAX_POOR_CONDITION_TICKS=(2L*CannabisCatalog.MAX_GROWTH_TIME+3)*3600*20*5;
    private static final Codec<Long> POOR_TICKS=Codec.LONG.comapFlatMap(value->value>=0 && value<=MAX_POOR_CONDITION_TICKS
            ?DataResult.success(value):DataResult.error(()->"Poor-condition time outside supported range"),java.util.function.Function.identity());
    public CannabisRecovery(CannabisGenetics offspring,int remaining,int height,int ticks,java.util.Optional<java.util.UUID> grower,java.util.Optional<CannabisAttempt> attempt){this(offspring,remaining,height,ticks,grower,attempt,0);}
    public CannabisRecovery(CannabisGenetics offspring,int remaining,int height,int ticks){this(offspring,remaining,height,ticks,java.util.Optional.empty(),java.util.Optional.empty());}
    public static final Codec<CannabisRecovery> CODEC=RecordCodecBuilder.create(instance->instance.group(
            CannabisGenetics.CODEC.fieldOf("offspring").forGetter(CannabisRecovery::offspring),
            Codec.intRange(1,CannabisCatalog.MAX_GROWTH_TIME).fieldOf("remaining_flower_steps").forGetter(CannabisRecovery::remainingFlowerSteps),
            Codec.intRange(2,4).fieldOf("height").forGetter(CannabisRecovery::height),
            Codec.intRange(0,72000).optionalFieldOf("step_ticks",0).forGetter(CannabisRecovery::stepTicks),
            com.tm.calemicrime.cannabis.knowledge.CannabisAttempt.UUID_CODEC.optionalFieldOf("grower").forGetter(CannabisRecovery::grower),
            com.tm.calemicrime.cannabis.knowledge.CannabisAttempt.CODEC.optionalFieldOf("attempt").forGetter(CannabisRecovery::attempt),
            POOR_TICKS.optionalFieldOf("poor_condition_ticks",0L).forGetter(CannabisRecovery::poorConditionTicks)
    ).apply(instance,CannabisRecovery::new));
    public static final StreamCodec<RegistryFriendlyByteBuf,CannabisRecovery> STREAM_CODEC=StreamCodec.of(
            (buffer,value)->{CannabisGenetics.STREAM_CODEC.encode(buffer,value.offspring());
                buffer.writeVarInt(value.remainingFlowerSteps());buffer.writeVarInt(value.height());buffer.writeVarInt(value.stepTicks());
                buffer.writeBoolean(value.grower().isPresent());value.grower().ifPresent(buffer::writeUUID);
                buffer.writeBoolean(value.attempt().isPresent());value.attempt().ifPresent(a->buffer.writeNbt(a.save()));buffer.writeVarLong(value.poorConditionTicks());},
            buffer->{var offspring=CannabisGenetics.STREAM_CODEC.decode(buffer);int remaining=buffer.readVarInt(),height=buffer.readVarInt(),ticks=buffer.readVarInt();
                var grower=buffer.readBoolean()?java.util.Optional.of(buffer.readUUID()):java.util.Optional.<java.util.UUID>empty();
                var attempt=buffer.readBoolean()?java.util.Optional.of(java.util.Objects.requireNonNull(com.tm.calemicrime.cannabis.knowledge.CannabisAttempt.load(java.util.Objects.requireNonNull(buffer.readNbt())))):java.util.Optional.<com.tm.calemicrime.cannabis.knowledge.CannabisAttempt>empty();
                return new CannabisRecovery(offspring,remaining,height,ticks,grower,attempt,buffer.readVarLong());});
    public CannabisRecovery {
        if(offspring==null || remainingFlowerSteps<1 || remainingFlowerSteps>CannabisCatalog.MAX_GROWTH_TIME
                || height<2 || height>4 || stepTicks<0 || stepTicks>72000 || poorConditionTicks<0 || poorConditionTicks>MAX_POOR_CONDITION_TICKS)throw new IllegalArgumentException("Invalid unfinished cannabis cycle");
    }
}

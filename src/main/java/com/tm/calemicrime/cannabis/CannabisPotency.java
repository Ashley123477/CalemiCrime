package com.tm.calemicrime.cannabis;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** A finite THC percentage. Individual product systems may impose narrower balance ranges. */
public record CannabisPotency(float percent) {

    public static final float MIN_PERCENT = 0.0F;
    public static final float MAX_PERCENT = 100.0F;
    public static final CannabisPotency ZERO = new CannabisPotency(0.0F);

    public static final Codec<CannabisPotency> CODEC = Codec.FLOAT.comapFlatMap(
            CannabisPotency::decode, CannabisPotency::percent);

    public static final StreamCodec<ByteBuf, CannabisPotency> STREAM_CODEC = StreamCodec.of(
            (buffer, potency) -> ByteBufCodecs.FLOAT.encode(buffer, potency.percent()),
            buffer -> {
                float value = ByteBufCodecs.FLOAT.decode(buffer);
                try {
                    return new CannabisPotency(value);
                }
                catch (IllegalArgumentException exception) {
                    throw new DecoderException("Invalid cannabis THC received from the network: " + value,
                            exception);
                }
            });

    public CannabisPotency {
        if (!isValid(percent)) {
            throw new IllegalArgumentException("Cannabis THC must be finite and within "
                    + MIN_PERCENT + "–" + MAX_PERCENT + "%: " + percent);
        }
    }

    public static CannabisPotency of(float percent) {
        return new CannabisPotency(percent);
    }

    public static CannabisPotency rounded(float percent) {
        CannabisPotency validated = of(percent);
        return of(Math.round(validated.percent * 10.0F) / 10.0F);
    }

    public static boolean isValid(float percent) {
        return Float.isFinite(percent) && percent >= MIN_PERCENT && percent <= MAX_PERCENT;
    }

    private static DataResult<CannabisPotency> decode(float percent) {
        try {
            return DataResult.success(of(percent));
        }
        catch (IllegalArgumentException exception) {
            return DataResult.error(exception::getMessage);
        }
    }
}

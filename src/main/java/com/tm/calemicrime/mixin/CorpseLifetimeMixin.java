package com.tm.calemicrime.mixin;

import com.tm.calemicrime.corpse.CorpseLifetime;
import com.tm.calemicrime.corpse.CorpseExpiry;
import de.maxhenkel.corpse.Main;
import de.maxhenkel.corpse.entities.CorpseEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = CorpseEntity.class, remap = false)
public abstract class CorpseLifetimeMixin {
    @Shadow private int age;
    @Shadow private int emptyAge;

    /** Physics and client ticking above this point remain upstream-owned. */
    @Inject(method = "tick", at = @At(value = "FIELD",
            target = "Lde/maxhenkel/corpse/entities/CorpseEntity;age:I", opcode = 180, ordinal = 0),
            cancellable = true, require = 1, allow = 1)
    private void calemicrime$realTimeLifetime(CallbackInfo ci) {
        var corpse = (CorpseEntity) (Object) this;
        long elapsed = CorpseLifetime.elapsedMillis(corpse, System.currentTimeMillis());
        if (CorpseLifetime.expired(elapsed)) {
            CorpseExpiry.expireWithDrops(corpse);
        } else {
            // Keep loaded age for upstream empty-inventory cleanup and CPlots' PvP
            // skeleton promotion. It must never shorten the real-time 60-minute expiry.
            if (age < Integer.MAX_VALUE) age++;
            corpse.setIsSkeleton(elapsed >= CorpseLifetime.SKELETON_MILLIS
                    || age >= Main.SERVER_CONFIG.corpseSkeletonTime.get());
            if (corpse.isEmpty()) {
                if (emptyAge < 0) emptyAge = age;
                else if ((long) age - emptyAge >= Main.SERVER_CONFIG.corpseDespawnTime.get()) corpse.discard();
            }
        }
        // Replaces only the upstream lifetime tail, including loaded-tick force_time.
        ci.cancel();
    }
}

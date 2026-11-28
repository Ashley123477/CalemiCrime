package com.tm.calemicrime.corpse;

import com.tm.calemicrime.main.CCReference;
import de.maxhenkel.corpse.entities.CorpseEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid = CCReference.MOD_ID)
public final class CorpseLifetimeEvents {
    private static final java.util.Set<CorpseEntity> PENDING_EXPIRY = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private CorpseLifetimeEvents() {}

    @SubscribeEvent
    public static void onJoinLevel(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof CorpseEntity corpse)) return;
        long elapsed = CorpseLifetime.elapsedMillis(corpse, System.currentTimeMillis());
        if (CorpseLifetime.expired(elapsed)) {
            // Let the saved inventory join before transferring it. Spawning drops inside
            // the join callback can interact with a chunk that is not FULL yet.
            PENDING_EXPIRY.add(corpse);
        } else if (elapsed >= CorpseLifetime.SKELETON_MILLIS) corpse.setIsSkeleton(true);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        for (var corpse : PENDING_EXPIRY) {
            if (corpse.level().getServer() != event.getServer()) continue;
            if (corpse.isRemoved() || !corpse.isAddedToLevel() || CorpseExpiry.expireWithDrops(corpse))
                PENDING_EXPIRY.remove(corpse);
        }
    }

    @SubscribeEvent
    public static void onLeaveLevel(EntityLeaveLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof CorpseEntity corpse)
            PENDING_EXPIRY.remove(corpse);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        PENDING_EXPIRY.removeIf(corpse -> corpse.level().getServer() == event.getServer());
    }
}

package com.tm.calemicrime.loot;

import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Server-side, one-time storage for loot-box rewards. The client only ever receives the opaque session id.
 */
public final class LootRewardSessionStore {

    private final Map<UUID, PendingReward> rewardsByPlayer = new HashMap<>();

    public boolean create(UUID playerId, UUID sessionId, ItemStack reward, long settlesAt) {
        if (reward.isEmpty() || rewardsByPlayer.containsKey(playerId)) {
            return false;
        }

        rewardsByPlayer.put(playerId, new PendingReward(sessionId, reward.copy(), settlesAt));
        return true;
    }

    public Optional<ItemStack> claim(UUID playerId, UUID sessionId) {
        PendingReward pending = rewardsByPlayer.get(playerId);
        if (pending == null || !pending.sessionId().equals(sessionId)) {
            return Optional.empty();
        }

        rewardsByPlayer.remove(playerId);
        return Optional.of(pending.reward().copy());
    }

    public Optional<ItemStack> take(UUID playerId) {
        PendingReward pending = rewardsByPlayer.remove(playerId);
        return pending == null ? Optional.empty() : Optional.of(pending.reward().copy());
    }

    public Optional<ItemStack> takeExpired(UUID playerId, long now) {
        PendingReward pending = rewardsByPlayer.get(playerId);
        return pending == null || now < pending.settlesAt() ? Optional.empty() : take(playerId);
    }

    public boolean hasPending(UUID playerId) {
        return rewardsByPlayer.containsKey(playerId);
    }

    public void clear() {
        rewardsByPlayer.clear();
    }

    private record PendingReward(UUID sessionId, ItemStack reward, long settlesAt) {
    }
}

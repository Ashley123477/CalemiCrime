package com.tm.calemicrime.loot;

import com.mojang.logging.LogUtils;
import com.tm.calemicrime.file.LootBoxFile;
import com.tm.calemicrime.packet.CCPacketHandler;
import com.tm.calemicrime.packet.PacketSendClientLoot;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;

import java.util.UUID;

/** Coordinates server-authoritative loot-box option generation and one-time reward redemption. */
public final class LootRewardSessions {

    public static final int OPTION_COUNT = 32;
    public static final int WINNING_INDEX = 11;
    // The normal animation lasts seven seconds. A missing client claim must not block
    // subsequent boxes indefinitely; the overworld clock also survives dimension changes.
    public static final int SETTLEMENT_TICKS = 20 * 10;

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final LootRewardSessionStore STORE = new LootRewardSessionStore();

    private LootRewardSessions() {
    }

    public static boolean begin(ServerPlayer player, String pool) {
        if (STORE.hasPending(player.getUUID())) {
            player.displayClientMessage(Component.literal("Finish opening your previous loot box first."), false);
            return false;
        }

        ItemStack[] options = new ItemStack[OPTION_COUNT];
        int[] rarities = new int[OPTION_COUNT];
        for (int index = 0; index < OPTION_COUNT; index++) {
            LootBoxFile.LootEntry entry = LootBoxFile.getLootBoxReward(player, pool);
            if (entry == null) {
                player.displayClientMessage(Component.literal("This loot box has no rewards available. Please contact server staff. Your box has not been used."), false);
                LOGGER.error("Could not generate loot-box option {} for pool '{}': no matching configured reward", index, pool);
                return false;
            }

            ItemStack option = entry.getStack();
            if (!isValidReward(option) || entry.rarityIndex() < 0 || entry.rarityIndex() > 4) {
                player.displayClientMessage(Component.literal("This loot box is unavailable. Please contact server staff. Your box has not been used."), false);
                LOGGER.error("Rejected invalid loot-box reward '{}' (count {}, rarity {}) in pool '{}'",
                        entry.itemArg(), entry.count(), entry.rarityIndex(), pool);
                return false;
            }

            options[index] = option;
            rarities[index] = entry.rarityIndex();
        }

        UUID sessionId = UUID.randomUUID();
        PacketSendClientLoot preview;
        try {
            preview = new PacketSendClientLoot(sessionId, options, rarities, player.registryAccess());
        } catch (RuntimeException exception) {
            player.displayClientMessage(Component.literal("This loot box is unavailable. Please contact server staff. Your box has not been used."), false);
            LOGGER.error("Could not encode loot-box preview in pool '{}'", pool, exception);
            return false;
        }
        if (!STORE.create(player.getUUID(), sessionId, options[WINNING_INDEX],
                player.getServer().overworld().getGameTime() + SETTLEMENT_TICKS)) {
            return false;
        }

        CCPacketHandler.INSTANCE.sendTo(preview, player, null);
        LOGGER.debug("Started loot-box session {} for player {} in pool '{}'", sessionId, player.getUUID(), pool);
        return true;
    }

    public static boolean redeem(ServerPlayer player, UUID sessionId) {
        return STORE.claim(player.getUUID(), sessionId).map(reward -> {
            deliver(player, reward);
            return true;
        }).orElse(false);
    }

    public static void settlePending(ServerPlayer player) {
        STORE.take(player.getUUID()).ifPresent(reward ->
                deliver(player, reward));
    }

    public static void settleExpired(ServerPlayer player) {
        STORE.takeExpired(player.getUUID(), player.getServer().overworld().getGameTime())
                .ifPresent(reward -> deliver(player, reward));
    }

    public static void clear() {
        STORE.clear();
    }

    /** Puts the reward straight into the opener's inventory; any overflow is dropped locked to them,
     * so bystanders cannot pick it up. */
    private static void deliver(ServerPlayer player, ItemStack reward) {
        ItemStack remainder = reward.copy();
        player.getInventory().add(remainder);
        if (remainder.isEmpty()) return;
        ItemEntity drop = new ItemEntity(player.level(), player.getX(), player.getY(), player.getZ(), remainder);
        drop.setTarget(player.getUUID());
        drop.setNoPickUpDelay();
        player.level().addFreshEntity(drop);
    }

    private static boolean isValidReward(ItemStack stack) {
        return !stack.isEmpty() && stack.getCount() > 0 && stack.getCount() <= stack.getMaxStackSize();
    }
}

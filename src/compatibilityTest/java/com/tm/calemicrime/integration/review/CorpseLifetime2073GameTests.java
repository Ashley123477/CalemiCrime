package com.tm.calemicrime.integration.review;

import com.mojang.authlib.GameProfile;
import com.tm.calemicrime.corpse.CorpseLifetime;
import com.tm.calemicrime.corpse.CorpseExpiry;
import com.tm.calemicrime.corpse.CorpseLifetimeEvents;
import com.ashley.cplots.api.accessor.CorpseAccessor;
import de.maxhenkel.corpse.corelib.death.Death;
import de.maxhenkel.corpse.entities.CorpseEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.server.level.*;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.gametest.*;
import java.util.UUID;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@GameTestHolder("calemicrime")
@PrefixGameTestTemplate(false)
public final class CorpseLifetime2073GameTests {
    @GameTest(templateNamespace="minecraft", template="bastion/mobs/empty")
    public static void loadedCorpseExpiresFromDateEvenWithZeroLoadedAge(GameTestHelper h) {
        var corpse = corpse(h, System.currentTimeMillis() - CorpseLifetime.LIFETIME_MILLIS - 1000);
        var before = itemIds(h, corpse);
        h.assertTrue(!corpse.isEmpty(), "Expiry fixture must contain loot");
        corpse.tick();
        h.assertTrue(corpse.isRemoved(), "Old unlooted corpse survived its first tick");
        h.assertValueEqual(newDrops(h, corpse, before).stream().mapToInt(e -> e.getItem().getCount()).sum(), 1,
                "Loaded expiry lost or duplicated its diamond");
        h.succeed();
    }

    @GameTest(templateNamespace="minecraft", template="bastion/mobs/empty")
    public static void savedUnloadedCorpseDropsAfterJoiningWorld(GameTestHelper h) {
        var corpse = corpse(h, System.currentTimeMillis() - 60_000);
        var saved = corpse.saveWithoutId(new CompoundTag());
        // Represents elapsed real time while the entity is not in the world or ticking.
        saved.getCompound("Death").putLong("Timestamp", System.currentTimeMillis() - 86_400_000);
        var restored = new CorpseEntity(h.getLevel());
        restored.load(saved);
        var before = itemIds(h, restored);
        h.assertTrue(h.getLevel().addFreshEntity(restored), "Expired saved inventory must join safely before transfer");
        h.assertTrue(!restored.isRemoved() && newDrops(h, restored, before).isEmpty(),
                "Expiry interacted with the world inside the entity join callback");
        // Exercise the deferred path without ticking the corpse itself.
        CorpseLifetimeEvents.onServerTick(new net.neoforged.neoforge.event.tick.ServerTickEvent.Post(() -> true, h.getLevel().getServer()));
        h.assertTrue(restored.isRemoved(), "Expired saved corpse was not discarded after safe transfer");
        h.assertValueEqual(newDrops(h, restored, before).stream().mapToInt(e -> e.getItem().getCount()).sum(), 1,
                "Unloaded expiry lost or duplicated its diamond");
        h.succeed();
    }

    @GameTest(templateNamespace="minecraft", template="bastion/mobs/empty")
    public static void expiryDropsEveryInventoryWithComponentsAndNoEquipmentDuplicates(GameTestHelper h) {
        var corpse = corpse(h, System.currentTimeMillis() - CorpseLifetime.LIFETIME_MILLIS - 1000);
        var expected = fillInventories(corpse);
        var before = itemIds(h, corpse);
        corpse.tick();
        h.assertTrue(corpse.isRemoved() && corpse.isEmpty(), "Expiry did not drain and remove the corpse");
        assertDrops(h, corpse, before, expected);
        corpse.tick();
        CorpseExpiry.expireWithDrops(corpse);
        assertDrops(h, corpse, before, expected);
        h.succeed();
    }

    @GameTest(templateNamespace="minecraft", template="bastion/mobs/empty")
    public static void expiredReloadDropsEverySavedInventoryExactlyOnce(GameTestHelper h) {
        var original = corpse(h, System.currentTimeMillis() - CorpseLifetime.LIFETIME_MILLIS - 1000);
        var expected = fillInventories(original);
        var restored = new CorpseEntity(h.getLevel());
        restored.load(original.saveWithoutId(new CompoundTag()));
        var before = itemIds(h, restored);
        h.assertTrue(h.getLevel().addFreshEntity(restored), "Saved corpse failed to join");
        var post = new net.neoforged.neoforge.event.tick.ServerTickEvent.Post(() -> true, h.getLevel().getServer());
        CorpseLifetimeEvents.onServerTick(post);
        CorpseLifetimeEvents.onServerTick(post);
        restored.tick();
        h.assertTrue(restored.isRemoved() && restored.isEmpty(), "Expired reload retained the corpse or loot");
        assertDrops(h, restored, before, expected);
        h.succeed();
    }

    @GameTest(templateNamespace="minecraft", template="bastion/mobs/empty")
    public static void rejectedDropRetainsOnlyItsSlotAcrossReloadAndRetry(GameTestHelper h) {
        var corpse = corpse(h, System.currentTimeMillis() - CorpseLifetime.LIFETIME_MILLIS - 1000);
        var expected = fillInventories(corpse);
        var before = itemIds(h, corpse);
        java.util.function.Consumer<net.neoforged.neoforge.event.entity.EntityJoinLevelEvent> reject = event -> {
            if (event.getEntity() instanceof ItemEntity item && item.getItem().is(Items.DIAMOND)
                    && item.distanceToSqr(corpse) < 9) event.setCanceled(true);
        };
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(reject);
        try { corpse.tick(); }
        finally { net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(reject); }
        h.assertTrue(!corpse.isRemoved(), "Rejected drop removed the corpse and lost the retained slot");
        h.assertTrue(ItemStack.matches(corpse.getDeath().getMainInventory().get(0), expected.get(0)),
                "Rejected stack was lost or modified");
        h.assertValueEqual(corpse.getDeath().getAllItems().size(), 1, "Successfully dropped slots were retained");
        var restored = new CorpseEntity(h.getLevel());
        restored.load(corpse.saveWithoutId(new CompoundTag()));
        h.assertTrue(h.getLevel().addFreshEntity(restored), "Retry inventory failed to reload");
        CorpseLifetimeEvents.onServerTick(new net.neoforged.neoforge.event.tick.ServerTickEvent.Post(() -> true, h.getLevel().getServer()));
        h.assertTrue(restored.isRemoved(), "Retried corpse failed to finish expiry");
        assertDrops(h, restored, before, expected);
        h.succeed();
    }

    @GameTest(templateNamespace="minecraft", template="bastion/mobs/empty")
    public static void freshCorpseRetainsLootAcrossSaveAndLoad(GameTestHelper h) {
        var corpse = corpse(h, System.currentTimeMillis() - 60_000);
        var restored = new CorpseEntity(h.getLevel());
        restored.load(corpse.saveWithoutId(new CompoundTag()));
        h.assertTrue(h.getLevel().addFreshEntity(restored), "Fresh saved corpse rejected");
        restored.tick();
        h.assertTrue(!restored.isRemoved() && !restored.isSkeleton(), "Fresh corpse aged early");
        h.assertTrue(restored.getDeath().getAllItems().stream().anyMatch(s -> s.is(Items.DIAMOND)), "Reload lost loot");
        restored.discard();
        h.succeed();
    }

    @GameTest(templateNamespace="minecraft", template="bastion/mobs/empty")
    public static void skeletonUsesRealElapsedTimeWithoutLoadedTicks(GameTestHelper h) {
        var corpse = corpse(h, System.currentTimeMillis() - 16 * 60_000);
        corpse.tick();
        h.assertTrue(corpse.isSkeleton() && !corpse.isRemoved(), "Real-time skeleton transition failed");
        h.succeed();
    }

    @GameTest(templateNamespace="minecraft", template="bastion/mobs/empty")
    public static void corpseSurvivesThirtyMinutesAndLoadsAsSkeletonBeforeSixty(GameTestHelper h) {
        var corpse = corpse(h, System.currentTimeMillis() - 59 * 60_000);
        h.assertTrue(h.getLevel().addFreshEntity(corpse), "Corpse expired before sixty real minutes");
        h.assertTrue(corpse.isSkeleton(), "Loaded corpse did not show its real-time skeleton stage");
        corpse.tick();
        h.assertTrue(!corpse.isRemoved(), "Corpse retained old thirty-minute expiry");
        corpse.discard();
        h.succeed();
    }

    @GameTest(templateNamespace="minecraft", template="bastion/mobs/empty")
    public static void pvpAgePromotionDoesNotShortenExpiry(GameTestHelper h) {
        var corpse = corpse(h, System.currentTimeMillis() - 60_000);
        ((CorpseAccessor) corpse).setAge(72000);
        corpse.tick();
        h.assertTrue(corpse.isSkeleton(), "CPlots skeleton promotion lost");
        h.assertTrue(!corpse.isRemoved(), "Loaded-age force expiry bypassed real-time deadline");
        h.succeed();
    }

    @GameTest(templateNamespace="minecraft", template="bastion/mobs/empty")
    public static void undatedFallbackSurvivesUnloadAndExpires(GameTestHelper h) {
        var corpse = corpse(h, 0);
        h.assertTrue(h.getLevel().addFreshEntity(corpse), "Undated corpse removed on first load");
        long fallback = corpse.getPersistentData().getLong("calemicrime:corpse_created_at");
        var saved = corpse.saveWithoutId(new CompoundTag());
        h.assertTrue(fallback > 0, "Fallback timestamp not initialized");
        corpse.discard();
        var restored = new CorpseEntity(h.getLevel());
        restored.load(saved);
        h.assertTrue(h.getLevel().addFreshEntity(restored), "Fresh fallback removed after reload");
        h.assertValueEqual(restored.getPersistentData().getLong("calemicrime:corpse_created_at"), fallback, "Reload reset timestamp");
        restored.getPersistentData().putLong("calemicrime:corpse_created_at", System.currentTimeMillis() - CorpseLifetime.LIFETIME_MILLIS - 1000);
        restored.tick();
        h.assertTrue(restored.isRemoved(), "Undated corpse became immortal");
        h.succeed();
    }

    @GameTest(templateNamespace="minecraft", template="bastion/mobs/empty")
    public static void emptyCorpsesKeepConfiguredEarlyCleanup(GameTestHelper h) {
        var corpse = corpse(h, System.currentTimeMillis());
        corpse.getDeath().getMainInventory().clear();
        corpse.getDeath().getEquipment().clear();
        h.assertTrue(corpse.isEmpty(), "Empty fixture has loot");
        corpse.tick();
        ((CorpseAccessor) corpse).setAge(de.maxhenkel.corpse.Main.SERVER_CONFIG.corpseDespawnTime.get() + 2);
        corpse.tick();
        h.assertTrue(corpse.isRemoved(), "Empty cleanup ignored upstream setting");
        h.succeed();
    }

    private static CorpseEntity corpse(GameTestHelper h, long timestamp) {
        var player = new ServerPlayer(h.getLevel().getServer(), h.getLevel(),
                new GameProfile(UUID.randomUUID(), "CorpseTest"), ClientInformation.createDefault());
        player.getInventory().setItem(0, new ItemStack(Items.DIAMOND));
        var corpse = CorpseEntity.createFromDeath(player, Death.fromPlayer(player));
        var pos = h.absolutePos(new BlockPos(1, 2, 1));
        corpse.setPos(pos.getX() + .5, pos.getY(), pos.getZ() + .5);
        setTimestamp(h, corpse, timestamp);
        return corpse;
    }

    private static void setTimestamp(GameTestHelper h, CorpseEntity corpse, long timestamp) {
        var death = corpse.getDeath().toNBT(h.getLevel().registryAccess());
        death.putLong("Timestamp", timestamp);
        var saved = corpse.saveWithoutId(new CompoundTag());
        saved.put("Death", death);
        corpse.load(saved);
    }

    private static List<ItemStack> fillInventories(CorpseEntity corpse) {
        var main = new ItemStack(Items.DIAMOND, 37);
        main.set(DataComponents.CUSTOM_NAME, Component.literal("Recovered diamonds"));
        var armor = new ItemStack(Items.DIAMOND_HELMET);
        armor.setDamageValue(17);
        var offhand = new ItemStack(Items.SHIELD);
        offhand.set(DataComponents.CUSTOM_NAME, Component.literal("Recovered shield"));
        var additional = new ItemStack(Items.SHULKER_BOX);
        additional.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.EMERALD, 12))));
        var death = corpse.getDeath();
        death.getMainInventory().set(0, main);
        death.getArmorInventory().set(0, armor);
        death.getOffHandInventory().set(0, offhand);
        death.getAdditionalItems().add(additional);
        // Render-only equipment is a duplicate image of real slots, never extra loot.
        death.getEquipment().set(0, armor.copy());
        return List.of(main.copy(), armor.copy(), offhand.copy(), additional.copy());
    }

    private static Set<UUID> itemIds(GameTestHelper h, CorpseEntity corpse) {
        return h.getLevel().getEntitiesOfClass(ItemEntity.class, corpse.getBoundingBox().inflate(3))
                .stream().map(ItemEntity::getUUID).collect(Collectors.toSet());
    }

    private static List<ItemEntity> newDrops(GameTestHelper h, CorpseEntity corpse, Set<UUID> before) {
        return h.getLevel().getEntitiesOfClass(ItemEntity.class, corpse.getBoundingBox().inflate(3),
                item -> !before.contains(item.getUUID()));
    }

    private static void assertDrops(GameTestHelper h, CorpseEntity corpse, Set<UUID> before, List<ItemStack> expected) {
        var actual = newDrops(h, corpse, before);
        h.assertValueEqual(actual.size(), expected.size(), "Expiry lost or duplicated inventory stacks");
        for (var stack : expected)
            h.assertValueEqual(actual.stream().filter(item -> ItemStack.matches(stack, item.getItem())).count(), 1L,
                    "Expiry lost or changed stack data for " + stack);
    }
}

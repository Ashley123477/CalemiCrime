package com.tm.calemicrime.item.drug;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.tm.calemicrime.api.helper.ItemStackData;
import com.tm.calemicrime.cannabis.CannabisCatalog;
import com.tm.calemicrime.cannabis.CannabisGenetics;
import com.tm.calemicrime.cannabis.CannabisGenome;
import com.tm.calemicrime.cannabis.CannabisProductData;
import com.tm.calemicrime.cannabis.CannabisQuality;
import com.tm.calemicrime.cannabis.CannabisStacks;
import com.tm.calemicrime.event.DrugEvents;
import com.tm.calemicrime.init.InitDataComponents;
import com.tm.calemicrime.init.InitItems;
import com.tm.calemicrime.init.InitMobEffects;
import com.tm.calemicrime.main.CCReference;
import com.tm.calemicrime.recipe.DruggedFoodRecipe;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

@GameTestHolder(CCReference.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DrugConsumptionGameTests {

    private DrugConsumptionGameTests() {
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void blackTarRetainsItsLethalExpiry(GameTestHelper helper) {
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        IItemDrug blackTar = (IItemDrug) InitItems.BLACK_TAR_HEROIN.get();
        blackTar.onExpired(player);
        helper.assertTrue(!player.isAlive(), "Black tar expiry must remain lethal for survival players");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void mushroomEveryUseRerollsAndCanReplaceABadTrip(GameTestHelper helper) {
        var chance = com.tm.calemicrime.main.CCConfig.drugs.mushroomBadTripChance;
        double original = chance.get();
        try {
            ItemStack source = new ItemStack(InitItems.PSILOCYBIN_MUSHROOM_ITEM.get());
            IItemDrug mushroom = (IItemDrug) source.getItem();
            var player = helper.makeMockPlayer(GameType.SURVIVAL);
            chance.set(0.0);
            var good = mushroom.getEffects(DrugUseContext.direct(source, player)).getFirst();
            helper.assertValueEqual(good.getAmplifier(), 0, "Zero bad-trip chance should always be good");
            chance.set(1.0);
            mushroom.onConsumed(DrugUseContext.direct(source, player));
            helper.assertValueEqual(player.getEffect(InitMobEffects.MUSHROOM_HIGH).getAmplifier(), 1,
                    "A certain bad trip should be applied authoritatively");
            chance.set(0.0);
            mushroom.onConsumed(DrugUseContext.food(source, new ItemStack(Items.BREAD), player, 1, 100));
            helper.assertValueEqual(player.getEffect(InitMobEffects.MUSHROOM_HIGH).getAmplifier(), 0,
                    "A good food redose must replace a bad trip, despite vanilla amplifier merging");
            chance.set(1.0);
            mushroom.onConsumed(DrugUseContext.direct(source, player));
            helper.assertValueEqual(player.getEffect(InitMobEffects.MUSHROOM_HIGH).getAmplifier(), 1,
                    "A bad direct redose must replace a good trip");
            chance.set(0.0);
            helper.assertValueEqual(mushroom.getEffects(DrugUseContext.preview(source)).getFirst().getAmplifier(), 0,
                    "Recipe previews must not roll trip outcomes");
            player.removeEffect(InitMobEffects.MUSHROOM_HIGH);
            mushroom.onConsumed(DrugUseContext.direct(source, player));
            helper.assertValueEqual(player.getEffect(InitMobEffects.MUSHROOM_HIGH).getAmplifier(), 0,
                    "A new trip should roll again after the previous trip ends");
            helper.succeed();
        } finally {
            chance.set(original);
        }
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void directCannabisUsesGradePotencyOnTheServer(GameTestHelper helper) {
        IItemDrug kush = (IItemDrug) InitItems.KUSH.get();
        ItemStack mild = kush(new CannabisProductData("blueberry", CannabisQuality.Grade.STANDARD));
        ItemStack exceptional = kush(new CannabisProductData("gmo", CannabisQuality.Grade.EXCEPTIONAL));

        MobEffectInstance mildHigh = kush.getEffects(DrugUseContext.preview(mild)).getFirst();
        MobEffectInstance exceptionalHigh = kush.getEffects(DrugUseContext.preview(exceptional)).getFirst();
        helper.assertValueEqual(mildHigh.getAmplifier(), 0, "A Standard kush did not remain High I");
        helper.assertValueEqual(exceptionalHigh.getAmplifier(), 4, "An Exceptional kush did not become High V");
        helper.assertTrue(exceptionalHigh.getDuration() > mildHigh.getDuration(),
                "A higher grade did not produce a longer effect");

        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack consumed = exceptional.copy();
        consumed.getItem().finishUsingItem(consumed, helper.getLevel(), player);
        helper.assertValueEqual(consumed.getCount(), 0, "Direct cannabis was not consumed server-side");
        MobEffectInstance applied = player.getEffect(InitMobEffects.KUSH_HIGH);
        helper.assertTrue(applied != null, "Direct cannabis did not apply its high on the server");
        helper.assertValueEqual(applied.getAmplifier(), exceptionalHigh.getAmplifier(),
                "Direct cannabis used a different potency calculation during application");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void druggedFoodPreservesAndConsumesCannabisSnapshot(GameTestHelper helper) {
        // A player-bred hybrid line: its drugged-food snapshot must carry only the compact
        // commercial identity (anchor pair + grade), never the genome, lineage or Breeding Attempts.
        CannabisCatalog catalogue = CannabisCatalog.server();
        CannabisGenome anchorBlend = CannabisGenome.blendAnchors(
                CannabisGenome.of(catalogue.find("blueberry").orElseThrow()),
                CannabisGenome.of(catalogue.find("haze").orElseThrow()));
        CannabisGenetics genetics = new CannabisGenetics(
                "", "blueberry", "haze", CannabisGenetics.FRESH_CROSS_CONSISTENCY,
                List.of("blueberry", "haze"), anchorBlend);
        CannabisProductData identity = CannabisProductData.of(genetics, catalogue);
        ItemStack source = kush(identity);
        ItemStack food = craft(helper, new ItemStack(Items.BREAD), source);
        DruggedContents contents = food.get(InitDataComponents.DRUGGED_CONTENTS.get());
        helper.assertTrue(contents != null, "Crafted cannabis food had no typed drug contents");
        helper.assertValueEqual(contents.doses().size(), 1, "Crafted cannabis food had the wrong dose count");

        DrugDose dose = contents.doses().getFirst();
        ItemStack capturedSource = dose.sourceStack();
        helper.assertValueEqual(capturedSource.get(InitDataComponents.CANNABIS_PRODUCT.get()), identity,
                "The commercial product identity was lost when incorporated into food");
        helper.assertFalse(capturedSource.has(InitDataComponents.CANNABIS_GENETICS.get()),
                "Full cannabis genetics were snapshotted into food");
        helper.assertFalse(capturedSource.has(InitDataComponents.CANNABIS_THC.get()),
                "An exact THC draw was snapshotted into food");

        IItemDrug kush = (IItemDrug) capturedSource.getItem();
        MobEffectInstance direct = kush.getEffects(DrugUseContext.preview(capturedSource)).getFirst();
        int additiveDuration = DruggedContents.foodAdditiveDuration(food);
        MobEffectInstance edible = kush.getEffects(DrugUseContext.previewFood(
                capturedSource, food, dose.quantity(), additiveDuration)).getFirst();
        helper.assertValueEqual(edible.getAmplifier(), direct.getAmplifier(),
                "Cannabis food did not use the direct grade-aware amplifier calculation");
        helper.assertValueEqual(edible.getDuration(), direct.getDuration() + additiveDuration,
                "Cannabis food did not preserve the existing food duration bonus");

        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        new DrugEvents().onDruggedFoodConsumed(new LivingEntityUseItemEvent.Finish(
                player, food.copy(), 0, food.copy()));
        MobEffectInstance applied = player.getEffect(InitMobEffects.KUSH_HIGH);
        helper.assertTrue(applied != null, "Cannabis food did not apply its high on the server");
        helper.assertValueEqual(applied.getAmplifier(), edible.getAmplifier(),
                "Cannabis food consumption discarded its captured grade");
        helper.assertValueEqual(applied.getDuration(), edible.getDuration(),
                "Cannabis food consumption used a different duration path");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void druggedContentsRoundTripAndStackDeterministically(GameTestHelper helper) {
        CannabisProductData standardIdentity =
                new CannabisProductData("blueberry", CannabisQuality.Grade.STANDARD);
        CannabisProductData eliteIdentity =
                new CannabisProductData("gmo", CannabisQuality.Grade.ELITE);
        ItemStack lowSource = kush(standardIdentity);
        ItemStack highSource = kush(eliteIdentity);
        ItemStack lowFood = craft(helper, new ItemStack(Items.BREAD), lowSource);
        ItemStack sameLowFood = craft(helper, lowSource.copy(), new ItemStack(Items.BREAD));
        ItemStack highFood = craft(helper, new ItemStack(Items.BREAD), highSource);

        helper.assertTrue(ItemStack.isSameItemSameComponents(lowFood, sameLowFood),
                "Identical drugged foods did not stack after ingredient order changed");
        helper.assertFalse(ItemStack.isSameItemSameComponents(lowFood, highFood),
                "Foods with different product identities merged into one stack identity");

        ItemStack mixedPotencyA = craft(helper, new ItemStack(Items.BREAD), lowSource.copy(), highSource.copy());
        ItemStack mixedPotencyB = craft(helper, highSource.copy(), new ItemStack(Items.BREAD), lowSource.copy());
        helper.assertTrue(ItemStack.isSameItemSameComponents(mixedPotencyA, mixedPotencyB),
                "Multiple cannabis snapshots were ordered by crafting slot instead of their stable identity");

        ItemStack meth = new ItemStack(InitItems.METH.get());
        ItemStack combinedA = craft(helper, new ItemStack(Items.BREAD), lowSource.copy(), meth.copy());
        ItemStack combinedB = craft(helper, meth.copy(), lowSource.copy(), new ItemStack(Items.BREAD));
        helper.assertTrue(ItemStack.isSameItemSameComponents(combinedA, combinedB),
                "Multi-drug food component equality depended on crafting-slot order");

        DruggedContents original = highFood.get(InitDataComponents.DRUGGED_CONTENTS.get());
        helper.assertValueEqual(codecRoundTrip(DruggedContents.CODEC, original), original,
                "Drugged contents did not survive persistent codec round-trip");

        ByteBuf raw = Unpooled.buffer();
        try {
            RegistryFriendlyByteBuf network = new RegistryFriendlyByteBuf(raw, helper.getLevel().registryAccess());
            DruggedContents.STREAM_CODEC.encode(network, original);
            helper.assertValueEqual(DruggedContents.STREAM_CODEC.decode(network), original,
                    "Drugged contents did not survive network codec round-trip");
        }
        finally {
            raw.release();
        }

        ItemStack restored = ItemStack.parse(helper.getLevel().registryAccess(),
                highFood.save(helper.getLevel().registryAccess())).orElseThrow();
        helper.assertTrue(ItemStack.isSameItemSameComponents(highFood, restored),
                "A full drugged food stack did not survive save/load");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void legacyDruggedFoodMigratesAndMalformedDataIsRejected(GameTestHelper helper) {
        ItemStack legacy = new ItemStack(Items.BREAD);
        CompoundTag legacyData = new CompoundTag();
        legacyData.putString(DruggedContents.LEGACY_KEY, "calemicrime:kush%calemicrime:meth%");
        ItemStackData.set(legacy, legacyData);
        DruggedContents legacyContents = DruggedContents.read(legacy).result().orElseThrow().orElseThrow();
        helper.assertValueEqual(legacyContents.doses().size(), 2,
                "Legitimate legacy drugged food was not decoded");

        var legacyPlayer = helper.makeMockPlayer(GameType.SURVIVAL);
        new DrugEvents().onDruggedFoodConsumed(new LivingEntityUseItemEvent.Finish(
                legacyPlayer, legacy.copy(), 0, legacy.copy()));
        helper.assertTrue(legacyPlayer.hasEffect(InitMobEffects.KUSH_HIGH),
                "Legitimate legacy cannabis food no longer applied its effect");
        helper.assertTrue(legacyPlayer.hasEffect(InitMobEffects.METH_HIGH),
                "Legitimate legacy non-cannabis food no longer applied its effect");

        ItemStack migrated = craft(helper, legacy, new ItemStack(InitItems.COCAINE.get()));
        helper.assertTrue(migrated.has(InitDataComponents.DRUGGED_CONTENTS.get()),
                "Recrafted legacy food did not migrate to the typed component");
        helper.assertFalse(ItemStackData.get(migrated).contains(DruggedContents.LEGACY_KEY),
                "The obsolete delimiter string survived typed migration");
        helper.assertValueEqual(migrated.get(InitDataComponents.DRUGGED_CONTENTS.get()).doses().size(), 3,
                "Legacy migration silently discarded a legitimate drug");

        helper.assertTrue(readLegacy("bad!id%").isEmpty(), "Malformed legacy item id was accepted");
        helper.assertTrue(readLegacy("minecraft:bread%").isEmpty(), "Legacy non-drug item id was accepted");
        helper.assertTrue(readLegacy("calemicrime:kush%%calemicrime:meth%").isEmpty(),
                "Legacy delimiter corruption was accepted");
        helper.assertTrue(readLegacy("a".repeat(DruggedContents.MAX_LEGACY_STRING_LENGTH + 1)).isEmpty(),
                "Oversized legacy drug data was accepted");

        helper.assertTrue(DruggedContents.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(
                "[{\"drug\":\"minecraft:bread\"}]")).result().isEmpty(),
                "Typed contents accepted a non-drug registry id");
        helper.assertTrue(DruggedContents.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(
                "[{\"drug\":\"calemicrime:kush\",\"quantity\":10}]")).result().isEmpty(),
                "Typed contents accepted an excessive dose");
        helper.assertTrue(DruggedContents.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(
                "[{\"drug\":\"calemicrime:kush\",\"components\":{\"calemicrime:cannabis_thc\":-1.0}}]"))
                .result().isEmpty(), "Typed contents accepted an obsolete THC snapshot on kush");
        helper.assertFalse(DruggedContents.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(
                "[{\"drug\":\"calemicrime:kush\"}]"))
                .result().isEmpty(),
                "A legacy kush dose with an empty source snapshot was rejected");
        helper.assertFalse(DruggedContents.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(
                "[{\"drug\":\"calemicrime:kush\",\"components\":{\"calemicrime:cannabis_product\":{\"strain_id\":\"blueberry\",\"grade\":\"SELECTED\"}}}]"))
                .result().isEmpty(),
                "A valid kush product-identity snapshot was rejected");
        helper.assertTrue(DruggedContents.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(
                "[{\"drug\":\"calemicrime:kush\",\"components\":{\"calemicrime:cannabis_product\":{\"strain_id\":\"bad!id\",\"grade\":\"SELECTED\"}}}]"))
                .result().isEmpty(), "Typed contents accepted invalid snapshotted product data");
        helper.assertTrue(DruggedContents.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(
                "[{\"drug\":\"calemicrime:meth\",\"components\":{\"calemicrime:cannabis_thc\":20.0}}]"))
                .result().isEmpty(), "Typed contents accepted cannabis data for a non-cannabis drug");

        ByteBuf raw = Unpooled.buffer();
        try {
            RegistryFriendlyByteBuf network = new RegistryFriendlyByteBuf(raw, helper.getLevel().registryAccess());
            ByteBufCodecs.VAR_INT.encode(network, DruggedContents.MAX_DISTINCT_DOSES + 1);
            helper.assertTrue(decodeRejected(() -> DruggedContents.STREAM_CODEC.decode(network)),
                    "Network contents accepted too many dose entries");
        }
        finally {
            raw.release();
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void nonCannabisDrugsRetainEffectsAndFoodDuration(GameTestHelper helper) {
        ItemStack methStack = new ItemStack(InitItems.METH.get());
        IItemDrug meth = (IItemDrug) methStack.getItem();
        MobEffectInstance direct = meth.getEffects(DrugUseContext.preview(methStack)).getFirst();
        helper.assertValueEqual(direct.getDuration(), meth.getDuration(),
                "Direct meth duration changed under the context API");

        ItemStack food = craft(helper, new ItemStack(Items.BREAD), methStack);
        DrugDose dose = food.get(InitDataComponents.DRUGGED_CONTENTS.get()).doses().getFirst();
        int additiveDuration = DruggedContents.foodAdditiveDuration(food);
        MobEffectInstance edible = meth.getEffects(DrugUseContext.previewFood(
                dose.sourceStack(), food, dose.quantity(), additiveDuration)).getFirst();
        helper.assertValueEqual(edible.getDuration(), meth.getDuration() + additiveDuration,
                "Non-cannabis food lost its existing additive duration behaviour");

        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        new DrugEvents().onDruggedFoodConsumed(new LivingEntityUseItemEvent.Finish(
                player, food.copy(), 0, food.copy()));
        MobEffectInstance applied = player.getEffect(InitMobEffects.METH_HIGH);
        helper.assertTrue(applied != null, "Non-cannabis drugged food no longer applied its high");
        helper.assertValueEqual(applied.getDuration(), edible.getDuration(),
                "Non-cannabis drugged food changed its effect duration");
        helper.assertFalse(DrugUseContext.preview(methStack).isAuthoritative(),
                "A preview context was incorrectly considered authoritative");
        helper.succeed();
    }

    private static ItemStack kush(CannabisProductData identity) {
        return CannabisStacks.product(InitItems.KUSH.get(), identity, 1);
    }

    private static ItemStack craft(GameTestHelper helper, ItemStack... stacks) {
        DruggedFoodRecipe recipe = new DruggedFoodRecipe(CraftingBookCategory.MISC);
        CraftingInput input = CraftingInput.of(stacks.length, 1, List.of(stacks));
        helper.assertTrue(recipe.matches(input, helper.getLevel()), "Expected drugged-food ingredients did not match");
        ItemStack output = recipe.assemble(input, helper.getLevel().registryAccess());
        helper.assertFalse(output.isEmpty(), "Drugged-food recipe returned an empty result");
        return output;
    }

    private static java.util.Optional<DruggedContents> readLegacy(String value) {
        ItemStack stack = new ItemStack(Items.BREAD);
        CompoundTag customData = new CompoundTag();
        customData.putString(DruggedContents.LEGACY_KEY, value);
        ItemStackData.set(stack, customData);
        return DruggedContents.read(stack).result().flatMap(optional -> optional);
    }

    private static <T> T codecRoundTrip(Codec<T> codec, T value) {
        var encoded = codec.encodeStart(NbtOps.INSTANCE, value).result().orElseThrow();
        return codec.parse(NbtOps.INSTANCE, encoded).result().orElseThrow();
    }

    private static boolean decodeRejected(Runnable decoder) {
        try {
            decoder.run();
            return false;
        }
        catch (RuntimeException ignored) {
            return true;
        }
    }
}

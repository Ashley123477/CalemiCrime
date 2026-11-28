package com.tm.calemicrime.cannabis;

import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.tm.calemicrime.blockentity.BlockEntityCannabis;
import com.tm.calemicrime.blockentity.BlockEntityDryingRack;
import com.tm.calemicrime.init.InitDataComponents;
import com.tm.calemicrime.init.InitItems;
import com.tm.calemicrime.main.CCReference;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

@GameTestHolder(CCReference.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CannabisDataValidationGameTests {

    private static final BlockPos SOIL = new BlockPos(2, 1, 2);
    private static final BlockPos PLANT = SOIL.above();
    private static final BlockPos RACK = new BlockPos(4, 1, 2);

    private CannabisDataValidationGameTests() {
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void thcRejectsNonFiniteAndOutOfRangeValues(GameTestHelper helper) {
        helper.assertValueEqual(CannabisPotency.of(21.4F).percent(), 21.4F,
                "A normal THC value changed");
        helper.assertValueEqual(CannabisPotency.of(0.0F).percent(), 0.0F,
                "Zero THC was not accepted");
        helper.assertValueEqual(CannabisPotency.of(CannabisPotency.MAX_PERCENT).percent(),
                CannabisPotency.MAX_PERCENT, "The supported THC maximum was not accepted");

        assertPotencyRejected(helper, -0.1F, "Negative THC was accepted");
        assertPotencyRejected(helper, CannabisPotency.MAX_PERCENT + 0.1F, "Above-bound THC was accepted");
        assertPotencyRejected(helper, Float.NaN, "NaN THC was accepted");
        assertPotencyRejected(helper, Float.POSITIVE_INFINITY, "Positive-infinite THC was accepted");
        assertPotencyRejected(helper, Float.NEGATIVE_INFINITY, "Negative-infinite THC was accepted");

        CannabisPotency original = CannabisPotency.of(27.3F);
        helper.assertValueEqual(codecRoundTrip(CannabisPotency.CODEC, original), original,
                "Legitimate THC did not survive persistent codec round-trip");
        helper.assertTrue(CannabisPotency.CODEC.encodeStart(NbtOps.INSTANCE, original).result().orElseThrow()
                        instanceof FloatTag,
                "The persistent THC representation changed from its compatible primitive float shape");

        ByteBuf network = Unpooled.buffer();
        try {
            CannabisPotency.STREAM_CODEC.encode(network, original);
            helper.assertValueEqual(CannabisPotency.STREAM_CODEC.decode(network), original,
                    "Legitimate THC did not survive network codec round-trip");
        }
        finally {
            network.release();
        }

        assertNetworkPotencyRejected(helper, -0.1F, "The network codec accepted negative THC");
        assertNetworkPotencyRejected(helper, CannabisPotency.MAX_PERCENT + 0.1F,
                "The network codec accepted above-bound THC");
        assertNetworkPotencyRejected(helper, Float.NaN, "The network codec accepted NaN THC");
        assertNetworkPotencyRejected(helper, Float.POSITIVE_INFINITY,
                "The network codec accepted positive-infinite THC");
        assertNetworkPotencyRejected(helper, Float.NEGATIVE_INFINITY,
                "The network codec accepted negative-infinite THC");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void geneticsCodecsEnforceIdentityAndAncestryBounds(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        CannabisGenetics pure = CannabisGenetics.pure("blueberry");
        helper.assertTrue(catalogue.resolve(pure).hasStatistics(),
                "A bundled strain did not resolve");

        // A forced discovery failure from the breeding engine: under the parental identity rule
        // sibling 0 keeps the first parent's named identity - no unnamed hybrid is produced.
        CannabisBreedingGameTests.RollingRandom roll = new CannabisBreedingGameTests.RollingRandom(0xB0B0L);
        roll.firstDouble = 2.0D; // force the discovery roll to fail
        CannabisGenetics hybrid = CannabisBreeding.generatePairOutcome(
                roll, catalogue, pure, CannabisGenetics.pure("haze")).sibling0();
        helper.assertValueEqual(hybrid.strainId(), "blueberry",
                "A failed discovery must keep the first parent's named identity");
        helper.assertTrue(hybrid.hasRecognizedIdentity(),
                "Breeding must never produce an unnamed procedural hybrid");
        helper.assertValueEqual(hybrid.primary(), "blueberry", "The offspring lost its primary anchor");
        helper.assertValueEqual(hybrid.secondary(), "", "A named offspring must not carry a secondary anchor");
        helper.assertValueEqual(hybrid.stability(), CannabisGenetics.MAX_STABILITY,
                "A parentally identified offspring must be fully consistent");
        helper.assertValueEqual(hybrid.contributors(), List.of("blueberry"),
                "A parentally identified offspring recorded the wrong contributors");
        helper.assertFalse(hybrid.displayName(catalogue).matches(".*(F\\d|S\\d|BX\\d).*"),
                "A player line name still contains the removed generation terminology");

        helper.assertTrue(parseGenetics("", "", "").isEmpty(), "A blank primary identifier was accepted");
        helper.assertTrue(parseGenetics("bad!strain", "", "").isEmpty(),
                "A malformed primary identifier was accepted");
        helper.assertTrue(parseGenetics("a".repeat(CannabisGenetics.MAX_STRAIN_ID_LENGTH + 1), "", "").isEmpty(),
                "An excessive persistent identifier was accepted");
        CannabisGenetics migratedUnknownGeneration = parseGenetics("blueberry", "haze", "UNKNOWN").orElseThrow();
        helper.assertTrue(migratedUnknownGeneration.isProceduralLine(),
                "A record with an unrecognized legacy generation value was rejected");
        helper.assertValueEqual(migratedUnknownGeneration.primary(), "blueberry",
                "The removed generation field disturbed the primary anchor");

        CannabisGenetics migratedHybrid = parseGenetics("blueberry", "haze", "F1").orElseThrow();
        helper.assertFalse(migratedHybrid.hasRecognizedIdentity(),
                "A legacy hybrid record gained a recognized identity");
        helper.assertValueEqual(migratedHybrid.stability(), CannabisGenetics.FRESH_CROSS_CONSISTENCY,
                "A legacy hybrid with a removed generation field lost its baseline consistency");
        CannabisGenetics migratedPure = parseGenetics("blueberry", "", "").orElseThrow();
        helper.assertValueEqual(migratedPure.strainId(), "blueberry",
                "A legacy pure seed did not infer its recognized identity");
        helper.assertTrue(migratedPure.isStable(), "A legacy reference strain did not remain stable");
        helper.assertValueEqual(codecRoundTrip(CannabisGenetics.CODEC, hybrid), hybrid,
                "Legitimate genetics did not survive persistent codec round-trip");
        CompoundTag encodedGenetics = (CompoundTag) CannabisGenetics.CODEC
                .encodeStart(NbtOps.INSTANCE, hybrid).result().orElseThrow();
        helper.assertValueEqual(encodedGenetics.getString("primary"), hybrid.primary(),
                "The persistent primary genetics field changed");
        helper.assertValueEqual(encodedGenetics.getString("secondary"), hybrid.secondary(),
                "The persistent secondary genetics field changed");
        helper.assertFalse(encodedGenetics.contains("generation"),
                "The persistent form still writes the removed generation field");
        helper.assertFalse(encodedGenetics.contains("backcross_target"),
                "The persistent form still writes the removed backcross_target field");
        helper.assertValueEqual(encodedGenetics.getInt("stability"), hybrid.stability(),
                "The persistent stability field was not written");

        ByteBuf network = Unpooled.buffer();
        try {
            CannabisGenetics.STREAM_CODEC.encode(network, hybrid);
            helper.assertValueEqual(CannabisGenetics.STREAM_CODEC.decode(network), hybrid,
                    "Legitimate genetics did not survive network codec round-trip");
        }
        finally {
            network.release();
        }

        ByteBuf oversizedNetwork = rawNetworkGenetics("",
                "a".repeat(CannabisGenetics.MAX_STRAIN_ID_LENGTH + 1), "", 100,
                List.of("blueberry"), CannabisGenome.neutral());
        try {
            helper.assertTrue(decodeRejected(() -> CannabisGenetics.STREAM_CODEC.decode(oversizedNetwork)),
                    "The network codec accepted an excessive strain identifier");
        }
        finally {
            oversizedNetwork.release();
        }

        ByteBuf invalidStabilityNetwork = rawNetworkGenetics("", "blueberry", "haze", 101,
                List.of("blueberry", "haze"), CannabisGenome.neutral());
        try {
            helper.assertTrue(decodeRejected(() -> CannabisGenetics.STREAM_CODEC.decode(invalidStabilityNetwork)),
                    "The network codec accepted impossible consistency");
        }
        finally {
            invalidStabilityNetwork.release();
        }

        ByteBuf invalidGenomeNetwork = rawNetworkGeneticsWithAlleles("", "blueberry", "haze", 20,
                40, 41, 3, 3, 5, 5, 10, 10, 9, 9);
        try {
            helper.assertTrue(decodeRejected(() -> CannabisGenetics.STREAM_CODEC.decode(invalidGenomeNetwork)),
                    "The network codec accepted an above-bound genome allele");
        }
        finally {
            invalidGenomeNetwork.release();
        }

        ByteBuf oversizedContributorsNetwork = Unpooled.buffer();
        ByteBufCodecs.stringUtf8(CannabisGenetics.MAX_STRAIN_ID_LENGTH).encode(oversizedContributorsNetwork, "");
        ByteBufCodecs.stringUtf8(CannabisGenetics.MAX_STRAIN_ID_LENGTH).encode(oversizedContributorsNetwork, "blueberry");
        ByteBufCodecs.stringUtf8(CannabisGenetics.MAX_STRAIN_ID_LENGTH).encode(oversizedContributorsNetwork, "haze");
        ByteBufCodecs.VAR_INT.encode(oversizedContributorsNetwork, 20);
        ByteBufCodecs.VAR_INT.encode(oversizedContributorsNetwork, CannabisGenetics.MAX_CONTRIBUTORS * 2 + 1);
        for (int i = 0; i < CannabisGenetics.MAX_CONTRIBUTORS * 2 + 1; i++) {
            ByteBufCodecs.stringUtf8(CannabisGenetics.MAX_STRAIN_ID_LENGTH).encode(oversizedContributorsNetwork, "blueberry");
        }
        CannabisGenome.STREAM_CODEC.encode(oversizedContributorsNetwork, CannabisGenome.neutral());
        try {
            helper.assertTrue(decodeRejected(() -> CannabisGenetics.STREAM_CODEC.decode(oversizedContributorsNetwork)),
                    "The network codec accepted an above-bound contributor list");
        }
        finally {
            oversizedContributorsNetwork.release();
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void missingAndUnknownGeneticsRemainExplicit(GameTestHelper helper) {
        CannabisGeneticsResolution resolved = CannabisStacks.resolveGenetics(CannabisStacks.seed("blueberry"));
        helper.assertValueEqual(resolved.status(), CannabisGeneticsResolution.Status.RESOLVED,
                "A valid catalogue strain was not resolved");
        helper.assertTrue(resolved.strain().isPresent(), "A valid strain had no statistics");

        ItemStack missingComponent = new ItemStack(InitItems.CANNABIS_SEEDS.get());
        CannabisGeneticsResolution missing = CannabisStacks.resolveGenetics(missingComponent);
        helper.assertValueEqual(missing.status(), CannabisGeneticsResolution.Status.LEGACY_MISSING,
                "A missing component was indistinguishable from explicit genetics");
        helper.assertValueEqual(missing.genetics(), CannabisGenetics.defaultGenetics(),
                "The documented legacy default migration changed");

        CannabisGenetics unknownIdentity = CannabisGenetics.pure("futurepack:missing_strain");
        ItemStack unknownSeed = CannabisStacks.seed(unknownIdentity);
        CannabisGeneticsResolution unknown = CannabisStacks.resolveGenetics(unknownSeed);
        helper.assertValueEqual(unknown.status(), CannabisGeneticsResolution.Status.UNKNOWN,
                "A syntactically valid unknown ID was not preserved as unknown");
        helper.assertTrue(unknown.strain().isEmpty(),
                "Unknown genetics silently inherited another strain's statistics");
        helper.assertValueEqual(unknown.genetics(), unknownIdentity, "The unknown identifier was replaced");
        helper.assertTrue(unknownIdentity.displayName(CannabisCatalog.server())
                        .startsWith("Unknown cannabis strain ["),
                "An unknown ID was displayed as an invented legitimate strain name");
        helper.assertValueEqual(CannabisStacks.thc(unknownSeed), 0.0F,
                "Unknown genetics silently inherited fallback THC statistics");

        CannabisProductData unknownProduct = CannabisStacks.productData(unknownIdentity);
        helper.assertValueEqual(unknownProduct.strainId(), "futurepack:missing_strain",
                "The unknown cultivar identifier was not preserved on the product identity");

        BlockEntityCannabis unknownPlant = new BlockEntityCannabis(
                helper.absolutePos(PLANT), InitItems.CANNABIS.get().defaultBlockState());
        unknownPlant.initialize(unknownIdentity, helper.getLevel().getRandom());
        CompoundTag unknownPlantSave = unknownPlant.saveWithoutMetadata(helper.getLevel().registryAccess());
        BlockEntityCannabis restoredUnknownPlant = new BlockEntityCannabis(
                helper.absolutePos(PLANT), InitItems.CANNABIS.get().defaultBlockState());
        restoredUnknownPlant.loadWithComponents(unknownPlantSave, helper.getLevel().registryAccess());
        helper.assertValueEqual(restoredUnknownPlant.genetics(), unknownIdentity,
                "A syntactically valid unknown plant identity was replaced during persistence");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void seedPlantAndDryingDataRemainCompatible(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        CannabisGenome anchorBlend = CannabisGenome.blendAnchors(
                CannabisGenome.of(catalogue.find("blueberry").orElseThrow()),
                CannabisGenome.of(catalogue.find("haze").orElseThrow()));
        CannabisGenetics genetics = new CannabisGenetics("", "blueberry", "haze",
                CannabisGenetics.FRESH_CROSS_CONSISTENCY, List.of("blueberry", "haze"), anchorBlend);
        ItemStack seed = CannabisStacks.seed(genetics);

        helper.setBlock(SOIL, Blocks.FARMLAND);
        helper.setBlock(PLANT, InitItems.CANNABIS.get());
        BlockEntityCannabis plant = helper.getBlockEntity(PLANT);
        plant.initialize(CannabisStacks.genetics(seed), helper.getLevel().getRandom());

        CompoundTag plantSave = plant.saveWithoutMetadata(helper.getLevel().registryAccess());
        BlockEntityCannabis restoredPlant = new BlockEntityCannabis(
                helper.absolutePos(PLANT), helper.getBlockState(PLANT));
        restoredPlant.loadWithComponents(plantSave, helper.getLevel().registryAccess());
        helper.assertValueEqual(restoredPlant.genetics(), genetics,
                "Seed genetics did not survive plant persistence");

        CompoundTag legacyPlantSave = plantSave.copy();
        CompoundTag legacyGenetics = legacyPlantSave.getCompound("Genetics");
        legacyGenetics.remove("StrainId");
        legacyGenetics.remove("Stability");
        legacyGenetics.remove("BackcrossTarget");
        legacyGenetics.remove("Contributors");
        legacyGenetics.remove("Genome");
        BlockEntityCannabis restoredLegacyPlant = new BlockEntityCannabis(
                helper.absolutePos(PLANT), helper.getBlockState(PLANT));
        restoredLegacyPlant.loadWithComponents(legacyPlantSave, helper.getLevel().registryAccess());
        helper.assertValueEqual(restoredLegacyPlant.genetics(), genetics,
                "A legacy F1 plant did not infer its procedural identity and stability");

        CompoundTag malformedPlantSave = plantSave.copy();
        malformedPlantSave.getCompound("Genetics").putString("Primary", "bad!strain");
        BlockEntityCannabis recoveredMalformedPlant = new BlockEntityCannabis(
                helper.absolutePos(PLANT), helper.getBlockState(PLANT));
        recoveredMalformedPlant.loadWithComponents(malformedPlantSave, helper.getLevel().registryAccess());
        helper.assertValueEqual(recoveredMalformedPlant.genetics(), CannabisGenetics.defaultGenetics(),
                "Malformed historical plant genetics did not use the documented safe migration");

        CannabisProductData product = CannabisProductData.of(restoredPlant.genetics(), catalogue);
        ItemStack harvestedBuds = CannabisStacks.product(InitItems.FRESH_CANNABIS_BUD.get(), product, 3);
        BlockEntityDryingRack rack = new BlockEntityDryingRack(
                helper.absolutePos(RACK), InitItems.DRYING_RACK.get().defaultBlockState());
        rack.setLevel(helper.getLevel());
        helper.assertTrue(rack.insert(harvestedBuds), "The drying rack rejected legitimate harvested buds");
        tickDryingRack(helper, rack, 31);

        CompoundTag rackSave = rack.saveWithoutMetadata(helper.getLevel().registryAccess());
        BlockEntityDryingRack restoredRack = new BlockEntityDryingRack(
                helper.absolutePos(RACK), InitItems.DRYING_RACK.get().defaultBlockState());
        restoredRack.setLevel(helper.getLevel());
        restoredRack.loadWithComponents(rackSave, helper.getLevel().registryAccess());
        helper.assertValueEqual(restoredRack.getDryingStack().get(InitDataComponents.CANNABIS_PRODUCT.get()),
                product, "Drying persistence lost the product identity");
        helper.assertFalse(restoredRack.getDryingStack().has(InitDataComponents.CANNABIS_GENETICS.get()),
                "Drying persistence restored full genetics onto the product");

        tickDryingRack(helper, restoredRack,
                restoredRack.getRequiredDryingTicks() - restoredRack.getDryingTicks());
        helper.assertTrue(restoredRack.getDryingStack().is(InitItems.KUSH.get()),
                "Drying did not produce dried cannabis");
        helper.assertValueEqual(restoredRack.getDryingStack().get(InitDataComponents.CANNABIS_PRODUCT.get()),
                product, "Drying output lost the product identity");
        helper.assertFalse(restoredRack.getDryingStack().has(InitDataComponents.CANNABIS_GENETICS.get()),
                "Drying output restored full genetics onto the product");
        helper.assertFalse(restoredRack.getDryingStack().has(InitDataComponents.CANNABIS_THC.get()),
                "Drying output restored an exact THC draw onto the product");
        helper.succeed();
    }

    private static void assertPotencyRejected(GameTestHelper helper, float value, String message) {
        helper.assertTrue(CannabisPotency.CODEC.parse(NbtOps.INSTANCE, FloatTag.valueOf(value)).result().isEmpty(),
                message);
    }

    private static void assertNetworkPotencyRejected(GameTestHelper helper, float value, String message) {
        ByteBuf buffer = Unpooled.buffer();
        try {
            ByteBufCodecs.FLOAT.encode(buffer, value);
            helper.assertTrue(decodeRejected(() -> CannabisPotency.STREAM_CODEC.decode(buffer)), message);
        }
        finally {
            buffer.release();
        }
    }

    private static java.util.Optional<CannabisGenetics> parseGenetics(
            String primary, String secondary, String generation) {
        JsonObject value = new JsonObject();
        value.addProperty("primary", primary);
        if (!secondary.isEmpty()) value.addProperty("secondary", secondary);
        if (!generation.isEmpty()) value.addProperty("generation", generation);
        return CannabisGenetics.CODEC.parse(JsonOps.INSTANCE, value).result();
    }

    private static <T> T codecRoundTrip(Codec<T> codec, T value) {
        var encoded = codec.encodeStart(NbtOps.INSTANCE, value).result().orElseThrow();
        return codec.parse(NbtOps.INSTANCE, encoded).result().orElseThrow();
    }

    private static void writeRawUtf8(ByteBuf buffer, String value) {
        byte[] bytes = value.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        ByteBufCodecs.VAR_INT.encode(buffer, bytes.length);
        buffer.writeBytes(bytes);
    }

    private static ByteBuf rawNetworkGenetics(String strainId, String primary, String secondary,
                                               int stability, List<String> contributors,
                                               CannabisGenome genome) {
        ByteBuf buffer = Unpooled.buffer();
        // Identifier fields are written as raw varint length + UTF-8 bytes so the helper
        // can build oversized payloads that the decoder must reject (the codec encoder
        // would refuse them first).
        writeRawUtf8(buffer, strainId);
        writeRawUtf8(buffer, primary);
        writeRawUtf8(buffer, secondary);
        ByteBufCodecs.VAR_INT.encode(buffer, stability);
        ByteBufCodecs.VAR_INT.encode(buffer, contributors.size());
        for (String contributor : contributors) {
            ByteBufCodecs.stringUtf8(CannabisGenetics.MAX_STRAIN_ID_LENGTH).encode(buffer, contributor);
        }
        CannabisGenome.STREAM_CODEC.encode(buffer, genome);
        return buffer;
    }

    private static ByteBuf rawNetworkGeneticsWithAlleles(String strainId, String primary, String secondary,
                                                          int stability, int... genomeAlleles) {
        if (genomeAlleles.length != CannabisGenome.ALLELE_COUNT) {
            throw new IllegalArgumentException("Expected " + CannabisGenome.ALLELE_COUNT + " raw alleles");
        }
        ByteBuf buffer = Unpooled.buffer();
        ByteBufCodecs.stringUtf8(CannabisGenetics.MAX_STRAIN_ID_LENGTH).encode(buffer, strainId);
        ByteBufCodecs.stringUtf8(CannabisGenetics.MAX_STRAIN_ID_LENGTH).encode(buffer, primary);
        ByteBufCodecs.stringUtf8(CannabisGenetics.MAX_STRAIN_ID_LENGTH).encode(buffer, secondary);
        ByteBufCodecs.VAR_INT.encode(buffer, stability);
        ByteBufCodecs.VAR_INT.encode(buffer, 2);
        ByteBufCodecs.stringUtf8(CannabisGenetics.MAX_STRAIN_ID_LENGTH).encode(buffer, "blueberry");
        ByteBufCodecs.stringUtf8(CannabisGenetics.MAX_STRAIN_ID_LENGTH).encode(buffer, "haze");
        for (int allele : genomeAlleles) {
            ByteBufCodecs.VAR_INT.encode(buffer, allele);
        }
        return buffer;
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

    private static void tickDryingRack(GameTestHelper helper, BlockEntityDryingRack rack, int ticks) {
        for (int tick = 0; tick < ticks; tick++) {
            BlockEntityDryingRack.tick(helper.getLevel(), rack.getBlockPos(), rack.getBlockState(), rack);
        }
    }
}

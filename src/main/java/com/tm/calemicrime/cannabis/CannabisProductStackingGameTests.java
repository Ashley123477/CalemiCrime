package com.tm.calemicrime.cannabis;

import com.mojang.serialization.Codec;
import com.tm.calemicrime.blockentity.BlockEntityCannabis;
import com.tm.calemicrime.init.InitDataComponents;
import com.tm.calemicrime.init.InitItems;
import com.tm.calemicrime.main.CCReference;
import com.tm.calemicrime.recipe.DryingRecipe;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Phase 7 verification: harvested/commercial cannabis products carry exactly the compact
 * product identity (cultivar + Quality grade) and vanilla component equality therefore groups
 * them by those two facts alone — no custom merge logic anywhere.
 *
 * <p>The 18 mandated stacking checks: identical cultivar+grade stacks regardless of the source
 * plant's genome, alleles, THC draw, lineage or Breeding Attempts; different grade or cultivar
 * never stacks; harvest derives the identity; the processing chain preserves it; seeds keep the
 * full genetics.</p>
 */
@GameTestHolder(CCReference.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CannabisProductStackingGameTests {

    private static final BlockPos SOIL_A = new BlockPos(1, 1, 2);
    private static final BlockPos ROOT_A = SOIL_A.above();
    private static final BlockPos SOIL_B = new BlockPos(4, 1, 2);
    private static final BlockPos ROOT_B = SOIL_B.above();

    private CannabisProductStackingGameTests() {
    }

    // -- 1: same strain, same grade, different genomes stack ----------------

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void sameStrainSameGradeDifferentGenomesStack(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        CannabisStrain nl5 = catalogue.find("northern_lights_5").orElseThrow();
        CannabisGenome canonical = CannabisGenome.of(nl5);
        // Two verified same-band genomes of one cultivar (both Selected): one improves yield,
        // the other improves yield but trades THC potential — different genomes, one grade.
        CannabisGenome genomeA = CannabisGenome.with(canonical, CannabisTrait.YIELD,
                nl5.yield() + 1, nl5.yield() + 1);
        CannabisGenome genomeB = CannabisGenome.with(genomeA, CannabisTrait.THC,
                (int) Math.round(nl5.minThc() - 1), (int) Math.round(nl5.maxThc() - 1));
        helper.assertFalse(genomeA.equals(genomeB), "Test setup: the source genomes were identical");
        helper.assertValueEqual(CannabisQuality.assess(
                        new CannabisGenetics(nl5.id(), nl5.id(), "", CannabisGenetics.MAX_STABILITY, null, genomeA), catalogue).grade(),
                CannabisQuality.assess(
                        new CannabisGenetics(nl5.id(), nl5.id(), "", CannabisGenetics.MAX_STABILITY, null, genomeB), catalogue).grade(),
                "Test setup: the two genomes scored different grades");

        CannabisGenetics lineA = new CannabisGenetics(nl5.id(), nl5.id(), "", CannabisGenetics.MAX_STABILITY, null, genomeA);
        CannabisGenetics lineB = new CannabisGenetics(nl5.id(), nl5.id(), "", CannabisGenetics.MAX_STABILITY, null, genomeB);
        CannabisProductData dataA = CannabisProductData.of(lineA, catalogue);
        CannabisProductData dataB = CannabisProductData.of(lineB, catalogue);

        helper.assertValueEqual(dataA, dataB, "The same cultivar and grade derived different product identities");
        ItemStack stackA = CannabisStacks.product(InitItems.FRESH_CANNABIS_BUD.get(), dataA, 3);
        ItemStack stackB = CannabisStacks.product(InitItems.FRESH_CANNABIS_BUD.get(), dataB, 3);
        helper.assertTrue(ItemStack.isSameItemSameComponents(stackA, stackB),
                "Products of one cultivar and one grade did not stack although their source genomes differed");
        helper.succeed();
    }

    // -- 2: different source THC draws still stack --------------------------

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void differentSourceThcDrawsStillStack(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        CannabisStrain nl5 = catalogue.find("northern_lights_5").orElseThrow();
        CannabisGenome canonical = CannabisGenome.of(nl5);
        // Both genomes are the same strain's small yield improvement (both Selected) but carry
        // different THC alleles, i.e. different source THC draws.
        CannabisGenome thcHigh = CannabisGenome.with(canonical, CannabisTrait.YIELD,
                nl5.yield() + 1, nl5.yield() + 1);
        thcHigh = CannabisGenome.with(thcHigh, CannabisTrait.THC,
                (int) Math.round(nl5.maxThc()), (int) Math.round(nl5.maxThc()));
        CannabisGenome thcLow = CannabisGenome.with(canonical, CannabisTrait.YIELD,
                nl5.yield() + 1, nl5.yield() + 1);
        thcLow = CannabisGenome.with(thcLow, CannabisTrait.THC,
                (int) Math.round(nl5.minThc()), (int) Math.round(nl5.minThc()));

        CannabisGenetics highDraw = new CannabisGenetics(nl5.id(), nl5.id(), "", CannabisGenetics.MAX_STABILITY, null, thcHigh);
        CannabisGenetics lowDraw = new CannabisGenetics(nl5.id(), nl5.id(), "", CannabisGenetics.MAX_STABILITY, null, thcLow);
        CannabisQuality.Assessment high = CannabisQuality.assess(highDraw, catalogue);
        CannabisQuality.Assessment low = CannabisQuality.assess(lowDraw, catalogue);
        helper.assertValueEqual(high.grade(), low.grade(), "Test setup: the two draws scored different grades");

        ItemStack stackA = CannabisStacks.product(InitItems.FRESH_CANNABIS_BUD.get(),
                CannabisProductData.of(highDraw, catalogue,18), 1);
        ItemStack stackB = CannabisStacks.product(InitItems.FRESH_CANNABIS_BUD.get(),
                CannabisProductData.of(lowDraw, catalogue,19), 1);
        helper.assertTrue(ItemStack.isSameItemSameComponents(stackA, stackB),
                "Products with different source THC draws of one cultivar and grade did not stack");
        helper.succeed();
    }

    // -- 3: different grades never stack ------------------------------------

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void differentGradesDoNotStack(GameTestHelper helper) {
        ItemStack standard = CannabisStacks.product(InitItems.FRESH_CANNABIS_BUD.get(),
                new CannabisProductData("blueberry", CannabisQuality.Grade.STANDARD), 1);
        ItemStack selected = CannabisStacks.product(InitItems.FRESH_CANNABIS_BUD.get(),
                new CannabisProductData("blueberry", CannabisQuality.Grade.SELECTED), 1);
        ItemStack exceptional = CannabisStacks.product(InitItems.FRESH_CANNABIS_BUD.get(),
                new CannabisProductData("blueberry", CannabisQuality.Grade.EXCEPTIONAL), 1);
        helper.assertFalse(ItemStack.isSameItemSameComponents(standard, selected),
                "Standard and Selected products of one cultivar stacked together");
        helper.assertFalse(ItemStack.isSameItemSameComponents(selected, exceptional),
                "Selected and Exceptional products of one cultivar stacked together");
        helper.assertFalse(ItemStack.isSameItemSameComponents(standard, exceptional),
                "Standard and Exceptional products of one cultivar stacked together");
        helper.succeed();
    }

    // -- 4: different strains never stack -----------------------------------

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void differentStrainsDoNotStack(GameTestHelper helper) {
        ItemStack blueberry = CannabisStacks.product(InitItems.FRESH_CANNABIS_BUD.get(),
                new CannabisProductData("blueberry", CannabisQuality.Grade.STANDARD), 1);
        ItemStack nl5 = CannabisStacks.product(InitItems.FRESH_CANNABIS_BUD.get(),
                new CannabisProductData("northern_lights_5", CannabisQuality.Grade.STANDARD), 1);
        helper.assertFalse(ItemStack.isSameItemSameComponents(blueberry, nl5),
                "Products of different cultivars at the same grade stacked together");
        helper.succeed();
    }

    // -- 5: products carry no CANNABIS_GENETICS ------------------------------

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void harvestedProductsCarryNoGeneticsComponent(GameTestHelper helper) {
        placePlant(helper, SOIL_A, ROOT_A, CannabisGenetics.pure("blueberry"));
        List<ItemEntity> drops = harvest(helper, ROOT_A);
        for (ItemStack product : droppedProducts(drops)) {
            helper.assertFalse(product.has(InitDataComponents.CANNABIS_GENETICS.get()),
                    "A harvested product still carries the full genetics component: " + product.getItem());
        }
        helper.succeed();
    }

    // -- 6: products carry no CANNABIS_THC discriminator ---------------------

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void harvestedProductsCarryNoThcComponent(GameTestHelper helper) {
        placePlant(helper, SOIL_A, ROOT_A, CannabisGenetics.pure("blueberry"));
        List<ItemEntity> drops = harvest(helper, ROOT_A);
        for (ItemStack product : droppedProducts(drops)) {
            helper.assertFalse(product.has(InitDataComponents.CANNABIS_THC.get()),
                    "A harvested product still carries an exact THC component: " + product.getItem());
        }
        helper.succeed();
    }

    // -- 7: harvest derives the correct strain id ----------------------------

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void harvestDerivesTheCultivarStrainId(GameTestHelper helper) {
        placePlant(helper, SOIL_A, ROOT_A, CannabisGenetics.pure("blueberry"));
        List<ItemEntity> drops = harvest(helper, ROOT_A);
        List<ItemStack> products = droppedProducts(drops);
        helper.assertValueEqual(products.size(), 2, "Harvest did not drop one bud and one leaf product");
        for (ItemStack product : products) {
            CannabisProductData data = product.get(InitDataComponents.CANNABIS_PRODUCT.get());
            helper.assertTrue(data != null, "A harvested product has no product identity: " + product.getItem());
            helper.assertValueEqual(data.strainId(), "blueberry",
                    "Harvest derived the wrong cultivar id: " + product.getItem());
        }
        helper.succeed();
    }

    // -- 8: harvest derives the correct grade --------------------------------

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void harvestDerivesTheQualityGrade(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        // Bud potency follows THC; leaf is a separately marked standard-ceiling byproduct.
        placePlant(helper, SOIL_A, ROOT_A, CannabisGenetics.pure("blueberry"));
        for (ItemStack product : droppedProducts(harvest(helper, ROOT_A))) {
            var data=product.get(InitDataComponents.CANNABIS_PRODUCT.get());
            if(product.is(InitItems.CANNABIS_LEAF.get())) {
                helper.assertValueEqual(data.grade(),CannabisQuality.Grade.STANDARD,"Leaf premium was minted");
                helper.assertTrue(data.byproduct(),"Leaf lost byproduct provenance");
            } else {
                var phenotype=CannabisGenetics.pure("blueberry").phenotype();
                helper.assertTrue(data.grade().ordinal()>=CannabisPotencyGrades.of(phenotype.thcMin()).ordinal()
                        && data.grade().ordinal()<=CannabisPotencyGrades.of(phenotype.thcMax()).ordinal(),"Harvest grade escaped inherited THC band");
            }
        }

        // Envelope-corner line: the strongest reachable genome of the same cultivar → Exceptional.
        CannabisStrain nl5 = catalogue.find("northern_lights_5").orElseThrow();
        CannabisGenome corner = CannabisEnvelope.of(nl5).corner();
        CannabisGenetics exceptionalLine = new CannabisGenetics(nl5.id(), nl5.id(), "",
                CannabisGenetics.MAX_STABILITY, null, corner);
        helper.assertValueEqual(CannabisQuality.assess(exceptionalLine, catalogue).grade(),
                CannabisQuality.Grade.EXCEPTIONAL, "Test setup: the corner genome was not Exceptional");
        placePlant(helper, SOIL_B, ROOT_B, exceptionalLine);
        for (ItemStack product : droppedProducts(harvest(helper, ROOT_B))) {
            helper.assertValueEqual(product.get(InitDataComponents.CANNABIS_PRODUCT.get()).grade(),
                    product.is(InitItems.CANNABIS_LEAF.get())?CannabisQuality.Grade.STANDARD:CannabisPotencyGrades.of(corner.thcA()),
                    "Product grade was derived from throughput instead of THC");
        }
        helper.succeed();
    }

    // -- 9: fresh → dried preserves the identity exactly ---------------------

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void processingChainPreservesTheProductIdentity(GameTestHelper helper) {
        CannabisProductData identity = new CannabisProductData("blueberry", CannabisQuality.Grade.SELECTED);
        ItemStack freshBud = CannabisStacks.product(InitItems.FRESH_CANNABIS_BUD.get(), identity, 1);
        ItemStack kush = dry(helper, freshBud, InitItems.KUSH.get());
        helper.assertValueEqual(kush.get(InitDataComponents.CANNABIS_PRODUCT.get()), identity,
                "Fresh-to-kush processing changed the product identity");
        helper.assertFalse(kush.has(InitDataComponents.CANNABIS_GENETICS.get()),
                "Processing restored full genetics onto the product");
        helper.assertFalse(kush.has(InitDataComponents.CANNABIS_THC.get()),
                "Processing restored an exact THC draw onto the product");

        ItemStack freshLeaf = CannabisStacks.product(InitItems.CANNABIS_LEAF.get(), identity, 1);
        ItemStack driedLeaf = dry(helper, freshLeaf, InitItems.DRIED_CANNABIS_LEAF.get());
        helper.assertValueEqual(driedLeaf.get(InitDataComponents.CANNABIS_PRODUCT.get()),
                new CannabisProductData(identity.strainId(),CannabisQuality.Grade.STANDARD,1,true),
                "Leaf processing must retain strain and byproduct provenance without premium bud grade");
        helper.succeed();
    }

    // -- 10: processed kush from different genomes stacks --------------------

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void processedKushFromDifferentGenomesStacks(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        CannabisStrain nl5 = catalogue.find("northern_lights_5").orElseThrow();
        CannabisGenome canonical = CannabisGenome.of(nl5);
        // Same verified same-band pair as the plain-product test: different genomes, one grade.
        CannabisGenome genomeA = CannabisGenome.with(canonical, CannabisTrait.YIELD,
                nl5.yield() + 1, nl5.yield() + 1);
        CannabisGenome genomeB = CannabisGenome.with(genomeA, CannabisTrait.THC,
                (int) Math.round(nl5.minThc() - 1), (int) Math.round(nl5.maxThc() - 1));
        helper.assertFalse(genomeA.equals(genomeB), "Test setup: the source genomes were identical");

        ItemStack budA = CannabisStacks.product(InitItems.FRESH_CANNABIS_BUD.get(),
                CannabisProductData.of(
                        new CannabisGenetics(nl5.id(), nl5.id(), "", CannabisGenetics.MAX_STABILITY, null, genomeA),
                        catalogue), 1);
        ItemStack budB = CannabisStacks.product(InitItems.FRESH_CANNABIS_BUD.get(),
                CannabisProductData.of(
                        new CannabisGenetics(nl5.id(), nl5.id(), "", CannabisGenetics.MAX_STABILITY, null, genomeB),
                        catalogue), 1);
        ItemStack kushA = dry(helper, budA, InitItems.KUSH.get());
        ItemStack kushB = dry(helper, budB, InitItems.KUSH.get());
        helper.assertTrue(ItemStack.isSameItemSameComponents(kushA, kushB),
                "Processed kush of one cultivar and grade did not stack although the source plants differed");
        helper.succeed();
    }

    // -- 11: different-grade kush never stacks --------------------------------

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void differentGradeKushDoNotStack(GameTestHelper helper) {
        ItemStack standard = dry(helper,
                CannabisStacks.product(InitItems.FRESH_CANNABIS_BUD.get(),
                        new CannabisProductData("blueberry", CannabisQuality.Grade.STANDARD), 1),
                InitItems.KUSH.get());
        ItemStack elite = dry(helper,
                CannabisStacks.product(InitItems.FRESH_CANNABIS_BUD.get(),
                        new CannabisProductData("blueberry", CannabisQuality.Grade.ELITE), 1),
                InitItems.KUSH.get());
        helper.assertFalse(ItemStack.isSameItemSameComponents(standard, elite),
                "Kush of different grades stacked together");
        helper.succeed();
    }

    // -- 12: different-cultivar kush never stacks -----------------------------

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void differentCultivarKushDoNotStack(GameTestHelper helper) {
        ItemStack blueberry = dry(helper,
                CannabisStacks.product(InitItems.FRESH_CANNABIS_BUD.get(),
                        new CannabisProductData("blueberry", CannabisQuality.Grade.STANDARD), 1),
                InitItems.KUSH.get());
        ItemStack gmo = dry(helper,
                CannabisStacks.product(InitItems.FRESH_CANNABIS_BUD.get(),
                        new CannabisProductData("gmo", CannabisQuality.Grade.STANDARD), 1),
                InitItems.KUSH.get());
        helper.assertFalse(ItemStack.isSameItemSameComponents(blueberry, gmo),
                "Kush of different cultivars stacked together");
        helper.succeed();
    }

    // -- 13: component round-trip --------------------------------------------

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void productDataSurvivesEveryCodecRoundTrip(GameTestHelper helper) {
        CannabisProductData identity = new CannabisProductData("blueberry", CannabisQuality.Grade.ELITE);
        helper.assertValueEqual(codecRoundTrip(CannabisProductData.CODEC, identity), identity,
                "The product identity did not survive the persistent codec");

        ByteBuf buffer = Unpooled.buffer();
        try {
            RegistryFriendlyByteBuf network = new RegistryFriendlyByteBuf(buffer, helper.getLevel().registryAccess());
            CannabisProductData.STREAM_CODEC.encode(network, identity);
            helper.assertValueEqual(CannabisProductData.STREAM_CODEC.decode(network), identity,
                    "The product identity did not survive the network codec");
        }
        finally {
            buffer.release();
        }

        helper.assertValueEqual(
                CannabisProductData.CODEC.parse(NbtOps.INSTANCE,
                        productNbt("northern_lights_5", "exceptional"))
                        .result().orElseThrow(),
                new CannabisProductData("northern_lights_5", CannabisQuality.Grade.EXCEPTIONAL,0),
                "A valid product identity was not decoded from storage");
        helper.assertTrue(CannabisProductData.CODEC.parse(NbtOps.INSTANCE,
                productNbt("bad!id", "standard")).result().isEmpty(),
                "The persistent codec accepted a malformed cultivar id");
        helper.assertTrue(CannabisProductData.CODEC.parse(NbtOps.INSTANCE,
                productNbt("blueberry", "legendary")).result().isEmpty(),
                "The persistent codec accepted an unknown grade");
        helper.succeed();
    }

    // -- 14: tooltip shows cultivar name + Quality only -----------------------

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void productTooltipShowsCultivarAndQuality(GameTestHelper helper) {
        ItemStack bud = CannabisStacks.product(InitItems.FRESH_CANNABIS_BUD.get(),
                new CannabisProductData("blueberry", CannabisQuality.Grade.SELECTED), 1);
        helper.assertValueEqual(bud.getHoverName().getString(), "Blueberry Fresh Cannabis Bud",
                "The product name did not use the catalogue display name and kind label");
        List<String> lines = tooltip(bud, helper);
        helper.assertTrue(lines.stream().anyMatch(line -> line.startsWith("Potency: Selected")),
                "The product tooltip is missing its Quality line: " + lines);
        helper.assertTrue(lines.stream().anyMatch(line -> line.equals("16–<20% THC")),
                "The product tooltip must show the grade's honest range, not a stored exact value");

        ItemStack kush = dry(helper,
                CannabisStacks.product(InitItems.FRESH_CANNABIS_BUD.get(),
                        new CannabisProductData("blueberry", CannabisQuality.Grade.ELITE), 1),
                InitItems.KUSH.get());
        helper.assertValueEqual(kush.getHoverName().getString(), "Blueberry Dried Cannabis Bud",
                "The kush name did not use the catalogue display name");
        helper.assertTrue(tooltip(kush, helper).stream().anyMatch(line -> line.startsWith("Potency: Elite")),
                "The kush tooltip is missing its Quality line: " + tooltip(kush, helper));
        helper.succeed();
    }

    // -- 15: no genome / lineage / Breeding Attempts leak ---------------------

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void productTooltipLeaksNoPlantGenetics(GameTestHelper helper) {
        // A line with a genome, lineage history and Breeding Attempts must show none of it.
        CannabisGenome canonical = CannabisGenome.of(
                CannabisCatalog.server().find("blueberry").orElseThrow());
        CannabisGenetics genetics = new CannabisGenetics("blueberry", "blueberry", "",
                CannabisGenetics.MAX_STABILITY, 7, List.of("blueberry", "haze"), canonical,
                List.of(new CannabisLineageStep("blueberry", "haze", "blueberry")));
        CannabisProductData identity = CannabisProductData.of(genetics, CannabisCatalog.server());
        ItemStack bud = CannabisStacks.product(InitItems.FRESH_CANNABIS_BUD.get(), identity, 1);

        List<String> all = new ArrayList<>(tooltip(bud, helper));
        all.add(bud.getHoverName().getString());
        for (String forbidden : List.of("thc_a", "thc_b", "yield_a", "Lineage", "Breeding Attempts",
                "Consistency", "Genome", "blueberry_x_", "21.", "16.")) {
            helper.assertFalse(all.stream().anyMatch(line -> line.contains(forbidden)),
                    "The product tooltip leaked plant-genetics detail: " + forbidden + " in " + all);
        }
        helper.succeed();
    }

    // -- 16: seeds retain full genetics ----------------------------------------

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void seedsRetainFullGenetics(GameTestHelper helper) {
        CannabisGenetics line = new CannabisGenetics("blueberry", "blueberry", "",
                CannabisGenetics.MAX_STABILITY, 3, List.of("blueberry", "haze"),
                CannabisGenome.of(CannabisCatalog.server().find("blueberry").orElseThrow()),
                List.of(new CannabisLineageStep("blueberry", "haze", "blueberry")));
        placePlant(helper, SOIL_A, ROOT_A, line);
        List<ItemEntity> drops = harvest(helper, ROOT_A);

        CannabisGenetics onSeed = null;
        for (ItemEntity entity : drops) {
            if (entity.getItem().is(InitItems.CANNABIS_SEEDS.get())) {
                onSeed = entity.getItem().get(InitDataComponents.CANNABIS_GENETICS.get());
            }
        }
        helper.assertTrue(onSeed != null, "Harvest did not drop a seed carrying genetics");
        helper.assertValueEqual(onSeed, line, "The harvest seed did not retain the full genetic line");
        helper.assertTrue(onSeed.lineage().size() == 1, "The harvest seed lost its lineage history");
        helper.assertTrue(onSeed.breedingAttempts() == 3, "The harvest seed lost its Breeding Attempts");
        helper.succeed();
    }

    // -- 17: seed lineage / Breeding Attempts propagation unaffected -----------

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void seedLineageAndBreedingAttemptsAreUnaffectedByProductChanges(GameTestHelper helper) {
        CannabisGenetics base = new CannabisGenetics("blueberry", "blueberry", "",
                CannabisGenetics.MAX_STABILITY, 4, List.of("blueberry"),
                CannabisGenome.of(CannabisCatalog.server().find("blueberry").orElseThrow()),
                List.of(new CannabisLineageStep("blueberry", "haze", "blueberry")));
        ItemStack seed = CannabisStacks.seed(base);
        CannabisGenetics roundTripped = codecRoundTrip(CannabisGenetics.CODEC, base);
        helper.assertValueEqual(roundTripped, base, "The seed genetics codec round-trip changed the line");
        helper.assertValueEqual(roundTripped.breedingAttempts(), 4, "Breeding Attempts did not survive the codec");
        helper.assertValueEqual(roundTripped.lineage(), base.lineage(), "Lineage did not survive the codec");

        // A product built from the same line must not carry any of it.
        CannabisProductData identity = CannabisProductData.of(base, CannabisCatalog.server());
        helper.assertValueEqual(identity.strainId(), "blueberry", "The product cultivar id changed");
        helper.assertFalse(seed.has(InitDataComponents.CANNABIS_PRODUCT.get()),
                "Seeds must not carry the commercial product identity");
        helper.assertValueEqual(seed.get(InitDataComponents.CANNABIS_GENETICS.get()), base,
                "The seed lost its full genetics next to the product identity model");
        helper.succeed();
    }

    // -- 18: one cultivar has at most five stack variants ----------------------

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void oneCultivarHasExactlyFiveStackVariants(GameTestHelper helper) {
        List<CannabisQuality.Grade> grades = List.of(CannabisQuality.Grade.STANDARD,
                CannabisQuality.Grade.SELECTED, CannabisQuality.Grade.SUPERIOR,
                CannabisQuality.Grade.ELITE, CannabisQuality.Grade.EXCEPTIONAL);
        List<ItemStack> variants = new ArrayList<>();
        for (CannabisQuality.Grade grade : grades) {
            variants.add(CannabisStacks.product(InitItems.KUSH.get(),
                    new CannabisProductData("blueberry", grade), 1));
        }
        for (int i = 0; i < variants.size(); i++) {
            for (int j = i + 1; j < variants.size(); j++) {
                helper.assertFalse(ItemStack.isSameItemSameComponents(variants.get(i), variants.get(j)),
                        "Two distinct quality variants of one cultivar stacked together: "
                                + grades.get(i) + " / " + grades.get(j));
            }
        }
        helper.succeed();
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private static void placePlant(GameTestHelper helper, BlockPos soil, BlockPos root, CannabisGenetics genetics) {
        helper.setBlock(soil, Blocks.FARMLAND);
        helper.setBlock(root, InitItems.CANNABIS.get());
        BlockEntityCannabis plant = helper.getBlockEntity(root);
        plant.initialize(genetics, helper.getLevel().getRandom());
        plant.syncSections(helper.getLevel());
        plant.forceStage(helper.getLevel(), CannabisStage.READY);
    }

    /** Harvests the plant and returns every item entity the operation spawned. */
    private static List<ItemEntity> harvest(GameTestHelper helper, BlockPos root) {
        Set<UUID> before = CannabisGeneticsTestUtil.trackedItemUuids(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHEARS));
        helper.useBlock(root, player);
        return CannabisGeneticsTestUtil.newTrackedItems(helper, before);
    }

    /** The fresh bud and fresh leaf products among a harvest's drops. */
    private static List<ItemStack> droppedProducts(List<ItemEntity> drops) {
        List<ItemStack> products = new ArrayList<>();
        for (ItemEntity entity : drops) {
            if (entity.getItem().is(InitItems.FRESH_CANNABIS_BUD.get())
                    || entity.getItem().is(InitItems.CANNABIS_LEAF.get())) {
                products.add(entity.getItem());
            }
        }
        return products;
    }

    private static ItemStack dry(GameTestHelper helper, ItemStack input, net.minecraft.world.item.Item expected) {
        DryingRecipe recipe = DryingRecipe.findUnique(helper.getLevel(), input)
                .orElseThrow(() -> new IllegalStateException("No drying recipe for " + input.getItem())).value();
        ItemStack output = recipe.assemble(new SingleRecipeInput(input), helper.getLevel().registryAccess());
        if (!output.is(expected)) {
            throw new IllegalStateException("Drying produced " + output.getItem() + " instead of " + expected);
        }
        return output;
    }

    private static List<String> tooltip(ItemStack stack, GameTestHelper helper) {
        List<Component> components = new ArrayList<>();
        stack.getItem().appendHoverText(stack, null, components, TooltipFlag.NORMAL);
        return components.stream().map(Component::getString).toList();
    }

    private static CompoundTag productNbt(String strainId, String grade) {
        CompoundTag tag = new CompoundTag();
        tag.putString("strain_id", strainId);
        tag.putString("grade", grade);
        return tag;
    }

    private static <T> T codecRoundTrip(Codec<T> codec, T value) {
        var encoded = codec.encodeStart(NbtOps.INSTANCE, value).result().orElseThrow();
        return codec.parse(NbtOps.INSTANCE, encoded).result().orElseThrow();
    }
}


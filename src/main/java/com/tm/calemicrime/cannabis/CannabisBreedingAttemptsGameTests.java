package com.tm.calemicrime.cannabis;

import com.mojang.authlib.GameProfile;
import com.tm.calemicrime.blockentity.BlockEntityCannabis;
import com.tm.calemicrime.init.InitDataComponents;
import com.tm.calemicrime.init.InitItems;
import com.tm.calemicrime.item.ItemCannabisSeed;
import com.tm.calemicrime.main.CCReference;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Tests for Breeding Attempts: the provenance counter of the current named cultivar line.
 *
 * <p>Rules under test: foundation/directly-created lines start at 0; ordinary same-strain
 * selective breeding (A + A -> A + A) gives both offspring max(parents) + 1; a successful named
 * discovery (A + B -> Z or A + A -> Z) resets both Z siblings to 0; a failed discovery
 * (A + B -> A + B) preserves each offspring's own parent's value; a failed self-recipe
 * (A + A -> A + A) is a selective-breeding generation (max + 1); a no-recipe A + B cross
 * preserves each parent's value. The value is history only: it must not affect lineage,
 * Quality, genetics, or Tier, and it must survive every persistence path.
 */
@GameTestHolder(CCReference.MOD_ID)
@PrefixGameTestTemplate(false)
public class CannabisBreedingAttemptsGameTests {

    private static final BlockPos SOIL = new BlockPos(2, 1, 2);
    private static final BlockPos ROOT = SOIL.above();

    private CannabisBreedingAttemptsGameTests() {
    }

    // ------------------------------------------------------------------
    // Propagation / reset rules
    // ------------------------------------------------------------------

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void foundationAndAcquiredStrainsStartWithZeroAttempts(GameTestHelper helper) {
        for (String id : List.of("afghani", "thai", "haze", "blueberry", "skunk_1",
                "northern_lights_5", "blue_dream")) {
            helper.assertValueEqual(CannabisGenetics.pure(id).breedingAttempts(), 0,
                    "Foundation/acquired seed " + id + " must start with zero breeding attempts");
        }
        helper.assertValueEqual(CannabisGenetics.defaultGenetics().breedingAttempts(), 0,
                "The default legacy line must start with zero breeding attempts");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void sameStrainSelectiveBreedingIncrementsToOneAttempt(GameTestHelper helper) {
        // Haze has no self-recipe: a haze + haze pair is ordinary selective breeding.
        CannabisBreeding.PairOutcome outcome = CannabisBreeding.generatePairOutcome(
                new CannabisBreedingGameTests.RollingRandom(101), CannabisCatalog.server(),
                CannabisGenetics.pure("haze"), CannabisGenetics.pure("haze"));
        helper.assertValueEqual(outcome.kind(), CannabisBreeding.OutcomeKind.SELECTIVE,
                "Same-cultivar breeding without a self-recipe must be selective");
        helper.assertValueEqual(outcome.sibling0().strainId(), "haze",
                "Selective offspring changed the cultivar identity");
        helper.assertValueEqual(outcome.sibling0().breedingAttempts(), 1,
                "Selective offspring of two first-round lines must record attempt 1");
        helper.assertValueEqual(outcome.sibling1().breedingAttempts(), 1,
                "The second selective sibling must record attempt 1");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void selectiveBreedingTakesMaximumParentAttemptsPlusOne(GameTestHelper helper) {
        CannabisGenetics a = CannabisGenetics.pure("haze").withBreedingAttempts(4);
        CannabisGenetics b = CannabisGenetics.pure("haze").withBreedingAttempts(7);
        CannabisBreeding.PairOutcome outcome = CannabisBreeding.generatePairOutcome(
                new CannabisBreedingGameTests.RollingRandom(102), CannabisCatalog.server(), a, b);
        helper.assertValueEqual(outcome.kind(), CannabisBreeding.OutcomeKind.SELECTIVE,
                "Same-cultivar breeding without a self-recipe must be selective");
        helper.assertValueEqual(outcome.sibling0().breedingAttempts(), 8,
                "Attempts must be max(parents) + 1 (max(4, 7) + 1 = 8)");
        helper.assertValueEqual(outcome.sibling1().breedingAttempts(), 8,
                "The second sibling must also take max(parents) + 1");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void repeatedSelectiveBreedingIncrementsOneRoundPerGeneration(GameTestHelper helper) {
        CannabisGenetics line = CannabisGenetics.pure("haze");
        helper.assertValueEqual(line.breedingAttempts(), 0, "Test setup: foundation line must be at 0");
        for (int generation = 1; generation <= 4; generation++) {
            line = CannabisBreeding.generatePairOutcome(
                    new CannabisBreedingGameTests.RollingRandom(1000L + generation),
                    CannabisCatalog.server(), line, line).sibling0();
            helper.assertValueEqual(line.strainId(), "haze",
                    "Generation " + generation + " lost the cultivar identity");
            helper.assertValueEqual(line.breedingAttempts(), generation,
                    "Generation " + generation + " must record exactly " + generation + " attempts");
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void successfulDiscoveryResetsBothSiblingsToZeroAttempts(GameTestHelper helper) {
        // A + B -> Z: both Z siblings start a new selective-breeding line at 0.
        CannabisGenetics a = CannabisGenetics.pure("blueberry").withBreedingAttempts(3);
        CannabisGenetics b = CannabisGenetics.pure("haze").withBreedingAttempts(5);
        CannabisBreeding.PairOutcome discovery = CannabisBreedingGameTests.forcedSuccessOutcome(a, b, 201);
        helper.assertValueEqual(discovery.kind(), CannabisBreeding.OutcomeKind.DISCOVERY_SUCCESS,
                "The forced roll must discover");
        helper.assertValueEqual(discovery.discoveredStrainId(), "blue_dream",
                "The wrong catalogue result was discovered");
        helper.assertValueEqual(discovery.sibling0().breedingAttempts(), 0,
                "A newly discovered Z line must start with zero attempts");
        helper.assertValueEqual(discovery.sibling1().breedingAttempts(), 0,
                "The second Z sibling must also start with zero attempts");

        // A + A -> Z (self-recipe): the same reset applies.
        CannabisGenetics s1 = CannabisGenetics.pure("skunk_1").withBreedingAttempts(2);
        CannabisGenetics s2 = CannabisGenetics.pure("skunk_1").withBreedingAttempts(9);
        CannabisBreeding.PairOutcome self = CannabisBreedingGameTests.forcedSuccessOutcome(s1, s2, 202);
        helper.assertValueEqual(self.discoveredStrainId(), "cheese",
                "The self-recipe discovery produced the wrong cultivar");
        helper.assertValueEqual(self.sibling0().breedingAttempts(), 0,
                "A self-recipe discovery must reset attempts to zero");
        helper.assertValueEqual(self.sibling1().breedingAttempts(), 0,
                "The second self-recipe discovery sibling must reset to zero");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void failedDiscoveryPreservesEachParentAttempts(GameTestHelper helper) {
        // blueberry x haze has a recipe (blue_dream); force the roll to fail: A + B -> A + B.
        CannabisGenetics a = CannabisGenetics.pure("blueberry").withBreedingAttempts(3);
        CannabisGenetics b = CannabisGenetics.pure("haze").withBreedingAttempts(5);
        CannabisBreeding.PairOutcome failed = CannabisBreedingGameTests.forcedFailureOutcome(a, b, 301);
        helper.assertValueEqual(failed.kind(), CannabisBreeding.OutcomeKind.PARENTAL,
                "The forced failure must produce the parental outcome");
        helper.assertValueEqual(failed.sibling0().strainId(), "blueberry",
                "Sibling 0 must keep the first parent's identity");
        helper.assertValueEqual(failed.sibling1().strainId(), "haze",
                "Sibling 1 must keep the second parent's identity");
        helper.assertValueEqual(failed.sibling0().breedingAttempts(), 3,
                "The blueberry offspring must inherit the blueberry parent's attempts unchanged");
        helper.assertValueEqual(failed.sibling1().breedingAttempts(), 5,
                "The haze offspring must inherit the haze parent's attempts unchanged");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void failedSelfRecipeIncrementsAsSelectiveBreeding(GameTestHelper helper) {
        // skunk_1 + skunk_1 -> cheese is a self-recipe; force the roll to fail: A + A -> A + A.
        // That is NOT a discovery - it is an ordinary selective-breeding generation.
        CannabisGenetics a = CannabisGenetics.pure("skunk_1").withBreedingAttempts(4);
        CannabisGenetics b = CannabisGenetics.pure("skunk_1").withBreedingAttempts(7);
        CannabisBreeding.PairOutcome failed = CannabisBreedingGameTests.forcedFailureOutcome(a, b, 401);
        helper.assertValueEqual(failed.kind(), CannabisBreeding.OutcomeKind.PARENTAL,
                "The forced self-recipe failure must produce the parental outcome");
        helper.assertValueEqual(failed.sibling0().strainId(), "skunk_1",
                "A failed self-recipe must keep the parents' identity");
        helper.assertValueEqual(failed.sibling0().breedingAttempts(), 8,
                "A failed self-recipe must increment as selective breeding (max(4, 7) + 1 = 8)");
        helper.assertValueEqual(failed.sibling1().breedingAttempts(), 8,
                "The second failed self-recipe sibling must also increment");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void noRecipeCrossPreservesEachParentAttempts(GameTestHelper helper) {
        // northern_lights_5 x blue_dream has no recipe: no roll at all.
        CannabisGenetics a = CannabisGenetics.pure("northern_lights_5").withBreedingAttempts(2);
        CannabisGenetics b = CannabisGenetics.pure("blue_dream").withBreedingAttempts(6);
        CannabisBreedingGameTests.RollingRandom rolling = new CannabisBreedingGameTests.RollingRandom(501);
        CannabisBreeding.PairOutcome noRecipe = CannabisBreeding.generatePairOutcome(
                rolling, CannabisCatalog.server(), a, b);
        helper.assertValueEqual(noRecipe.kind(), CannabisBreeding.OutcomeKind.PARENTAL,
                "A no-recipe cross must produce the parental outcome");
        helper.assertValueEqual(rolling.rollsBeforeFirstBoolean, 0,
                "A no-recipe cross must perform no discovery roll");
        helper.assertValueEqual(noRecipe.sibling0().breedingAttempts(), 2,
                "The northern_lights_5 offspring must keep its own parent's attempts");
        helper.assertValueEqual(noRecipe.sibling1().breedingAttempts(), 6,
                "The blue_dream offspring must keep its own parent's attempts");
        helper.succeed();
    }

    // ------------------------------------------------------------------
    // Persistence
    // ------------------------------------------------------------------

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void attemptsSurviveCodecAndComponentRoundTrips(GameTestHelper helper) {
        CannabisGenetics genetics = CannabisGenetics.pure("haze").withBreedingAttempts(12);
        helper.assertValueEqual(genetics.breedingAttempts(), 12, "Test setup: expected 12 attempts");

        // NBT / codec round-trip.
        var encoded = CannabisGenetics.CODEC.encodeStart(NbtOps.INSTANCE, genetics).result().orElseThrow();
        CannabisGenetics restored = CannabisGenetics.CODEC.parse(NbtOps.INSTANCE, encoded).result().orElseThrow();
        helper.assertTrue(restored.equals(genetics),
                "The NBT codec round-trip changed the genetics");
        helper.assertValueEqual(restored.breedingAttempts(), 12,
                "The NBT codec round-trip lost the breeding attempts");

        // Network / stream round-trip.
        ByteBuf buffer = Unpooled.buffer();
        try {
            CannabisGenetics.STREAM_CODEC.encode(buffer, genetics);
            CannabisGenetics network = CannabisGenetics.STREAM_CODEC.decode(buffer);
            helper.assertTrue(network.equals(genetics),
                    "The network codec round-trip changed the genetics");
            helper.assertValueEqual(network.breedingAttempts(), 12,
                    "The network codec round-trip lost the breeding attempts");
        }
        finally {
            buffer.release();
        }

        // ItemStack component round-trip (seeds persist through the genetics component).
        ItemStack seed = CannabisStacks.seed(genetics);
        CannabisGenetics onSeed = seed.get(InitDataComponents.CANNABIS_GENETICS.get());
        helper.assertTrue(onSeed.equals(genetics),
                "The seed's genetics component changed the genetics");
        helper.assertValueEqual(onSeed.breedingAttempts(), 12,
                "The seed's genetics component lost the breeding attempts");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void plantSaveLoadPreservesAttempts(GameTestHelper helper) {
        helper.setBlock(SOIL, Blocks.FARMLAND);
        helper.setBlock(ROOT, InitItems.CANNABIS.get());
        BlockEntityCannabis plant = helper.getBlockEntity(ROOT);
        plant.initialize(CannabisGenetics.pure("blueberry").withBreedingAttempts(9),
                helper.getLevel().getRandom());
        plant.syncSections(helper.getLevel());

        CompoundTag saved = plant.saveWithoutMetadata(helper.getLevel().registryAccess());
        helper.assertValueEqual(saved.getCompound("Genetics").getInt("BreedingAttempts"), 9,
                "The plant NBT did not persist the breeding attempts");

        plant.loadWithComponents(saved, helper.getLevel().registryAccess());
        helper.assertValueEqual(plant.genetics().breedingAttempts(), 9,
                "The plant reload lost the breeding attempts");
        helper.assertValueEqual(plant.genetics().strainId(), "blueberry",
                "The plant reload changed the cultivar identity");

        helper.setBlock(ROOT, Blocks.AIR);
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void missingOrNegativeAttemptsSafelyDecodeAsZero(GameTestHelper helper) {
        // A missing persisted value decodes as 0.
        com.mojang.serialization.DataResult<CannabisGenetics> missing = CannabisGenetics.decode("haze", "haze", "",
                Optional.of(100), null, null, null, Optional.empty());
        helper.assertTrue(missing.result().isPresent(),
                "A missing breeding attempts value must still decode");
        helper.assertValueEqual(missing.result().orElseThrow().breedingAttempts(), 0,
                "A missing breeding attempts value must decode as 0");

        // A malformed negative value clamps to 0.
        com.mojang.serialization.DataResult<CannabisGenetics> negative = CannabisGenetics.decode("haze", "haze", "",
                Optional.of(100), null, null, null, Optional.of(-7));
        helper.assertValueEqual(negative.result().orElseThrow().breedingAttempts(), 0,
                "A negative persisted value must clamp to 0");

        // The NBT codec accepts a compound tag without the key at all.
        CompoundTag tag = new CompoundTag();
        tag.putString("primary", "haze");
        var parsed = CannabisGenetics.CODEC.parse(NbtOps.INSTANCE, tag).result();
        helper.assertTrue(parsed.isPresent(),
                "An old-format genetics compound (no breeding_attempts key) must still parse");
        helper.assertValueEqual(parsed.orElseThrow().breedingAttempts(), 0,
                "Old-format genetics must decode with zero attempts");

        // The record constructor clamps a negative value as well.
        helper.assertValueEqual(new CannabisGenetics("haze", "haze", "", 100, -3, null, null, List.of())
                        .breedingAttempts(), 0,
                "A negative attempts value must never survive construction");
        helper.succeed();
    }

    // ------------------------------------------------------------------
    // Inertness + display
    // ------------------------------------------------------------------

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void attemptsDoNotChangeLineageOrQuality(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        CannabisGenetics base = CannabisBreedingGameTests.forcedSuccessOutcome(
                CannabisGenetics.pure("blueberry"), CannabisGenetics.pure("haze"), 701).sibling0();
        helper.assertValueEqual(base.strainId(), "blue_dream", "Test setup: the discovery failed");
        helper.assertValueEqual(base.breedingAttempts(), 0, "Test setup: the discovery must reset attempts");

        CannabisGenetics drifted = base.withBreedingAttempts(7);
        helper.assertTrue(base.lineage().equals(drifted.lineage()),
                "Breeding attempts altered the stored lineage");
        helper.assertValueEqual(base.genome(), drifted.genome(),
                "Breeding attempts altered the genome");
        helper.assertValueEqual(base.stability(), drifted.stability(),
                "Breeding attempts altered the consistency");
        helper.assertTrue(base.contributors().equals(drifted.contributors()),
                "Breeding attempts altered the contributors");
        helper.assertValueEqual(CannabisQuality.assess(base, catalogue),
                CannabisQuality.assess(drifted, catalogue),
                "Breeding attempts changed the Quality assessment");
        helper.assertValueEqual(base.phenotype(), drifted.phenotype(),
                "Breeding attempts changed the phenotype");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void tooltipAndInspectShowBreedingAttempts(GameTestHelper helper) throws Exception {
        // A selective-bred haze line (attempts 1) must show the Breeding Attempts line in the
        // concise tooltip, without the shift-expanded genetics section duplicating it.
        CannabisGenetics line = CannabisBreeding.generatePairOutcome(
                new CannabisBreedingGameTests.RollingRandom(801), CannabisCatalog.server(),
                CannabisGenetics.pure("haze"), CannabisGenetics.pure("haze")).sibling0();
        helper.assertValueEqual(line.breedingAttempts(), 1, "Test setup: the line must be at attempt 1");

        ItemStack seed = CannabisStacks.seed(line);
        // The tooltip reads the real client keyboard; a headless GameTest world has no keyboard,
        // so the Shift view is injected through the item's test seam.
        try {
            ItemCannabisSeed.setShiftHeldForTests(true);
            List<Component> advanced = new ArrayList<>();
            InitItems.CANNABIS_SEEDS.get().appendHoverText(seed, null, advanced, TooltipFlag.NORMAL);
            List<String> shifted = advanced.stream().map(Component::getString).toList();
            helper.assertValueEqual(shifted.stream().filter(l -> l.startsWith("Breeding Attempts")).count(), 1L,
                    "The shift seed tooltip must show exactly one Breeding Attempts line (no duplication): " + shifted);
        }
        finally {
            ItemCannabisSeed.setShiftHeldForTests(null);
        }

        List<Component> normal = new ArrayList<>();
        InitItems.CANNABIS_SEEDS.get().appendHoverText(seed, null, normal, TooltipFlag.NORMAL);
        List<String> concise = normal.stream().map(Component::getString).toList();
        helper.assertTrue(concise.stream().anyMatch(l -> l.startsWith("Breeding Attempts: 1")),
                "The concise seed tooltip is missing the Breeding Attempts line: " + concise);

        // /cannabis inspect must report the value for a plant carrying it.
        helper.setBlock(SOIL, Blocks.FARMLAND);
        helper.setBlock(ROOT, InitItems.CANNABIS.get());
        BlockEntityCannabis plant = helper.getBlockEntity(ROOT);
        plant.initialize(CannabisGenetics.pure("blueberry").withBreedingAttempts(9),
                helper.getLevel().getRandom());
        plant.syncSections(helper.getLevel());

        ServerLevel level = helper.getLevel();
        ServerPlayer player = new ServerPlayer(level.getServer(), level,
                new GameProfile(UUID.randomUUID(), "GameTest"), ClientInformation.createDefault());
        BlockPos absRoot = helper.absolutePos(ROOT);
        player.moveTo(absRoot.getX() + 0.5D, absRoot.getY() + 4.0D, absRoot.getZ() + 0.5D, 0.0F, 90.0F);
        List<String> messages = new ArrayList<>();
        CommandSourceStack source = new CommandSourceStack(new CommandSource() {
            @Override
            public void sendSystemMessage(Component message) {
                messages.add(message.getString());
            }

            @Override
            public boolean acceptsSuccess() {
                return true;
            }

            @Override
            public boolean acceptsFailure() {
                return true;
            }

            @Override
            public boolean shouldInformAdmins() {
                return false;
            }
        }, player.position(), player.getRotationVector(), level, 2, "GameTest",
                Component.literal("GameTest"), level.getServer(), player);
        com.mojang.brigadier.CommandDispatcher<CommandSourceStack> dispatcher =
                level.getServer().getCommands().getDispatcher();
        int result = dispatcher.execute(dispatcher.parse("cannabis inspect", source));
        helper.assertValueEqual(result, 1, "/cannabis inspect failed on a valid plant");
        helper.assertTrue(messages.stream().anyMatch(m -> m.startsWith("Breeding Attempts: 9")),
                "/cannabis inspect is missing the Breeding Attempts line: " + messages);

        helper.setBlock(ROOT, Blocks.AIR);
        helper.succeed();
    }
}

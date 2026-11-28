package com.tm.calemicrime.cannabis;

import com.tm.calemicrime.block.BlockCannabis;
import com.tm.calemicrime.blockentity.BlockEntityCannabis;
import com.tm.calemicrime.init.InitDataComponents;
import com.tm.calemicrime.init.InitItems;
import com.tm.calemicrime.item.ItemCannabisSeed;
import com.tm.calemicrime.main.CCReference;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import com.mojang.authlib.GameProfile;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

import java.util.Set;
import java.util.UUID;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * GameTests for the player-facing layer: seed tooltips (concise normal, detailed shift),
 * /cannabis inspect on the new data model, and the removal of the manual pollination hooks and
 * the F/S/BX terminology.
 */
@GameTestHolder(CCReference.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CannabisTooltipInspectGameTests {

    private static final BlockPos SOIL = new BlockPos(2, 1, 2);
    private static final BlockPos ROOT = SOIL.above();

    private CannabisTooltipInspectGameTests() {
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void seedTooltipShowsTierAndQualityWithoutRawAlleles(GameTestHelper helper) {
        ItemStack namedSeed = CannabisStacks.seed("blueberry");
        List<String> normal = tooltip(namedSeed, helper, false, false);
        List<String> shifted = tooltip(namedSeed, helper, true, false);
        List<String> ctrlOnly = tooltip(namedSeed, helper, false, true);

        helper.assertTrue(normal.stream().anyMatch(line -> line.startsWith("Tier")),
                "A named cultivar seed tooltip is missing its Tier line: " + normal);
        helper.assertTrue(normal.stream().anyMatch(line -> line.startsWith("Breeder score: Standard")),
                "A canonical cultivar seed tooltip is missing its Standard quality line: " + normal);
        helper.assertTrue(normal.stream().anyMatch(line -> line.startsWith("Breeding Attempts: 0")),
                "The concise seed tooltip is missing the Breeding Attempts line: " + normal);
        helper.assertTrue(normal.stream().anyMatch(line -> line.equals("Hold Shift for genetics")),
                "The concise seed tooltip is missing the Shift genetics hint: " + normal);
        helper.assertTrue(normal.stream().anyMatch(line -> line.equals("Hold Ctrl + Shift for lineage")),
                "The concise seed tooltip is missing the Ctrl + Shift lineage hint: " + normal);
        helper.assertFalse(normal.stream().anyMatch(line -> line.contains("Yield:")),
                "The concise tooltip leaked shift-only detail");

        for (String expected : List.of("Yield:", "Growth time:", "Flowering time:",
                "THC potential:", "Height:", "Consistency:")) {
            helper.assertTrue(shifted.stream().anyMatch(line -> line.startsWith(expected)),
                    "The shift tooltip is missing " + expected + ": " + shifted);
        }
        helper.assertValueEqual(shifted.stream().filter(line -> line.startsWith("Breeding Attempts")).count(), 1L,
                "The shift tooltip duplicated the Breeding Attempts line: " + shifted);
        helper.assertFalse(shifted.stream().anyMatch(line -> line.startsWith("Lineage")),
                "The shift tooltip leaked the Ctrl + Shift-only lineage section: " + shifted);
        helper.assertFalse(ctrlOnly.stream().anyMatch(line -> line.startsWith("Lineage")),
                "Ctrl alone must not reveal the Ctrl + Shift-only lineage section: " + ctrlOnly);
        helper.assertFalse(ctrlOnly.stream().anyMatch(line -> line.startsWith("Yield:")),
                "Ctrl alone must not reveal the Shift-only genetics section: " + ctrlOnly);
        helper.assertTrue(shifted.stream().noneMatch(line -> line.startsWith("Generation"))
                        && shifted.stream().noneMatch(line -> line.startsWith("Backcross")),
                "The tooltip still shows removed F/S/BX presentation");
        helper.assertTrue(normal.stream().noneMatch(line -> line.contains("thc_a") || line.contains("allele")),
                "The tooltip leaked raw allele data");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void ctrlShiftRevealsTheFullStoredLineageInOrder(GameTestHelper helper) {
        // Two-generation route: Blueberry × Haze → Blue Dream, then Blue Dream × Granddaddy
        // Purple → Purple Dream. The tooltip must show the stored steps, in breeding order,
        // with catalogue display names.
        CannabisGenetics dream = CannabisBreedingGameTests.forcedSuccessOutcome(
                CannabisGenetics.pure("blueberry"), CannabisGenetics.pure("haze"), 311).sibling0();
        helper.assertValueEqual(dream.strainId(), "blue_dream", "Test setup: the first discovery failed");
        CannabisGenetics purple = CannabisBreedingGameTests.forcedSuccessOutcome(
                dream, CannabisGenetics.pure("granddaddy_purple"), 312).sibling0();
        helper.assertValueEqual(purple.strainId(), "purple_dream", "Test setup: the second discovery failed");
        helper.assertValueEqual(purple.lineage().size(), 2, "Test setup: the route must have two steps");
        ItemStack seed = CannabisStacks.seed(purple);

        List<String> shiftOnly = tooltip(seed, helper, true, false);
        helper.assertFalse(shiftOnly.stream().anyMatch(line -> line.startsWith("Lineage")),
                "The shift view leaked the Ctrl + Shift-only lineage section: " + shiftOnly);

        List<String> ctrlShift = learnedTooltip(seed, helper);
        int first = indexOfLine(ctrlShift, "Blueberry × Haze → Blue Dream");
        int second = indexOfLine(ctrlShift, "Blue Dream × Granddaddy Purple → Purple Dream");
        helper.assertTrue(first >= 0,
                "The Ctrl + Shift tooltip is missing the first stored lineage step: " + ctrlShift);
        helper.assertTrue(second >= 0,
                "The Ctrl + Shift tooltip is missing the second stored lineage step: " + ctrlShift);
        helper.assertTrue(second > first,
                "The Ctrl + Shift lineage steps are out of breeding order: " + ctrlShift);
        helper.assertFalse(ctrlShift.stream().anyMatch(line -> line.contains("blue_dream")
                        || line.contains("purple_dream") || line.contains("granddaddy_purple")
                        || line.contains("blueberry") || line.contains("haze")),
                "The lineage view dumped raw strain ids instead of display names: " + ctrlShift);
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void emptyLineageShowsTheFoundationMessage(GameTestHelper helper) {
        ItemStack seed = CannabisStacks.seed("blueberry");
        List<String> ctrlShift = learnedTooltip(seed, helper);
        helper.assertTrue(ctrlShift.stream()
                        .anyMatch(line -> line.equals("Lineage: Foundation / No breeding history")),
                "An empty lineage must show the foundation / no-history message: " + ctrlShift);
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void harvestedReplacementSeedKeepsTooltipGenetics(GameTestHelper helper) {
        BlockPos soil = new BlockPos(6, 1, 2);
        BlockPos root = soil.above();
        BlockEntityCannabis plant = placePlantAt(helper, soil, root,
                CannabisGenetics.pure("blueberry").withBreedingAttempts(2));
        helper.assertTrue(plant.forceStage(helper.getLevel(), CannabisStage.READY),
                "Test setup: could not ready the planted organism");

        Set<UUID> before = CannabisGeneticsTestUtil.trackedItemUuids(helper);
        harvestWithShears(helper, root);
        ItemStack seed = droppedSeed(helper, before);
        helper.assertTrue(seed != null, "The harvest did not emit a replacement seed");
        CannabisGenetics harvested = seed.get(InitDataComponents.CANNABIS_GENETICS.get());
        helper.assertTrue(harvested != null,
                "The harvested replacement seed lost its CANNABIS_GENETICS component");
        helper.assertValueEqual(harvested.strainId(), "blueberry",
                "The harvested seed changed the cultivar identity");
        helper.assertValueEqual(harvested.breedingAttempts(), 2,
                "The harvested seed lost the Breeding Attempts provenance");

        List<String> normal = tooltip(seed, helper, false, false);
        helper.assertTrue(normal.stream().anyMatch(line -> line.startsWith("Tier")),
                "The harvested seed tooltip is missing its Tier line: " + normal);
        helper.assertTrue(normal.stream().anyMatch(line -> line.startsWith("Breeder score:")),
                "The harvested seed tooltip is missing its Quality line: " + normal);
        helper.assertTrue(normal.stream().anyMatch(line -> line.startsWith("Breeding Attempts: 2")),
                "The harvested seed tooltip lost the Breeding Attempts line: " + normal);

        List<String> shifted = tooltip(seed, helper, true, false);
        for (String expected : List.of("Yield:", "Growth time:", "Flowering time:",
                "THC potential:", "Height:", "Consistency:")) {
            helper.assertTrue(shifted.stream().anyMatch(line -> line.startsWith(expected)),
                    "The harvested seed shift tooltip is missing " + expected + ": " + shifted);
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void committedBreedingOffspringSeedKeepsTooltipGeneticsAndLineage(GameTestHelper helper) {
        // Northern Lights #5 × Blue Dream has no discovery recipe, so the locked pair's outcome
        // is deterministically PARENTAL: the committed sibling offspring keeps the first
        // parent's line (including its stored lineage) without consuming a discovery roll.
        CannabisGenetics nl5 = CannabisBreedingGameTests.forcedSuccessOutcome(
                CannabisGenetics.pure("afghani"), CannabisGenetics.pure("thai"), 411).sibling0();
        helper.assertValueEqual(nl5.strainId(), "northern_lights_5", "Test setup: the first discovery failed");
        CannabisGenetics dream = CannabisBreedingGameTests.forcedSuccessOutcome(
                CannabisGenetics.pure("blueberry"), CannabisGenetics.pure("haze"), 412).sibling0();
        helper.assertValueEqual(dream.strainId(), "blue_dream", "Test setup: the second discovery failed");

        BlockPos soilA = new BlockPos(2, 1, 2);
        BlockPos rootA = soilA.above();
        BlockPos soilB = new BlockPos(3, 1, 2);
        BlockPos rootB = soilB.above();
        BlockEntityCannabis a = placePlantAt(helper, soilA, rootA, nl5);
        BlockEntityCannabis b = placePlantAt(helper, soilB, rootB, dream);
        CannabisGeneticsTestUtil.isolateCluster(helper, List.of(rootA, rootB));
        a.forceStage(helper.getLevel(), CannabisStage.FLOWERING);
        b.forceStage(helper.getLevel(), CannabisStage.FLOWERING);
        helper.assertTrue(a.hasPair() && b.hasPair(),
                "Test setup: the adjacent flowering plants did not pair");
        CannabisBreeding.PairOutcome outcome = a.pairOutcome();
        helper.assertValueEqual(outcome.kind(), CannabisBreeding.OutcomeKind.PARENTAL,
                "Test setup: the pair consumed a discovery roll");

        a.forceStage(helper.getLevel(), CannabisStage.READY);
        Set<UUID> before = CannabisGeneticsTestUtil.trackedItemUuids(helper);
        harvestWithShears(helper, rootA);

        ItemStack seed = droppedSeed(helper, before);
        helper.assertTrue(seed != null, "The pair-locked harvest did not emit the committed seed");
        CannabisGenetics offspring = seed.get(InitDataComponents.CANNABIS_GENETICS.get());
        helper.assertTrue(offspring != null,
                "The committed offspring seed lost its CANNABIS_GENETICS component");
        helper.assertValueEqual(offspring, outcome.sibling0(),
                "The harvest did not return the pair's committed sibling offspring");

        List<String> normal = tooltip(seed, helper, false, false);
        helper.assertTrue(normal.stream().anyMatch(line -> line.startsWith("Tier")),
                "The committed offspring tooltip is missing its Tier line: " + normal);
        helper.assertTrue(normal.stream().anyMatch(line -> line.startsWith("Breeder score:")),
                "The committed offspring tooltip is missing its Quality line: " + normal);
        helper.assertTrue(normal.stream().anyMatch(line -> line.startsWith("Breeding Attempts: 0")),
                "The committed offspring tooltip is missing the Breeding Attempts line: " + normal);
        List<String> shifted = tooltip(seed, helper, true, false);
        helper.assertTrue(shifted.stream().anyMatch(line -> line.startsWith("Yield:")),
                "The committed offspring shift tooltip is missing the detailed genetics: " + shifted);

        List<String> ctrlShift = learnedTooltip(seed, helper);
        helper.assertTrue(ctrlShift.stream()
                        .anyMatch(line -> line.equals("Afghani × Thai → Northern Lights #5")),
                "The committed offspring must expose its stored lineage: " + ctrlShift);
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void crossOffspringTooltipShowsNamedIdentityAndFullConsistency(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        // A failed discovery roll: sibling 0 keeps the first parent's named identity, so the
        // seed behaves like any named strain in its tooltip (Tier + Quality, full consistency).
        CannabisGenetics sibling = CannabisBreedingGameTests.forcedFailureOutcome(
                        CannabisGenetics.pure("blueberry"), CannabisGenetics.pure("haze"), 777)
                .sibling0();
        helper.assertValueEqual(sibling.strainId(), "blueberry",
                "Test setup: the cross offspring must keep the blueberry identity");
        ItemStack seed = CannabisStacks.seed(sibling);

        List<String> normal = tooltip(seed, helper, false, false);
        List<String> shifted = tooltip(seed, helper, true, false);

        helper.assertTrue(normal.stream().anyMatch(line -> line.startsWith("Tier")),
                "A named cross offspring must display its catalogue Tier: " + normal);
        helper.assertTrue(normal.stream().anyMatch(line -> line.startsWith("Breeder score:")),
                "The cross offspring tooltip is missing its quality line: " + normal);
        helper.assertTrue(shifted.stream().anyMatch(line -> line.startsWith("Consistency: 100%")),
                "The cross offspring tooltip must show full consistency: " + shifted);
        helper.assertTrue(shifted.stream().noneMatch(line -> line.startsWith("Lineage:")),
                "A named cross offspring must not show a procedural lineage line: " + shifted);
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void inspectReportsTheNewDataModel(GameTestHelper helper) throws Exception {
        helper.setBlock(SOIL, Blocks.FARMLAND);
        helper.setBlock(ROOT, InitItems.CANNABIS.get());
        BlockEntityCannabis plant = helper.getBlockEntity(ROOT);
        plant.initialize(CannabisGenetics.pure("blueberry"), helper.getLevel().getRandom());
        plant.syncSections(helper.getLevel());

        // GameTestHelper's mock player is a bare Player subclass, and the command requires a real
        // ServerPlayer for getPlayerOrException; build one directly. It has no network
        // connection, so the command source swallows the command's chat replies.
        ServerLevel level = helper.getLevel();
        ServerPlayer player = new ServerPlayer(level.getServer(), level,
                new GameProfile(UUID.randomUUID(), "GameTest"), ClientInformation.createDefault());
        // The player lives in world space: stand directly above the plant's absolute root position
        // and look straight down at the block's centre - a raycast that cannot miss. (In this
        // build a positive xRot looks down; -90 would aim at the sky.)
        BlockPos absRoot = helper.absolutePos(ROOT);
        player.moveTo(absRoot.getX() + 0.5D, absRoot.getY() + 4.0D, absRoot.getZ() + 0.5D, 0.0F, 90.0F);
        CommandSourceStack source = new CommandSourceStack(new CommandSource() {
            @Override
            public void sendSystemMessage(Component message) {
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
        int result = runCommand(helper, source, "cannabis inspect");
        helper.assertValueEqual(result, 1, "/cannabis inspect failed on a valid plant");
        // A non-staff player outside their own (or an allied) rented plot may not read the plant.
        int outsider = runCommand(helper, source.withPermission(0), "cannabis inspect");
        helper.assertValueEqual(outsider, 0, "/cannabis inspect worked outside the player's own or allied plot");

        helper.setBlock(ROOT, Blocks.AIR);
        int empty = runCommand(helper, source, "cannabis inspect");
        helper.assertValueEqual(empty, 0, "/cannabis inspect succeeded without a targeted plant");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void noManualPollinationHooksSurvive(GameTestHelper helper) {
        helper.assertFalse(declaresMethod(BlockCannabis.class, "useWithoutItem"),
                "BlockCannabis still overrides useWithoutItem (manual self-pollination hook)");
        helper.assertFalse(declaresMethod(BlockEntityCannabis.class, "pollenDonor"),
                "The pollen donor API still exists");
        helper.assertFalse(declaresMethod(BlockEntityCannabis.class, "setPollenDonor"),
                "The pollen donor API still exists");
        helper.assertFalse(declaresMethod(BlockEntityCannabis.class, "isSelfPollinated"),
                "The self-pollination API still exists");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void noFsBxTerminationSurvivesInPlayerFacingNames(GameTestHelper helper) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        java.util.function.Predicate<String> removedTerm = line ->
                line.matches(".*\\bF\\d+\\b.*") || line.matches(".*\\bS\\d+\\b.*") || line.matches(".*\\bBX\\d+\\b.*");

        // Selective same-cultivar, forced discovery success, forced discovery failure, and a plain
        // procedural cross must all present clean names.
        List<CannabisGenetics> lines = new ArrayList<>();
        lines.add(CannabisBreeding.generatePairOutcome(
                CannabisGeneticsTestUtil.recombinationRandom(11), catalogue,
                CannabisGenetics.pure("skunk_1"), CannabisGenetics.pure("skunk_1")).sibling0());
        CannabisBreedingGameTests.RollingRandom success = new CannabisBreedingGameTests.RollingRandom(12);
        success.firstDouble = 0.0D;
        lines.add(CannabisBreeding.generatePairOutcome(
                success, catalogue, CannabisGenetics.pure("blueberry"), CannabisGenetics.pure("haze")).sibling0());
        CannabisBreedingGameTests.RollingRandom failure = new CannabisBreedingGameTests.RollingRandom(13);
        failure.firstDouble = 2.0D;
        lines.add(CannabisBreeding.generatePairOutcome(
                failure, catalogue, CannabisGenetics.pure("blueberry"), CannabisGenetics.pure("haze")).sibling0());
        lines.add(CannabisGenetics.pure("blueberry"));

        for (CannabisGenetics line : lines) {
            helper.assertFalse(removedTerm.test(line.displayName(catalogue)),
                    "A player-facing line name still carries removed terminology: " + line.displayName(catalogue));
            helper.assertFalse(removedTerm.test(line.consistencyLabel()),
                    "The consistency label still carries removed terminology: " + line.consistencyLabel());
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void noLegacyFieldsArePersistedByPlants(GameTestHelper helper) {
        helper.setBlock(SOIL, Blocks.FARMLAND);
        helper.setBlock(ROOT, InitItems.CANNABIS.get());
        BlockEntityCannabis plant = helper.getBlockEntity(ROOT);
        plant.initialize(CannabisGenetics.pure("blueberry"), helper.getLevel().getRandom());
        plant.syncSections(helper.getLevel());
        plant.forceStage(helper.getLevel(), CannabisStage.FLOWERING);

        CompoundTag saved = plant.saveWithoutMetadata(helper.getLevel().registryAccess());
        CompoundTag genetics = saved.getCompound("Genetics");
        helper.assertFalse(genetics.contains("Generation"),
                "Plant NBT still persists the removed Generation field");
        helper.assertFalse(genetics.contains("BackcrossTarget"),
                "Plant NBT still persists the removed BackcrossTarget field");
        helper.assertTrue(genetics.contains("Stability") && genetics.contains("Genome"),
                "Plant NBT lost its current identity fields");
        helper.succeed();
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    /**
     * Renders the seed tooltip with the given modifier-key state. The tooltip reads the REAL
     * client keyboard in production; a headless GameTest world has no keyboard, so the states
     * are injected through the item's test seams and always restored afterwards.
     */
    private static List<String> tooltip(ItemStack stack, GameTestHelper helper, boolean shift, boolean ctrl) {
        try {
            ItemCannabisSeed.setShiftHeldForTests(shift);
            ItemCannabisSeed.setCtrlHeldForTests(ctrl);
            List<Component> components = new ArrayList<>();
            InitItems.CANNABIS_SEEDS.get().appendHoverText(stack, null, components, TooltipFlag.NORMAL);
            return components.stream().map(Component::getString).toList();
        }
        finally {
            ItemCannabisSeed.setShiftHeldForTests(null);
            ItemCannabisSeed.setCtrlHeldForTests(null);
        }
    }

    /** A reader who actually learned the stored routes; gifts are checked separately. */
    private static List<String> learnedTooltip(ItemStack stack,GameTestHelper helper){
        var before=com.tm.calemicrime.cannabis.knowledge.CannabisKnowledgePresentation.view();
        var routes=new java.util.HashMap<String,Float>();
        CannabisStacks.genetics(stack).lineage().forEach(s->routes.put(com.tm.calemicrime.cannabis.knowledge.CannabisAttempt.routeKey(s.parentA(),s.parentB(),s.result()),0.5F));
        try{com.tm.calemicrime.cannabis.knowledge.CannabisKnowledgePresentation.install(new com.tm.calemicrime.cannabis.knowledge.CannabisKnowledgeView(java.util.Set.of(),java.util.Set.of(),routes,java.util.List.of(),java.util.Set.of(),java.util.List.of()));return tooltip(stack,helper,true,true);}
        finally{com.tm.calemicrime.cannabis.knowledge.CannabisKnowledgePresentation.install(before);}
    }

    private static int indexOfLine(List<String> lines, String expected) {
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).equals(expected)) return i;
        }
        return -1;
    }

    private static BlockEntityCannabis placePlantAt(GameTestHelper helper, BlockPos soil, BlockPos root,
                                                    CannabisGenetics genetics) {
        helper.setBlock(soil, Blocks.FARMLAND);
        helper.setBlock(root, InitItems.CANNABIS.get());
        BlockEntityCannabis plant = helper.getBlockEntity(root);
        plant.initialize(genetics, helper.getLevel().getRandom());
        plant.syncSections(helper.getLevel());
        return plant;
    }

    private static void harvestWithShears(GameTestHelper helper, BlockPos root) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHEARS));
        helper.useBlock(root, player);
    }

    private static ItemStack droppedSeed(GameTestHelper helper, Set<UUID> before) {
        for (ItemEntity entity : CannabisGeneticsTestUtil.newTrackedItems(helper, before)) {
            if (entity.getItem().is(InitItems.CANNABIS_SEEDS.get())) {
                return entity.getItem();
            }
        }
        return null;
    }

    private static int runCommand(GameTestHelper helper, CommandSourceStack source, String command)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        com.mojang.brigadier.CommandDispatcher<CommandSourceStack> dispatcher =
                helper.getLevel().getServer().getCommands().getDispatcher();
        return dispatcher.execute(dispatcher.parse(command, source));
    }

    private static boolean declaresMethod(Class<?> type, String name) {
        for (java.lang.reflect.Method method : type.getDeclaredMethods()) {
            if (method.getName().equals(name)) return true;
        }
        return false;
    }
}


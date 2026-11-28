package com.tm.calemicrime.command;

import com.ashley.cplots.api.Location;
import com.ashley.cplots.api.util.RegionProfile;
import com.ashley.cplots.api.util.RegionRuleSet.RuleOverrideType;
import com.ashley.cplots.api.util.helper.RegionHelper;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@GameTestHolder("calemicrime_unstuck")
@PrefixGameTestTemplate(false)
public final class UnstuckTeleportTests {
    @GameTest(templateNamespace = "calemicrime_unstuck", template = "empty", skyAccess = true, setupTicks = 2)
    public static void nearestLocalSurfaceWorksOutsidePlots(GameTestHelper h) throws Exception {
        ObservedPlayer p = player(h);
        BlockPos origin = p.blockPosition();
        surface(h, origin.east(2));
        surface(h, origin.east(5));
        Vec3 found = UnstuckTeleport.findDestination(p, p.position());
        h.assertTrue(Vec3.atBottomCenterOf(origin.east(2)).equals(found), "Must select nearest valid surface");
        var dispatcher = h.getLevel().getServer().getCommands().getDispatcher();
        h.assertTrue(dispatcher.execute("crime unstuck", p.createCommandSourceStack()) == 1, "Recovery command can start outside a plot");
        h.assertTrue(!UnstuckTeleport.begin(p), "Duplicate request rejected");
        h.assertTrue(dispatcher.execute("crime unstuck cancel", p.createCommandSourceStack()) == 1, "Cancel command consumes pending recovery");
        h.succeed();
    }

    @GameTest(templateNamespace = "calemicrime_unstuck", template = "empty", skyAccess = true, setupTicks = 2)
    public static void remoteAndHighSurfacesNeverBecomeFallbacks(GameTestHelper h) {
        ObservedPlayer p = player(h);
        surface(h, p.blockPosition().east(17));
        surface(h, p.blockPosition().above(5));
        int loadedBefore = h.getLevel().getChunkSource().getLoadedChunksCount();
        h.assertTrue(UnstuckTeleport.findDestination(p, p.position()) == null, "No long-range or vertical escape");
        h.assertTrue(!UnstuckTeleport.isSafeDestination(p, new BlockPos(1_000_000, p.getBlockY(), 1_000_000)), "Unloaded destination rejected");
        h.assertTrue(h.getLevel().getChunkSource().getLoadedChunksCount() == loadedBefore, "Search must not load chunks");
        for (int depth = 1; depth <= UnstuckTeleport.MIN_SUPPORT_DEPTH; depth++)
            h.getLevel().setBlockAndUpdate(p.blockPosition().above(5).below(depth), Blocks.AIR.defaultBlockState());
        BlockPos edge = p.blockPosition().east(16);
        surface(h, edge);
        h.assertTrue(Vec3.atBottomCenterOf(edge).equals(UnstuckTeleport.findDestination(p, p.position())), "Exact 16-block limit allowed");
        h.succeed();
    }

    @GameTest(templateNamespace = "calemicrime_unstuck", template = "empty", skyAccess = true, setupTicks = 2)
    public static void skyAndStandingClearanceAreMandatory(GameTestHelper h) {
        ObservedPlayer p = player(h);
        BlockPos feet = p.blockPosition().east(2);
        surface(h, feet);
        h.assertTrue(UnstuckTeleport.isSafeDestination(p, feet), "Open stone surface valid: " + diagnostic(p, feet));
        h.getLevel().setBlockAndUpdate(feet.above(3), Blocks.GLASS.defaultBlockState());
        h.assertTrue(!UnstuckTeleport.isSafeDestination(p, feet), "Glass roof must also block open-sky recovery");
        h.getLevel().setBlockAndUpdate(feet.above(3), Blocks.AIR.defaultBlockState());
        h.getLevel().setBlockAndUpdate(feet.above(), Blocks.STONE.defaultBlockState());
        h.assertTrue(!UnstuckTeleport.isSafeDestination(p, feet), "Standing headroom mandatory");
        h.succeed();
    }

    @GameTest(templateNamespace = "calemicrime_unstuck", template = "empty", skyAccess = true, setupTicks = 2)
    public static void fluidsHazardsLeavesAndPartialFloorsAreRejected(GameTestHelper h) {
        ObservedPlayer p = player(h);
        BlockPos feet = p.blockPosition().east(2);
        for (var block : List.of(Blocks.MAGMA_BLOCK, Blocks.CACTUS, Blocks.OAK_LEAVES,
                Blocks.OAK_SLAB, Blocks.WATER, Blocks.LAVA, Blocks.CAMPFIRE, Blocks.POWDER_SNOW)) {
            surface(h, feet);
            h.getLevel().setBlockAndUpdate(feet.below(), block.defaultBlockState());
            h.assertTrue(!UnstuckTeleport.isSafeDestination(p, feet), "Unsafe floor accepted: " + block);
        }
        surface(h, feet);
        h.getLevel().setBlockAndUpdate(feet.east().below(), Blocks.NETHERRACK.defaultBlockState());
        h.getLevel().setBlockAndUpdate(feet.east(), Blocks.FIRE.defaultBlockState());
        h.assertTrue(!UnstuckTeleport.isSafeDestination(p, feet), "Adjacent fire rejected");
        h.succeed();
    }

    @GameTest(templateNamespace = "calemicrime_unstuck", template = "empty", skyAccess = true, setupTicks = 2)
    public static void allLocalRegionsExcludeTheWholePlayerBody(GameTestHelper h) {
        ObservedPlayer p = player(h);
        BlockPos feet = p.blockPosition().east(2);
        surface(h, feet);
        RegionProfile plot = region(h, feet, new AABB(feet).inflate(1));
        try {
            for (var type : RegionProfile.Type.values()) {
                plot.setType(type);
                for (var rule : RuleOverrideType.values()) {
                    plot.getRuleSet().ruleSets[0] = rule;
                    h.assertTrue(!UnstuckTeleport.isSafeDestination(p, feet), "Plot type/rules must not bypass exclusion");
                }
            }
            plot.setRegion(new AABB(feet.above()));
            h.assertTrue(!UnstuckTeleport.isSafeDestination(p, feet), "Head overlapping plot excluded");
            plot.setGlobal(true);
            plot.setType(RegionProfile.Type.RESIDENTIAL);
            h.assertTrue(!UnstuckTeleport.isSafeDestination(p, feet), "Global typed plot excluded");
            plot.setType(RegionProfile.Type.NONE);
            h.assertTrue(UnstuckTeleport.isSafeDestination(p, feet), "Generic global city rules allow public street recovery");
        } finally { remove(plot); }
        h.succeed();
    }

    @GameTest(templateNamespace = "calemicrime_unstuck", template = "empty", skyAccess = true, setupTicks = 2)
    public static void effectivePvpRulesBlockStartAndCancelPending(GameTestHelper h) {
        ObservedPlayer p = player(h);
        RegionProfile zone = region(h, p.blockPosition(), new AABB(p.blockPosition()).inflate(2));
        try {
            zone.getRuleSet().ruleSets[5] = RuleOverrideType.ALLOW;
            h.assertTrue(!UnstuckTeleport.begin(p), "PvP zone rejects start");
            zone.getRuleSet().ruleSets[5] = RuleOverrideType.PREVENT;
            h.assertTrue(UnstuckTeleport.begin(p), "PvP prevention permits start");
            zone.getRuleSet().ruleSets[5] = RuleOverrideType.ALLOW;
            NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(p));
            h.assertTrue(!UnstuckTeleport.cancel(p, "cleanup"), "PvP change cancels pending recovery");
        } finally { remove(zone); UnstuckTeleport.cancel(p, "cleanup"); }
        h.succeed();
    }

    @GameTest(templateNamespace = "calemicrime_unstuck", template = "empty", skyAccess = true, setupTicks = 2, timeoutTicks = 650)
    public static void realThirtySecondCountdownThenTeleport(GameTestHelper h) {
        ObservedPlayer p = player(h);
        Vec3 origin = p.position();
        BlockPos target = p.blockPosition().east(2);
        surface(h, target);
        h.assertTrue(UnstuckTeleport.begin(p), "Start accepted");
        long started = h.getLevel().getGameTime();
        h.runAfterDelay(599, () -> {
            UnstuckTeleport.tick(p);
            h.assertTrue(p.teleports == 0 && p.position().equals(origin), "Must not teleport early");
        });
        h.runAfterDelay(600, () -> {
            h.assertTrue(h.getLevel().getGameTime() - started >= 600, "Waited 600 real server ticks");
            p.fallDistance = 10;
            p.setDeltaMovement(new Vec3(1, -1, 1));
            UnstuckTeleport.tick(p);
            // FakePlayer's network listener deliberately ignores teleports; observe the real API call.
            h.assertTrue(p.teleports == 1 && Vec3.atBottomCenterOf(target).equals(p.lastDestination),
                    "Teleport only after countdown: count=" + p.teleports + " destination=" + p.lastDestination + " messages=" + p.messages);
            h.assertTrue(p.fallDistance == 0 && p.getDeltaMovement().equals(Vec3.ZERO), "Reset fall and velocity");
            UnstuckTeleport.tick(p);
            h.assertTrue(p.teleports == 1 && !UnstuckTeleport.cancel(p, "cleanup"), "Complete exactly once");
            h.assertTrue(UnstuckTeleport.cooldownRemaining(p) > 0 && !UnstuckTeleport.begin(p),
                    "A completed recovery starts the cooldown, so unstuck cannot be chained");
            h.succeed();
        });
    }

    @GameTest(templateNamespace = "calemicrime_unstuck", template = "empty", skyAccess = true, setupTicks = 2)
    public static void movementAndDamageCancelThroughRegisteredEvents(GameTestHelper h) {
        ObservedPlayer p = player(h);
        h.assertTrue(UnstuckTeleport.begin(p), "Start accepted");
        p.setPos(p.getX() + 0.3, p.getY(), p.getZ());
        NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(p));
        h.assertTrue(!UnstuckTeleport.cancel(p, "cleanup"), "Movement event cancels request");
        h.assertTrue(UnstuckTeleport.begin(p), "Can restart after moving");
        NeoForge.EVENT_BUS.post(new LivingDamageEvent.Post(p, new DamageContainer(p.damageSources().generic(), 1)));
        h.assertTrue(!UnstuckTeleport.cancel(p, "cleanup"), "Damage event cancels request");
        h.assertTrue(p.teleports == 0, "Cancelled requests never teleport");
        h.succeed();
    }

    @GameTest(templateNamespace = "calemicrime_unstuck", template = "empty", skyAccess = true, setupTicks = 2)
    public static void logoutDeathAndDimensionChangeClearCountdowns(GameTestHelper h) {
        ObservedPlayer p = player(h);
        h.assertTrue(UnstuckTeleport.begin(p), "Start accepted");
        NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(p));
        h.assertTrue(UnstuckTeleport.begin(p), "Logout discarded request");
        NeoForge.EVENT_BUS.post(new LivingDeathEvent(p, p.damageSources().generic()));
        h.assertTrue(UnstuckTeleport.begin(p), "Death discarded request");
        NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerChangedDimensionEvent(p,
                net.minecraft.world.level.Level.OVERWORLD, net.minecraft.world.level.Level.NETHER));
        h.assertTrue(!UnstuckTeleport.cancel(p, "cleanup"), "Dimension event discarded request");
        h.succeed();
    }

    @GameTest(templateNamespace = "calemicrime_unstuck", template = "empty", skyAccess = true, setupTicks = 2, timeoutTicks = 650)
    public static void changedDestinationIsRecheckedAtCompletion(GameTestHelper h) {
        ObservedPlayer p = player(h);
        BlockPos target = p.blockPosition().east(2);
        surface(h, target);
        h.assertTrue(UnstuckTeleport.findDestination(p, p.position()) != null, "Initially valid exit");
        h.assertTrue(UnstuckTeleport.begin(p), "Start accepted");
        h.runAfterDelay(600, () -> {
            // Change protection immediately before completion; a cached target would bypass it.
            RegionProfile plot = region(h, target, new AABB(target).inflate(1));
            try {
                UnstuckTeleport.tick(p);
                h.assertTrue(p.teleports == 0, "New protection must prevent teleport");
                h.assertTrue(!UnstuckTeleport.cancel(p, "cleanup"), "No target ends request");
                h.assertTrue(p.messages.stream().anyMatch(s -> s.contains("No safe open-sky")), "Actionable failure feedback");
            } finally { remove(plot); }
            h.succeed();
        });
    }

    @GameTest(templateNamespace = "calemicrime_unstuck", template = "empty", skyAccess = true, setupTicks = 2)
    public static void globalPvpAndWorldBorderRejectDestination(GameTestHelper h) {
        ObservedPlayer p = player(h);
        BlockPos feet = p.blockPosition().east(2);
        surface(h, feet);
        RegionProfile zone = region(h, feet, new AABB(feet));
        zone.setGlobal(true);
        zone.getRuleSet().ruleSets[5] = RuleOverrideType.ALLOW;
        try { h.assertTrue(!UnstuckTeleport.isSafeDestination(p, feet), "Global PvP rejects destination"); }
        finally { remove(zone); }
        var border = h.getLevel().getWorldBorder();
        double oldX = border.getCenterX(), oldZ = border.getCenterZ(), oldSize = border.getSize();
        try {
            border.setCenter(p.getX(), p.getZ());
            border.setSize(2);
            h.assertTrue(!UnstuckTeleport.isSafeDestination(p, feet), "Outside border rejects destination");
            border.setCenter(feet.getX() + 1.4, feet.getZ() + 0.5);
            h.assertTrue(!UnstuckTeleport.isSafeDestination(p, feet), "Whole body must fit even when destination center is inside border");
        } finally { border.setCenter(oldX, oldZ); border.setSize(oldSize); }
        h.succeed();
    }

    @GameTest(templateNamespace = "calemicrime_unstuck", template = "empty", skyAccess = true, setupTicks = 2, batch = "unstuck_cleanup")
    public static void explicitCancelAndShutdownClearState(GameTestHelper h) {
        ObservedPlayer p = player(h);
        h.assertTrue(UnstuckTeleport.begin(p), "Start accepted");
        h.assertTrue(UnstuckTeleport.cancel(p, "Cancelled"), "Explicit cancellation succeeds");
        h.assertTrue(!UnstuckTeleport.cancel(p, "Cancelled"), "Cancellation consumes request");
        h.assertTrue(UnstuckTeleport.begin(p), "Can restart");
        // Invoke our own cleanup only; posting a server stop would shut down CPlots test fixtures.
        UnstuckTeleport.stopped(new ServerStoppedEvent(h.getLevel().getServer()));
        h.assertTrue(!UnstuckTeleport.cancel(p, "cleanup"), "Shutdown discarded request");
        h.succeed();
    }

    @GameTest(templateNamespace = "calemicrime_unstuck", template = "empty", skyAccess = true, setupTicks = 2)
    public static void verticalHoleRecoveryNeedsNoWalkingRoute(GameTestHelper h) {
        ObservedPlayer p = player(h);
        BlockPos origin = p.blockPosition();
        // A four-block-deep, one-block-wide hole with a solid bottom and vertical sides.
        surface(h, origin);
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            if (x != 0 || z != 0) surface(h, origin.offset(x, 4, z));
        }
        Vec3 target = UnstuckTeleport.findDestination(p, p.position());
        h.assertTrue(target != null && target.y == p.getY() + 4,
                "Must recover onto rim without climbing or finding a walking path out of hole");
        h.succeed();
    }

    @GameTest(templateNamespace = "calemicrime_unstuck", template = "empty", skyAccess = true, setupTicks = 2)
    public static void openSkyThinRoofsAndDecksAreRejected(GameTestHelper h) {
        ObservedPlayer p = player(h);
        BlockPos roof = p.blockPosition().east(3).above(3);
        for (int depth = 1; depth <= 7; depth++) {
            h.getLevel().setBlockAndUpdate(roof.below(depth), Blocks.STONE.defaultBlockState());
            h.assertTrue(!UnstuckTeleport.isSafeDestination(p, roof), "Unsupported surface accepted at depth " + depth);
        }
        h.assertTrue(UnstuckTeleport.findDestination(p, p.position()) == null, "No fallback onto a thin roof");
        h.succeed();
    }

    @GameTest(templateNamespace = "calemicrime_unstuck", template = "empty", skyAccess = true, setupTicks = 2)
    public static void fencesWallsGatesAndBarsPreventEntry(GameTestHelper h) {
        ObservedPlayer p = player(h);
        BlockPos target = p.blockPosition().east(3);
        BlockPos barrier = p.blockPosition().east();
        surface(h, target);
        surface(h, barrier);
        for (var block : List.of(Blocks.OAK_FENCE, Blocks.COBBLESTONE_WALL,
                Blocks.OAK_FENCE_GATE, Blocks.IRON_BARS, Blocks.GLASS_PANE)) {
            h.getLevel().setBlockAndUpdate(barrier, block.defaultBlockState());
            h.assertTrue(UnstuckTeleport.isSafeDestination(p, target), "Enclosed destination itself is clear");
            h.assertTrue(!UnstuckTeleport.hasClearApproach(p, p.position(), target), "Crossed boundary: " + block);
            h.assertTrue(UnstuckTeleport.findDestination(p, p.position()) == null, "Must not teleport across " + block);
        }
        h.succeed();
    }

    @GameTest(templateNamespace = "calemicrime_unstuck", template = "empty", skyAccess = true, setupTicks = 2)
    public static void raisedYardCannotSkipLowerFenceOrGate(GameTestHelper h) {
        ObservedPlayer p = player(h);
        BlockPos target = p.blockPosition().east(3).above(4);
        BlockPos barrier = p.blockPosition().east();
        surface(h, target);
        surface(h, barrier);
        for (var block : List.of(Blocks.OAK_FENCE, Blocks.OAK_FENCE_GATE, Blocks.COBBLESTONE_WALL, Blocks.IRON_BARS, Blocks.GLASS_PANE)) {
            h.getLevel().setBlockAndUpdate(barrier, block.defaultBlockState());
            h.assertTrue(!UnstuckTeleport.hasClearApproach(p, p.position(), target), "Elevated exit skipped lower " + block);
        }
        h.succeed();
    }

    @GameTest(templateNamespace = "calemicrime_unstuck", template = "empty", skyAccess = true, setupTicks = 2)
    public static void solidWallPreventsEnteringOpenCourtyard(GameTestHelper h) {
        ObservedPlayer p = player(h);
        BlockPos target = p.blockPosition().east(3);
        BlockPos barrier = p.blockPosition().east();
        surface(h, target);
        h.getLevel().setBlockAndUpdate(barrier, Blocks.STONE.defaultBlockState());
        h.getLevel().setBlockAndUpdate(barrier.above(), Blocks.STONE.defaultBlockState());
        h.assertTrue(!UnstuckTeleport.hasClearApproach(p, p.position(), target), "Cannot cross solid wall into open-sky courtyard");
        h.assertTrue(UnstuckTeleport.findDestination(p, p.position()) == null, "Cannot choose courtyard or wall top");
        h.succeed();
    }

    @GameTest(templateNamespace = "calemicrime_unstuck", template = "empty", skyAccess = true, setupTicks = 2)
    public static void nearbyFenceBesideDiagonalExitDoesNotBlockRecovery(GameTestHelper h) {
        ObservedPlayer p = player(h);
        BlockPos target = p.blockPosition().offset(3, 0, 3);
        BlockPos fence = p.blockPosition().east(3);
        surface(h, target);
        surface(h, fence);
        h.getLevel().setBlockAndUpdate(fence, Blocks.OAK_FENCE.defaultBlockState());
        h.assertTrue(UnstuckTeleport.hasClearApproach(p, p.position(), target), "Fence beside exit must not count as crossing");
        h.assertTrue(Vec3.atBottomCenterOf(target).equals(UnstuckTeleport.findDestination(p, p.position())), "Diagonal exit stays usable");
        h.succeed();
    }

    @GameTest(templateNamespace = "calemicrime_unstuck", template = "empty", skyAccess = true, setupTicks = 2, timeoutTicks = 650)
    public static void fenceAddedDuringCountdownIsRechecked(GameTestHelper h) {
        ObservedPlayer p = player(h);
        BlockPos target = p.blockPosition().east(3);
        surface(h, target);
        h.assertTrue(Vec3.atBottomCenterOf(target).equals(UnstuckTeleport.findDestination(p, p.position())), "Initially valid exit");
        h.assertTrue(UnstuckTeleport.begin(p), "Start accepted");
        h.runAfterDelay(600, () -> {
            BlockPos fence = p.blockPosition().east();
            surface(h, fence);
            h.getLevel().setBlockAndUpdate(fence, Blocks.OAK_FENCE.defaultBlockState());
            UnstuckTeleport.tick(p);
            h.assertTrue(p.teleports == 0, "New fence must prevent the scheduled teleport");
            h.assertTrue(!UnstuckTeleport.cancel(p, "cleanup"), "No exit consumes request");
            h.succeed();
        });
    }

    @GameTest(templateNamespace = "calemicrime_unstuck", template = "empty", skyAccess = true, setupTicks = 2)
    public static void ceilingBlocksUpwardExit(GameTestHelper h) {
        ObservedPlayer p = player(h);
        BlockPos origin = p.blockPosition();
        surface(h, origin);
        BlockPos target = origin.east(2).above(3);
        surface(h, target);
        h.assertTrue(UnstuckTeleport.hasClearApproach(p, p.position(), target), "Open column may rise to a nearby exit");
        // A ceiling right above the head: the old height-only sweep passed over it.
        h.getLevel().setBlockAndUpdate(origin.above(2), Blocks.STONE.defaultBlockState());
        h.assertTrue(!UnstuckTeleport.hasClearApproach(p, p.position(), target), "Must not lift through a ceiling");
        h.assertTrue(UnstuckTeleport.findDestination(p, p.position()) == null, "Sealed room has no upward exit");
        h.succeed();
    }

    @GameTest(templateNamespace = "calemicrime_unstuck", template = "empty", skyAccess = true, setupTicks = 2)
    public static void wallAtOwnHeightBlocksDownwardExit(GameTestHelper h) {
        ObservedPlayer p = player(h);
        BlockPos origin = p.blockPosition();
        // A one-block-thick floor with open air under it, and a lower exit outside.
        h.getLevel().setBlockAndUpdate(origin.below(), Blocks.STONE.defaultBlockState());
        BlockPos target = origin.east(3).below(3);
        surface(h, target);
        h.assertTrue(UnstuckTeleport.hasClearApproach(p, p.position(), target), "Open edge may drop to a lower exit");
        h.getLevel().setBlockAndUpdate(origin.east(), Blocks.STONE.defaultBlockState());
        h.getLevel().setBlockAndUpdate(origin.east().above(), Blocks.STONE.defaultBlockState());
        h.assertTrue(!UnstuckTeleport.hasClearApproach(p, p.position(), target), "Must not drop out through a wall");
        h.succeed();
    }

    private static ObservedPlayer player(GameTestHelper h) {
        ObservedPlayer p = new ObservedPlayer(h.getLevel());
        Vec3 origin = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(18, 8, 18)));
        p.setPos(origin.x, origin.y, origin.z);
        return p;
    }

    private static String diagnostic(ObservedPlayer p, BlockPos feet) {
        var level = p.serverLevel();
        var body = p.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(Vec3.atBottomCenterOf(feet));
        return "feet=" + feet + " sky=" + level.canSeeSky(feet)
                + " surface=" + level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, feet.getX(), feet.getZ())
                + " motion=" + level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, feet.getX(), feet.getZ())
                + " ground=" + level.getBlockState(feet.below()) + " collision=" + level.noCollision(p, body)
                + " ceiling=" + level.dimensionType().hasCeiling() + " chunk=" + level.hasChunkAt(feet)
                + " regions=" + RegionHelper.allProfiles.size();
    }

    private static void surface(GameTestHelper h, BlockPos feet) {
        for (int depth = 1; depth <= UnstuckTeleport.MIN_SUPPORT_DEPTH; depth++)
            h.getLevel().setBlockAndUpdate(feet.below(depth), Blocks.STONE.defaultBlockState());
        h.getLevel().setBlockAndUpdate(feet, Blocks.AIR.defaultBlockState());
        h.getLevel().setBlockAndUpdate(feet.above(), Blocks.AIR.defaultBlockState());
    }

    private static RegionProfile region(GameTestHelper h, BlockPos key, AABB area) {
        RegionProfile profile = new RegionProfile(h.getLevel(), new Location(h.getLevel(), key));
        profile.setRegion(area);
        RegionHelper.allProfiles.put(new RegionHelper.RegionKey(h.getLevel().dimension(), key), profile);
        return profile;
    }

    private static void remove(RegionProfile profile) {
        RegionHelper.allProfiles.remove(new RegionHelper.RegionKey(profile.getLevel().dimension(), profile.getOrigin().getBlockPos()));
    }

    private static final class ObservedPlayer extends FakePlayer {
        final List<String> messages = new ArrayList<>();
        int teleports;
        Vec3 lastDestination;
        ObservedPlayer(ServerLevel level) { super(level, new GameProfile(UUID.randomUUID(), "UnstuckCheck")); }
        @Override public void sendSystemMessage(Component message) { messages.add(message.getString()); }
        @Override public void displayClientMessage(Component message, boolean actionBar) { messages.add(message.getString()); }
        @Override public void teleportTo(double x, double y, double z) {
            teleports++;
            lastDestination = new Vec3(x, y, z);
            super.teleportTo(x, y, z);
        }
    }
}


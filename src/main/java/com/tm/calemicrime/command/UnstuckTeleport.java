package com.tm.calemicrime.command;

import com.ashley.cplots.api.Location;
import com.ashley.cplots.api.util.RegionProfile;
import com.ashley.cplots.api.util.RegionRuleSet;
import com.ashley.cplots.api.util.helper.RegionHelper;
import com.tm.calemicrime.main.CCReference;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Nearby recovery only. All state and world/region checks run on the server thread. */
@EventBusSubscriber(modid = CCReference.MOD_ID)
public final class UnstuckTeleport {
    static final int DELAY_TICKS = 30 * 20;
    static final int MAX_DISTANCE = 16;
    static final int MAX_VERTICAL_DISTANCE = 4;
    static final int MIN_SUPPORT_DEPTH = 8;
    /** Ten minutes between successful recoveries, so unstuck cannot be chained into a travel route. */
    static final int COOLDOWN_TICKS = 10 * 60 * 20;
    private static final double MOVEMENT_TOLERANCE_SQUARED = 0.25 * 0.25;
    private static final Map<UUID, Pending> PENDING = new HashMap<>();
    /** Server tick of each player's last successful recovery. Kept across logouts; cleared on server stop. */
    private static final Map<UUID, Long> LAST_RECOVERY = new HashMap<>();

    private UnstuckTeleport() {}

    public static boolean begin(ServerPlayer player) {
        if (PENDING.containsKey(player.getUUID())) {
            CrimeCommandsBase.sendError(player, "Unstuck is already counting down. Use /crime unstuck cancel to cancel.");
            return false;
        }
        long cooldown = cooldownRemaining(player);
        if (cooldown > 0) {
            CrimeCommandsBase.sendError(player, "Unstuck is on cooldown for another " + (cooldown / 1200) + "m "
                    + (cooldown % 1200) / 20 + "s.");
            return false;
        }
        String reason = unavailableReason(player);
        if (reason != null) {
            CrimeCommandsBase.sendError(player, reason);
            return false;
        }
        PENDING.put(player.getUUID(), new Pending(player.serverLevel(), player.position(),
                player.serverLevel().getGameTime() + DELAY_TICKS));
        CrimeCommandsBase.sendWarning(player, "Unstuck in 30 seconds. Stay still; moving or taking damage cancels it.");
        return true;
    }

    public static boolean cancel(ServerPlayer player, String message) {
        if (PENDING.remove(player.getUUID()) == null) return false;
        CrimeCommandsBase.sendError(player, message);
        return true;
    }

    private static String unavailableReason(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || player.isPassenger()
                || player.isSleeping() || player.isFallFlying()) {
            return "You cannot use unstuck in your current state.";
        }
        if (isPvp(player, player.blockPosition())) return "Unstuck is disabled in PvP zones.";
        if (com.tm.calemicrime.plots.PlotAccess.isForeignRentedPlot(player, player.blockPosition()))
            return "Unstuck cannot be used inside another team's plot.";
        return null;
    }

    /** Ticks until this player may start unstuck again; staff (permission 2) have no cooldown. */
    static long cooldownRemaining(ServerPlayer player) {
        Long last = LAST_RECOVERY.get(player.getUUID());
        if (last == null || player.hasPermissions(2)) return 0;
        return Math.max(0, last + COOLDOWN_TICKS - player.server.getTickCount());
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) tick(player);
    }

    static void tick(ServerPlayer player) {
        Pending pending = PENDING.get(player.getUUID());
        if (pending == null) return;
        if (player.serverLevel() != pending.level()
                || player.position().distanceToSqr(pending.origin()) > MOVEMENT_TOLERANCE_SQUARED) {
            cancel(player, "Unstuck cancelled because you moved.");
            return;
        }
        String reason = unavailableReason(player);
        if (reason != null) {
            cancel(player, reason);
            return;
        }
        long remaining = pending.finishesAt() - pending.level().getGameTime();
        if (remaining > 0) {
            if (remaining % 20 == 0 && (remaining % 200 == 0 || remaining <= 100)) {
                player.displayClientMessage(net.minecraft.network.chat.Component.literal(
                        "Unstuck in " + remaining / 20 + " seconds..."), true);
            }
            return;
        }
        PENDING.remove(player.getUUID());
        // Search at completion so changed blocks and permissions cannot invalidate a cached target.
        Vec3 destination = findDestination(player, pending.origin());
        if (destination == null) {
            CrimeCommandsBase.sendError(player, "No safe open-sky location with solid ground and no barrier crossing within 16 blocks and 4 blocks vertically. Contact staff for help.");
            return;
        }
        player.teleportTo(destination.x, destination.y, destination.z);
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0;
        LAST_RECOVERY.put(player.getUUID(), (long) player.server.getTickCount());
        CrimeCommandsBase.sendSuccess(player, "You're unstuck!");
    }

    static Vec3 findDestination(ServerPlayer player, Vec3 origin) {
        ServerLevel level = player.serverLevel();
        if (level.dimensionType().hasCeiling()) return null;
        Vec3 closest = null;
        double closestDistance = Double.MAX_VALUE;
        BlockPos center = BlockPos.containing(origin);
        for (int dx = -MAX_DISTANCE; dx <= MAX_DISTANCE; dx++) {
            for (int dz = -MAX_DISTANCE; dz <= MAX_DISTANCE; dz++) {
                int x = center.getX() + dx, z = center.getZ() + dz;
                // Never load/generate chunks just to look for an escape.
                if (!level.hasChunk(x >> 4, z >> 4)) continue;
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                Vec3 candidate = new Vec3(x + 0.5, y, z + 0.5);
                double distance = origin.distanceToSqr(candidate);
                if (distance < 0.25 || distance > MAX_DISTANCE * MAX_DISTANCE
                        || Math.abs(candidate.y - origin.y) > MAX_VERTICAL_DISTANCE
                        || distance >= closestDistance) continue;
                BlockPos feet = BlockPos.containing(candidate);
                if (isSafeDestination(player, feet) && hasClearApproach(player, origin, feet)) {
                    closest = candidate;
                    closestDistance = distance;
                }
            }
        }
        return closest;
    }

    static boolean isSafeDestination(ServerPlayer player, BlockPos feet) {
        ServerLevel level = player.serverLevel();
        AABB body = player.getDimensions(Pose.STANDING).makeBoundingBox(Vec3.atBottomCenterOf(feet));
        if (feet.getY() <= level.getMinBuildHeight() || body.maxY >= level.getMaxBuildHeight()
                || !level.getWorldBorder().isWithinBounds(body) || !level.hasChunkAt(feet)
                || level.dimensionType().hasCeiling()
                || level.getHeight(Heightmap.Types.WORLD_SURFACE, feet.getX(), feet.getZ()) > feet.getY()
                || !level.canSeeSky(feet) || !level.getBlockState(feet).isAir()
                || !level.getBlockState(feet.above()).isAir()) return false;
        // Thin roofs, decks and overhangs are not recovery ground. Check the entire column,
        // rather than a material allowlist that would reject paved streets and custom terrain.
        for (int depth = 1; depth <= MIN_SUPPORT_DEPTH; depth++) {
            BlockPos floor = feet.below(depth);
            if (floor.getY() < level.getMinBuildHeight()) return false;
            BlockState ground = level.getBlockState(floor);
            if (ground.is(BlockTags.LEAVES) || !ground.getFluidState().isEmpty()
                    || !Block.isShapeFullBlock(ground.getCollisionShape(level, floor))) return false;
        }
        // Check the whole standing body, including plot edges and overlapping OFF/ALLOW regions.
        // CPlots keeps unloaded protectors in allProfiles through its persistent ledger.
        for (RegionProfile profile : RegionHelper.allProfiles.values()) {
            if (profile.getLevel() != level) continue;
            if (profile.isGlobal() ? profile.getType() != RegionProfile.Type.NONE
                    : profile.getRegion().intersects(body)) return false;
        }
        // Include adjacent hazards and require that inspection itself cannot load a chunk.
        for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-1, -1, -1), feet.offset(1, 1, 1))) {
            if (!level.hasChunkAt(pos) || isHazard(level.getBlockState(pos))) return false;
        }
        return !isPvp(player, feet) && level.noCollision(player, body);
    }

    /** A barrier test at the exit's elevation, not a walking path from the trapped player.
     * The space above a hole is empty, so its rim remains eligible for vertical recovery.
     * A higher exit must be reached by rising straight up the player's own open column (no lifting
     * through a ceiling into or out of a sealed room), and a lower exit must also be reachable
     * horizontally at the player's own height (no dropping out through a floor or wall).
     */
    static boolean hasClearApproach(ServerPlayer player, Vec3 origin, BlockPos feet) {
        ServerLevel level = player.serverLevel();
        var dimensions = player.getDimensions(Pose.STANDING);
        double halfWidth = dimensions.width() / 2.0;
        Vec3 start = new Vec3(origin.x, feet.getY(), origin.z);
        Vec3 end = Vec3.atBottomCenterOf(feet);
        if (!sweepClear(level, player, start, end)) return false;
        AABB sweep = dimensions.makeBoundingBox(start).minmax(dimensions.makeBoundingBox(end));
        if (feet.getY() > origin.y) {
            AABB body = dimensions.makeBoundingBox(origin);
            AABB column = new AABB(origin.x - halfWidth, body.maxY, origin.z - halfWidth,
                    origin.x + halfWidth, feet.getY() + dimensions.height(), origin.z + halfWidth).deflate(1.0E-7);
            for (var shape : level.getBlockCollisions(player, column)) {
                for (AABB obstacle : shape.toAabbs()) {
                    // A block the player is already wedged in is what they are escaping, not a ceiling.
                    if (obstacle.intersects(column) && !obstacle.intersects(body)) return false;
                }
            }
        }
        else if (feet.getY() < origin.y
                && !sweepClear(level, player, origin, new Vec3(end.x, origin.y, end.z))) return false;
        // A raised destination must not allow the trace to pass above a lower fence or gate.
        // Inspect the vertical span between the player and exit, projecting only boundaries
        // into the horizontal trace; ordinary terrain below a hole's rim is allowed.
        int lowY = Math.min(net.minecraft.util.Mth.floor(origin.y), feet.getY()) - 1;
        int highY = Math.max(net.minecraft.util.Mth.floor(origin.y), feet.getY()) + 2;
        for (BlockPos pos : BlockPos.betweenClosed(
                new BlockPos(net.minecraft.util.Mth.floor(sweep.minX), lowY, net.minecraft.util.Mth.floor(sweep.minZ)),
                new BlockPos(net.minecraft.util.Mth.floor(sweep.maxX), highY, net.minecraft.util.Mth.floor(sweep.maxZ)))) {
            BlockState state = level.getBlockState(pos);
            if (!state.is(BlockTags.FENCES) && !state.is(BlockTags.WALLS)
                    && !state.is(BlockTags.FENCE_GATES)
                    && !(state.getBlock() instanceof net.minecraft.world.level.block.IronBarsBlock)) continue;
            AABB boundary = new AABB(pos.getX() - halfWidth, start.y - 1, pos.getZ() - halfWidth,
                    pos.getX() + 1 + halfWidth, start.y + 1, pos.getZ() + 1 + halfWidth);
            if (crosses(boundary, start, end)) return false;
        }
        return true;
    }

    /** True when a standing player could slide from start to end at a fixed height without hitting a block. */
    private static boolean sweepClear(ServerLevel level, ServerPlayer player, Vec3 start, Vec3 end) {
        var dimensions = player.getDimensions(Pose.STANDING);
        double halfWidth = dimensions.width() / 2.0;
        AABB sweep = dimensions.makeBoundingBox(start).minmax(dimensions.makeBoundingBox(end));
        if (!level.getWorldBorder().isWithinBounds(sweep)) return false;
        // Collision queries must never cause neighboring chunks to load.
        for (int x = net.minecraft.util.Mth.floor(sweep.minX) - 1;
             x <= net.minecraft.util.Mth.floor(sweep.maxX) + 1; x++) {
            for (int z = net.minecraft.util.Mth.floor(sweep.minZ) - 1;
                 z <= net.minecraft.util.Mth.floor(sweep.maxZ) + 1; z++) {
                if (!level.hasChunk(x >> 4, z >> 4)) return false;
            }
        }
        // Expand each actual collision box by a standing player's dimensions and trace the
        // feet point. A bounding rectangle alone would reject obstacles beside a diagonal exit.
        for (var shape : level.getBlockCollisions(player, sweep)) {
            for (AABB obstacle : shape.toAabbs()) {
                AABB expanded = new AABB(obstacle.minX - halfWidth + 1.0E-7,
                        obstacle.minY - dimensions.height() + 1.0E-7, obstacle.minZ - halfWidth + 1.0E-7,
                        obstacle.maxX + halfWidth - 1.0E-7, obstacle.maxY - 1.0E-7, obstacle.maxZ + halfWidth - 1.0E-7);
                if (crosses(expanded, start, end)) return false;
            }
        }
        return true;
    }

    private static boolean crosses(AABB obstacle, Vec3 start, Vec3 end) {
        return obstacle.contains(start) || obstacle.contains(end) || obstacle.clip(start, end).isPresent();
    }

    private static boolean isPvp(ServerPlayer player, BlockPos pos) {
        return RegionHelper.resolveRule(new Location(player.level(), pos), player, 5)
                == RegionRuleSet.RuleOverrideType.ALLOW;
    }

    private static boolean isHazard(BlockState state) {
        return !state.getFluidState().isEmpty() || state.is(BlockTags.FIRE)
                || state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.CACTUS)
                || state.is(Blocks.CAMPFIRE) || state.is(Blocks.SOUL_CAMPFIRE)
                || state.is(Blocks.SWEET_BERRY_BUSH) || state.is(Blocks.WITHER_ROSE)
                || state.is(Blocks.POWDER_SNOW) || state.is(Blocks.POINTED_DRIPSTONE)
                || state.is(Blocks.COBWEB) || state.is(Blocks.NETHER_PORTAL)
                || state.is(Blocks.END_PORTAL) || state.is(Blocks.END_GATEWAY);
    }

    @SubscribeEvent
    public static void damaged(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getOriginalDamage() > 0)
            cancel(player, "Unstuck cancelled because you took damage.");
    }

    @SubscribeEvent
    public static void died(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) PENDING.remove(player.getUUID());
    }

    @SubscribeEvent
    public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) cancel(player, "Unstuck cancelled because you changed dimension.");
    }

    @SubscribeEvent
    public static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) { PENDING.remove(event.getEntity().getUUID()); }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) { PENDING.clear(); LAST_RECOVERY.clear(); }

    private record Pending(ServerLevel level, Vec3 origin, long finishesAt) {}
}

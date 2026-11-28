package com.tm.calemicrime.blockentity;

import com.tm.calemicrime.api.Location;
import com.tm.calemicrime.main.CCReference;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Server-side authorization shared by the editor packet and region wand. */
@EventBusSubscriber(modid = CCReference.MOD_ID)
public final class RadiationProjectorAccess {
    public static final int MAX_REGION_COMPONENT = 30_000_000;
    public static final float MAX_RADIATION_STRENGTH = 1000F;
    private static final long SESSION_TICKS = 20 * 60 * 5;
    private static final Map<UUID, EditingSession> EDITORS = new HashMap<>();

    private RadiationProjectorAccess() {}

    public static boolean canConfigure(Player player) {
        return player != null && player.isAlive() && player.isCreative()
                && !player.isSpectator() && player.hasPermissions(2);
    }

    public static boolean canInteract(Player player, BlockEntityRadiationProjector projector) {
        return canConfigure(player) && projector != null && !projector.isRemoved()
                && player.level() == projector.getLevel()
                && player.level().hasChunkAt(projector.getBlockPos())
                && player.level().getWorldBorder().isWithinBounds(projector.getBlockPos())
                && player.canInteractWithBlock(projector.getBlockPos(), 1.0)
                && player.level().getBlockEntity(projector.getBlockPos()) == projector;
    }

    public static boolean beginEditing(ServerPlayer player, BlockEntityRadiationProjector projector) {
        if (!canInteract(player, projector)) return false;
        EDITORS.put(player.getUUID(), new EditingSession(projector,
                player.level().getGameTime() + SESSION_TICKS));
        return true;
    }

    public static boolean applyPacket(ServerPlayer player, String command, BlockPos pos,
                                      BlockPos offset, BlockPos size, float strength) {
        if (player == null || !"syncregion".equalsIgnoreCase(command) || pos == null
                || !validConfiguration(pos, offset, size, strength)) return false;
        EditingSession session = EDITORS.get(player.getUUID());
        if (session == null || player.level().getGameTime() > session.expiresAt()
                || !pos.equals(session.projector().getBlockPos())
                || !canInteract(player, session.projector())) return false;
        BlockEntityRadiationProjector projector = session.projector();
        projector.setRegionOffset(new Location(player.level(), offset));
        projector.setRegionSize(new Location(player.level(), size));
        projector.setRadiationStrength(strength);
        projector.markUpdated();
        beginEditing(player, projector);
        return true;
    }

    public static boolean validConfiguration(BlockPos pos, BlockPos offset, BlockPos size, float strength) {
        if (pos == null || offset == null || size == null || !Float.isFinite(strength)
                || strength < 0 || strength > MAX_RADIATION_STRENGTH) return false;
        for (int axis = 0; axis < 3; axis++) {
            int origin = component(pos, axis), shift = component(offset, axis), extent = component(size, axis);
            long start = (long) origin + shift, end = start + extent;
            if (Math.abs((long) shift) > MAX_REGION_COMPONENT || extent <= 0
                    || extent > MAX_REGION_COMPONENT || Math.abs(start) > MAX_REGION_COMPONENT
                    || Math.abs(end) > MAX_REGION_COMPONENT) return false;
        }
        return true;
    }

    private static int component(BlockPos pos, int axis) {
        return axis == 0 ? pos.getX() : axis == 1 ? pos.getY() : pos.getZ();
    }

    @SubscribeEvent
    public static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) EDITORS.remove(player.getUUID());
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) { EDITORS.clear(); }

    private record EditingSession(BlockEntityRadiationProjector projector, long expiresAt) {}
}

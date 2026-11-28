package com.tm.calemicrime.plots;

import com.ashley.cplots.api.util.helper.RegionTeamHelper;
import com.ashley.cplots.persistence.PersistentPlots;
import com.ashley.cplots.persistence.PlotLedger;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

/** Who counts as "home" inside a rented plot: its tenant team and that team's allies. */
public final class PlotAccess {
    private PlotAccess() {}

    /**
     * True when the position lies in a rented plot whose tenant is the player's team or has the player
     * (or the player's team) as an ally. Staff (permission level 2) always pass. Positions outside any
     * rented plot fail, so rival plants on open ground cannot be read either.
     */
    public static boolean isHomeOrAllied(ServerPlayer player, BlockPos pos) {
        if (player.hasPermissions(2)) return true;
        PlotLedger.Lease lease = rentedLeaseAt(player.level().dimension().location().toString(), pos);
        if (lease == null) return false;
        var tenantTeam = RegionTeamHelper.getTeam(lease.tenant);
        if (tenantTeam == null) return false;
        var ownTeam = RegionTeamHelper.getTeam(player);
        if (ownTeam != null && lease.tenant.equals(ownTeam.getId())) return true;
        return tenantTeam.isAlly(player) || (ownTeam != null && tenantTeam.isAlly(ownTeam.getName()));
    }

    /**
     * True when the position lies in an actively rented plot that is not the player's team's and not an
     * allied team's. Staff (permission 2) are never "foreign". Vacant plots and open ground are not foreign.
     */
    public static boolean isForeignRentedPlot(ServerPlayer player, BlockPos pos) {
        if (player.hasPermissions(2)) return false;
        return rentedLeaseAt(player.level().dimension().location().toString(), pos) != null
                && !isHomeOrAllied(player, pos);
    }

    /** The active lease of the highest-priority non-global region containing the position, or null. */
    static PlotLedger.Lease rentedLeaseAt(String dimension, BlockPos pos) {
        var ledger = PersistentPlots.ledger();
        PlotLedger.Region best = null;
        for (var region : ledger.regions.values()) {
            if (region.global || region.leaseKey == null || !dimension.equals(region.dimension)) continue;
            int x0 = region.x + region.offsetX, y0 = region.y + region.offsetY, z0 = region.z + region.offsetZ;
            if (pos.getX() < x0 || pos.getX() >= x0 + region.sizeX || pos.getY() < y0 || pos.getY() >= y0 + region.sizeY
                    || pos.getZ() < z0 || pos.getZ() >= z0 + region.sizeZ) continue;
            var lease = ledger.leases.get(region.leaseKey);
            if (lease == null || lease.tenant == null || lease.expires <= PersistentPlots.now()) continue;
            if (best == null || region.priority > best.priority) best = region;
        }
        return best == null ? null : ledger.leases.get(best.leaseKey);
    }
}

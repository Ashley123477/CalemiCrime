package com.tm.calemicrime.plots;

import com.ashley.cplots.api.util.helper.RegionTeamHelper;
import com.ashley.cplots.persistence.PersistentPlots;
import com.ashley.cplots.persistence.PlotLedger;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

/** Who counts as "home" inside a rented plot. */
public final class PlotAccess {
    private PlotAccess() {}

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

    public static boolean isForeignRentedPlot(ServerPlayer player, BlockPos pos) {
        if (player.hasPermissions(2)) return false;
        return rentedLeaseAt(player.level().dimension().location().toString(), pos) != null
                && !isHomeOrAllied(player, pos);
    }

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

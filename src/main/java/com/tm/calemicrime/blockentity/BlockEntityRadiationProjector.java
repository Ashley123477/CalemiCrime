package com.tm.calemicrime.blockentity;

import com.tm.calemicrime.api.Location;
import com.tm.calemicrime.api.blockentity.BlockEntityBase;
import com.tm.calemicrime.init.InitBlockEntityTypes;
import com.tm.calemicrime.init.InitMobEffects;
import com.tm.calemicrime.util.HazardHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class BlockEntityRadiationProjector extends BlockEntityBase {

    private Location regionOffset = new Location(getLevel(), 0, 0, 0);
    private Location regionSize = new Location(getLevel(), 16, 16, 16);

    private float radiationStrength = 1F;

    public BlockEntityRadiationProjector(BlockPos pos, BlockState state) {
        super(InitBlockEntityTypes.RADIATION_PROJECTOR.get(), pos, state);
    }

    public Location getRegionOffset() {
        return regionOffset;
    }

    public Location getRegionSize() {
        return regionSize;
    }

    public float getRadiationStrength() {
        return radiationStrength;
    }

    public AABB getRegion() {

        Vec3 start = new Vec3((double) worldPosition.getX() + regionOffset.x,
                (double) worldPosition.getY() + regionOffset.y, (double) worldPosition.getZ() + regionOffset.z);
        Vec3 end = start.add(regionSize.x, regionSize.y, regionSize.z);

        return new AABB(start, end);
    }

    public void setRegion(AABB aabb) {

        Vec3i start = BlockPos.containing(aabb.minX, aabb.minY, aabb.minZ);
        Vec3i end = BlockPos.containing(aabb.maxX + 1, aabb.maxY + 1, aabb.maxZ + 1);

        end = end.subtract(start);
        start = start.subtract(new Vec3i(getLocation().x, getLocation().y, getLocation().z));

        setRegionOffset(new Location(level, new BlockPos(start)));
        setRegionSize(new Location(level, new BlockPos(end)));
    }

    /** Inclusive block corners from the wand; validation precedes any authoritative mutation. */
    public boolean applyWandRegion(BlockPos first, BlockPos second) {
        if (level == null || level.isClientSide() || first == null || second == null) return false;
        BlockPos start = new BlockPos(Math.min(first.getX(), second.getX()), Math.min(first.getY(), second.getY()), Math.min(first.getZ(), second.getZ()));
        long x = Math.abs((long) first.getX() - second.getX()) + 1;
        long y = Math.abs((long) first.getY() - second.getY()) + 1;
        long z = Math.abs((long) first.getZ() - second.getZ()) + 1;
        if (x > RadiationProjectorAccess.MAX_REGION_COMPONENT || y > RadiationProjectorAccess.MAX_REGION_COMPONENT
                || z > RadiationProjectorAccess.MAX_REGION_COMPONENT) return false;
        BlockPos offset = start.subtract(worldPosition);
        BlockPos size = new BlockPos((int) x, (int) y, (int) z);
        if (!RadiationProjectorAccess.validConfiguration(worldPosition, offset, size, radiationStrength)) return false;
        setRegionOffset(new Location(level, offset));
        setRegionSize(new Location(level, size));
        markUpdated();
        return true;
    }

    public boolean isInRegion(Entity entity) {
        return getRegion().contains(entity.position());
    }

    public void setRegionOffset(Location value) {
        regionOffset = value;
    }

    public void setRegionSize(Location value) {
        regionSize = value;
    }

    public void setRadiationStrength(float value) {
        radiationStrength = value;
    }

    public static void tick(Level level, BlockPos pos, BlockState state, BlockEntityRadiationProjector radiationProjector) {

        if (level.getGameTime() % 20 == 0) {

            for (Player player : level.players()) {

                if (radiationProjector.isInRegion(player)) {

                    HazardHelper.attemptRadiationDamage(player, radiationProjector.getRadiationStrength());
                }
            }
        }

        if (level.getGameTime() % (20 * 6) == 0) {

            for (Player player : level.players()) {

                if (radiationProjector.isInRegion(player)) {

                    HazardHelper.playGeigerSound(player, radiationProjector.getRadiationStrength());

                }
            }
        }
    }

    public AABB getRenderBoundingBox() {
        return getRegion();
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);

        // Partial NBT (including command placement) starts from fresh defaults, never
        // from null coordinates or whichever configuration this instance had before.
        regionOffset = defaultOffset();
        regionSize = new Location(level, 16, 16, 16);
        Location loadedOffset = readRegionLocation(tag, "RegionOffset", regionOffset);
        Location loadedSize = readRegionLocation(tag, "RegionEdge", regionSize);
        if (RadiationProjectorAccess.validConfiguration(worldPosition, loadedOffset.getBlockPos(), loadedSize.getBlockPos(), 0)) {
            regionOffset = loadedOffset;
            regionSize = loadedSize;
        }

        radiationStrength = !tag.contains("RadiationStrength") ? 1F
                : tag.contains("RadiationStrength", Tag.TAG_ANY_NUMERIC) ? tag.getFloat("RadiationStrength") : 0F;
        if (!Float.isFinite(radiationStrength) || radiationStrength < 0
                || radiationStrength > RadiationProjectorAccess.MAX_RADIATION_STRENGTH) radiationStrength = 0;
    }

    private Location defaultOffset() {
        int limit = RadiationProjectorAccess.MAX_REGION_COMPONENT;
        return new Location(level,
                Math.clamp(worldPosition.getX(), -limit, limit - 16) - worldPosition.getX(),
                Math.clamp(worldPosition.getY(), -limit, limit - 16) - worldPosition.getY(),
                Math.clamp(worldPosition.getZ(), -limit, limit - 16) - worldPosition.getZ());
    }

    private Location readRegionLocation(CompoundTag tag, String key, Location fallback) {
        if (!tag.contains(key, Tag.TAG_COMPOUND)) return fallback;
        var coordinates = tag.getCompound(key);
        if (!coordinates.contains("locX", Tag.TAG_INT) || !coordinates.contains("locY", Tag.TAG_INT)
                || !coordinates.contains("locZ", Tag.TAG_INT)) return fallback;
        return Location.readFromNBT(level, coordinates);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);

        CompoundTag regionOffsetTag = new CompoundTag();
        regionOffset.writeToNBT(regionOffsetTag);
        tag.put("RegionOffset", regionOffsetTag);

        CompoundTag regionEdgeTag = new CompoundTag();
        regionSize.writeToNBT(regionEdgeTag);
        tag.put("RegionEdge", regionEdgeTag);

        tag.putFloat("RadiationStrength", radiationStrength);
    }
}

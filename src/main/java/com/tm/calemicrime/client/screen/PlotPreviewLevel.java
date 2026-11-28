package com.tm.calemicrime.client.screen;

import java.util.*;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.*;
import net.minecraft.resources.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.*;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.world.Difficulty;
import net.minecraft.world.TickRateManager;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.alchemy.PotionBrewing;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.entity.*;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.*;
import net.minecraft.world.level.saveddata.maps.*;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.ticks.*;

/** A view of the snapshot for model code that requires Level. Never registered, ticked or connected to world storage. */
final class PlotPreviewLevel extends Level {
    private final PlotPreviewScene scene;
    private final TickRateManager tickRate=new TickRateManager();
    private final Scoreboard scoreboard=new Scoreboard();
    private final LevelEntityGetter<Entity> entities=new LevelEntityGetterAdapter<>(new EntityLookup<>(),new EntitySectionStorage<>(Entity.class,key -> Visibility.HIDDEN));
    private final ChunkSource chunks=new ChunkSource() {
        @Override public ChunkAccess getChunk(int x,int z,ChunkStatus status,boolean create) { return null; }
        @Override public void tick(BooleanSupplier time,boolean spawn) {}
        @Override public String gatherStats() { return "Read-only plot preview"; }
        @Override public int getLoadedChunksCount() { return 0; }
        @Override public LevelLightEngine getLightEngine() { return scene.getLightEngine(); }
        @Override public BlockGetter getLevel() { return PlotPreviewLevel.this; }
    };
    PlotPreviewLevel(PlotPreviewScene scene) {
        super(new ClientLevel.ClientLevelData(Difficulty.PEACEFUL,false,false),
                ResourceKey.create(Registries.DIMENSION,ResourceLocation.parse(scene.data.dimension())),Minecraft.getInstance().level.registryAccess(),
                Minecraft.getInstance().level.dimensionTypeRegistration(),() -> InactiveProfiler.INSTANCE,true,false,0,0);
        this.scene=scene;
    }
    @Override public BlockState getBlockState(BlockPos p) { return scene.getBlockState(p); }
    @Override public FluidState getFluidState(BlockPos p) { return scene.getFluidState(p); }
    @Override public BlockEntity getBlockEntity(BlockPos p) { return scene.getBlockEntity(p); }
    @Override public int getBrightness(LightLayer layer,BlockPos p) { return 15; }
    @Override public int getRawBrightness(BlockPos p,int amount) { return 15; }
    @Override public float getShade(Direction direction,boolean shade) { return scene.getShade(direction,shade); }
    @Override public int getBlockTint(BlockPos p,ColorResolver resolver) { return scene.getBlockTint(p,resolver); }
    @Override public boolean setBlock(BlockPos p,BlockState s,int flags,int recursion) { return false; }
    @Override public void setBlockEntity(BlockEntity entity) { throw new UnsupportedOperationException("Read-only plot scene"); }
    @Override public void removeBlockEntity(BlockPos p) { throw new UnsupportedOperationException("Read-only plot scene"); }
    @Override public boolean hasChunk(int x,int z) { return x>=(scene.data.scene().x()>>4) && x<=((scene.data.scene().endX()-1)>>4) && z>=(scene.data.scene().z()>>4) && z<=((scene.data.scene().endZ()-1)>>4); }
    @Override public ChunkSource getChunkSource() { return chunks; }
    @Override public LevelTickAccess<Block> getBlockTicks() { return BlackholeTickAccess.emptyLevelList(); }
    @Override public LevelTickAccess<Fluid> getFluidTicks() { return BlackholeTickAccess.emptyLevelList(); }
    @Override public void sendBlockUpdated(BlockPos p,BlockState old,BlockState state,int flags) {}
    @Override public void gameEvent(Holder<net.minecraft.world.level.gameevent.GameEvent> event,net.minecraft.world.phys.Vec3 pos,net.minecraft.world.level.gameevent.GameEvent.Context context) {}
    @Override public void levelEvent(Player player,int type,BlockPos pos,int data) {}
    @Override public void playSeededSound(Player p,double x,double y,double z,Holder<SoundEvent> sound,SoundSource source,float volume,float pitch,long seed) {}
    @Override public void playSeededSound(Player p,Entity entity,Holder<SoundEvent> sound,SoundSource source,float volume,float pitch,long seed) {}
    @Override public String gatherChunkSourceStats() { return "Read-only plot preview"; }
    @Override public Entity getEntity(int id) { return null; }
    @Override public List<? extends Player> players() { return List.of(); }
    @Override protected LevelEntityGetter<Entity> getEntities() { return entities; }
    @Override public TickRateManager tickRateManager() { return tickRate; }
    @Override public MapItemSavedData getMapData(MapId id) { return null; }
    @Override public void setMapData(MapId id,MapItemSavedData data) { throw new UnsupportedOperationException("Read-only plot scene"); }
    @Override public MapId getFreeMapId() { throw new UnsupportedOperationException("Read-only plot scene"); }
    @Override public void destroyBlockProgress(int id,BlockPos pos,int progress) {}
    @Override public Scoreboard getScoreboard() { return scoreboard; }
    @Override public RecipeManager getRecipeManager() { return Minecraft.getInstance().level.getRecipeManager(); }
    @Override public PotionBrewing potionBrewing() { return Minecraft.getInstance().level.potionBrewing(); }
    @Override public Holder<Biome> getUncachedNoiseBiome(int x,int y,int z) { return Minecraft.getInstance().level.getUncachedNoiseBiome(x,y,z); }
    @Override public net.minecraft.world.flag.FeatureFlagSet enabledFeatures() { return Minecraft.getInstance().level.enabledFeatures(); }
    @Override public net.minecraft.server.MinecraftServer getServer() { return null; }
    @Override public void setDayTimeFraction(float value) {}
    @Override public float getDayTimeFraction() { return 0; }
    @Override public float getDayTimePerTick() { return 0; }
    @Override public void setDayTimePerTick(float value) {}
}

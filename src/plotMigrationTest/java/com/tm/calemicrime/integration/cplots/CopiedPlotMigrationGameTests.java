package com.tm.calemicrime.integration.cplots;

import com.ashley.blockmigrator.migration.EncounterReporter;
import com.ashley.blockmigrator.migration.MigrationStatistics;
import com.ashley.blockmigrator.migration.compile.MigrationPackCompiler;
import com.ashley.blockmigrator.migration.compat.AuxiliaryBlockEntityMigration;
import com.ashley.blockmigrator.migration.pack.MigrationPackSchema;
import com.ashley.blockmigrator.migration.palette.PaletteMigrator;
import com.ashley.cplots.block.entity.*;
import com.ashley.cplots.registry.BlockRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Copies of real legacy chunk NBT, decoded with actual installed successor registries. */
@GameTestHolder("calemicrime")
@PrefixGameTestTemplate(false)
public final class CopiedPlotMigrationGameTests {
    @GameTest(templateNamespace="minecraft", template="bastion/mobs/empty", timeoutTicks=200)
    public static void copiedLegacyPlotEntitiesLoadWithoutLosingState(GameTestHelper helper) throws Exception {
        Path evidence = Path.of(System.getProperty("calemicrime.plotEvidence"));
        var packs = new ArrayList<MigrationPackSchema.LoadedPack>();
        for (String name : List.of("calemicrime_plots_to_cplots", "remaining_recovery_1_0_5_mekanism",
                "remaining_recovery_1_0_5_nifty", "crimeadditions_resources_and_sewage")) {
            try (var stream = Objects.requireNonNull(AuxiliaryBlockEntityMigration.class.getResourceAsStream("/migrations/"+name+".json"))) {
                var result = MigrationPackSchema.parse(new InputStreamReader(stream), name);
                if (result.isError()) throw new IllegalArgumentException(result.error().toString());
                packs.add(result.pack());
            }
        }
        var compiled = MigrationPackCompiler.compile(packs, Set.of("cplots", "mekanism", "crimeadditions"), 4);
        helper.assertTrue(compiled.errors().isEmpty(), "Plot migration rules failed: " + compiled.errors());
        int entities = 0, mines = 0, rents = 0, regions = 0;
        Files.createDirectories(evidence.resolve("migrated-chunks"));
        try (var paths = Files.list(evidence.resolve("chunks"))) {
            for (Path path : paths.sorted().toList()) {
                CompoundTag chunk;
                try (var input = new DataInputStream(Files.newInputStream(path))) {
                    chunk = NbtIo.read(input);
                }
                CompoundTag original = chunk.copy();
                var outcome = PaletteMigrator.migrateChunk("minecraft:overworld", chunk.getInt("xPos"), chunk.getInt("zPos"),
                        chunk, compiled.set(), new MigrationStatistics(), new EncounterReporter(4), null, false);
                helper.assertTrue(outcome.errors().isEmpty(), "Copied chunk palette failed: " + outcome.errors());
                AuxiliaryBlockEntityMigration.migrate(chunk, compiled.set().compatibility(), compiled.set());
                var before = original.getList("block_entities", Tag.TAG_COMPOUND);
                var after = chunk.getList("block_entities", Tag.TAG_COMPOUND);
                for (int i=0; i<before.size(); i++) {
                    CompoundTag old = before.getCompound(i);
                    String id=old.getString("id");
                    if (!Set.of("calemicrime:region_protector","calemicrime:rent_acceptor","calemicrime:mine_generator").contains(id)) continue;
                    CompoundTag migrated=after.getCompound(i);
                    String target=id.replace("calemicrime:","cplots:");
                    helper.assertValueEqual(migrated.getString("id"),target,"Block entity ID not migrated");
                    for (String key:old.getAllKeys()) if (!key.equals("id") && !key.equals("Items"))
                        helper.assertTrue(Objects.equals(old.get(key),migrated.get(key)),"Migration changed "+id+"."+key);
                    BlockPos pos=new BlockPos(1,1,1);
                    var block=target.endsWith("region_protector")?BlockRegistry.REGION_PROTECTOR.get():
                            target.endsWith("rent_acceptor")?BlockRegistry.RENT_ACCEPTOR.get():BlockRegistry.MINE_GENERATOR.get();
                    helper.setBlock(pos,block);
                    BlockEntity live=helper.getBlockEntity(pos);
                    live.loadWithComponents(migrated,helper.getLevel().registryAccess());
                    CompoundTag saved=live.saveWithoutMetadata(helper.getLevel().registryAccess());
                    if (live instanceof RegionProtectorBlockEntity protector) {
                        regions++;
                        for (String key:List.of("RegionOffset","RegionEdge","Priority","Global","regionType","RegionRuleSet"))
                            if (old.contains(key)) helper.assertTrue(old.get(key).equals(saved.get(key)),"Region lost "+key);
                    } else if (live instanceof RentAcceptorBlockEntity rent) {
                        rents++;
                        for (String key:List.of("ResidentTeam","ResidentTeamName","FileKey","MaxRentTime","CostToFillRentTime",
                                "AutoPlotReset","PlotResetTime","IsPlotReset","RentType","RegionRuleSet","DirtyDate"))
                            if (old.contains(key)) helper.assertTrue(sameValue(old.get(key),saved.get(key)),
                                    "Rent lost "+key+": "+old.get(key)+" -> "+saved.get(key));
                        long elapsed=Math.max(0,old.getLong("SystemTime")-old.getLong("LastRentRefreshTime"));
                        int expected=(int)Math.max(0,Math.round(old.getFloat("MaxRentTime")*3600-elapsed));
                        helper.assertTrue(Math.abs(rent.getRemainingRentSeconds()-expected)<=1,"Rent duration changed");
                        helper.assertValueEqual(saved.getInt("ClockVersion"),1,"Rent clock was not converted");
                    } else if (live instanceof MineGeneratorBlockEntity mine) {
                        mines++;
                        helper.assertValueEqual(mine.getRegionOffset(),new BlockPos(old.getCompound("RegionOffset").getInt("locX"),
                                old.getCompound("RegionOffset").getInt("locY"),old.getCompound("RegionOffset").getInt("locZ")),"Legacy mine offset lost");
                        helper.assertValueEqual(mine.getRegionSize(),new BlockPos(old.getCompound("RegionEdge").getInt("locX"),
                                old.getCompound("RegionEdge").getInt("locY"),old.getCompound("RegionEdge").getInt("locZ")),"Legacy mine dimensions lost");
                        helper.assertValueEqual(mine.hasOuterLayer(),old.getBoolean("HasOuterLayer"),"Legacy mine shell lost");
                        BlockPos start=mine.getBlockPos().offset(mine.getRegionOffset());
                        BlockPos end=start.offset(mine.getRegionSize());
                        helper.assertValueEqual(mine.getRegion(),new net.minecraft.world.phys.AABB(
                                net.minecraft.world.phys.Vec3.atLowerCornerOf(start),net.minecraft.world.phys.Vec3.atLowerCornerOf(end)),
                                "Copied mine boundaries differ from original min-inclusive/max-exclusive semantics");
                        helper.assertValueEqual(mine.getRemainingTimeToFill(),old.getInt("Time"),"Mine timer lost");
                        for (Tag raw:migrated.getList("Items",10)) {
                            var item=(CompoundTag)raw;
                            var actual=mine.getItem(item.getInt("Slot"));
                            helper.assertValueEqual(actual.getCount(),item.getInt("count"),"Weighted mine count lost");
                            helper.assertValueEqual(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(actual.getItem()).toString(),
                                    item.getString("id"),"Weighted mine item lost");
                        }
                    }
                    entities++;
                }
                try (var output=new DataOutputStream(Files.newOutputStream(evidence.resolve("migrated-chunks").resolve(path.getFileName())))) {
                    NbtIo.write(chunk,output);
                }
            }
        }
        helper.assertTrue(mines>0 && rents>0 && regions>0,"Copied evidence missing a legacy block type");
        Files.writeString(evidence.resolve("runtime-results.txt"),"Copied runtime entities="+entities+", regions="+regions+", rents="+rents+", mines="+mines+"\n");
        helper.succeed();
    }

    private static boolean sameValue(Tag expected, Tag actual) {
        // 1.18 saved some durations as ints; CPlots' canonical codec writes floats/longs.
        if (expected instanceof NumericTag a && actual instanceof NumericTag b)
            return Double.compare(a.getAsDouble(), b.getAsDouble()) == 0;
        return Objects.equals(expected, actual);
    }
}

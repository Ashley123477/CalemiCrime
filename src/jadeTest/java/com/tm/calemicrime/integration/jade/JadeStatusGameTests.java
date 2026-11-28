package com.tm.calemicrime.integration.jade;

import com.tm.calemicrime.block.BlockCannabis;
import com.tm.calemicrime.blockentity.BlockEntityCannabis;
import com.tm.calemicrime.cannabis.CannabisGenetics;
import com.tm.calemicrime.cannabis.CannabisStage;
import com.tm.calemicrime.init.InitItems;
import java.lang.reflect.Proxy;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import snownee.jade.api.BlockAccessor;

/** Included only by -PwithJade; checks the real provider using Jade's installed API. */
@GameTestHolder("calemicrime")
@PrefixGameTestTemplate(false)
public final class JadeStatusGameTests {
    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void rootAndUpperSectionReportIdenticalPrivateStatus(GameTestHelper helper) {
        BlockPos root = new BlockPos(2, 2, 2);
        helper.setBlock(root.below(), Blocks.FARMLAND);
        helper.setBlock(root, InitItems.CANNABIS.get());
        BlockEntityCannabis plant = helper.getBlockEntity(root);
        plant.initialize(CannabisGenetics.pure("blueberry"), helper.getLevel().getRandom());
        helper.assertTrue(plant.forceStage(helper.getLevel(), CannabisStage.READY), "Could not grow fixture");
        var rootData = status(helper, root);
        helper.assertValueEqual(rootData, status(helper, root.above()), "Upper section reports different status");
        helper.assertValueEqual(rootData.getString("Stage"), "ready", "Ready stage was not reported");
        helper.assertValueEqual(rootData.getLong("NextPenalty"), plant.stressGraceTicks() + plant.stressTicksPerGrade(), "Jade did not use this plant's scaled countdown");
        Set<String> fields = Set.of("Stage", "Loaded", "Problems", "Known", "Progress", "Penalty", "StressEnabled", "NextPenalty");
        helper.assertValueEqual(rootData.getAllKeys(), fields, "HUD payload exposed unexpected fields");
        helper.setBlock(root.below(), Blocks.DIRT);
        var poor = status(helper, root.above());
        helper.assertTrue((poor.getInt("Problems") & BlockEntityCannabis.MISSING_FARMLAND) != 0,
                "Ready plant's upper section omitted missing farmland");
        helper.assertValueEqual(poor.getString("Stage"), "ready", "Poor conditions changed readiness");
        helper.succeed();
    }

    private static CompoundTag status(GameTestHelper helper, BlockPos relative) {
        BlockPos position = helper.absolutePos(relative);
        BlockAccessor accessor = (BlockAccessor) Proxy.newProxyInstance(BlockAccessor.class.getClassLoader(),
                new Class<?>[]{BlockAccessor.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getLevel" -> helper.getLevel();
                    case "getBlock" -> helper.getLevel().getBlockState(position).getBlock();
                    case "getPosition" -> position;
                    default -> throw new UnsupportedOperationException("Unexpected accessor request: " + method.getName());
                });
        var data = new CompoundTag();
        CannabisJadePlugin.Status.INSTANCE.appendServerData(data, accessor);
        helper.assertTrue(data.contains("CalemiCrimeCannabisStatus"), "Jade did not receive plant status");
        return data.getCompound("CalemiCrimeCannabisStatus");
    }
}

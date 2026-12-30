package com.trtr;

import com.trtr.block.entity.KilnBlockEntity;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.furnacegear.DamperBlock;
import com.trtr.furnacegear.FurnaceGearModule;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.Ores;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 炉窑附件：风门。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class FurnaceGearGameTests {
    private static KilnBlockEntity kiln(GameTestHelper helper, BlockPos pos, int damper) {
        helper.setBlock(pos, TRTRBlocks.KILN.get());
        helper.setBlock(pos.above(), FurnaceGearModule.DAMPER.get().defaultBlockState().setValue(DamperBlock.SETTING, damper));
        KilnBlockEntity kiln = helper.getBlockEntity(pos);
        kiln.insert(Compositions.with(TRTRItems.CRUSHED_ORE.get(), Ores.chalcocite()));
        kiln.insert(Compositions.with(TRTRItems.CRUSHED_ORE.get(), Mixture.of(Heat.AMBIENT_K, TRTRSubstances.HEMATITE, 6)));
        kiln.addFuel(FurnaceFuel.CHARCOAL);
        kiln.addFuel(FurnaceFuel.CHARCOAL);
        helper.assertTrue(kiln.ignite() && kiln.chimneyHeight() == 1, "The damper is a length of chimney too");
        for (int second = 0; second < 120; second++) kiln.stepSecond();
        return kiln;
    }

    /** 同样两份木炭、同样的矿：开着的窑焙掉硫，关死的窑凉一些、省炭、留着硫，赤铁矿变成磁铁矿。 */
    @GameTest(template = "empty")
    public static void aShutDamperSmothersTheKiln(GameTestHelper helper) {
        KilnBlockEntity open = kiln(helper, new BlockPos(1, 1, 1), 3);
        KilnBlockEntity shut = kiln(helper, new BlockPos(5, 1, 5), 0);
        helper.assertTrue(open.temperature() > shut.temperature() + 150 && shut.fuelCount() > open.fuelCount() && shut.smothered(),
                "Hotter and hungrier open, cooler and thrifty shut");
        helper.assertTrue(!Compositions.of(open.getItem(0)).contains(TRTRSubstances.CHALCOCITE)
                && Compositions.of(shut.getItem(0)).contains(TRTRSubstances.CHALCOCITE), "Roasting needs the air");
        helper.assertTrue(Compositions.of(open.getItem(1)).contains(TRTRSubstances.HEMATITE)
                && Math.abs(Compositions.of(shut.getItem(1)).amountOf(TRTRSubstances.MAGNETITE) - 4) < 1e-6, "Hematite is reduced only in the smoke");
        BlockPos damper = shut.getBlockPos().above();
        helper.getLevel().setBlock(damper.relative(Direction.EAST), net.minecraft.world.level.block.Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
        for (int second = 0; second < 60; second++) shut.stepSecond();
        helper.assertTrue(!shut.smothered() && !Compositions.of(shut.getItem(0)).contains(TRTRSubstances.CHALCOCITE),
                "A redstone signal draws the plate up and the roast goes on");
        helper.succeed();
    }
}

package com.trtr;

import java.util.List;

import com.trtr.block.Reconnecting;
import com.trtr.electric.ElectricModule;
import com.trtr.fluid.FluidModule;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 旧存档里的管道、导线载入后补上连接（docs/033）。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class LooksGameTests {
    private static <T extends Comparable<T>> void shows(GameTestHelper helper, BlockPos pos, Property<T> property, T value, String what) {
        BlockState state = helper.getBlockState(pos);
        helper.assertTrue(state.hasProperty(property), what + ": " + state + " has no " + property.getName());
        helper.assertTrue(state.getValue(property).equals(value), what + ": expected " + property.getName() + "=" + value + ", got " + state);
    }

    /** 旧存档里的管道和导线没算过连接：区块载入时排一刻，自己补上（docs/033 缺陷）。 */
    @GameTest(template = "empty")
    public static void connectionsFromOldSavesAreRepairedWhenTheChunkLoads(GameTestHelper helper) {
        int silent = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE; // as read from disk: no shape updates
        List<Block> blocks = List.of(FluidModule.CERAMIC_PIPE.get(), FluidModule.GAS_PIPE.get(), ElectricModule.OVERHEAD_WIRE.get());
        for (int i = 0; i < blocks.size(); i++) {
            BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1 + 2 * i));
            helper.getLevel().setBlock(pos, blocks.get(i).defaultBlockState(), silent);
            helper.getLevel().setBlock(pos.east(), blocks.get(i).defaultBlockState(), silent);
            helper.assertTrue(((Reconnecting) blocks.get(i)).unconnected(helper.getLevel().getBlockState(pos)), "Placed like an old save: unconnected");
        }
        LevelChunk chunk = helper.getLevel().getChunkAt(helper.absolutePos(new BlockPos(1, 1, 1)));
        LevelChunk other = helper.getLevel().getChunkAt(helper.absolutePos(new BlockPos(2, 1, 5)));
        Reconnecting.OnChunkLoad.onLoad(new ChunkEvent.Load(chunk, false));
        if (other != chunk) Reconnecting.OnChunkLoad.onLoad(new ChunkEvent.Load(other, false));
        helper.runAfterDelay(4, () -> {
            for (int i = 0; i < blocks.size(); i++) {
                BlockPos pos = new BlockPos(1, 1, 1 + 2 * i);
                shows(helper, pos, net.minecraft.world.level.block.PipeBlock.EAST, true, "Repaired after load: " + blocks.get(i));
                shows(helper, pos.east(), net.minecraft.world.level.block.PipeBlock.WEST, true, "And its neighbour");
            }
            helper.succeed();
        });
    }
}

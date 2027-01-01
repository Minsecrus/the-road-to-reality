package com.trtr.fluid;

import java.util.ArrayList;
import java.util.List;

import com.trtr.TRTR;
import com.trtr.chem.Solution;
import com.trtr.measure.Measures;
import com.trtr.measure.Quantity;
import com.trtr.process.WaterScale;
import com.trtr.water.Waters;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** A water works in small: an intake in a pool, a pump, a tower, two houses (docs/058). */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class PipeworkGameTests {
    private static void run(GameTestHelper helper, Block pipe, BlockPos... path) {
        for (BlockPos pos : path) helper.setBlock(pos, pipe);
    }

    private static List<BlockPos> between(BlockPos from, BlockPos to) {
        List<BlockPos> path = new ArrayList<>();
        BlockPos.betweenClosed(from, to).forEach(pos -> path.add(pos.immutable()));
        return path;
    }

    private static VesselBlockEntity vessel(GameTestHelper helper, BlockPos pos, VesselKind kind) {
        helper.setBlock(pos, FluidModule.block(kind));
        return helper.getBlockEntity(pos);
    }

    private static double read(GameTestHelper helper, BlockPos pos, Quantity quantity) {
        return Measures.truth(helper.getLevel(), helper.absolutePos(pos), quantity, null);
    }

    /** The pump lifts what it is turned to lift, feels the height and the pipe, and cannot suck from eleven blocks; the tower feeds both houses with the pump at rest, the near one best. */
    @GameTest(template = "empty")
    public static void aTowerFeedsTwoHousesAndAPumpStaysNearTheWater(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        for (BlockPos pos : between(new BlockPos(0, 0, 0), new BlockPos(4, 1, 4))) helper.setBlock(pos, Blocks.STONE_BRICKS);
        List<BlockPos> pool = between(new BlockPos(1, 1, 1), new BlockPos(3, 1, 3));
        for (BlockPos pos : pool) helper.setBlock(pos, Blocks.WATER);
        BlockPos mouthPos = new BlockPos(2, 1, 2);
        helper.setBlock(mouthPos, FluidModule.PIPE_MOUTH.get().defaultBlockState().setValue(PipeMouthBlock.WATERLOGGED, true));
        PipeMouthBlockEntity mouth = helper.getBlockEntity(mouthPos);
        Waters.recheck(level);

        int[] stands = {4, 10, 14}; // three, nine and thirteen blocks over the water
        double[] lifted = new double[3];
        for (int i = 0; i < 3; i++) {
            BlockPos pumpPos = new BlockPos(2, stands[i], 2);
            run(helper, FluidModule.CERAMIC_PIPE.get(), between(new BlockPos(2, 2, 2), pumpPos.below()).toArray(BlockPos[]::new));
            helper.setBlock(pumpPos, FluidModule.PUMP.get().defaultBlockState().setValue(PumpBlock.FACING, Direction.UP));
            VesselBlockEntity tank = vessel(helper, pumpPos.above(), VesselKind.LARGE_BARREL);
            PumpBlockEntity pump = helper.getBlockEntity(pumpPos);
            for (int second = 0; second < 10; second++) {
                pump.supplied(1);
                mouth.stepSecond();
            }
            lifted[i] = tank.volumeMb();
            if (i == 0) {
                helper.assertTrue(Math.abs(read(helper, new BlockPos(2, 3, 2), Quantity.FLOW) - WaterScale.litresPerSecond(100)) < 1e-6, "A gauge in the line reads the litres");
                helper.assertTrue(pump.head() > 4 && pump.head() < 5 && pump.demandWatts() > 100, "From the pool to the top of the tank: " + pump.head() + ", " + pump.demandWatts() + " W");
            }
            for (BlockPos pos : between(new BlockPos(2, 2, 2), pumpPos.above())) helper.setBlock(pos, Blocks.AIR);
        }
        helper.assertTrue(Math.abs(lifted[0] - 1000) < 1e-6, "Near the water it draws full strokes: " + lifted[0]);
        helper.assertTrue(lifted[1] > 50 && lifted[1] < 600, "Nine blocks up it cavitates: " + lifted[1]);
        helper.assertTrue(lifted[2] == 0, "From thirteen nothing comes at all: " + lifted[2]);
        int left = (int) pool.stream().filter(pos -> level.getFluidState(helper.absolutePos(pos)).isSource()).count();
        helper.assertTrue(left == 9 - (int) ((lifted[0] + lifted[1]) / 1000), "and the pool is that much emptier: " + left);

        // The tower stands on its own now: a main down to the ground, a house beside it, a house at the end of a long line.
        VesselBlockEntity tower = vessel(helper, new BlockPos(6, 11, 6), VesselKind.IRON_TANK);
        tower.setSolution(Solution.water(16_000));
        run(helper, FluidModule.CERAMIC_PIPE.get(), between(new BlockPos(6, 2, 6), new BlockPos(6, 10, 6)).toArray(BlockPos[]::new));
        VesselBlockEntity near = vessel(helper, new BlockPos(7, 2, 6), VesselKind.LARGE_BARREL);
        run(helper, FluidModule.CERAMIC_PIPE.get(), between(new BlockPos(6, 2, 7), new BlockPos(6, 2, 8)).toArray(BlockPos[]::new));
        run(helper, FluidModule.CERAMIC_PIPE.get(), between(new BlockPos(1, 2, 8), new BlockPos(5, 2, 8)).toArray(BlockPos[]::new));
        run(helper, FluidModule.CERAMIC_PIPE.get(), between(new BlockPos(1, 2, 6), new BlockPos(1, 2, 7)).toArray(BlockPos[]::new));
        VesselBlockEntity far = vessel(helper, new BlockPos(2, 2, 6), VesselKind.LARGE_BARREL);
        for (int second = 0; second < 3; second++) FluidTransport.push(tower);
        double first = near.volumeMb(), other = far.volumeMb();
        helper.assertTrue(other > 100 && first > 1.5 * other, "With no pump both are served, the near one better: " + first + ", " + other);
        near.setSolution(Solution.water(near.capacityMb()));
        far.setSolution(Solution.water(far.capacityMb()));
        FluidTransport.push(tower);
        helper.assertTrue(read(helper, new BlockPos(6, 2, 6), Quantity.FLOW) == 0 && read(helper, new BlockPos(6, 2, 6), Quantity.PRESSURE) > read(helper, new BlockPos(6, 9, 6), Quantity.PRESSURE) + 60,
                "With both full nothing runs, and a gauge shows how high the tower stands over it: " + read(helper, new BlockPos(6, 2, 6), Quantity.PRESSURE));
        near.setSolution(Solution.EMPTY);
        far.setSolution(Solution.EMPTY);
        run(helper, FluidModule.CAST_IRON_PIPE.get(), between(new BlockPos(6, 2, 6), new BlockPos(6, 10, 6)).toArray(BlockPos[]::new));
        double before = tower.volumeMb();
        for (int second = 0; second < 3; second++) FluidTransport.push(tower);
        helper.assertTrue(far.volumeMb() > 1.2 * other, "A wider main and the far house gets more: " + far.volumeMb());
        helper.assertTrue(Math.abs(before - tower.volumeMb() - near.volumeMb() - far.volumeMb()) < 1e-6, "None of it lost");
        helper.succeed();
    }

    /** A hot tank, a pump, two ways round and home again: the pump pays friction only, the pipe cools what runs through it, and the long way comes home the colder. */
    @GameTest(template = "empty", batch = "pipe_circuit")
    public static void hotWaterGoesRoundAndComesHomeCooler(GameTestHelper helper) {
        VesselBlockEntity tank = vessel(helper, new BlockPos(1, 2, 1), VesselKind.IRON_TANK);
        tank.setSolution(Solution.water(8000).atTemperature(360));
        BlockPos pumpPos = new BlockPos(3, 2, 1);
        helper.setBlock(new BlockPos(2, 2, 1), FluidModule.CERAMIC_PIPE.get());
        helper.setBlock(pumpPos, FluidModule.PUMP.get().defaultBlockState().setValue(PumpBlock.FACING, Direction.EAST));
        PumpBlockEntity pump = helper.getBlockEntity(pumpPos);
        // Out to the fork at x = 5, back along z = 3 (short) and z = 6 (long), home into the tank's other side.
        run(helper, FluidModule.CERAMIC_PIPE.get(), new BlockPos(4, 2, 1), new BlockPos(5, 2, 1), new BlockPos(5, 2, 2));
        run(helper, FluidModule.CERAMIC_PIPE.get(), between(new BlockPos(1, 2, 3), new BlockPos(5, 2, 3)).toArray(BlockPos[]::new));
        run(helper, FluidModule.CERAMIC_PIPE.get(), between(new BlockPos(5, 2, 4), new BlockPos(5, 2, 6)).toArray(BlockPos[]::new));
        run(helper, FluidModule.CERAMIC_PIPE.get(), between(new BlockPos(1, 2, 6), new BlockPos(4, 2, 6)).toArray(BlockPos[]::new));
        run(helper, FluidModule.CERAMIC_PIPE.get(), new BlockPos(1, 2, 5), new BlockPos(1, 2, 4), new BlockPos(1, 2, 2));
        int[] pipes = new int[1];
        FluidTransport.registerCooling((level, stretch, kelvin, flow) -> {
            pipes[0] += stretch.size();
            return 290 + (kelvin - 290) * Math.exp(-0.4 * stretch.size() / flow * 10);
        });
        pump.supplied(1);
        double moved = FluidTransport.push(tank);
        FluidTransport.registerCooling(null);
        helper.assertTrue(Math.abs(moved - 100) < 1e-6 && Math.abs(tank.volumeMb() - 8000) < 1e-6, "A stroke a second goes round, none is lost: " + moved + ", " + tank.volumeMb());
        helper.assertTrue(pipes[0] == 19, "Every pipe cools once: " + pipes[0]);
        helper.assertTrue(tank.solution().temperatureK() < 360 - 0.3 && tank.solution().temperatureK() > 359, "It comes home cooler: " + tank.solution().temperatureK());
        helper.assertTrue(pump.head() < 0.5, "No height to climb, only friction: " + pump.head());
        double near = read(helper, new BlockPos(3, 2, 3), Quantity.FLOW), far = read(helper, new BlockPos(3, 2, 6), Quantity.FLOW);
        helper.assertTrue(Math.abs(near + far - 0.1) < 1e-6 && near > far && far > 0.02, "The short way takes more: " + near + ", " + far);
        helper.succeed();
    }
}

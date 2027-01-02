package com.trtr.water;

import java.util.ArrayList;
import java.util.List;

import com.trtr.block.Looks;
import com.trtr.block.RunningState;
import com.trtr.electric.ElectricModule;
import com.trtr.environment.EnvironmentModule;
import com.trtr.fluid.FluidModule;
import com.trtr.process.WaterScale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** What the client check photographs of the water works (docs/058). Everything is set up as a player would leave it. */
public final class WaterScenes {
    private static void fill(ServerLevel level, BlockPos from, BlockPos to, BlockState state) {
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    private static BlockState facing(Block block, Direction way) {
        return block.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, way);
    }

    /** The five things that treat water, in the line of a pipe; the filters and the bed of stones clean, half and full. Names from west to east. */
    public static List<String> treatment(ServerLevel level, BlockPos at) {
        List<String> names = new ArrayList<>();
        List<BlockState> row = new ArrayList<>();
        row.add(facing(EnvironmentModule.TAILINGS_POND.get(), Direction.EAST));
        names.add("tailings pond");
        row.add(facing(EnvironmentModule.NEUTRALIZATION_POND.get(), Direction.EAST).setValue(Looks.FILL, 2));
        names.add("liming basin");
        for (int fill = 0; fill <= 2; fill++) {
            row.add(facing(WaterModule.SAND_FILTER.get(), Direction.EAST).setValue(Looks.FILL, fill));
            names.add("sand filter, mud " + fill);
        }
        row.add(facing(WaterModule.WATER_SOFTENER.get(), Direction.EAST));
        names.add("softener");
        for (int fill = 0; fill <= 2; fill++) {
            row.add(facing(WaterModule.TRICKLING_FILTER.get(), Direction.EAST).setValue(Looks.FILL, fill));
            names.add("trickling filter, slime " + fill);
        }
        for (int i = 0; i < row.size(); i++) {
            level.setBlock(at.east(2 * i), row.get(i), Block.UPDATE_ALL);
            level.setBlock(at.east(2 * i + 1), FluidModule.CAST_IRON_PIPE.get().defaultBlockState(), Block.UPDATE_ALL);
        }
        level.setBlock(at.west(), FluidModule.CAST_IRON_PIPE.get().defaultBlockState(), Block.UPDATE_ALL);
        return names;
    }

    /** A lock with a barge in its chamber: the near gate shut with its paddles drawn, the far gate open, the water two blocks up behind the near one. */
    public static void lock(ServerLevel level, BlockPos at) {
        fill(level, at, at.offset(14, 3, 3), Blocks.STONE_BRICKS.defaultBlockState());
        fill(level, at.offset(1, 0, 1), at.offset(13, 3, 2), Blocks.AIR.defaultBlockState());
        fill(level, at.offset(1, 0, 1), at.offset(9, 0, 2), Blocks.WATER.defaultBlockState());
        fill(level, at.offset(11, 0, 1), at.offset(13, 2, 2), Blocks.WATER.defaultBlockState());
        BlockState gate = WaterModule.LOCK_GATE.get().defaultBlockState().setValue(LockGateBlock.AXIS, Direction.Axis.Z);
        for (int y = 0; y <= 3; y++) for (int z = 1; z <= 2; z++) {
            level.setBlock(at.offset(4, y, z), gate.setValue(LockGateBlock.OPEN, true).setValue(LockGateBlock.WATERLOGGED, y == 0).setValue(LockGateBlock.LOW, z == 1).setValue(LockGateBlock.HIGH, z == 2),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            level.setBlock(at.offset(10, y, z), gate.setValue(LockGateBlock.PADDLE, y == 0).setValue(LockGateBlock.LOW, z == 1).setValue(LockGateBlock.HIGH, z == 2), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        fill(level, at.offset(1, 1, 3), at.offset(13, 3, 3), Blocks.AIR.defaultBlockState()); // the near wall is cut away for the camera
        var barge = com.trtr.barge.BargeModule.BARGE.get().create(level);
        if (barge != null) {
            barge.moveTo(at.getX() + 7, at.getY() + 0.55, at.getZ() + 2, -90, 0);
            level.addFreshEntity(barge);
        }
    }

    private static BoundingBox river;

    /** A river with a weir set up on a post and no wall yet: asked, it points in blue at every place the wall wants a block. */
    public static void weir(ServerLevel level, BlockPos at, Player player) {
        fill(level, at, at.offset(12, 3, 8), Blocks.GRASS_BLOCK.defaultBlockState());
        fill(level, at.offset(1, 0, 2), at.offset(11, 3, 6), Blocks.AIR.defaultBlockState());
        fill(level, at.offset(1, 0, 2), at.offset(11, 0, 6), Blocks.WATER.defaultBlockState());
        ChunkPos here = new ChunkPos(at);
        river = BoundingBox.fromCorners(at.offset(1, 0, 2), at.offset(11, 0, 6));
        Waters.layRiver(level, river, here, List.of(here, new ChunkPos(here.x + 300, here.z)), WaterScale.mbPerSecond(0.5), 0);
        BlockPos gate = at.offset(6, 2, 4);
        level.setBlock(gate.below(), Blocks.OAK_LOG.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(gate.below(2), Blocks.OAK_LOG.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(gate, WaterModule.WEIR.get().defaultBlockState().setValue(WeirBlock.FACING, Direction.EAST), Block.UPDATE_ALL);
        WaterData data = WaterData.get(level);
        Dams.Dam dam = data.dams.at(gate);
        for (int second = 0; second < 8; second++) data.dams.step(level, data, dam, 1);
        level.getBlockState(gate).useWithoutItem(level, player, new BlockHitResult(Vec3.atCenterOf(gate), Direction.UP, gate, false));
        for (int second = 0; second < 2; second++) data.dams.step(level, data, dam, 1);
    }

    /** Takes the river of the last scene out of the book again. */
    public static void noRiver(ServerLevel level) {
        WaterData data = WaterData.get(level);
        data.rivers.laidTimes = 1;
        if (river != null) Waters.unlayRiver(level, river);
        river = null;
        data.dams.dams.clear();
        data.floods.sheets.clear();
    }

    /** The turbine run backwards: a lever beside it, the glass pond above it filling. */
    public static void pumpedStorage(ServerLevel level, BlockPos at) {
        BlockState glass = Blocks.GLASS.defaultBlockState();
        fill(level, at.offset(1, 0, -1), at.offset(5, 0, 1), Blocks.STONE_BRICKS.defaultBlockState());
        fill(level, at.offset(1, 0, 0), at.offset(4, 0, 0), Blocks.WATER.defaultBlockState());
        level.setBlock(at, ElectricModule.WATER_TURBINE.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(at.north(), com.trtr.power.PowerModule.IRON_SHAFT.get().defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z), Block.UPDATE_ALL);
        for (int y = 1; y <= 3; y++) for (Direction side : Direction.Plane.HORIZONTAL) level.setBlock(at.relative(side).above(y), glass, Block.UPDATE_ALL);
        fill(level, at.offset(-1, 4, -1), at.offset(3, 6, 1), glass);
        fill(level, at.offset(0, 4, 0), at.offset(2, 6, 0), Blocks.AIR.defaultBlockState());
        fill(level, at.above(), at.above(3), Blocks.WATER.defaultBlockState());
        fill(level, at.offset(0, 4, 0), at.offset(2, 4, 0), Blocks.WATER.defaultBlockState());
        level.setBlock(at.west(), Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.WALL).setValue(LeverBlock.FACING, Direction.WEST).setValue(LeverBlock.POWERED, true), Block.UPDATE_ALL);
        if (level.getBlockEntity(at) instanceof com.trtr.electric.TurbineBlockEntity turbine) RunningState.show(turbine, true);
    }

    /** West to east: a tide gate shut and one with water running through, river silt and the sand at the tail of a pool, a lock gate shut. */
    public static List<String> pieces(ServerLevel level, BlockPos at) {
        level.setBlock(at, facing(WaterModule.TIDE_GATE.get(), Direction.SOUTH), Block.UPDATE_ALL);
        level.setBlock(at.east(2), facing(WaterModule.TIDE_GATE.get(), Direction.SOUTH).setValue(TideGateBlock.OPEN, true), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        level.setBlock(at.east(4), WaterModule.RIVER_SILT.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(at.east(6), WaterModule.LOCK_GATE.get().defaultBlockState().setValue(LockGateBlock.AXIS, Direction.Axis.X).setValue(LockGateBlock.LOW, true).setValue(LockGateBlock.HIGH, true), Block.UPDATE_ALL);
        level.setBlock(at.east(8), WaterModule.WEIR.get().defaultBlockState().setValue(WeirBlock.FACING, Direction.SOUTH), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        return List.of("tide gate, shut", "tide gate, running", "river silt", "lock gate", "weir");
    }

    /** A river over its banks: the field on the near side is under it, the one behind the dyke is dry. */
    public static void flood(ServerLevel level, BlockPos at) {
        fill(level, at, at.offset(18, 0, 10), Blocks.GRASS_BLOCK.defaultBlockState());
        fill(level, at.offset(8, 0, 0), at.offset(10, 0, 10), Blocks.WATER.defaultBlockState());
        for (int side : new int[] {2, 14}) {
            fill(level, at.offset(side, 0, 2), at.offset(side + 2, 0, 8), Blocks.FARMLAND.defaultBlockState().setValue(BlockStateProperties.MOISTURE, 7));
            fill(level, at.offset(side, 1, 2), at.offset(side + 2, 1, 8), Blocks.WHEAT.defaultBlockState().setValue(BlockStateProperties.AGE_7, 7));
        }
        fill(level, at.offset(12, 1, 0), at.offset(12, 1, 10), Blocks.STONE_BRICKS.defaultBlockState());
        fill(level, at.offset(-1, 1, -1), at.offset(19, 1, -1), Blocks.STONE_BRICKS.defaultBlockState());
        fill(level, at.offset(-1, 1, 11), at.offset(19, 1, 11), Blocks.STONE_BRICKS.defaultBlockState());
        fill(level, at.offset(-1, 1, -1), at.offset(-1, 1, 11), Blocks.STONE_BRICKS.defaultBlockState());
        ChunkPos here = new ChunkPos(at.offset(8, 0, 5));
        river = BoundingBox.fromCorners(at.offset(8, 0, 0), at.offset(10, 0, 10));
        Waters.layRiver(level, river, here, List.of(here, new ChunkPos(here.x + 300, here.z)), WaterScale.mbPerSecond(1), 0);
        WaterData.get(level).rivers.laidTimes = 4; // a day of thunder upstream
    }

    private WaterScenes() {}
}

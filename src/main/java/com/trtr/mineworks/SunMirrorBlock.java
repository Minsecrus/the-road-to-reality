package com.trtr.mineworks;

import java.util.EnumMap;
import java.util.Map;

import com.trtr.process.SunBeam;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 银镜（docs/013 银的用途、docs/019 照明）：把日光引进巷道。晴天白天看得见天的镜子接住日光，朝 FACING 射出去；
 * 光路上 {@link SunBeam#REACH} 格以内的下一面镜子接住再转一个方向，每转一次弱一档。照着的镜子自己发光。
 * 不是明火：瓦斯巷和缺氧的巷道里也照得亮。每秒重算一次，亮度沿光路一段一段传，两面镜子对照不会自己亮下去。
 */
public class SunMirrorBlock extends Block {
    /** 光射出去的方向。 */
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    /** 光的档数：直接照到日光是最高档，0 是没有光。 */
    public static final IntegerProperty BEAM = IntegerProperty.create("beam", 0, SunBeam.FULL);
    private static final int PERIOD = 20;
    private static final Map<Direction, VoxelShape> SHAPES = new EnumMap<>(Direction.class);

    static {
        SHAPES.put(Direction.NORTH, Shapes.or(box(1, 1, 9, 15, 15, 12), box(6, 6, 12, 10, 10, 16)));
        SHAPES.put(Direction.SOUTH, Shapes.or(box(1, 1, 4, 15, 15, 7), box(6, 6, 0, 10, 10, 4)));
        SHAPES.put(Direction.WEST, Shapes.or(box(9, 1, 1, 12, 15, 15), box(12, 6, 6, 16, 10, 10)));
        SHAPES.put(Direction.EAST, Shapes.or(box(4, 1, 1, 7, 15, 15), box(0, 6, 6, 4, 10, 10)));
        SHAPES.put(Direction.DOWN, Shapes.or(box(1, 9, 1, 15, 12, 15), box(6, 12, 6, 10, 16, 10)));
        SHAPES.put(Direction.UP, Shapes.or(box(1, 4, 1, 15, 7, 15), box(6, 0, 6, 10, 4, 10)));
    }

    public SunMirrorBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(BEAM, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, BEAM);
    }

    /** 朝放它的人看去的方向射。 */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getNearestLookingDirection());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACING));
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return rotate(state, mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        if (!old.is(this)) level.scheduleTick(pos, this, 1);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        level.scheduleTick(pos, this, PERIOD);
        int beam = beamAt(level, pos, state.getValue(FACING));
        if (beam != state.getValue(BEAM)) level.setBlock(pos, state.setValue(BEAM, beam), 3);
    }

    /** 这面镜子现在接到几档光。 */
    public static int beamAt(ServerLevel level, BlockPos pos, Direction facing) {
        if (level.isDay() && !level.isRaining() && level.canSeeSky(pos)) return SunBeam.FULL;
        int best = 0;
        for (Direction from : Direction.values()) {
            // light that arrives along the facing would strike the back of the glass
            if (from == facing.getOpposite()) continue;
            best = Math.max(best, SunBeam.reflected(incoming(level, pos, from)));
        }
        return best;
    }

    /** 顺着 from 那一侧看过去，正朝这里射光的镜子有几档；被挡住、太远、朝别处都是 0。 */
    private static int incoming(ServerLevel level, BlockPos pos, Direction from) {
        BlockPos.MutableBlockPos cursor = pos.mutable();
        for (int step = 0; step < SunBeam.REACH; step++) {
            cursor.move(from);
            if (!level.isLoaded(cursor)) return 0;
            BlockState state = level.getBlockState(cursor);
            if (state.getBlock() instanceof SunMirrorBlock) {
                return state.getValue(FACING) == from.getOpposite() ? state.getValue(BEAM) : 0;
            }
            if (state.getLightBlock(level, cursor) > 0) return 0;
        }
        return 0;
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return com.trtr.block.OpenModel.SHADE;
    }
}

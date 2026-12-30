package com.trtr.raremetals;

import java.util.EnumMap;
import java.util.Map;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 硒光电池：铁板上一层硒，压一层透光的薄膜，见光就出电（1883 年的弗里茨电池）。贴在任何一面上，每秒读一次正面那一格的光，
 * 日光、灯光、炉火都算，亮度 0～15 就是红石信号的强度。配接触器能让电灯天黑自己亮。
 */
public class SeleniumCellBlock extends DirectionalBlock {
    public static final MapCodec<SeleniumCellBlock> CODEC = simpleCodec(SeleniumCellBlock::new);
    public static final IntegerProperty POWER = BlockStateProperties.POWER;
    private static final int INTERVAL = 20;
    /** 贴在背面（FACING 的反面）的一块薄板。 */
    private static final Map<Direction, VoxelShape> SHAPES = new EnumMap<>(Map.of(
            Direction.UP, box(2, 0, 2, 14, 3, 14), Direction.DOWN, box(2, 13, 2, 14, 16, 14),
            Direction.NORTH, box(2, 2, 13, 14, 14, 16), Direction.SOUTH, box(2, 2, 0, 14, 14, 3),
            Direction.WEST, box(13, 2, 2, 16, 14, 14), Direction.EAST, box(0, 2, 2, 3, 14, 14)));

    public SeleniumCellBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP).setValue(POWER, 0));
    }

    @Override
    protected MapCodec<? extends DirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, POWER);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getClickedFace());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACING));
    }

    /** 正面那一格此刻有多亮；被不透光的方块挡死就是 0。 */
    public static int light(Level level, BlockPos pos, BlockState state) {
        return Math.max(0, Math.min(15, level.getMaxLocalRawBrightness(pos.relative(state.getValue(FACING)))));
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moved) {
        super.onPlace(state, level, pos, oldState, moved);
        if (!level.isClientSide() && !oldState.is(this)) level.scheduleTick(pos, this, 1);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        int power = light(level, pos, state);
        if (power != state.getValue(POWER)) {
            level.setBlock(pos, state.setValue(POWER, power), Block.UPDATE_ALL);
            level.updateNeighborsAt(pos.relative(state.getValue(FACING).getOpposite()), this);
        }
        level.scheduleTick(pos, this, INTERVAL);
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return state.getValue(POWER);
    }

    /** 隔着贴着的那块方块也给得到信号。 */
    @Override
    protected int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return direction == state.getValue(FACING) ? state.getValue(POWER) : 0;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        super.onRemove(state, level, pos, newState, moved);
        if (!state.is(newState.getBlock())) level.updateNeighborsAt(pos.relative(state.getValue(FACING).getOpposite()), this);
    }

    /** 模型不是实心立方体：不按整块给邻面压环境光暗影（docs/033）。 */
    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return com.trtr.block.OpenModel.SHADE;
    }
}

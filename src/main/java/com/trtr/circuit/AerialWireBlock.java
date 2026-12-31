package com.trtr.circuit;

import java.util.Map;

import com.trtr.block.Reconnecting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 天线线：细铜线，隔一段一个瓷瓶。一格一格接上去就行，接到收音机、发射机上的那一头是引下线。没有碰撞箱。 */
public class AerialWireBlock extends Block implements Reconnecting {
    public static final Map<Direction, BooleanProperty> SIDES = PipeBlock.PROPERTY_BY_DIRECTION;
    private static final VoxelShape SHAPE = Block.box(5, 5, 5, 11, 11, 11);

    public AerialWireBlock(Properties properties) {
        super(properties);
        BlockState bare = stateDefinition.any();
        for (BooleanProperty side : SIDES.values()) bare = bare.setValue(side, false);
        registerDefaultState(bare);
    }

    private static boolean joins(LevelAccessor level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getBlock() instanceof AerialWireBlock || state.getBlock() instanceof CircuitBlock machine && machine.<CircuitBlock.Kind>kind().aerial;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        SIDES.values().forEach(builder::add);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return reconnected(defaultBlockState(), context.getLevel(), context.getClickedPos());
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        return state.setValue(SIDES.get(side), joins(level, neighbourPos));
    }

    @Override
    public boolean unconnected(BlockState state) {
        return SIDES.values().stream().noneMatch(state::getValue);
    }

    @Override
    public BlockState reconnected(BlockState state, LevelAccessor level, BlockPos pos) {
        for (Direction side : Direction.values()) state = state.setValue(SIDES.get(side), joins(level, pos.relative(side)));
        return state;
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        Reconnecting.repair(state, level, pos);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return com.trtr.block.OpenModel.SHADE;
    }
}

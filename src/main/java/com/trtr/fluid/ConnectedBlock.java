package com.trtr.fluid;

import java.util.Map;
import java.util.function.Function;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 管、槽、阀：每一面一个布尔属性，放下时和邻居变化时重算，模型和碰撞箱按它拼。
 * 只管外观：液体和气体怎么走仍由 {@link FluidTransport}、{@link Atmosphere} 按方块判断，不看这些属性。
 * 一面都没接的画成南北向的一段。
 */
public abstract class ConnectedBlock extends Block implements com.trtr.block.Reconnecting {
    /** 六面的连接属性（与原版围栏、管状方块同名）。 */
    public static final Map<Direction, BooleanProperty> SIDES = net.minecraft.world.level.block.PipeBlock.PROPERTY_BY_DIRECTION;

    private final VoxelShape[] shapes = new VoxelShape[1 << 6];

    protected ConnectedBlock(Properties properties, VoxelShape core, Function<Direction, VoxelShape> arm) {
        super(properties);
        BlockState bare = stateDefinition.any();
        for (BooleanProperty side : SIDES.values()) {
            bare = bare.setValue(side, false);
        }
        registerDefaultState(bare);
        for (int mask = 0; mask < shapes.length; mask++) {
            VoxelShape shape = core;
            for (Direction side : Direction.values()) {
                boolean stub = mask == 0 && side.getAxis() == Direction.Axis.Z;
                if (stub || (mask >> side.get3DDataValue() & 1) != 0) {
                    shape = Shapes.or(shape, arm.apply(side));
                }
            }
            shapes[mask] = shape;
        }
    }

    /** 半径 radius 像素、从中心伸到 side 这一面的一段管。 */
    protected static VoxelShape arm(Direction side, double radius) {
        double low = 8 - radius;
        double high = 8 + radius;
        return switch (side) {
            case DOWN -> box(low, 0, low, high, low, high);
            case UP -> box(low, high, low, high, 16, high);
            case NORTH -> box(low, low, 0, high, high, low);
            case SOUTH -> box(low, low, high, high, high, 16);
            case WEST -> box(0, low, low, low, high, high);
            case EAST -> box(high, low, low, 16, high, high);
        };
    }

    /** side 这一面的邻居接不接得上；螺纹对不对得上另看（{@link com.trtr.steel.Threading}）。 */
    protected abstract boolean connects(LevelAccessor level, BlockPos neighbourPos, BlockState neighbour, Direction side);

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        SIDES.values().forEach(builder::add);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = defaultBlockState();
        for (Direction side : Direction.values()) {
            BlockPos next = context.getClickedPos().relative(side);
            state = state.setValue(SIDES.get(side), connects(context.getLevel(), next, context.getLevel().getBlockState(next), side));
        }
        return state;
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        FluidTransport.changed(level);
        return state.setValue(SIDES.get(side), joins(level, pos, neighbourPos, neighbour, side));
    }

    @Override
    protected void onPlace(BlockState state, net.minecraft.world.level.Level level, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(state, level, pos, old, moved);
        FluidTransport.changed(level);
    }

    @Override
    protected void onRemove(BlockState state, net.minecraft.world.level.Level level, BlockPos pos, BlockState next, boolean moved) {
        super.onRemove(state, level, pos, next, moved);
        FluidTransport.changed(level);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        int mask = 0;
        for (Direction side : Direction.values()) {
            if (state.getValue(SIDES.get(side))) {
                mask |= 1 << side.get3DDataValue();
            }
        }
        return shapes[mask];
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return moved(state, rotation::rotate);
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return moved(state, mirror::mirror);
    }

    private static BlockState moved(BlockState state, Function<Direction, Direction> turn) {
        BlockState result = state;
        for (Direction side : Direction.values()) {
            result = result.setValue(SIDES.get(turn.apply(side)), state.getValue(SIDES.get(side)));
        }
        return result;
    }

    @Override
    public boolean unconnected(BlockState state) {
        return SIDES.values().stream().noneMatch(state::getValue);
    }

    @Override
    public BlockState reconnected(BlockState state, LevelAccessor level, BlockPos pos) {
        for (Direction side : Direction.values()) {
            BlockPos next = pos.relative(side);
            state = state.setValue(SIDES.get(side), joins(level, pos, next, level.getBlockState(next), side));
        }
        return state;
    }

    private boolean joins(LevelAccessor level, BlockPos pos, BlockPos next, BlockState neighbour, Direction side) {
        return connects(level, next, neighbour, side) && com.trtr.steel.Threading.joined(level, pos, next);
    }

    /** 放下的那一刻还不知道是什么螺纹，物品上的记到方块上以后再看一遍接不接得上；挨着的也跟着重看。 */
    @Override
    public void setPlacedBy(net.minecraft.world.level.Level level, BlockPos pos, BlockState state, @org.jetbrains.annotations.Nullable net.minecraft.world.entity.LivingEntity placer,
            net.minecraft.world.item.ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide() || !com.trtr.steel.Threading.threaded(level, pos)) return;
        level.setBlock(pos, reconnected(state, level, pos), Block.UPDATE_ALL);
        for (Direction side : Direction.values()) {
            BlockPos next = pos.relative(side);
            if (level.getBlockState(next).getBlock() instanceof ConnectedBlock other) level.setBlock(next, other.reconnected(level.getBlockState(next), level, next), Block.UPDATE_ALL);
        }
    }

    /** 区块载入时排的那一刻（旧存档里没算过连接的管道，见 {@link com.trtr.block.Reconnecting}）。 */
    @Override
    protected void tick(BlockState state, net.minecraft.server.level.ServerLevel level, BlockPos pos, net.minecraft.util.RandomSource random) {
        com.trtr.block.Reconnecting.repair(state, level, pos);
    }
}

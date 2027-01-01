package com.trtr.fluid;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 阀门（docs/018）：手动的右键开关；红石的有信号才开。关着时管路在这里断开。 */
public class ValveBlock extends ConnectedBlock {
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;

    /** 手轮（红石阀是执行器）装在第一个没接管的面上，从顶面数起；方块状态文件里的顺序与此相同。 */
    private static final Direction[] CONTROL = {Direction.UP, Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.DOWN};

    private final boolean redstone;

    public ValveBlock(Properties properties, boolean redstone) {
        super(properties, box(4, 4, 4, 12, 12, 12), side -> arm(side, 4));
        this.redstone = redstone;
        registerDefaultState(defaultBlockState().setValue(OPEN, false));
    }

    /** 开着几成，0 关死，1 全开。 */
    static double opening(Level level, BlockPos pos, BlockState state) {
        return state.getValue(OPEN) ? 1 : 0;
    }

    /** 这一秒从阀里过了这么多。 */
    static void passed(Level level, BlockPos pos, double milliBuckets) {}

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(OPEN);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return super.getStateForPlacement(context).setValue(OPEN, redstone && context.getLevel().hasNeighborSignal(context.getClickedPos()));
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (redstone) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide()) {
            level.setBlock(pos, state.cycle(OPEN), 3);
            level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.6F, state.getValue(OPEN) ? 0.8F : 1.1F);
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        if (redstone && !level.isClientSide()) {
            boolean powered = level.hasNeighborSignal(pos);
            if (powered != state.getValue(OPEN)) {
                level.setBlock(pos, state.setValue(OPEN, powered), 3);
            }
        }
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        VoxelShape shape = super.getShape(state, level, pos, context);
        for (Direction side : CONTROL) {
            if (!state.getValue(SIDES.get(side))) {
                return Shapes.or(shape, arm(side, 4));
            }
        }
        return shape;
    }

    @Override
    protected boolean connects(LevelAccessor level, BlockPos neighbourPos, BlockState neighbour, Direction side) {
        return PipeBlock.carriesLiquid(neighbour, side);
    }
}

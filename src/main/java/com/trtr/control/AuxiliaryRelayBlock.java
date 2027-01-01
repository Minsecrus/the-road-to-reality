package com.trtr.control;

import com.trtr.signal.SignalLines;
import com.trtr.signal.SignalPort;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * 中间继电器：背后是线圈，来红石，或者仪表线那头的触点合上，它就吸合；正面送红石，顶上一对触点接仪表线。
 * 浮子、压力开关这些只会出红石的，靠它把消息送上仪表线；远处的按钮靠它去拨只认红石的东西。
 */
public class AuxiliaryRelayBlock extends Block implements EntityBlock, SignalPort {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;
    private static final VoxelShape SHAPE = box(2, 0, 2, 14, 12, 14);

    public AuxiliaryRelayBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(POWERED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, POWERED);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AuxiliaryRelayBlockEntity(pos, state);
    }

    @Override
    public boolean port(BlockState state, Direction side) {
        return side == Direction.UP || side == state.getValue(FACING).getOpposite();
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState before, boolean moved) {
        super.onPlace(state, level, pos, before, moved);
        if (!before.is(this) && level.getBlockEntity(pos) instanceof AuxiliaryRelayBlockEntity relay) relay.look();
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbour, BlockPos from, boolean moved) {
        super.neighborChanged(state, level, pos, neighbour, from, moved);
        if (level.getBlockEntity(pos) instanceof AuxiliaryRelayBlockEntity relay) relay.look();
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moved) {
        if (level instanceof ServerLevel server && !now.is(this)) SignalLines.get(server).detach(pos);
        super.onRemove(state, level, pos, now, moved);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide()) player.displayClientMessage(net.minecraft.network.chat.Component.translatable(state.getValue(POWERED) ? "message.trtr.auxiliary_relay.pulled" : "message.trtr.auxiliary_relay.dropped"), true);
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    public boolean canConnectRedstone(BlockState state, BlockGetter level, BlockPos pos, @Nullable Direction direction) {
        return direction != null && direction.getAxis() == state.getValue(FACING).getAxis();
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return state.getValue(POWERED) && direction.getOpposite() == state.getValue(FACING) ? 15 : 0;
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

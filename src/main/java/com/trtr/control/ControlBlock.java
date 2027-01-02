package com.trtr.control;

import java.util.function.BiFunction;

import com.trtr.block.RunningState;
import com.trtr.electric.ElectricBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * 仪表柜的方块：正面是表盘，背面贴着被测的设备，左右两面收信号，另外几面送红石。
 * 接线和控制柜一个规矩，省得玩家记两套。仪表线也一样好记：背后进来，柜顶出去，底下进电。
 */
public class ControlBlock extends ElectricBlock implements com.trtr.signal.SignalPort {
    public enum Kind { CONTROLLER, SEQUENCER, RECORDER, POSITIONER, NUMERIC }

    public ControlBlock(Properties properties, Kind kind, VoxelShape shape, BiFunction<BlockPos, BlockState, ? extends BlockEntity> factory) {
        super(properties.lightLevel(state -> RunningState.light(state, 3)), kind, shape, factory);
        registerDefaultState(defaultBlockState().setValue(RunningState.RUNNING, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(RunningState.RUNNING);
    }

    /** 执行机构背后是它要拨的阀，信号从柜顶和正面进；别的柜子背后进、柜顶出，可编程控制器只进不出。 */
    @Override
    public boolean port(BlockState state, Direction side) {
        Kind kind = kind();
        if (kind == Kind.POSITIONER) return side == Direction.UP || side == state.getValue(FACING);
        if (kind == Kind.NUMERIC) return false;
        return side == state.getValue(FACING).getOpposite() || side == Direction.UP && kind != Kind.SEQUENCER;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moved) {
        if (level instanceof net.minecraft.server.level.ServerLevel server && !now.is(this)) com.trtr.signal.SignalLines.get(server).detach(pos);
        super.onRemove(state, level, pos, now, moved);
    }

    @Override
    public boolean canConnectRedstone(BlockState state, BlockGetter level, BlockPos pos, @Nullable Direction direction) {
        return direction != null;
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        // direction 是问的人所在的方向；换算成本方块朝那一面。
        return level.getBlockEntity(pos) instanceof ControllerBlockEntity controller ? controller.signalOn(direction.getOpposite()) : 0;
    }

    /** 放下去就看一眼背后贴着什么，量得了什么就量什么。 */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide()) return;
        if (level.getBlockEntity(pos) instanceof ControllerBlockEntity controller) controller.placed();
    }
}

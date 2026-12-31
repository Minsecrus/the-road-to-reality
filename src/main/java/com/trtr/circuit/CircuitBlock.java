package com.trtr.circuit;

import java.util.function.BiFunction;

import com.trtr.block.RunningState;
import com.trtr.electric.ElectricBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/** 装板子的机器和示波器的方块。 */
public class CircuitBlock extends ElectricBlock {
    public enum Kind {
        CRYSTAL_RECEIVER(true, 0), RADIO_RECEIVER(true, 5), SPARK_TRANSMITTER(true, 10), RADIO_TRANSMITTER(true, 6),
        CONTROL_CABINET(false, 3), OSCILLOSCOPE(false, 6);

        /** 接不接天线。 */
        public final boolean aerial;
        final int light;

        Kind(boolean aerial, int light) {
            this.aerial = aerial;
            this.light = light;
        }
    }

    public CircuitBlock(Properties properties, Kind kind, VoxelShape shape, BiFunction<BlockPos, BlockState, ? extends BlockEntity> factory) {
        super(properties.lightLevel(state -> RunningState.light(state, kind.light)), kind, shape, factory);
        registerDefaultState(defaultBlockState().setValue(RunningState.RUNNING, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(RunningState.RUNNING);
    }

    @Override
    public boolean canConnectRedstone(BlockState state, BlockGetter level, BlockPos pos, @Nullable Direction direction) {
        return direction != null && kind() != Kind.OSCILLOSCOPE;
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return kind() == Kind.CONTROL_CABINET || kind() == Kind.CRYSTAL_RECEIVER || kind() == Kind.RADIO_RECEIVER;
    }

    /** 控制柜只从正面、上面和下面送信号：另外三面是输入，不能听见自己。 */
    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        if (!isSignalSource(state)) return 0;
        Direction towards = direction.getOpposite();
        if (kind() == Kind.CONTROL_CABINET && towards.getAxis().isHorizontal() && towards != state.getValue(FACING)) return 0;
        return level.getBlockEntity(pos) instanceof Handler handler ? handler.signal() : 0;
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockEntity(pos) instanceof TransmitterBlockEntity transmitter) transmitter.beat();
        else if (level.getBlockEntity(pos) instanceof CabinetBlockEntity cabinet) cabinet.beat();
    }
}

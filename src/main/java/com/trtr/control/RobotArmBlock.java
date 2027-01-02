package com.trtr.control;

import com.trtr.block.RunningState;
import com.trtr.electric.ElectricBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import org.jetbrains.annotations.Nullable;

/** 机械手的底座：铸铁座子里是油泵、油箱和转盘；上面的臂由方块实体画。 */
public class RobotArmBlock extends ElectricBlock {
    public RobotArmBlock(Properties properties) {
        super(properties, RobotArmBlockEntity.Kind.ROBOT_ARM, Block.box(1, 0, 1, 15, 16, 15), RobotArmBlockEntity::new);
        registerDefaultState(defaultBlockState().setValue(RunningState.RUNNING, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(RunningState.RUNNING);
    }

    @Override
    public boolean canConnectRedstone(BlockState state, BlockGetter level, BlockPos pos, @Nullable Direction direction) {
        return direction != null;
    }
}

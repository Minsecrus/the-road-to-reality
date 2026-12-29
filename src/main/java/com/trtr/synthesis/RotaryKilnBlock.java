package com.trtr.synthesis;

import com.trtr.block.RunningState;
import com.trtr.power.MachineBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/** 回转窑：烧着的时候窑头看得见火。 */
public class RotaryKilnBlock extends MachineBlock {
    public RotaryKilnBlock(Properties properties, int light) {
        super(properties.lightLevel(state -> RunningState.light(state, light)), Block.box(0, 0, 0, 16, 16, 16), RotaryKilnBlockEntity::new);
        registerDefaultState(defaultBlockState().setValue(RunningState.RUNNING, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(RunningState.RUNNING);
    }
}

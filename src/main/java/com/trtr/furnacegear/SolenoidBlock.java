package com.trtr.furnacegear;

import com.trtr.electric.ElectricBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** 电磁开关的方块：红石线会自己接上来。 */
public class SolenoidBlock extends ElectricBlock {
    public SolenoidBlock(Properties properties) {
        super(properties, SolenoidBlockEntity.Kind.SOLENOID, Block.box(2, 0, 2, 14, 9, 14), SolenoidBlockEntity::new);
    }

    @Override
    public boolean canConnectRedstone(BlockState state, BlockGetter level, BlockPos pos, @Nullable Direction direction) {
        return direction != null;
    }
}

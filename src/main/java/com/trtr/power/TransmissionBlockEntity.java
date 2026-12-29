package com.trtr.power;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** 纯传动件：木轴、铁轴、齿轮箱、凸轮轴、离合器。没有自己的状态，几何和损耗都在方块上。 */
public class TransmissionBlockEntity extends MechanicalBlockEntity {
    public TransmissionBlockEntity(BlockPos pos, BlockState state) {
        super(PowerModule.TRANSMISSION_ENTITY.get(), pos, state);
    }

    @Override
    public boolean isCamshaft() {
        return getBlockState().getBlock() instanceof ShaftBlock shaft && shaft.isCamshaft();
    }

    @Override
    public boolean connects(Direction side, MechanicalBlockEntity other) {
        if (super.connects(side, other)) {
            // A camshaft's ends carry rotation onwards; a reciprocating load belongs on its side.
            return !other.isReciprocating();
        }
        return isCamshaft() && other.isReciprocating();
    }
}

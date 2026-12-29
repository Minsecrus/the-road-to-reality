package com.trtr.power;

import com.trtr.network.PowerSettlement;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** 齿轮箱：六面都能接，用来转向和分流。每个损耗 3%。 */
public class GearboxBlock extends MechBlock {
    public GearboxBlock(Properties properties) {
        super(properties, TransmissionBlockEntity::new);
    }

    @Override
    public boolean connects(BlockState state, Direction side) {
        return true;
    }

    @Override
    public double loss() {
        return PowerSettlement.GEARBOX_LOSS;
    }
}

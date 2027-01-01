package com.trtr.grid;

import com.trtr.electric.SwitchBlock;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** 油断路器：新装上的是断开的，灌了油才合得上。 */
public class OilBreakerBlock extends SwitchBlock {
    public OilBreakerBlock(Properties properties) {
        super(properties, OilBreakerBlockEntity.Kind.OIL_BREAKER, Block.box(1, 0, 1, 15, 16, 15), OilBreakerBlockEntity::new);
        registerDefaultState(defaultBlockState().setValue(OPEN, true));
    }

    /** 顶上报“断开了”，别的面听跳闸的命令。 */
    @Override
    protected boolean contacts() {
        return true;
    }

    @Override
    public boolean port(BlockState state, net.minecraft.core.Direction side) {
        return true;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }
}

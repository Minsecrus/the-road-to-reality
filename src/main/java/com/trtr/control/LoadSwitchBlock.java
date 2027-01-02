package com.trtr.control;

import com.trtr.electric.SwitchBlock;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** 减载开关：串在一路负载前面，表盘朝着人，电从左右两头进出。前后不通，挨着旁边那路也不会串。 */
public class LoadSwitchBlock extends SwitchBlock {
    public enum Kind { LOAD_SWITCH }

    public LoadSwitchBlock(Properties properties) {
        super(properties, Kind.LOAD_SWITCH, Block.box(1, 0, 1, 15, 14, 15), LoadSwitchBlockEntity::new);
    }

    /** 顶上报“断开了”，背面听命令：那头的触点合着，就一直断着。 */
    @Override
    protected boolean contacts() {
        return true;
    }

    @Override
    public boolean port(BlockState state, Direction side) {
        return side == Direction.UP || side == state.getValue(FACING).getOpposite();
    }
}

package com.trtr.signal;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** 有仪表接线端子的方块：仪表线朝它伸出一段。端子上此刻在干什么，由方块实体报给 {@link SignalLines#set}。 */
public interface SignalPort {
    /** 这一面有没有端子。 */
    boolean port(BlockState state, Direction side);
}

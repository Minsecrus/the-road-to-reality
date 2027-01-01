package com.trtr.settler;

import com.trtr.block.FacingShapes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.Shapes;

/** 值班钟：顶上的油灯亮着就是有人在值。 */
public class WatchClockBlock extends WatchBlock {
    private static final FacingShapes SHAPE = FacingShapes.of(Shapes.or(Block.box(3, 0, 8, 13, 14, 16), Block.box(6, 14, 10, 10, 16, 14)));

    public WatchClockBlock(Properties properties) {
        super(Watch.Kind.CLOCK, SHAPE, 7, properties);
    }
}

package com.trtr.settler;

import com.trtr.block.FacingShapes;
import com.trtr.block.Looks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;

/** 更鼓：打更的敲鼓报时，时辰看鼓前的香。香头亮着、冒着细烟，就是有人在值。 */
public class WatchDrumBlock extends WatchBlock {
    private static final FacingShapes SHAPE = FacingShapes.of(Shapes.or(Block.box(1, 0, 7, 15, 7, 14), Block.box(2, 3, 5, 14, 15, 16), Block.box(10, 0, 0.5, 14, 2, 4.5)));

    public WatchDrumBlock(Properties properties) {
        super(Watch.Kind.DRUM, SHAPE, 4, properties);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(Looks.RUNNING) || random.nextInt(3) != 0) return;
        // The tip of the stick: in front of the head, off to one side (scripts/generate_x_settlers_data.py, drum).
        Direction front = state.getValue(FACING), side = front.getClockWise();
        double out = 5.5 / 16, off = 4.0 / 16;
        level.addParticle(ParticleTypes.WHITE_SMOKE, pos.getX() + 0.5 + out * front.getStepX() + off * side.getStepX(), pos.getY() + 9.0 / 16,
                pos.getZ() + 0.5 + out * front.getStepZ() + off * side.getStepZ(), 0, 0.01, 0);
    }
}

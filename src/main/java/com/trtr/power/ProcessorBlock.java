package com.trtr.power;

import com.trtr.block.FacingShapes;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 捣矿机、磨盘、锯：投料、出料的加工机。 */
public class ProcessorBlock extends MachineBlock {
    private static final VoxelShape STAMP_MILL = Shapes.or(Block.box(0, 0, 2, 16, 5.5, 14), Block.box(0, 5.5, 3, 16, 16, 13));
    private static final VoxelShape MILLSTONE = Shapes.or(Block.box(0, 0, 0, 16, 2, 16), Block.box(1, 2, 1, 15, 11.6, 15),
            Block.box(6, 11.6, 6, 10, 16, 10));
    private static final VoxelShape SAW = Shapes.or(Block.box(0.5, 0, 1, 15.5, 6, 15), Block.box(0, 6, 0, 16, 8, 16),
            Block.box(4.5, 8, 7, 11.5, 14, 9), Block.box(6.2, 8, 13, 9.8, 16, 16), Block.box(6.2, 14, 6, 9.8, 16, 13));

    private final ProcessorBlockEntity.Kind kind;

    public ProcessorBlock(Properties properties, ProcessorBlockEntity.Kind kind) {
        super(properties, FacingShapes.of(shape(kind)).get(Direction.SOUTH), ProcessorBlockEntity::new);
        this.kind = kind;
    }

    private static VoxelShape shape(ProcessorBlockEntity.Kind kind) {
        return switch (kind) {
            case STAMP_MILL -> STAMP_MILL;
            case MILLSTONE -> MILLSTONE;
            case SAW -> SAW;
        };
    }

    public ProcessorBlockEntity.Kind kind() {
        return kind;
    }
}

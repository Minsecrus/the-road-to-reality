package com.trtr.dressing;

import com.trtr.block.FacingShapes;
import com.trtr.power.MachineBlock;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 接机械动力的选矿设备：碾、颚式破碎机、球磨机、圆池淘洗台、跳汰机、摇床、浮选槽。 */
public class DressingMachineBlock extends MachineBlock {
    // 外形以朝北为准，与 scripts/generate_x_dressing_data.py 里的模型一致；模型的北面朝着放下它的玩家。
    private static final VoxelShape EDGE_RUNNER = Shapes.or(Block.box(0, 0, 0, 16, 5, 16), Block.box(2, 5, 3, 5, 13, 13),
            Block.box(11, 5, 3, 14, 13, 13), Block.box(0, 7, 7, 16, 9, 9), Block.box(6, 5, 6, 10, 16, 10));
    private static final VoxelShape JAW_CRUSHER = Shapes.or(Block.box(1.6, 0, 1.6, 14.4, 15, 14), Block.box(0, 1, 1, 2, 15, 15),
            Block.box(14, 1, 1, 16, 15, 15));
    private static final VoxelShape BALL_MILL = Shapes.or(Block.box(0, 0, 3, 16, 3, 13), Block.box(0, 3, 5, 16, 10, 11),
            Block.box(3, 2, 2, 13, 14, 14));
    private static final VoxelShape BUDDLE = Shapes.or(Block.box(0, 0, 0, 16, 5, 16), Block.box(6, 5, 6, 10, 16, 10),
            Block.box(1.5, 7.5, 7, 14.5, 9, 9), Block.box(7, 9, 1.5, 9, 10.5, 14.5));
    private static final VoxelShape JIG = Shapes.or(Block.box(0.5, 0, 0.5, 15.5, 12, 15.5), Block.box(0.7, 12, 6, 15.3, 16, 8),
            Block.box(7, 12, 3, 9, 15, 13));
    private static final VoxelShape SHAKING_TABLE = Shapes.or(Block.box(3, 7, 1.5, 16, 9.4, 14.5), Block.box(4, 0, 2, 6, 7, 14),
            Block.box(13, 0, 2, 15, 7, 14), Block.box(0, 0, 4, 3, 12, 12), Block.box(3, 9.4, 13.5, 16, 11, 14.5),
            Block.box(3, 4.6, 0, 16, 6.8, 1.6));
    private static final VoxelShape FLOTATION_CELL = Shapes.or(Block.box(0.5, 0, 2.7, 15.5, 13, 15.3),
            Block.box(1, 3, 0.4, 15, 6.4, 2.7), Block.box(0.5, 13, 7.5, 15.5, 15.6, 10.5));

    private final DressingMachineBlockEntity.Kind kind;

    public DressingMachineBlock(Properties properties, DressingMachineBlockEntity.Kind kind) {
        super(properties, FacingShapes.of(shape(kind)).get(Direction.SOUTH), DressingMachineBlockEntity::new);
        this.kind = kind;
    }

    private static VoxelShape shape(DressingMachineBlockEntity.Kind kind) {
        return switch (kind) {
            case EDGE_RUNNER -> EDGE_RUNNER;
            case JAW_CRUSHER -> JAW_CRUSHER;
            case BALL_MILL -> BALL_MILL;
            case BUDDLE -> BUDDLE;
            case JIG -> JIG;
            case SHAKING_TABLE -> SHAKING_TABLE;
            case FLOTATION_CELL -> FLOTATION_CELL;
        };
    }

    public DressingMachineBlockEntity.Kind kind() {
        return kind;
    }
}

package com.trtr.power;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 人力曲柄、畜力绞盘。 */
public class SourceMachineBlock extends MachineBlock {
    /** 台架和朝玩家一侧的摇把。 */
    private static final VoxelShape CRANK = Shapes.or(Block.box(2, 0, 2, 14, 12.5, 13), Block.box(7, 7, 13, 9, 15, 16));
    /** 立柱、绳鼓和顶上的灯笼齿轮；长杠从头顶以下横出去，不挡人。 */
    private static final VoxelShape WHIM = Shapes.or(Block.box(0, 0, 6, 16, 2, 10), Block.box(6, 0, 0, 10, 2, 16),
            Block.box(4, 2, 4, 12, 16, 12));

    private final SourceBlockEntity.Kind kind;

    public SourceMachineBlock(Properties properties, SourceBlockEntity.Kind kind) {
        super(properties, kind == SourceBlockEntity.Kind.WHIM ? WHIM : CRANK, SourceBlockEntity::new);
        this.kind = kind;
    }

    public SourceBlockEntity.Kind kind() {
        return kind;
    }
}

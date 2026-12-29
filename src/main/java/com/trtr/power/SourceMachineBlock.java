package com.trtr.power;

import net.minecraft.world.level.block.Block;

/** 人力曲柄、畜力绞盘。 */
public class SourceMachineBlock extends MachineBlock {
    private final SourceBlockEntity.Kind kind;

    public SourceMachineBlock(Properties properties, SourceBlockEntity.Kind kind) {
        super(properties, Block.box(1, 0, 1, 15, 14, 15), SourceBlockEntity::new);
        this.kind = kind;
    }

    public SourceBlockEntity.Kind kind() {
        return kind;
    }
}

package com.trtr.power;

import net.minecraft.world.level.block.Block;

/** 捣矿机、磨盘、锯：投料、出料的加工机。 */
public class ProcessorBlock extends MachineBlock {
    private final ProcessorBlockEntity.Kind kind;

    public ProcessorBlock(Properties properties, ProcessorBlockEntity.Kind kind) {
        super(properties, Block.box(0, 0, 0, 16, 16, 16), ProcessorBlockEntity::new);
        this.kind = kind;
    }

    public ProcessorBlockEntity.Kind kind() {
        return kind;
    }
}

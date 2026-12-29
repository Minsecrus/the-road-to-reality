package com.trtr.dressing;

import com.trtr.power.MachineBlock;
import net.minecraft.world.level.block.Block;

/** 接机械动力的选矿设备：碾、颚式破碎机、球磨机、圆池淘洗台、跳汰机、摇床、浮选槽。 */
public class DressingMachineBlock extends MachineBlock {
    private final DressingMachineBlockEntity.Kind kind;

    public DressingMachineBlock(Properties properties, DressingMachineBlockEntity.Kind kind) {
        super(properties, Block.box(0, 0, 0, 16, 16, 16), DressingMachineBlockEntity::new);
        this.kind = kind;
    }

    public DressingMachineBlockEntity.Kind kind() {
        return kind;
    }
}

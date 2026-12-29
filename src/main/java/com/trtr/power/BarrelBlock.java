package com.trtr.power;

import net.minecraft.world.level.block.Block;

/**
 * 大木桶（docs/018 流体 容器）：桶板加铁箍，第一种不渗漏的大容器，容量 8000 mB。
 * 这里只有方块外壳和容量；装液体的逻辑由流体模块接入。
 */
public class BarrelBlock extends Block {
    public static final int CAPACITY_MB = 8000;

    public BarrelBlock(Properties properties) {
        super(properties);
    }

    public int capacityMb() {
        return CAPACITY_MB;
    }
}

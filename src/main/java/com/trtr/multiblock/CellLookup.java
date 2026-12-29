package com.trtr.multiblock;

/** 扫描器读取世界的唯一入口。测试里用数组或 Map 实现，游戏里由 LevelCellLookup 按方块标签实现。 */
@FunctionalInterface
public interface CellLookup {
    Cell at(int x, int y, int z);
}

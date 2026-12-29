package com.trtr.multiblock;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;

/** 把世界接到扫描器上：按方块标签给出每一格的属性；核心部件自身算作不限耐温的壁。 */
public final class LevelCellLookup implements CellLookup {
    private final BlockGetter level;
    private final BlockPos core;
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

    public LevelCellLookup(BlockGetter level, BlockPos core) {
        this.level = level;
        this.core = core;
    }

    @Override
    public Cell at(int x, int y, int z) {
        if (x == core.getX() && y == core.getY() && z == core.getZ()) {
            return Cell.CORE;
        }
        cursor.set(x, y, z);
        if (level instanceof Level world && !world.isLoaded(cursor)) {
            return Cell.SOLID;
        }
        return MasonryTags.cellOf(level.getBlockState(cursor));
    }
}

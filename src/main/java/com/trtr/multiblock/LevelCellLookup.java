package com.trtr.multiblock;

import com.trtr.lime.MortarSetting;
import com.trtr.lime.MortaredBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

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
        BlockState state = level.getBlockState(cursor);
        // 砂浆到点就算硬化，哪怕方块状态还没来得及换（区块刚加载回来）。
        if (state.getBlock() instanceof MortaredBlock && level instanceof Level world && MortarSetting.set(world, cursor, state)) {
            state = state.setValue(MasonryTags.CURED, true);
        }
        return MasonryTags.cellOf(state);
    }
}

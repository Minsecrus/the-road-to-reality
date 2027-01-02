package com.trtr.electric;

import com.trtr.block.Looks;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 电阻炉：炉膛里立着几根石墨棒，看炉门下面露出来的棒头就知道。 */
public final class RodFurnaceBlock extends RunningElectricBlock implements Looks.Source {
    /** 0 一根也没有，1 到四根，2 到八根，3 更多。 */
    public static final IntegerProperty RODS = IntegerProperty.create("rods", 0, 3);

    public RodFurnaceBlock(Properties properties, Enum<?> kind, VoxelShape shape, int light) {
        super(properties, kind, shape, ElectricFurnaceBlockEntity::new, light);
        registerDefaultState(defaultBlockState().setValue(RODS, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(RODS);
    }

    @Override
    public BlockState look(BlockState state, BlockEntity entity) {
        return entity instanceof ElectricFurnaceBlockEntity furnace ? state.setValue(RODS, Math.min(3, (furnace.rods() + 3) / 4)) : state;
    }
}

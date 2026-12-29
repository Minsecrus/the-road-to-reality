package com.trtr.leadsilver;

import com.trtr.lime.FurnaceCoreBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 灰吹炉（docs/013 M3d 灰吹法）。FLASH 为真表示出现了"闪光"：铅吹尽，皿上只剩银扣。 */
public class CupellationHearthBlock extends FurnaceCoreBlock {
    public static final BooleanProperty FLASH = BooleanProperty.create("flash");

    /** 正面的火口和顶上放灰皿的坑。 */
    private static final VoxelShape SHAPE = Shapes.join(mouth(4, 1, 12, 6, 4), Block.box(4, 13, 4, 12, 16, 12), BooleanOp.ONLY_FIRST);

    public CupellationHearthBlock(Properties properties) {
        super(properties, SHAPE, () -> LeadSilverModule.CUPELLATION_HEARTH_ENTITY.get());
        registerDefaultState(defaultBlockState().setValue(FLASH, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(FLASH);
    }
}

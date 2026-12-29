package com.trtr.leadsilver;

import com.trtr.lime.FurnaceCoreBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** 灰吹炉（docs/013 M3d 灰吹法）。FLASH 为真表示出现了"闪光"：铅吹尽，皿上只剩银扣。 */
public class CupellationHearthBlock extends FurnaceCoreBlock {
    public static final BooleanProperty FLASH = BooleanProperty.create("flash");

    public CupellationHearthBlock(Properties properties) {
        super(properties, () -> LeadSilverModule.CUPELLATION_HEARTH_ENTITY.get());
        registerDefaultState(defaultBlockState().setValue(FLASH, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(FLASH);
    }
}

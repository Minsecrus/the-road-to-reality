package com.trtr.synthesis;

import java.util.function.BiFunction;

import com.trtr.block.Looks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/** 装触媒的设备（变换炉、合成塔）：触媒在不在看得出来（docs/033）。 */
public class CatalystBlock extends SynthesisBlock implements Looks.Source {
    /** 方块实体告诉方块里面有没有触媒。 */
    public interface Holder {
        boolean hasCatalyst();
    }

    public CatalystBlock(Properties properties, BiFunction<BlockPos, BlockState, ? extends BlockEntity> factory) {
        super(properties, factory);
        registerDefaultState(defaultBlockState().setValue(Looks.FITTED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(Looks.FITTED);
    }

    @Override
    public BlockState look(BlockState state, BlockEntity entity) {
        return entity instanceof Holder holder ? state.setValue(Looks.FITTED, holder.hasCatalyst()) : state;
    }
}

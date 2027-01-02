package com.trtr.steel;

import com.trtr.fluid.PipeBlock;
import com.trtr.process.MaterialCompatibility.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** 丝扣钢管（蒸汽管、高压水管，1830 年代起）：两头车螺纹，用管接头拧在一起，承得住高压。螺纹对不上的拧不到一起，看着就没接上（{@link Threading}）。 */
public class ScrewedPipeBlock extends PipeBlock implements EntityBlock {
    public ScrewedPipeBlock(Properties properties, int bore) {
        super(properties, bore, Material.IRON, false);
    }

    @Override
    public int maxHead() {
        return Threading.MAX_HEAD;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ThreadedBlockEntity(pos, state);
    }
}

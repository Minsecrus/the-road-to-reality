package com.trtr.steel;

import com.trtr.fluid.PipeBlock;
import com.trtr.process.MaterialCompatibility.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** 丝扣钢管（蒸汽管、高压水管，1830 年代起）：两头车螺纹，用管接头拧在一起，承得住高压。螺纹对不上的拧不到一起，看着就没接上。 */
public class ScrewedPipeBlock extends PipeBlock implements EntityBlock {
    /** 十六个大气压：焊接钢管按公称压力 1.6 兆帕算。 */
    private static final int MAX_HEAD = 160;

    public ScrewedPipeBlock(Properties properties, int bore) {
        super(properties, bore, Material.IRON, false);
    }

    @Override
    public int maxHead() {
        return MAX_HEAD;
    }

    @Override
    protected boolean connects(LevelAccessor level, BlockPos neighbourPos, BlockState neighbour, Direction side) {
        return super.connects(level, neighbourPos, neighbour, side) && Threading.joined(level, neighbourPos.relative(side.getOpposite()), neighbourPos);
    }

    /** 放下的那一刻还不知道是什么螺纹，记上以后再看一遍接不接得上；挨着的管子也跟着重看。 */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide()) return;
        level.setBlock(pos, reconnected(state, level, pos), Block.UPDATE_ALL);
        for (Direction side : Direction.values()) {
            BlockPos next = pos.relative(side);
            if (level.getBlockState(next).getBlock() instanceof ScrewedPipeBlock other) level.setBlock(next, other.reconnected(level.getBlockState(next), level, next), Block.UPDATE_ALL);
        }
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ScrewedPipeBlockEntity(pos, state);
    }
}

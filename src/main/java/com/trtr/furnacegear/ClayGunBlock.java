package com.trtr.furnacegear;

import com.trtr.power.MachineBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 泥炮（docs/014 出铁、docs/018 高炉附件）：站在出铁口前面，炮口（FACING）对着它，放置时朝玩家面对的方向。
 * 红石信号的上升沿捅开出铁口；比较器读炉缸里积了多少铁。
 */
public class ClayGunBlock extends MachineBlock {
    public ClayGunBlock(Properties properties) {
        super(properties, Block.box(1, 0, 0, 15, 14, 16), ClayGunBlockEntity::new);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbour, BlockPos from, boolean moved) {
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof ClayGunBlockEntity gun) {
            gun.signal(level.hasNeighborSignal(pos));
        }
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof ClayGunBlockEntity gun ? gun.ironLevel() : 0;
    }
}

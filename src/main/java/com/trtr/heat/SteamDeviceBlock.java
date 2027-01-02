package com.trtr.heat;

import java.util.function.BiFunction;

import com.trtr.fluid.InlineDevice;
import com.trtr.ironworks.DeviceBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 接在汽管上的设备（{@link SteamPort}）共用的方块：朝向，热没热（LIT）。放下、拆掉都要叫管网重认。 */
public class SteamDeviceBlock extends DeviceBlock {
    public SteamDeviceBlock(Properties properties, VoxelShape north, BiFunction<BlockPos, BlockState, ? extends BlockEntity> factory) {
        super(properties, north, factory, true);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(state, level, pos, old, moved);
        if (!old.is(this)) SteamMains.changed();
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        super.onRemove(state, level, pos, next, moved);
        if (!next.is(this)) SteamMains.changed();
    }

    /** 水也从里面穿过的（暖气片、汽水换热器）：水管接在左右两头。 */
    public static final class Inline extends SteamDeviceBlock implements InlineDevice.Housing {
        public Inline(Properties properties, VoxelShape north, BiFunction<BlockPos, BlockState, ? extends BlockEntity> factory) {
            super(properties, north, factory);
        }

        @Override
        public boolean opens(BlockState state, Direction side) {
            return side.getAxis().isHorizontal() && side.getAxis() != state.getValue(FACING).getAxis();
        }
    }
}

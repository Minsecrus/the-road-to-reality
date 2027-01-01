package com.trtr.control;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** 画着线路的屏面：只让屏连成片、让人看得出哪盏灯是哪一路，自己不接线。 */
public class WallMimicBlockEntity extends WallPanelBlockEntity {
    public WallMimicBlockEntity(BlockPos pos, BlockState state) {
        super(ControlModule.WALL_MIMIC_ENTITY.get(), pos, state);
    }

    @Override
    protected double watts() {
        return 0;
    }

    @Override
    public boolean wired() {
        return false;
    }

    @Override
    protected void second(boolean powered) {
    }

    @Override
    protected void press(Player player, double u, double v) {
        BooleanProperty line = WallBlock.Mimic.at(u, v);
        level.setBlock(worldPosition, getBlockState().cycle(line), Block.UPDATE_ALL);
        level.playSound(null, worldPosition, SoundEvents.INK_SAC_USE, SoundSource.BLOCKS, 0.5F, 1.3F);
    }
}

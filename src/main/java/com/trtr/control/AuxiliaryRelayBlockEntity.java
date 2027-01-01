package com.trtr.control;

import com.trtr.signal.Contacts;
import com.trtr.signal.SignalLines;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** 中间继电器的线圈：背后来的是什么就听什么，一变就动。 */
public class AuxiliaryRelayBlockEntity extends BlockEntity implements SignalLines.Listener {
    public AuxiliaryRelayBlockEntity(BlockPos pos, BlockState state) {
        super(ControlModule.AUXILIARY_RELAY_ENTITY.get(), pos, state);
    }

    private Direction back() {
        return getBlockState().getValue(AuxiliaryRelayBlock.FACING).getOpposite();
    }

    void look() {
        if (!(level instanceof ServerLevel server)) return;
        BlockPos behind = worldPosition.relative(back());
        pull(Contacts.told(server, worldPosition, back()) || level.isLoaded(behind) && level.getSignal(behind, back()) > 0);
    }

    private void pull(boolean now) {
        boolean was = getBlockState().getValue(AuxiliaryRelayBlock.POWERED);
        if (was != now) {
            level.setBlock(worldPosition, getBlockState().setValue(AuxiliaryRelayBlock.POWERED, now), Block.UPDATE_ALL);
            level.playSound(null, worldPosition, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.25F, now ? 1.7F : 1.5F);
        }
        Contacts.tell(level, worldPosition, now);
    }

    @Override
    public void contact(Direction side, boolean closed, long time) {
        if (side == back()) look();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        // Next tick: whatever it listens to may still be loading.
        if (level instanceof ServerLevel server) server.getServer().tell(new net.minecraft.server.TickTask(server.getServer().getTickCount(), () -> {
            if (!isRemoved()) look();
        }));
    }
}

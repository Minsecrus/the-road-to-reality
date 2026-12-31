package com.trtr.furnacegear;

import com.trtr.electric.ElectricBlockEntity;
import com.trtr.network.ElectricSettlement;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 电磁开关：线圈一通电就吸动铁芯，拨贴着它的重机器（{@link Commanded}）的操纵杆。红石接通线圈，电从电网或电池来。
 * 出力气的是机器自己的轴，线圈只要几十瓦，一组电池就带得动。信号不断，每秒拨一次；机器还没干完就不理它。
 */
public class SolenoidBlockEntity extends ElectricBlockEntity {
    public enum Kind { SOLENOID }

    public static final double WATTS = 20;

    private boolean pulled;

    public SolenoidBlockEntity(BlockPos pos, BlockState state) {
        super(FurnaceGearModule.SOLENOID_ENTITY.get(), pos, state);
    }

    private boolean signalled() {
        return level != null && level.hasNeighborSignal(worldPosition);
    }

    @Override
    public double demandWatts() {
        return signalled() ? WATTS : 0;
    }

    @Override
    protected void work(ElectricSettlement.Result result, double ratio, double amperes) {
        boolean pull = signalled() && ratio > 0 && result.demand() > 0;
        if (pull != pulled) {
            pulled = pull;
            level.playSound(null, worldPosition, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.4F, pull ? 1.2F : 0.9F);
        }
        if (!pull) return;
        for (Direction side : Direction.values()) {
            BlockPos next = worldPosition.relative(side);
            if (level.isLoaded(next) && level.getBlockEntity(next) instanceof Commanded machine) machine.command();
        }
    }

    private boolean attached() {
        for (Direction side : Direction.values()) {
            if (level.getBlockEntity(worldPosition.relative(side)) instanceof Commanded) return true;
        }
        return false;
    }

    /** 右键看它缺什么：机器、信号还是电。 */
    @Override
    public void useEmpty(Player player) {
        player.displayClientMessage(Component.translatable("message.trtr.solenoid." + (!attached() ? "no_machine"
                : !signalled() ? "waiting" : pulled ? "pulled" : "no_current")), true);
    }
}

package com.trtr.control;

import com.trtr.process.CurrentLoop;
import com.trtr.signal.SignalLines;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

/** 手操器：面上一条 0～100 的刻度，点在哪里把手就推到哪里，屏后按这个数送 4～20 mA。远处的阀、汽门、控制棒跟着走。 */
public class WallSetterBlockEntity extends WallPanelBlockEntity implements Watched {
    /** 刻度在面上从多高到多高，和贴图对得上。 */
    public static final double BOTTOM = 4 / 16.0, TOP = 14 / 16.0;
    private static final double WATTS = 4;

    private double wanted;
    private boolean powered;

    public WallSetterBlockEntity(BlockPos pos, BlockState state) {
        super(ControlModule.WALL_SETTER_ENTITY.get(), pos, state);
    }

    @Override
    protected double watts() {
        return WATTS;
    }

    public double wanted() {
        return wanted;
    }

    /** 把手推到几成。 */
    public void set(double fraction) {
        wanted = Math.clamp(fraction, 0, 1);
        sync();
    }

    @Override
    protected void press(Player player, double u, double v) {
        // To the nearest twentieth, as a hand on a lever does; crouching, to the nearest hundredth.
        double steps = player.isShiftKeyDown() ? 100 : 20;
        set(Math.rint(Math.clamp((v - BOTTOM) / (TOP - BOTTOM), 0, 1) * steps) / steps);
        level.playSound(null, worldPosition, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.3F, 0.8F + (float) wanted);
        player.displayClientMessage(plate().copy().append(" · ").append(Component.translatable(powered ? "message.trtr.wall.setter" : "message.trtr.wall.setter_dead", Math.round(100 * wanted))), true);
    }

    @Override
    protected void second(boolean powered) {
        super.second(powered);
        this.powered = powered;
    }

    @Override
    protected SignalLines.Terminal input(boolean powered) {
        return SignalLines.Terminal.driver(CurrentLoop.milliamps(wanted), powered);
    }

    @Override
    public byte shows() {
        return (byte) (powered ? Math.round(100 * wanted) : -1);
    }

    @Override
    protected void look(CompoundTag tag) {
        tag.putDouble("wanted", wanted);
    }

    @Override
    protected void seen(CompoundTag tag) {
        wanted = tag.getDouble("wanted");
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("wanted", wanted);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        wanted = tag.getDouble("wanted");
    }
}

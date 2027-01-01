package com.trtr.control;

import java.util.List;

import com.trtr.block.RunningState;
import com.trtr.electric.ElectricBlockEntity;
import com.trtr.network.ElectricSettlement;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 仪表柜里的东西共有的一面：背后贴着设备读数，几面送红石，自己要吃电。
 *
 * <p>朝向和控制柜一样：正面对着人，背面贴着被测的设备，左右两面收信号。没有电就什么也不做，输出全部落下来——
 * 真的调节器也是这样设计的，气动的失气关阀，电动的失电断开。
 */
public abstract class ControllerBlockEntity extends ElectricBlockEntity {
    /** 电网塌下去这么多秒才算断电：发电机跟着负载走总慢一拍，不然一开大负载仪表就全忘了。 */
    private static final int CARRIES_OVER = 3;

    private int starved = CARRIES_OVER;
    protected boolean on = true;

    protected ControllerBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** 这台仪表要多少瓦。 */
    protected abstract double watts();

    /** 一秒一次，powered 说这一秒有没有电。 */
    protected abstract void second(boolean powered);

    /** 面板上的几行字。 */
    protected abstract void report(List<Component> lines);

    /** 这一面此刻送多少红石。 */
    public abstract int signalOn(Direction side);

    /** 面板要的全部东西。 */
    public abstract CompoundTag panel(HolderLookup.Provider registries);

    // ---- 朝向

    public Direction facing() {
        return getBlockState().getValue(ControlBlock.FACING);
    }

    /** 被测设备的位置：背面贴着的那一格。 */
    public BlockPos measuredPos() {
        return worldPosition.relative(facing().getOpposite());
    }

    /** 表贴着设备的哪一面。 */
    public Direction measuredSide() {
        return facing();
    }

    /** 左手边、右手边：人站在正面看，和控制柜一个规矩。 */
    public Direction side(int k) {
        return k == 0 ? facing().getClockWise() : facing().getCounterClockWise();
    }

    /**
     * 只从柜底进线。开关柜的电缆从地下进柜，这里也是；更要紧的是它不能当一段导线用——
     * 要是从背后的设备取电，自己一断开那台设备的接触器就把自己也断了，再也合不回来。
     */
    @Override
    public boolean connects(Direction side) {
        return side == Direction.DOWN;
    }

    /** 第 k 路输入此刻的红石强度（比较器读数也算）。 */
    protected int readInput(int k) {
        Direction from = side(k);
        BlockPos next = worldPosition.relative(from);
        if (level == null || !level.isLoaded(next)) return 0;
        BlockState state = level.getBlockState(next);
        int signal = level.getSignal(next, from);
        return state.hasAnalogOutputSignal() ? Math.max(signal, state.getAnalogOutputSignal(level, next)) : signal;
    }

    // ---- 电

    @Override
    public double demandWatts() {
        return on ? watts() : 0;
    }

    @Override
    protected void work(ElectricSettlement.Result result, double ratio, double amperes) {
        boolean live = energised() && accepts(result.supply()) && ratio > 0.5;
        starved = live ? 0 : Math.min(starved + 1, CARRIES_OVER);
        boolean powered = on && starved < CARRIES_OVER;
        running(powered);
        second(powered);
    }

    protected void running(boolean running) {
        BlockState state = getBlockState();
        if (level != null && state.hasProperty(RunningState.RUNNING) && state.getValue(RunningState.RUNNING) != running) {
            level.setBlock(worldPosition, state.setValue(RunningState.RUNNING, running), 3);
        }
    }

    public boolean isOn() {
        return on;
    }

    public void switchOn(boolean on) {
        this.on = on;
        setChanged();
    }

    /** 输出变了：通知邻居，拨一声。 */
    protected void flipped(boolean clicked) {
        if (level == null) return;
        level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        setChanged();
        if (clicked) level.playSound(null, worldPosition, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.3F, 1.5F);
    }

    /** 看了一眼表盘：此刻的读数抄进笔记本。 */
    protected abstract void note(ServerPlayer player);

    // ---- 手

    @Override
    public void useEmpty(Player player) {
        if (player instanceof ServerPlayer server) {
            ControlPayloads.open(server, this);
            note(server);
        }
        else player.displayClientMessage(status(), true);
    }

    @Override
    public Component status() {
        List<Component> lines = new java.util.ArrayList<>();
        report(lines);
        return lines.isEmpty() ? Component.empty() : lines.getFirst();
    }

    /** 面板上公共的几样。 */
    protected CompoundTag common(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("on", on);
        tag.putBoolean("powered", starved < CARRIES_OVER);
        List<Component> lines = new java.util.ArrayList<>();
        report(lines);
        tag.put("lines", ControlPayloads.texts(lines, registries));
        return tag;
    }

    /** 面板上做了一件事。 */
    public abstract void act(ServerPlayer player, ControlPayloads.Action action);

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("on", on);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        on = !tag.contains("on") || tag.getBoolean("on");
    }
}

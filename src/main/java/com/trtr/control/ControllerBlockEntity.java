package com.trtr.control;

import java.util.List;

import com.trtr.block.RunningState;
import com.trtr.electric.ElectricBlockEntity;
import com.trtr.measure.Stamps;
import com.trtr.network.ElectricSettlement;
import com.trtr.process.CurrentLoop;
import com.trtr.signal.SignalLines;
import com.trtr.signal.SignalPort;
import com.trtr.signal.SignalWireBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 仪表柜里的东西共有的一面：背后贴着设备读数，几面送红石，自己要吃电。
 *
 * <p>朝向和控制柜一样：正面对着人，背面贴着被测的设备，左右两面收信号。没有电就什么也不做，输出全部落下来——
 * 真的调节器也是这样设计的，气动的失气关阀，电动的失电断开。
 */
public abstract class ControllerBlockEntity extends ElectricBlockEntity implements Panel, com.trtr.electric.Insulated {
    @Override
    protected com.trtr.process.Insulation.Kind insulatedAs() {
        return com.trtr.process.Insulation.Kind.FITTING;
    }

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
    public int signalOn(Direction side) {
        return 0;
    }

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

    // ---- 仪表线

    /** 背后贴着的不是设备，是一条仪表线，或者另一台仪表的端子：读数从线上来。 */
    public boolean wired() {
        BlockPos back = measuredPos();
        if (level == null || !level.isLoaded(back)) return false;
        BlockState state = level.getBlockState(back);
        return state.getBlock() instanceof SignalWireBlock || state.getBlock() instanceof SignalPort device && device.port(state, facing());
    }

    /** 背后那条线上此刻走着多少毫安。 */
    public double milliamps() {
        return level instanceof ServerLevel server ? SignalLines.get(server).milliamps(worldPosition, facing().getOpposite()) : 0;
    }

    /** 一秒一次，量一个数：贴着设备就自己量，接着线就听线上的。 */
    protected double look(Channel channel) {
        return wired() ? channel.received(level, milliamps()) : channel.second(level, measuredPos(), measuredSide());
    }

    /** 刻度定过没有：放下去时照着背后定过，或者有人拨过。先放柜子后拉线的，线通了再定。 */
    private boolean fitted = true;

    /** 照着背后那样东西定量和量程。 */
    public abstract void pickMeasure();

    /** 放下去时调用。 */
    final void placed() {
        fitted = false;
        pickMeasure();
    }

    protected final void fit() {
        fitted = true;
        setChanged();
    }

    /** 放下去的时候看一眼背后：是线就照着线那头变送器的刻度来，是设备就挑一样量得了的。 */
    protected boolean pick(Channel channel) {
        if (!wired()) {
            boolean found = channel.pick(level, measuredPos(), measuredSide());
            if (found) fit();
            return found;
        }
        if (!(level instanceof ServerLevel server)) return false;
        for (SignalLines.Face face : SignalLines.get(server).others(worldPosition, facing().getOpposite())) {
            if (level.isLoaded(face.pos()) && level.getBlockEntity(face.pos()) instanceof Scaled sender) {
                channel.match(sender.scale());
                fit();
                return true;
            }
        }
        return false;
    }

    /** 送得出刻度的那一头：变送器、转发读数的记录仪。 */
    interface Scaled {
        Channel scale();
    }

    /** 柜顶的端子送什么；不送信号的返回 null。 */
    protected SignalLines.Terminal sends(boolean powered) {
        return null;
    }

    /** 背后接着线的时候，背后那只端子在圈里当什么。收信号的表供着电等对面来掐电流。 */
    protected SignalLines.Terminal input(boolean powered) {
        return SignalLines.Terminal.receiver(powered);
    }

    private void wire(boolean powered) {
        if (!(level instanceof ServerLevel server)) return;
        SignalLines lines = SignalLines.get(server);
        Direction back = facing().getOpposite();
        if (wired()) lines.set(worldPosition, back, input(powered));
        else lines.detach(worldPosition, back);
        SignalLines.Terminal out = sends(powered);
        if (out != null) lines.set(worldPosition, Direction.UP, out);
    }

    /** 读数没来是怎么没来的：表针掉到零以下，还是顶死在头上。是哪里坏了，要拿表笔沿线去找。 */
    protected Component silence(Channel channel) {
        if (!wired()) return Component.translatable("message.trtr.control.no_reading", channel.label());
        double now = milliamps();
        return Component.translatable(now <= CurrentLoop.DEAD_MA ? "message.trtr.signal.below_zero" : "message.trtr.signal.pinned",
                String.format(java.util.Locale.ROOT, "%.1f", now));
    }

    /** 抄进笔记本的是哪里的读数：隔着线的记这台表自己。 */
    protected BlockPos subject() {
        return wired() ? worldPosition : measuredPos();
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
        wire(powered);
        if (!fitted && wired()) pickMeasure();
        second(powered);
        wire(powered);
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

    // ---- 记录纸

    /** 撕下此刻这一截纸；没有记录仪的、纸上还什么都没有的返回空。 */
    protected ItemStack torn() {
        return ItemStack.EMPTY;
    }

    protected final ItemStack tear(StripChart paper, Channel channel, double setpoint) {
        if (paper.blank()) return ItemStack.EMPTY;
        ItemStack strip = new ItemStack(ControlModule.CHART_STRIP.get());
        strip.set(Chart.CHART.get(), new Chart(channel.quantity(), channel.dial().low(), channel.dial().high(), setpoint, paper.pace(),
                Chart.ink(paper.pen()), Chart.ink(paper.second()), Stamps.at(level, subject())));
        paper.tear();
        setChanged();
        return strip;
    }

    /** 面板上的“撕下”：换上去的那张白纸从身上出。 */
    protected void tear(ServerPlayer player) {
        var carried = com.trtr.haulage.Carried.of(player);
        for (int slot = 0; slot < carried.getContainerSize(); slot++) {
            if (!carried.getItem(slot).is(Items.PAPER)) continue;
            swap(player, carried.getItem(slot));
            carried.setChanged();
            return;
        }
        if (player.hasInfiniteMaterials()) swap(player, new ItemStack(Items.PAPER));
        else player.displayClientMessage(Component.translatable("message.trtr.chart.needs_paper"), true);
    }

    private void swap(Player player, ItemStack fresh) {
        ItemStack strip = torn();
        if (strip.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.trtr.chart.nothing_yet"), true);
            return;
        }
        fresh.consume(1, player);
        level.playSound(null, worldPosition, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.8F, 0.8F);
        com.trtr.haulage.Carried.give(player, strip);
    }

    // ---- 手

    /** 拿着一张白纸右键：旧的撕下来，新的装上去。 */
    @Override
    public boolean wants(ItemStack held) {
        return held.is(Items.PAPER);
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        swap(player, held);
    }

    @Override
    public boolean takes(ItemStack stack) {
        return wants(stack);
    }

    @Override
    public void useEmpty(Player player) {
        if (player instanceof ServerPlayer server) {
            ControlMenu.open(server, this);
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
        tag.put("lines", Panel.texts(lines, registries));
        return tag;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("on", on);
        tag.putBoolean("fitted", fitted);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        on = !tag.contains("on") || tag.getBoolean("on");
        fitted = !tag.contains("fitted") || tag.getBoolean("fitted");
    }
}

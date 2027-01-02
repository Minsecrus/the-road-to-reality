package com.trtr.control;

import java.util.List;
import java.util.Locale;

import com.trtr.block.RunningState;
import com.trtr.electric.ElectricBlockEntity;
import com.trtr.network.ElectricSettlement;
import com.trtr.process.CurrentLoop;
import com.trtr.signal.SignalLines;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 电动执行机构（docs/052）：小电动机带一根丝杠，把背后那只阀、汽门、风门拨到信号要的开度（{@link Throttled}）。
 *
 * <p>听仪表线的时候 4 mA 是关死，20 mA 是全开；没接线就听红石，强度十五档。两样不是一回事：红石 0 就是关死，
 * 仪表线上没有电流却是线断了。断了线停在哪里，由面板上那只旋钮定：放水的阀该开着，进汽的门该关上，
 * 选错了比不选更糟。停电时丝杠自锁，停在原处。
 */
public class PositionerBlockEntity extends ElectricBlockEntity implements Panel, com.trtr.electric.Insulated {
    /** 从关死走到全开要多少秒。电动阀门的执行机构多在十几秒到一分钟。 */
    private static final double STROKE_SECONDS = 20;
    /** 差这么一点不动：丝杠来回抖只是白磨。 */
    private static final double DEAD_BAND = 0.005;
    private static final double MOTOR_WATTS = 60, IDLE_WATTS = 3;

    /** 断了线怎么办。 */
    public enum Failing { HOLD, SHUT, OPEN }

    private Failing failing = Failing.HOLD;
    /** 信号要的开度；断线又选了停在原处时是 NaN。 */
    private double wanted = Double.NaN;
    private boolean moving;
    /** 只有几个档位的东西离要的开度最近也就到这里：信号没变之前不再去拨。 */
    private double rests = Double.NaN;

    public PositionerBlockEntity(BlockPos pos, BlockState state) {
        super(ControlModule.POSITIONER_ENTITY.get(), pos, state);
    }

    private Direction facing() {
        return getBlockState().getValue(ControlBlock.FACING);
    }

    /** 背后那样东西；拨不了的是 null。 */
    public Throttled target() {
        return level == null ? null : Throttles.at(level, worldPosition.relative(facing().getOpposite()));
    }

    @Override
    public boolean connects(Direction side) {
        return side == Direction.DOWN;
    }

    /** 接着仪表线没有：柜顶、正面两处端子，哪一处接了就听哪一处。 */
    private Direction wire() {
        if (!(level instanceof ServerLevel server)) return null;
        SignalLines lines = SignalLines.get(server);
        return lines.feeds(worldPosition, Direction.UP) ? Direction.UP : lines.feeds(worldPosition, facing()) ? facing() : null;
    }

    private double milliamps(Direction wire) {
        return level instanceof ServerLevel server ? SignalLines.get(server).milliamps(worldPosition, wire) : 0;
    }

    public void setFailing(Failing failing) {
        this.failing = failing;
        setChanged();
    }

    /** 信号要多少。 */
    private double command() {
        Direction wire = wire();
        if (wire == null) return level.getBestNeighborSignal(worldPosition) / 15.0;
        double now = milliamps(wire);
        if (CurrentLoop.reads(now)) return CurrentLoop.fraction(now);
        return switch (failing) {
            case HOLD -> Double.NaN;
            case SHUT -> 0;
            case OPEN -> 1;
        };
    }

    private double off() {
        Throttled target = target();
        if (target == null || !target.free() || Double.isNaN(wanted) || Math.abs(wanted - rests) <= DEAD_BAND) return 0;
        // Told to shut, it screws the valve home; a seat left a hair open leaks for ever.
        double goal = wanted <= DEAD_BAND ? 0 : wanted >= 1 - DEAD_BAND ? 1 : wanted;
        double off = goal - target.opening();
        return goal != wanted && off != 0 ? Math.copySign(Math.max(Math.abs(off), 2 * DEAD_BAND), off) : off;
    }

    @Override
    public double demandWatts() {
        return Math.abs(off()) > DEAD_BAND ? MOTOR_WATTS : IDLE_WATTS;
    }

    @Override
    protected void work(ElectricSettlement.Result result, double ratio, double amperes) {
        if (!(level instanceof ServerLevel server)) return;
        for (Direction side : new Direction[] {Direction.UP, facing()}) SignalLines.get(server).set(worldPosition, side, SignalLines.Terminal.load());
        wanted = command();
        boolean powered = energised() && accepts(result.supply()) && ratio > 0.5;
        double off = off();
        boolean moves = powered && Math.abs(off) > DEAD_BAND;
        if (moves) {
            Throttled target = target();
            double before = target.opening();
            target.setOpening(Math.clamp(before + Math.clamp(off, -1 / STROKE_SECONDS, 1 / STROKE_SECONDS), 0, 1));
            // A plate on hooks does not stop halfway: step it over once the screw has come as far as the next one.
            if (target.opening() == before) target.setOpening(wanted);
            moves = target.opening() != before;
            rests = moves ? Double.NaN : wanted;
            if (moves && !moving) level.playSound(null, worldPosition, SoundEvents.PISTON_CONTRACT, SoundSource.BLOCKS, 0.2F, 1.8F);
        }
        moving = moves;
        RunningState.show(this, moving);
        setChanged();
    }

    /** 比较器读的是阀真正停在哪里，不是信号要它去哪里。 */
    @Override
    public int analogSignal() {
        Throttled target = target();
        return target == null ? 0 : (int) Math.round(15 * target.opening());
    }

    @Override
    public void useEmpty(Player player) {
        if (player instanceof ServerPlayer server) ControlMenu.open(server, this);
    }

    private static String percent(double opening) {
        return String.format(Locale.ROOT, "%.0f", 100 * opening);
    }

    @Override
    public CompoundTag panel(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        List<Component> lines = new java.util.ArrayList<>();
        Throttled target = target();
        tag.putString("kind", "actuator");
        tag.putDouble("low", 0);
        tag.putDouble("high", 100);
        Panel.put(tag, "needle", target == null ? Double.NaN : target.opening());
        Panel.put(tag, "red", wanted);
        tag.putInt("lever", failing.ordinal());
        tag.putBoolean("closed", moving);
        lines.add(target == null ? Component.translatable("message.trtr.positioner.nothing")
                : !target.free() ? Component.translatable("message.trtr.positioner.governed")
                : Component.translatable("message.trtr.positioner.at", percent(target.opening())));
        Direction wire = wire();
        if (wire == null) {
            lines.add(Component.translatable("message.trtr.positioner.redstone", level == null ? 0 : level.getBestNeighborSignal(worldPosition)));
        } else {
            double now = milliamps(wire);
            lines.add(CurrentLoop.reads(now)
                    ? Component.translatable("message.trtr.positioner.told", String.format(Locale.ROOT, "%.1f", now), percent(CurrentLoop.fraction(now)))
                    : Component.translatable("message.trtr.positioner.lost", String.format(Locale.ROOT, "%.1f", now)));
        }
        if (!energised()) lines.add(Component.translatable("message.trtr.positioner.no_power"));
        tag.put("lines", Panel.texts(lines, registries));
        return tag;
    }

    @Override
    public void act(ServerPlayer player, Panel.Action action) {
        if (action.what() == Panel.ACTION) setFailing(Failing.values()[action.stop(failing.ordinal(), Failing.values().length)]);
    }

    @Override
    public net.minecraft.world.inventory.MenuType<ControlMenu> menu() {
        return ControlModule.HEAD_MENU.get();
    }

    @Override
    public boolean takes(net.minecraft.world.item.ItemStack stack) {
        return false;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString("failing", failing.name());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        for (Failing option : Failing.values()) if (option.name().equals(tag.getString("failing"))) failing = option;
    }
}

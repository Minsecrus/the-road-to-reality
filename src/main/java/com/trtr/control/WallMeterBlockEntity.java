package com.trtr.control;

import java.util.List;

import com.trtr.process.CurrentLoop;
import com.trtr.signal.SignalLines;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 屏装表头：线那头的变送器送来什么，指针就指什么；直接贴在设备上也量得了。刻度上有两只红针，拨到哪里，越过去就报警，
 * 顶上的触点也跟着合上，接到断路器上就是联锁。线断了指针掉到零以下，也算低过下限。
 */
public class WallMeterBlockEntity extends WallPanelBlockEntity implements Watched, Alarm.Holder, ControllerBlockEntity.Scaled {
    private static final double WATTS = 3;
    /** 越过去又回来，要回来满刻度的这么多才算好了：指针抖一抖不该报两回。 */
    private static final double DEADBAND = 0.01;

    private final Channel channel = new Channel();
    private final Alarm alarm = new Alarm();
    private double reading = Double.NaN;
    /** 下限、上限在刻度的几成；0 和 1 是拨到头，不管。 */
    private double low = 0, high = 1;
    private boolean powered;
    /** 客户端画着的指针：满刻度的百分之几，掉到零以下是 −5，顶死是 105。 */
    private int needle = -5;

    public WallMeterBlockEntity(BlockPos pos, BlockState state) {
        super(ControlModule.WALL_METER_ENTITY.get(), pos, state);
    }

    @Override
    protected double watts() {
        return WATTS;
    }

    @Override
    public Channel scale() {
        return channel;
    }

    @Override
    public Alarm alarm() {
        return alarm;
    }

    public double reading() {
        return reading;
    }

    public boolean first() {
        return alarm.state() == Alarm.State.FIRST;
    }

    /** 量什么、哪一档（测试和展览用）。 */
    public void settings(com.trtr.measure.Quantity quantity, int range) {
        channel.set(quantity);
        for (int k = 0; k < range; k++) channel.nextRange();
        sync();
    }

    /** 两只红针拨到几成（测试和展览用）。 */
    public void limits(double low, double high) {
        this.low = Math.clamp(low, 0, 1);
        this.high = Math.clamp(high, 0, 1);
        sync();
    }

    @Override
    public void pickMeasure() {
        pick(channel);
        sync();
    }

    @Override
    public byte shows() {
        return !powered ? -1 : StripChart.percent(reading, channel.dial());
    }

    /** 指针在刻度的几成；断了线在零以下，那头的测头坏了顶死在头上。 */
    private double at() {
        if (!powered) return Double.NaN;
        if (!Double.isNaN(reading)) return (reading - channel.dial().low()) / channel.dial().span();
        return wired() && milliamps() > CurrentLoop.DEAD_MA ? 1.05 : -0.05;
    }

    @Override
    protected void second(boolean powered) {
        super.second(powered);
        this.powered = powered;
        reading = powered ? look(channel) : Double.NaN;
        double at = at();
        if (powered) {
            double slack = alarm.active() ? DEADBAND : 0;
            alarm.set(level, worldPosition, low > 0 && at < low + slack || high < 1 && at > high - slack, level.getGameTime());
        }
        int shown = Double.isNaN(at) ? -5 : (int) Math.round(100 * Math.clamp(at, -0.05, 1.05));
        if (shown != needle) {
            needle = shown;
            sync();
        }
        alarmChanged();
    }

    @Override
    protected SignalLines.Terminal sends(boolean powered) {
        return SignalLines.Terminal.contact(alarm.active());
    }

    @Override
    public void alarmChanged() {
        if (level == null) return;
        Alarm.Look look = powered ? alarm.look() : Alarm.Look.DARK;
        if (getBlockState().getValue(WallBlock.LOOK) != look) level.setBlock(worldPosition, getBlockState().setValue(WallBlock.LOOK, look), Block.UPDATE_ALL);
        if (level instanceof net.minecraft.server.level.ServerLevel server) SignalLines.get(server).set(worldPosition, net.minecraft.core.Direction.UP, SignalLines.Terminal.contact(alarm.active()));
        setChanged();
    }

    @Override
    protected void press(Player player, double u, double v) {
        boolean first = first();
        if (Alarm.acknowledge(level, worldPosition)) {
            player.displayClientMessage(plate().copy().append(" · ").append(Component.translatable(first ? "message.trtr.wall.acknowledged_first" : "message.trtr.wall.acknowledged")), true);
        } else {
            useEmpty(player);
        }
    }

    // ---- 点开细看

    @Override
    public MenuType<ControlMenu> menu() {
        return ControlModule.WALL_METER_MENU.get();
    }

    @Override
    protected void note(ServerPlayer player) {
        channel.note(player, level, subject(), reading, "wall_meter");
    }

    @Override
    protected void report(List<Component> lines) {
        lines.add(plate());
        lines.add(Double.isNaN(reading) ? silence(channel) : Component.translatable("message.trtr.transmitter.pointing", channel.label(), channel.show(reading)));
        lines.add(Component.translatable("message.trtr.transmitter.scale", channel.span()));
    }

    @Override
    public CompoundTag panel(HolderLookup.Provider registries) {
        CompoundTag tag = common(registries);
        channel.panel(tag);
        Panel.put(tag, "needle", at());
        Panel.put(tag, "reading", reading);
        tag.putDouble("limit_low", low);
        tag.putDouble("limit_high", high);
        tag.putInt("look", getBlockState().getValue(WallBlock.LOOK).ordinal());
        return tag;
    }

    @Override
    public void act(ServerPlayer player, Panel.Action action) {
        switch (action.what()) {
            case Panel.MEASURE -> {
                fit();
                channel.next(level, measuredPos(), measuredSide());
            }
            case Panel.RANGE -> {
                fit();
                channel.nextRange();
            }
            case Panel.LOW -> low = action.index() == Panel.TO ? action.turned() : Math.clamp(low + action.value() / 100.0, 0, 1);
            case Panel.HIGH -> high = action.index() == Panel.TO ? action.turned() : Math.clamp(high + action.value() / 100.0, 0, 1);
            default -> {
                return;
            }
        }
        sync();
    }

    // ---- 客户端

    /** 满刻度的几成。 */
    public float needle() {
        return needle / 100F;
    }

    public double lowLimit() {
        return low;
    }

    public double highLimit() {
        return high;
    }

    /** 刻度两头的数。 */
    public double from() {
        return channel.dial().low();
    }

    public double to() {
        return channel.dial().high();
    }

    public String unit() {
        return channel.quantity().unit;
    }

    @Override
    protected void look(CompoundTag tag) {
        channel.save(tag);
        tag.putInt("needle", needle);
        tag.putDouble("limit_low", low);
        tag.putDouble("limit_high", high);
    }

    @Override
    protected void seen(CompoundTag tag) {
        channel.load(tag);
        needle = tag.getInt("needle");
        low = tag.getDouble("limit_low");
        high = tag.getDouble("limit_high");
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        channel.save(tag);
        alarm.save(tag);
        tag.putDouble("limit_low", low);
        tag.putDouble("limit_high", high);
        tag.putBoolean("powered", powered);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.getBoolean("seen")) return;
        channel.load(tag);
        alarm.load(tag);
        low = tag.getDouble("limit_low");
        high = tag.contains("limit_high") ? tag.getDouble("limit_high") : 1;
        powered = tag.getBoolean("powered");
    }
}

package com.trtr.control;

import java.util.List;
import java.util.Locale;

import com.trtr.measure.Quantity;
import com.trtr.process.CurrentLoop;
import com.trtr.process.Impulses;
import com.trtr.signal.SignalLines;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 长图记录仪（docs/052）：背后来什么就画什么。贴着设备直接量；接着仪表线听电流；拨到“时长”或“计数”，
 * 就听触点一通一断，触点从仪表线来，也可以从背后的红石来：电报机、收音机的继电器都行。
 *
 * <p>画完的纸撕得下来（{@link Chart}）。柜顶把读数再变成 4～20 mA 送出去，远处来的数就这样接进调节器。
 */
public class RecorderBlockEntity extends ControllerBlockEntity implements SignalLines.Listener, ControllerBlockEntity.Scaled {
    public static final double WATTS = 8;
    /** 一卷纸露在外面的那一截有多少点。 */
    public static final int LENGTH = 240;
    /** 走纸：一点几秒。四分钟、四十分钟、四个钟头（游戏里十二天）。 */
    private static final int[] PACES = {1, 10, 60};

    /** 听的是什么。 */
    public enum Feed { LEVEL, DURATION, COUNT }

    private final Channel channel = new Channel();
    private final StripChart paper = new StripChart(LENGTH);
    private Feed feed = Feed.LEVEL;
    private double reading = Double.NaN;
    private boolean powered;

    private boolean closed;
    /** 最近一次合上是哪一刻。 */
    private long rose = -1;
    /** 最近几下各是哪一刻，从早到晚。一下一下之间总有早晚，快慢要拿几下平均着看。 */
    private final java.util.ArrayDeque<Long> rises = new java.util.ArrayDeque<>();
    private static final int AVERAGED = 6;
    private double heard = Double.NaN;
    private double total;

    public RecorderBlockEntity(BlockPos pos, BlockState state) {
        super(ControlModule.RECORDER_ENTITY.get(), pos, state);
    }

    @Override
    protected double watts() {
        return WATTS;
    }

    @Override
    public Channel scale() {
        return channel;
    }

    public double reading() {
        return reading;
    }

    /** 计数时一共来了多少。 */
    public double total() {
        return total;
    }

    public byte[] trend() {
        return paper.pen();
    }

    @Override
    public void pickMeasure() {
        if (!pick(channel)) return;
        // Wired to a contact, it is fitted with the movement that listens to one.
        if (wired() && level instanceof net.minecraft.server.level.ServerLevel server) {
            for (SignalLines.Face face : SignalLines.get(server).others(worldPosition, facing().getOpposite())) {
                if (level.isLoaded(face.pos()) && level.getBlockEntity(face.pos()) instanceof ImpulseBlockEntity sender) listen(sender.counting() ? Feed.COUNT : Feed.DURATION);
            }
        }
        setChanged();
    }

    /** 摆展台和测试用。 */
    public void settings(Quantity quantity, int range, Feed feed, int pace) {
        channel.set(quantity);
        for (int k = 0; k < range; k++) channel.nextRange();
        listen(feed);
        paper.pace(pace);
        setChanged();
    }

    private void listen(Feed next) {
        feed = next == Feed.COUNT && Double.isNaN(Channel.perSecond(channel.quantity())) ? Feed.LEVEL : next;
        rose = -1;
        rises.clear();
        heard = Double.NaN;
        total = 0;
    }

    // ---- 听触点

    @Override
    public void contact(Direction side, boolean closed, long time) {
        if (side == facing().getOpposite()) edge(closed, time);
    }

    /** 背后是红石：电报机、继电器、比较器前面的检测器。 */
    @Override
    public void neighbourChanged() {
        super.neighbourChanged();
        if (level == null || feed == Feed.LEVEL || wired()) return;
        edge(level.getSignal(measuredPos(), facing().getOpposite()) > 0, level.getGameTime());
    }

    private void edge(boolean now, long time) {
        if (now == closed || feed == Feed.LEVEL) return;
        closed = now;
        if (!powered) return; // the relay behind the dial has no current: this one is gone for good
        if (now) {
            if (rises.size() > 1 && time - rose > 3 * gap()) rises.clear(); // it had stopped: what came before says nothing about now
            rises.addLast(time);
            if (rises.size() > AVERAGED) rises.removeFirst();
            rose = time;
            if (feed == Feed.COUNT) total += channel.dial().high() * Channel.perSecond(channel.quantity());
        } else if (feed == Feed.DURATION && rose >= 0) {
            double share = Impulses.fraction(time - rose);
            heard = Double.isNaN(share) ? Double.NaN : channel.dial().rounded(channel.dial().low() + share * channel.dial().span());
        }
        setChanged();
    }

    /** 最近几下平均隔了多少刻；还没有两下是 0。 */
    private long gap() {
        return rises.size() < 2 ? 0 : Math.round((double) (rises.getLast() - rises.getFirst()) / (rises.size() - 1));
    }

    // ---- 每秒

    @Override
    protected void second(boolean powered) {
        if (powered != this.powered) {
            this.powered = powered;
            rose = -1;
            rises.clear();
            heard = Double.NaN;
        }
        long now = level.getGameTime();
        long since = rose < 0 ? Long.MAX_VALUE : now - rose;
        reading = !powered ? Double.NaN : switch (feed) {
            case LEVEL -> look(channel);
            case DURATION -> since > Impulses.SILENT ? Double.NaN : heard;
            case COUNT -> rose < 0 ? 0 : channel.dial().rounded(Impulses.rate(channel.dial().high(), gap(), since));
        };
        paper.write(now, StripChart.percent(reading, channel.dial()), StripChart.BLANK);
        setChanged();
    }

    @Override
    protected SignalLines.Terminal sends(boolean powered) {
        return SignalLines.Terminal.driver(Double.isNaN(reading) ? CurrentLoop.NOTHING_MA
                : CurrentLoop.milliamps((reading - channel.dial().low()) / channel.dial().span()), powered);
    }

    /** 比较器读的是指针在刻度上的位置。 */
    @Override
    public int analogSignal() {
        return Double.isNaN(reading) ? 0 : (int) Math.round(15 * Math.clamp((reading - channel.dial().low()) / channel.dial().span(), 0, 1));
    }

    @Override
    protected ItemStack torn() {
        return tear(paper, channel, Double.NaN);
    }

    @Override
    protected void note(ServerPlayer player) {
        channel.note(player, level, subject(), reading, "chart_recorder");
    }

    // ---- 面板

    @Override
    protected void report(List<Component> lines) {
        if (!Double.isNaN(reading)) lines.add(Component.translatable("message.trtr.transmitter.pointing", channel.label(), channel.show(reading)));
        else if (feed == Feed.LEVEL) lines.add(silence(channel));
        else lines.add(Component.translatable("message.trtr.recorder.no_contact"));
        if (feed == Feed.COUNT) {
            lines.add(Component.translatable("message.trtr.recorder.total", amount(total) + " " + Channel.totalUnit(channel.quantity()),
                    Math.round(total / (channel.dial().high() * Channel.perSecond(channel.quantity()))), ImpulseBlockEntity.weight(channel)));
        }
        if (!isOn()) lines.add(Component.translatable("message.trtr.control.switched_off"));
        lines.add(Component.translatable("message.trtr.transmitter.scale", channel.span()));
    }

    private static String amount(double value) {
        return value >= 1e6 ? String.format(Locale.ROOT, "%.3g", value) : ControlModule.plain(value);
    }

    @Override
    public CompoundTag panel(HolderLookup.Provider registries) {
        CompoundTag tag = common(registries);
        tag.putString("screen", "recorder");
        channel.panel(tag);
        tag.put("knobs", ControlPayloads.Knob.list(registries, List.of(
                new ControlPayloads.Knob(ControlPayloads.MEASURE, "measure", channel.label()),
                new ControlPayloads.Knob(ControlPayloads.RANGE, "range", channel.span()),
                new ControlPayloads.Knob(ControlPayloads.FEED, "feed", Component.translatable("menu.trtr.control.feed." + feed.name().toLowerCase(Locale.ROOT))),
                new ControlPayloads.Knob(ControlPayloads.PACE, "pace", Component.literal(paper.pace() + " s")),
                new ControlPayloads.Knob(ControlPayloads.REWIND, "zero_total", Component.empty()),
                new ControlPayloads.Knob(ControlPayloads.TEAR, "tear", Component.empty()))));
        tag.putInt("pace", paper.pace());
        tag.putByteArray("trend", paper.pen());
        return tag;
    }

    @Override
    public void act(ServerPlayer player, ControlPayloads.Action action) {
        switch (action.what()) {
            case ControlPayloads.SWITCH -> switchOn(action.value() > 0);
            case ControlPayloads.MEASURE -> {
                fit();
                channel.next(level, measuredPos(), measuredSide());
                paper.tear(); // another scale: what is on the paper would read wrong
                listen(feed);
            }
            case ControlPayloads.RANGE -> {
                fit();
                channel.nextRange();
                paper.tear();
                listen(feed);
            }
            case ControlPayloads.FEED -> {
                Feed next = Feed.values()[(feed.ordinal() + 1) % Feed.values().length];
                listen(next);
            }
            case ControlPayloads.PACE -> {
                int at = 0;
                for (int k = 0; k < PACES.length; k++) if (PACES[k] == paper.pace()) at = k;
                paper.pace(PACES[(at + 1) % PACES.length]);
            }
            case ControlPayloads.REWIND -> total = 0;
            case ControlPayloads.TEAR -> tear(player);
            default -> {
                return;
            }
        }
        setChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        channel.save(tag);
        paper.save(tag);
        tag.putString("feed", feed.name());
        tag.putBoolean("closed", closed);
        tag.putLong("rose", rose);
        tag.putLongArray("rises", rises.stream().mapToLong(Long::longValue).toArray());
        tag.putDouble("total", total);
        tag.putBoolean("powered", powered);
        if (!Double.isNaN(heard)) tag.putDouble("heard", heard);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        channel.load(tag);
        paper.load(tag);
        for (Feed option : Feed.values()) if (option.name().equals(tag.getString("feed"))) feed = option;
        closed = tag.getBoolean("closed");
        rose = tag.contains("rose") ? tag.getLong("rose") : -1;
        rises.clear();
        for (long rise : tag.getLongArray("rises")) rises.add(rise);
        total = tag.getDouble("total");
        powered = tag.getBoolean("powered");
        heard = tag.contains("heard") ? tag.getDouble("heard") : Double.NaN;
    }
}

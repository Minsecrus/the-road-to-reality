package com.trtr.control;

import java.util.List;

import com.trtr.measure.Gauge;
import com.trtr.measure.Quantity;
import com.trtr.process.ControlRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 过程调节器（1940 年代）：背后贴着的设备上量一个数，和设定值比，按比例积分算出开度，再把开度摊成通断送出去。
 *
 * <p>算出来的开度有两条路送出去。接触器、电磁阀、漏斗只认通和断，开度 40% 就是每个周期里通四成的时间：
 * 电热的温控表至今这么干（时间比例输出），1930 年代灶台上的能量调节器也是这么干的。柜顶接了仪表线，
 * 就把开度变成 4～20 mA 送给执行机构（{@link PositionerBlockEntity}），阀和汽门停在 40% 那里，继电器歇着，触点也不烧。
 *
 * <p>调不好就守不住：比例带太宽，输出不够,守在设定值下面一截（静差）；太窄就来回扑；积分时间太短会越荡越大。
 * 积分还会饱和——够不着设定值的时候积分一直攒，等够得着了就冲过头。这些都没有替玩家藏起来，面板上看得见。
 */
public class ProcessControllerBlockEntity extends ControllerBlockEntity implements Watched, com.trtr.upkeep.Serviced {
    /** 一台电子式调节器耗的功率，W：几只电子管加一只继电器。 */
    public static final double WATTS = 25;
    /** 趋势图记这么多秒。 */
    public static final int TREND = 120;
    /** 输出继电器拨这么多下，触点就烧蚀了，要换一只新继电器。拨一下烧掉多少见 process.Wear。 */
    public static final int CONTACT_LIFE = (int) Math.round(1 / com.trtr.process.Wear.PER_SWITCHING);

    private final Channel channel = new Channel();
    private double setpoint = 1300;
    private double band = 20;
    private double reset;
    private int cycle = 10;
    private boolean reverse;

    private ControlRules.State state = ControlRules.State.RESET;
    private double reading = Double.NaN;
    private int position;
    private boolean contact;
    private int wear;
    /** 记录纸上的两条线：测得的值和开度。 */
    private final StripChart paper = new StripChart(TREND);

    /** 曲线上的空白：不是 0，是那时不知道。 */
    public static final byte BLANK = StripChart.BLANK;

    public ProcessControllerBlockEntity(BlockPos pos, BlockState state) {
        super(ControlModule.CONTROLLER_ENTITY.get(), pos, state);
    }

    @Override
    public net.minecraft.world.inventory.MenuType<ControlMenu> menu() {
        return ControlModule.CONTROLLER_MENU.get();
    }

    @Override
    protected double watts() {
        return WATTS;
    }

    public Quantity quantity() {
        return channel.quantity();
    }

    public double setpoint() {
        return setpoint;
    }

    public double output() {
        return state.output();
    }

    public double reading() {
        return reading;
    }

    /** 停下来的时候把积分攒下的那一份清掉：这是玩家解开积分饱和的办法——停一下再开。 */
    @Override
    public void switchOn(boolean on) {
        if (!on) state = ControlRules.State.RESET;
        super.switchOn(on);
    }

    /** 摆鸡架和游戏测试用：一次把表调好。 */
    public void settings(Quantity quantity, double setpoint, double band, double reset, int cycle, boolean reverse) {
        channel.set(quantity);
        this.setpoint = inRange(setpoint);
        this.band = Math.clamp(band, ControlRules.MIN_BAND, ControlRules.MAX_BAND);
        this.reset = Math.clamp(reset, 0, ControlRules.MAX_RESET);
        this.cycle = Math.clamp(cycle, ControlRules.MIN_CYCLE, ControlRules.MAX_CYCLE);
        this.reverse = reverse;
        this.state = ControlRules.State.RESET;
        setChanged();
    }

    private double inRange(double value) {
        return Math.clamp(value, channel.dial().low(), channel.dial().high());
    }

    /** 放下去的时候看一眼背后是什么，能量什么就量什么。 */
    @Override
    public void pickMeasure() {
        if (!pick(channel)) return;
        // 一个说得过去的起点：炉温守 1300 K，别的守在量程正中；液位、压力多半是放掉多的，所以测高了开大。
        Gauge dial = channel.dial();
        setpoint = quantity() == Quantity.TEMPERATURE && dial.high() > 1300 && dial.low() < 1300 ? 1300 : (dial.low() + dial.high()) / 2;
        reverse = quantity() != Quantity.TEMPERATURE || dial.high() < 1300;
        setChanged();
    }

    public boolean burnt() {
        return wear >= CONTACT_LIFE;
    }

    @Override
    protected void second(boolean powered) {
        reading = look(channel);
        if (!powered || Double.isNaN(reading) || burnt() && !analog()) {
            state = new ControlRules.State(state.integral(), 0);
            set(false);
            record(powered);
            return;
        }
        state = ControlRules.step(state, reading, setpoint, channel.dial().span(), band, reset, reverse);
        position++;
        set(!analog() && ControlRules.on(state.output(), cycle, position));
        record(true);
    }

    /** 柜顶接着仪表线：开度走电流，继电器不用动。 */
    public boolean analog() {
        return level instanceof net.minecraft.server.level.ServerLevel server
                && com.trtr.signal.SignalLines.get(server).feeds(worldPosition, Direction.UP);
    }

    @Override
    protected com.trtr.signal.SignalLines.Terminal sends(boolean powered) {
        return com.trtr.signal.SignalLines.Terminal.driver(com.trtr.process.CurrentLoop.milliamps(state.output()), powered);
    }

    private void set(boolean now) {
        if (now == contact) return;
        contact = now;
        wear++;
        flipped(true);
    }

    /** 记一秒。没电时笔抬着，没读数时笔不落纸。 */
    private void record(boolean powered) {
        paper.write(level == null ? 0 : level.getGameTime(), powered ? StripChart.percent(reading, channel.dial()) : BLANK,
                powered ? (byte) Math.round(100 * state.output()) : BLANK);
        setChanged();
    }

    /** 记录纸上测得的那条线，从最早到最新，满刻度的百分数；没读到的那几秒是 {@link #BLANK}。 */
    @Override
    public Component plate() {
        return getBlockState().getBlock().getName().append(" · ").append(channel.label());
    }

    @Override
    public byte shows() {
        return StripChart.percent(reading, channel.dial());
    }

    public byte[] trend() {
        return paper.pen();
    }

    @Override
    protected net.minecraft.world.item.ItemStack torn() {
        return tear(paper, channel, setpoint);
    }

    @Override
    protected void note(ServerPlayer player) {
        channel.note(player, level, subject(), reading, "process_controller");
    }

    /** 背面贴着设备、底下是进线，其余四面一齐送出去。 */
    @Override
    public int signalOn(Direction side) {
        return side != facing().getOpposite() && side != Direction.DOWN && contact ? 15 : 0;
    }

    @Override
    public int signal() {
        return contact ? 15 : 0;
    }

    /** 比较器读的是开度：0～15 格就是 0～100%。 */
    @Override
    public int analogSignal() {
        return (int) Math.round(15 * state.output());
    }

    /** 触点烧蚀了：拿一只继电器右键换上。 */
    @Override
    public boolean wants(net.minecraft.world.item.ItemStack held) {
        return held.is(com.trtr.circuit.CircuitModule.RELAY.get()) || super.wants(held);
    }

    @Override
    public void use(net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand,
            net.minecraft.world.item.ItemStack held) {
        if (super.wants(held)) {
            super.use(player, hand, held);
            return;
        }
        if (wear <= 0) {
            player.displayClientMessage(Component.translatable("message.trtr.control.contacts_good",
                    100 - 100 * wear / CONTACT_LIFE), true);
            return;
        }
        held.consume(1, player);
        wear = 0;
        setChanged();
        player.displayClientMessage(Component.translatable("message.trtr.control.contacts_new"), true);
    }

    /** 触点：烧掉一半就备一只，烧蚀了换上。 */
    @Override
    @org.jetbrains.annotations.Nullable
    public com.trtr.upkeep.Fault due() {
        if (analog() || !burnt() && wear <= CONTACT_LIFE / 2) return super.due();
        var relay = com.trtr.upkeep.Upkeep.just(com.trtr.circuit.CircuitModule.RELAY.get(), 1);
        return com.trtr.upkeep.Serviced.worse(super.due(), com.trtr.upkeep.Fault.of(this, burnt() ? "contacts.burnt" : "contacts.worn", "relay", burnt() ? com.trtr.upkeep.Fault.Urgency.STOPPED : com.trtr.upkeep.Fault.Urgency.SOON,
                com.trtr.upkeep.Fault.First.NOTHING, 100, List.of(relay), who -> who.click(worldPosition, relay.part())));
    }

    @Override
    protected void report(List<Component> lines) {
        // 第一行是读数，面板的抬头写的就是它；后面才是旋钮和毛病。
        if (Double.isNaN(reading)) {
            lines.add(silence(channel));
        } else {
            lines.add(Component.translatable("message.trtr.control.holding", channel.label(), channel.show(reading),
                    channel.show(setpoint), (int) Math.round(100 * state.output())));
        }
        if (analog()) lines.add(Component.translatable("message.trtr.control.by_wire", String.format(java.util.Locale.ROOT, "%.1f", com.trtr.process.CurrentLoop.milliamps(state.output()))));
        else if (burnt()) lines.add(Component.translatable("message.trtr.control.contacts_burnt"));
        if (!isOn()) lines.add(Component.translatable("message.trtr.control.switched_off"));
        lines.add(Component.translatable("message.trtr.control.tuning", String.format(java.util.Locale.ROOT, "%.0f", band),
                reset <= 0 ? Component.translatable("message.trtr.control.no_reset") : Component.literal((int) reset + " s"), cycle));
        if (reset > 0 && Math.abs(state.integral()) > 0.9) lines.add(Component.translatable("message.trtr.control.wound_up"));
        if (!burnt() && wear > CONTACT_LIFE / 2) {
            lines.add(Component.translatable("message.trtr.control.contacts_worn", 100 - 100 * wear / CONTACT_LIFE));
        }
    }

    @Override
    public CompoundTag panel(HolderLookup.Provider registries) {
        CompoundTag tag = common(registries);
        channel.panel(tag);
        tag.putDouble("setpoint", setpoint);
        Panel.put(tag, "reading", reading);
        tag.putDouble("band", band);
        tag.putDouble("reset", reset);
        tag.putInt("cycle", cycle);
        tag.putBoolean("reverse", reverse);
        tag.putDouble("output", state.output());
        tag.putBoolean("contact", contact);
        tag.putBoolean("by_wire", analog());
        tag.putInt("life", Math.max(0, 100 - 100 * wear / CONTACT_LIFE));
        tag.putByteArray("trend", paper.pen());
        tag.putByteArray("opening", paper.second());
        return tag;
    }

    @Override
    public void act(ServerPlayer player, Panel.Action action) {
        switch (action.what()) {
            case Panel.SWITCH -> switchOn(action.value() > 0);
            case Panel.SETPOINT -> setpoint = inRange(action.index() == Panel.TO
                    ? Math.rint((channel.dial().low() + channel.dial().span() * action.turned()) / channel.knob()) * channel.knob() : setpoint + action.value() * channel.knob());
            case Panel.BAND -> band = Math.clamp(action.index() == Panel.TO ? ControlRules.band(action.turned()) : band + action.value(), ControlRules.MIN_BAND, ControlRules.MAX_BAND);
            case Panel.RESET -> reset = Math.clamp(action.index() == Panel.TO ? ControlRules.reset(action.turned()) : reset + action.value() * (reset + action.value() < 20 ? 1 : 5), 0, ControlRules.MAX_RESET);
            case Panel.CYCLE -> cycle = Math.clamp(action.index() == Panel.TO ? ControlRules.cycle(action.turned()) : cycle + action.value(), ControlRules.MIN_CYCLE, ControlRules.MAX_CYCLE);
            case Panel.ACTION -> reverse = action.stop(reverse ? 1 : 0, 2) == 1;
            case Panel.MEASURE -> {
                fit();
                channel.next(level, measuredPos(), measuredSide());
                paper.tear(); // another scale: what is on the paper would read wrong
                setpoint = inRange(setpoint);
                state = ControlRules.State.RESET;
            }
            case Panel.RANGE -> {
                fit();
                channel.nextRange();
                paper.tear();
                setpoint = inRange(setpoint);
                state = ControlRules.State.RESET;
            }
            case Panel.REWIND -> state = ControlRules.State.RESET;
            case Panel.TEAR -> tear(player);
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
        tag.putDouble("setpoint", setpoint);
        tag.putDouble("band", band);
        tag.putDouble("reset", reset);
        tag.putInt("cycle", cycle);
        tag.putBoolean("reverse", reverse);
        tag.putDouble("integral", state.integral());
        tag.putBoolean("contact", contact);
        tag.putInt("wear", wear);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        channel.load(tag);
        paper.load(tag);
        if (tag.contains("setpoint")) setpoint = tag.getDouble("setpoint");
        if (tag.contains("band")) band = tag.getDouble("band");
        reset = tag.getDouble("reset");
        if (tag.contains("cycle")) cycle = tag.getInt("cycle");
        reverse = tag.getBoolean("reverse");
        state = new ControlRules.State(tag.getDouble("integral"), 0);
        contact = tag.getBoolean("contact");
        wear = tag.getInt("wear");
    }
}

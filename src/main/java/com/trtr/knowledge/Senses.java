package com.trtr.knowledge;

import java.util.function.Supplier;

import com.trtr.measure.Gauge;
import com.trtr.measure.Gauges;
import com.trtr.measure.Quantity;
import com.trtr.process.Describing;
import com.trtr.process.Instrument;
import com.trtr.process.SensoryCues;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

/**
 * 设备的状态行里，冷热、酸碱、电压这些量怎么说（docs/022）：先是人看得见、摸得着的样子；看的人手边有合适的仪器，
 * 后面才添上那件仪器此刻读到的数，带着它自己的量程、分度和误差。设备出厂自带的表用 {@link #dial}。
 *
 * <p>设备的状态行不许绕过这里直接写出真值。
 */
public final class Senses {
    /** 找“正看着它的人”的距离。 */
    private static final double VIEWER_RANGE = 6;
    private static final ThreadLocal<Player> ASKING = new ThreadLocal<>();

    /** 明确知道是谁在看的时候（Jade 的提问、右键的那个人）：answer 里的读数都按他手边的仪器给。 */
    public static <T> T askedBy(@Nullable Player player, Supplier<T> answer) {
        Player before = ASKING.get();
        ASKING.set(player);
        try {
            return answer.get();
        } finally {
            if (before == null) ASKING.remove();
            else ASKING.set(before);
        }
    }

    @Nullable
    private static Player viewer(@Nullable Level level, BlockPos pos) {
        Player asking = ASKING.get();
        if (asking != null || level == null) return asking;
        return level.getNearestPlayer(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, VIEWER_RANGE, false);
    }

    /** 这个人身上那件仪器量出来的数；没带着、超出量程返回 null。 */
    @Nullable
    private static Gauge.Reading read(@Nullable Player viewer, Instrument instrument, double truth) {
        Gauge.Reading reading = shown(viewer, instrument, InstrumentItem.gaugeOf(instrument), truth);
        return reading != null && reading.state() == Gauge.State.READS ? reading : null;
    }

    /** 同上，指针顶到头的也算；一件仪器上有几把尺的，说明读的是哪一把。 */
    @Nullable
    private static Gauge.Reading shown(@Nullable Player viewer, Instrument instrument, @Nullable Gauge standard, double truth) {
        ItemStack held = viewer == null || standard == null ? ItemStack.EMPTY : InstrumentItem.carried(viewer, instrument);
        return held.isEmpty() ? null : InstrumentItem.gauge(standard, held).read(truth, InstrumentItem.zero(held), steady(viewer));
    }

    /** 盯着看的人一秒抄一个数：界面几刻问一遍，同一秒里指针不乱跳。客户端每帧重画的提示框里干脆不动。 */
    private static double steady(Player viewer) {
        if (viewer.level().isClientSide()) return 0;
        long second = viewer.level().getGameTime() / 20;
        return net.minecraft.util.RandomSource.create(net.minecraft.world.level.levelgen.RandomSupport.mixStafford13(second * 31 + viewer.getId())).nextGaussian();
    }

    // ---- 冷热

    /** 只说样子，不给数。 */
    public static MutableComponent heatWord(double kelvin) {
        return Component.translatable(SensoryCues.heatKey(kelvin));
    }

    public static Component heat(BlockEntity at, double kelvin) {
        return heat(at.getLevel(), at.getBlockPos(), kelvin);
    }

    /** 火色或手感；带着高温计、温度计的人旁边再看得到度数，带着火色卡的人看得到一个范围。 */
    public static Component heat(@Nullable Level level, BlockPos pos, double kelvin) {
        Component word = heatWord(kelvin);
        Player viewer = viewer(level, pos);
        if (viewer == null) return word;
        Describing.FireReading reading = fire(viewer, kelvin);
        return switch (reading.kind()) {
            case EXACT -> Component.translatable("fire.trtr.exact", word, reading.lowK());
            case RANGE -> Component.translatable("fire.trtr.range", word, reading.lowK(), reading.highK());
            case COLOUR -> word;
        };
    }

    /** 这个人手边的仪器此刻读得出几度：温度计、高温计给一个数，火色卡给一段，都没有就只有火色。 */
    public static Describing.FireReading fire(Player viewer, double kelvin) {
        for (Instrument instrument : new Instrument[] {Instrument.MERCURY_THERMOMETER, Instrument.PYROMETER}) {
            Gauge.Reading reading = read(viewer, instrument, kelvin);
            if (reading == null) continue;
            int value = (int) Math.round(reading.value());
            return new Describing.FireReading(Describing.FireKind.EXACT, value, value);
        }
        return Describing.fire(kelvin, Descriptor.instruments(viewer).contains(Instrument.FIRE_COLOUR_CARD)
                ? java.util.Set.of(Instrument.FIRE_COLOUR_CARD) : java.util.Set.of());
    }

    // ---- 尺寸

    /** 带着千分尺的人读到的尺寸，毫米；没带、量不到返回 null。 */
    @Nullable
    public static String microns(@Nullable Player viewer, double truth) {
        Gauge.Reading reading = read(viewer, Instrument.MICROMETER, truth);
        return reading == null ? null : millimetres(reading.value());
    }

    public static String millimetres(double microns) {
        return Gauge.write(microns / 1000, 0.01);
    }

    /** 设备加工面的误差；没带千分尺返回空。 */
    public static Component microns(BlockEntity at, String key, double truth) {
        String read = microns(viewer(at.getLevel(), at.getBlockPos()), truth);
        return read == null ? Component.empty() : Component.literal(" · ").append(Component.translatable("sense.trtr.mm." + key, read));
    }

    /** 轴在瓦里旷多少；没带千分尺返回空。 */
    public static Component play(BlockEntity at, double truth) {
        return microns(at, "play", Math.max(0, truth));
    }

    // ---- 酸碱

    /** 水的样子：很酸的水清得见底、石头上结黄锈，碱水摸着滑腻。带着试纸的人知道它变红还是变蓝。 */
    public static Component acidity(BlockEntity at, double ph) {
        Component word = Component.translatable("sense.trtr.water." + (ph < 4.5 ? "rusty" : ph < 6 ? "barren" : ph <= 8.5 ? "plain" : "slippery"));
        Player viewer = viewer(at.getLevel(), at.getBlockPos());
        if (viewer == null || !Descriptor.instruments(viewer).contains(Instrument.LITMUS_PAPER)) return word;
        return word.copy().append(Component.translatable("describe.trtr.separator"))
                .append(Component.translatable("message.trtr.knowledge.litmus." + InstrumentItem.litmus(ph)));
    }

    /** 带着比重计的人读得到的比重，前面带分隔；没带返回空。 */
    public static Component density(BlockEntity at, double density) {
        return density(viewer(at.getLevel(), at.getBlockPos()), density);
    }

    public static Component density(@Nullable Player viewer, double density) {
        Gauge.Reading reading = read(viewer, Instrument.HYDROMETER, density);
        return reading == null ? Component.empty() : Component.literal(" · ").append(Component.translatable("message.trtr.knowledge.hydrometer",
                Gauge.write(reading.value(), reading.step())));
    }

    // ---- 电

    /** 线上有没有电：灯和电机的样子说得出大概，带着电压表的人读得到数。 */
    public static Component line(BlockEntity at, boolean live, double ratio, double volts) {
        String key = !live ? "dead" : ratio >= 0.95 ? "full" : ratio >= 0.6 ? "low" : "sagging";
        Component word = Component.translatable("sense.trtr.line." + key);
        Gauge.Reading reading = live ? read(viewer(at.getLevel(), at.getBlockPos()), Instrument.VOLTMETER, volts) : null;
        return reading == null ? word : word.copy().append(" · ").append(Gauge.write(reading.value(), reading.step()) + " V");
    }

    /** 这一段里有多少电流：只有电流表知道；没带返回空。带着电压表的人还算得出功率。 */
    public static Component current(BlockEntity at, double amperes, double volts) {
        Player viewer = viewer(at.getLevel(), at.getBlockPos());
        Gauge.Reading through = read(viewer, Instrument.AMMETER, amperes);
        if (through == null) return Component.empty();
        String text = Gauge.write(through.value(), through.step()) + " A";
        Gauge.Reading across = read(viewer, Instrument.VOLTMETER, volts);
        return Component.literal(across == null ? text : text + " · " + Math.round(through.value() * across.value()) + " W");
    }

    // ---- 轴

    /** 一圈要多久，盯着轴上一道印子就数得出来；转快了只见一片影子。带着测功仪的人后面还有转速、扭矩和乘出来的功率。 */
    public static Component turning(BlockEntity at, double rpm, double torque) {
        String key = rpm < 6 ? "creeping" : rpm < 20 ? "lazy" : rpm < 45 ? "steady" : rpm < 110 ? "brisk" : rpm < 200 ? "quick" : "racing";
        return dynamometer(at, Component.translatable("sense.trtr.shaft." + key), rpm, torque);
    }

    /** 有力顶着，就是不动：轴拧过去一点又弹回来，差得越少拧得越多。lacking 是要的劲比使得出的大几倍。 */
    public static Component straining(BlockEntity at, double lacking, double torque) {
        return dynamometer(at, Component.translatable("sense.trtr.shaft." + (lacking < 1.5 ? "nearly" : lacking < 3.5 ? "short" : "hopeless")), 0, torque);
    }

    /** 测功仪上读到的转速，r/min；手边没有返回 NaN。 */
    public static double rpm(BlockEntity at, double rpm) {
        Gauge.Reading reading = shown(viewer(at.getLevel(), at.getBlockPos()), Instrument.DYNAMOMETER, Gauges.REVOLUTIONS, rpm);
        return reading == null ? Double.NaN : reading.value();
    }

    private static Component dynamometer(BlockEntity at, MutableComponent word, double rpm, double torque) {
        Player viewer = viewer(at.getLevel(), at.getBlockPos());
        Gauge.Reading turns = shown(viewer, Instrument.DYNAMOMETER, Gauges.REVOLUTIONS, rpm), pull = shown(viewer, Instrument.DYNAMOMETER, Gauges.TORSION, torque);
        if (turns == null || pull == null) return word;
        return word.append(" · ").append(Component.translatable("message.trtr.knowledge.dynamometer", Gauge.write(turns.value(), turns.step()),
                Gauge.write(pull.value(), pull.step()), Math.round(com.trtr.process.Shafting.rpm(turns.value()) * pull.value())));
    }

    // ---- 设备自带的表

    /** 设备出厂带着的表上此刻指着几：满刻度取盖得住 rated 的那一档。封死的釜、装了调温器的炉子都带，人看不见里面。 */
    public static Component dial(@Nullable BlockEntity at, Quantity quantity, double truth, double rated) {
        Gauge fitted = null;
        for (Gauge each : Gauges.dials(quantity)) {
            fitted = each;
            if (each.low() <= rated && rated <= each.high()) break;
        }
        double noise = at == null || at.getLevel() == null ? 0 : at.getLevel().getRandom().nextGaussian();
        Gauge.Reading reading = fitted.read(truth, 0, noise);
        return Component.literal(Gauge.write(reading.value(), reading.step()) + " " + quantity.unit);
    }

    /** 封死的釜上那只压力表，按大气压刻的；釜里的压力是绝对的，表从外面的一个大气压起算。 */
    public static Component atmDial(BlockEntity at, double absoluteAtm, double ratedAtm) {
        return atmText(at.getLevel(), Math.max(0, absoluteAtm - 1), ratedAtm);
    }

    /** 压力表：表压，按大气压刻度，分度是满刻度的五十分之一。 */
    public static Component atmText(@Nullable Level level, double gaugeAtm, double ratedAtm) {
        double step = Gauges.nice(ratedAtm * 1.5 / 75);
        double noise = level == null ? 0 : level.getRandom().nextGaussian();
        Gauge.Reading reading = new Gauge(0, ratedAtm * 2, step, step / 5, 0).read(gaugeAtm, 0, noise);
        return Component.literal((reading.state() == Gauge.State.ABOVE ? "> " : "") + Gauge.write(Math.max(0, reading.value()), step) + " atm");
    }

    private Senses() {}
}

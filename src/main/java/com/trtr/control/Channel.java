package com.trtr.control;

import java.util.List;
import java.util.Locale;

import com.trtr.measure.Gauge;
import com.trtr.measure.Gauges;
import com.trtr.measure.Measures;
import com.trtr.measure.Quantity;
import com.trtr.process.CurrentLoop;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/**
 * 仪表柜背后接的那一路测量：量什么，用哪一档量程，表上此刻指着几。调节器贴在设备上，直接读设备报的测点，不经过红石：
 * 红石只有十六档，一档就是几十度，守不住一个窗口。真的调节器也是这样接的，热电偶的补偿导线一直通到表的背后。
 *
 * <p>设备报得出什么就量得了什么（{@link Measures}），这里不认识任何一种设备。
 */
final class Channel {
    /** 放上去时先试这几样；都没有再看设备报的别的。 */
    private static final List<Quantity> FIRST = List.of(Quantity.LEVEL, Quantity.TEMPERATURE, Quantity.PRESSURE);

    private Quantity quantity = Quantity.TEMPERATURE;
    private int range;
    private final double[] seen = new double[8];
    private int taken;

    Quantity quantity() {
        return quantity;
    }

    Gauge dial() {
        List<Gauge> dials = Gauges.dials(quantity);
        return dials.get(Math.min(range, dials.size() - 1));
    }

    /** 拨一下旋钮走多少。 */
    double knob() {
        return Gauges.knob(dial());
    }

    void set(Quantity quantity) {
        this.quantity = quantity;
        range = 0;
        taken = 0;
    }

    /** 看一眼背后是什么，此刻读得到什么就量什么，量程取盖得住它的最小一档。 */
    boolean pick(Level level, BlockPos pos, Direction side) {
        List<Quantity> offered = Measures.quantities(level, pos, side);
        for (Quantity option : java.util.stream.Stream.concat(FIRST.stream().filter(offered::contains), offered.stream()).toList()) {
            double truth = Measures.truth(level, pos, option, side);
            if (Double.isNaN(truth) && offered.size() > 1) continue;
            set(option);
            List<Gauge> dials = Gauges.dials(option);
            for (int k = 0; k < dials.size(); k++) {
                if (truth >= dials.get(k).low() && truth <= dials.get(k).high()) {
                    range = k;
                    break;
                }
            }
            return true;
        }
        return false;
    }

    /** 换成设备报的下一样；背后什么也没有时在全部量里转。 */
    void next(Level level, BlockPos pos, Direction side) {
        List<Quantity> offered = Measures.quantities(level, pos, side);
        if (offered.isEmpty()) offered = Quantity.onSite();
        set(offered.get((offered.indexOf(quantity) + 1) % offered.size()));
    }

    /** 照着另一台的刻度盘来：新装的表配的就是对面变送器的量程。 */
    void match(Channel other) {
        set(other.quantity);
        range = other.range;
    }

    /** 最大的一档。 */
    void widest() {
        List<Gauge> dials = Gauges.dials(quantity);
        for (int k = 0; k < dials.size(); k++) {
            // The same low end, as far up as it goes: a cold furnace is still a furnace.
            if (dials.get(k).low() == dial().low() && dials.get(k).high() > dial().high()) range = k;
        }
    }

    /** 量程两头写出来，带单位。 */
    Component span() {
        return Component.literal(ControlModule.plain(dial().low()) + "–" + ControlModule.plain(dial().high()) + " " + quantity.unit);
    }

    /** 这种量一秒一秒加起来有意思的（流过多少升、用了多少焦、转了多少圈）：加一秒乘多少。别的是 NaN。 */
    static double perSecond(Quantity quantity) {
        return switch (quantity) {
            case FLOW, POWER -> 1;
            case SPEED -> 1 / 60.0;
            default -> Double.NaN;
        };
    }

    /** 加起来以后的单位。 */
    static String totalUnit(Quantity quantity) {
        return switch (quantity) {
            case FLOW -> "L";
            case POWER -> "J";
            default -> "r";
        };
    }

    void nextRange() {
        range = (range + 1) % Gauges.dials(quantity).size();
        taken = 0;
    }

    /** 此刻的读数，不带滞后；读不到是 NaN，超出量程就顶在那一头。 */
    double now(Level level, BlockPos pos, Direction side) {
        return Measures.read(level, pos, quantity, side, dial(), 0).value();
    }

    /** 从仪表线上送来的读数：对面几成刻度，这边就指几成。两头的量程不一样，这里就会读错，仪器自己不知道。 */
    double received(Level level, double milliamps) {
        if (!CurrentLoop.reads(milliamps)) return Double.NaN;
        Gauge dial = dial();
        return dial.read(dial.low() + dial.span() * CurrentLoop.fraction(milliamps), 0, level.getRandom().nextGaussian()).value();
    }

    /** 走一秒，返回表上指着的数：测量元件慢几秒，所以是几秒前的那个（{@link Gauges#lagSeconds}）。 */
    double second(Level level, BlockPos pos, Direction side) {
        double now = now(level, pos, side);
        if (Double.isNaN(now)) {
            taken = 0;
            return Double.NaN;
        }
        seen[taken % seen.length] = now;
        taken++;
        int back = Math.min(Gauges.lagSeconds(quantity), Math.min(taken, seen.length));
        return seen[Math.floorMod(taken - back, seen.length)];
    }

    void forget() {
        taken = 0;
    }

    Component label() {
        return label(quantity);
    }

    static Component label(Quantity quantity) {
        return Component.translatable("quantity.trtr." + quantity.name().toLowerCase(Locale.ROOT));
    }

    /** 抄进笔记本：哪台设备、量的什么、指着几。 */
    void note(ServerPlayer player, Level level, BlockPos pos, double reading, String instrument) {
        if (Double.isNaN(reading)) return;
        com.trtr.knowledge.Notebook.reading(player, com.trtr.measure.Stamps.at(level, pos), instrument, "message.trtr.sensor.named",
                "#quantity.trtr." + quantity.name().toLowerCase(Locale.ROOT), Gauge.write(reading, knob()) + " " + quantity.unit);
    }

    /** 读数后面带单位；读不到写两道杠。 */
    Component show(double value) {
        return Component.literal(Gauge.write(value, knob()) + (Double.isNaN(value) ? "" : " " + quantity.unit));
    }

    void save(CompoundTag tag) {
        tag.putString("measure", quantity.name().toLowerCase(Locale.ROOT));
        tag.putInt("range", range);
    }

    void load(CompoundTag tag) {
        for (Quantity option : Quantity.values()) {
            if (option.name().equalsIgnoreCase(tag.getString("measure"))) quantity = option;
        }
        range = Math.clamp(tag.getInt("range"), 0, Gauges.dials(quantity).size() - 1);
    }

    /** 面板要的那几样。 */
    void panel(CompoundTag tag) {
        save(tag);
        tag.putString("unit", quantity.unit);
        tag.putDouble("low", dial().low());
        tag.putDouble("high", dial().high());
        tag.putInt("digits", Gauge.decimals(knob()));
    }
}

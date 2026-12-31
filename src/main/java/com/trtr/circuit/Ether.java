package com.trtr.circuit;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import com.trtr.circuit.solve.Airwave;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.level.LevelEvent;

/**
 * 一个世界的空中：谁在发，谁在听。发射机按下电键、拍完一个字时告诉这里，这里去问每一台收音机听不听得清。
 * 不逐刻运行：没有人发，什么也不算。
 */
public final class Ether {
    /** 一个电台此刻的样子。halfWidth：能量铺开多宽；depth：声音加上去的深度，电报是 1。 */
    public record Signal(double hertz, double watts, double halfWidth, double depth) {}

    public interface Station {
        BlockPos at();

        /** 按下电键时发的是什么；根本发不出去返回 null。 */
        Signal carrier();

        /** 此刻有没有电波出去；没有返回 null。 */
        Signal onAir();
    }

    private static final Map<Level, Ether> ALL = new HashMap<>();

    private final Level level;
    private final Set<Station> stations = new LinkedHashSet<>();
    private final Set<ReceiverBlockEntity> receivers = new LinkedHashSet<>();

    private Ether(Level level) {
        this.level = level;
    }

    public static Ether of(Level level) {
        return ALL.computeIfAbsent(level, Ether::new);
    }

    /** 世界卸载了，空中也就没有了。 */
    static void forget(LevelEvent.Unload event) {
        ALL.remove(event.getLevel());
    }

    void join(Station station) {
        stations.add(station);
    }

    void leave(Station station) {
        if (stations.remove(station)) receivers.forEach(receiver -> receiver.silence(station));
    }

    void join(ReceiverBlockEntity receiver) {
        receivers.add(receiver);
    }

    void leave(ReceiverBlockEntity receiver) {
        receivers.remove(receiver);
    }

    public Set<Station> stations() {
        return stations;
    }

    /** 太阳高度角的正弦；没有太阳的世界永远是夜里。 */
    public static double sun(Level level) {
        return level.dimensionType().hasSkyLight() ? Math.cos(2 * Math.PI * level.getTimeOfDay(1)) : -1;
    }

    /** 一个电台到了 pos 处的场强，V/m。 */
    double field(Station station, Signal signal, BlockPos pos) {
        double blocks = Math.sqrt(station.at().distSqr(pos));
        return Airwave.field(signal.watts(), blocks, signal.hertz(), sun(level));
    }

    /** 电键按下或松开，话筒开或关。 */
    void changed(Station station) {
        receivers.forEach(receiver -> receiver.carrier(station));
    }

    /** 拍完一个字，或说完一小段话。 */
    void symbol(Station station, String text) {
        receivers.forEach(receiver -> receiver.symbol(station, text));
    }

    void finished(Station station) {
        receivers.forEach(receiver -> receiver.finished(station));
    }
}

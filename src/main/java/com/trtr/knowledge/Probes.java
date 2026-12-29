package com.trtr.knowledge;

import java.util.List;
import java.util.OptionalDouble;
import java.util.concurrent.CopyOnWriteArrayList;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * 比重计、石蕊、温度计、高温计对着方块读数时问谁（docs/022 仪器）。流体、溶液模块在这里登记自己的容器：
 *
 * <pre>
 * Probes.registerDensity((level, pos) -> level.getBlockEntity(pos) instanceof VatBlockEntity vat
 *         ? OptionalDouble.of(vat.density()) : OptionalDouble.empty());
 * </pre>
 *
 * 密度单位 g/cm³；酸碱度为 pH；温度为 K。先登记的先问，第一个有读数的算数。
 */
public final class Probes {
    public interface Probe {
        OptionalDouble read(Level level, BlockPos pos);
    }

    private static final List<Probe> DENSITY = new CopyOnWriteArrayList<>();
    private static final List<Probe> ACIDITY = new CopyOnWriteArrayList<>();
    private static final List<Probe> TEMPERATURE = new CopyOnWriteArrayList<>();

    public static void registerDensity(Probe probe) {
        DENSITY.add(0, probe);
    }

    public static void registerAcidity(Probe probe) {
        ACIDITY.add(0, probe);
    }

    public static void registerTemperature(Probe probe) {
        TEMPERATURE.add(0, probe);
    }

    public static OptionalDouble density(Level level, BlockPos pos) {
        return first(DENSITY, level, pos);
    }

    public static OptionalDouble acidity(Level level, BlockPos pos) {
        return first(ACIDITY, level, pos);
    }

    public static OptionalDouble temperature(Level level, BlockPos pos) {
        return first(TEMPERATURE, level, pos);
    }

    /** 石蕊只分三档：pH &lt; 6 变红，&gt; 8 变蓝，其间不变色。返回语言键后缀。 */
    public static String litmus(double ph) {
        return ph < 6 ? "red" : ph > 8 ? "blue" : "unchanged";
    }

    private static OptionalDouble first(List<Probe> probes, Level level, BlockPos pos) {
        for (Probe probe : probes) {
            OptionalDouble value = probe.read(level, pos);
            if (value.isPresent()) return value;
        }
        return OptionalDouble.empty();
    }

    private Probes() {}
}

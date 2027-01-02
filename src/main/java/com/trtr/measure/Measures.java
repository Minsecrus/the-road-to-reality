package com.trtr.measure;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 仪器问真值的唯一一处。手持仪器、传感器、调节器、表头都从这里读，设备只管报（{@link Measured}）。
 * 没有方块实体的东西（河水、耕地、烧热的岩面、冰）由各模块登记一个 {@link Source}。
 */
public final class Measures {
    /** 世界里某处的一个量；不归它管的返回 NaN。 */
    @FunctionalInterface
    public interface Source {
        double measure(Level level, BlockPos pos, Quantity quantity);
    }

    private static final List<Source> SOURCES = new CopyOnWriteArrayList<>();

    /** 扩展点：后登记的先问。 */
    public static void register(Source source) {
        SOURCES.addFirst(source);
    }

    /** pos 处这个量此刻的真值；没加载、量不到返回 NaN。side 是仪器贴着设备的哪一面，不分面时给 null。 */
    public static double truth(@Nullable Level level, BlockPos pos, Quantity quantity, @Nullable Direction side) {
        if (level == null || !level.isLoaded(pos)) return Double.NaN;
        BlockEntity entity = level.getBlockEntity(pos);
        double reported = reported(entity, quantity, side);
        if (!Double.isNaN(reported)) return reported;
        for (Source source : SOURCES) {
            double value = source.measure(level, pos, quantity);
            if (!Double.isNaN(value)) return value;
        }
        // Anything a comparator can read has a fullness: a chest, a hopper, a composter. Sixteen steps of it.
        if (quantity == Quantity.LEVEL && !anyOf(entity)) {
            BlockState state = level.getBlockState(pos);
            if (state.hasAnalogOutputSignal()) return 100.0 * state.getAnalogOutputSignal(level, pos) / 15;
        }
        return Double.NaN;
    }

    private static boolean anyOf(@Nullable BlockEntity entity) {
        return entity instanceof Measured || entity instanceof Heated || entity instanceof Filled || entity instanceof Wired || entity instanceof Turning;
    }

    /** 设备自己报的；它的几样接口里谁有读数用谁的。 */
    private static double reported(@Nullable BlockEntity entity, Quantity quantity, @Nullable Direction side) {
        if (entity instanceof Measured device && device.quantities(side).contains(quantity)) return device.measure(quantity, side);
        if (entity instanceof Heated hot && quantity == Quantity.TEMPERATURE) return hot.measuredK(side);
        if (entity instanceof Filled tank && (LIQUOR.contains(quantity) || Filled.weighs(quantity, side))) return Filled.measure(tank, quantity, side);
        if (entity instanceof Wired wired) {
            return switch (quantity) {
                case VOLTAGE -> wired.measuredVolts();
                case CURRENT -> wired.measuredAmperes();
                case FREQUENCY -> wired.measuredHertz() > 0 ? wired.measuredHertz() : Double.NaN;
                case POWER -> wired.measuredWatts();
                case LEAKAGE -> wired.measuredLeakage();
                case ENERGY -> wired.measuredJoules();
                default -> turning(entity, quantity);
            };
        }
        return turning(entity, quantity);
    }

    private static double turning(@Nullable BlockEntity entity, Quantity quantity) {
        if (!(entity instanceof Turning machine)) return Double.NaN;
        return switch (quantity) {
            case POWER -> machine.measuredShaftWatts();
            case SPEED -> machine.measuredRpm();
            case TORQUE -> machine.measuredTorque();
            case VIBRATION -> machine.measuredVibration();
            default -> Double.NaN;
        };
    }

    private static final Set<Quantity> LIQUOR = Set.of(Quantity.LEVEL, Quantity.TEMPERATURE, Quantity.DENSITY, Quantity.ACIDITY);
    private static final Set<Quantity> LINE = Set.of(Quantity.VOLTAGE, Quantity.CURRENT, Quantity.POWER);

    /** 设备说自己有这一项，哪怕此刻没有读数。 */
    private static boolean offers(@Nullable BlockEntity entity, Quantity quantity, @Nullable Direction side) {
        return entity instanceof Measured device && device.quantities(side).contains(quantity)
                || entity instanceof Heated && quantity == Quantity.TEMPERATURE || entity instanceof Filled && (LIQUOR.contains(quantity) || Filled.weighs(quantity, side))
                || entity instanceof Wired && LINE.contains(quantity);
    }

    /** 现场从这一面量得到哪些量：设备报的在前，此刻没有读数的也算（空罐子照样有液位这一项）。要化验才知道的不在内。 */
    public static List<Quantity> quantities(@Nullable Level level, BlockPos pos, @Nullable Direction side) {
        if (level == null || !level.isLoaded(pos)) return List.of();
        BlockEntity entity = level.getBlockEntity(pos);
        Set<Quantity> found = EnumSet.noneOf(Quantity.class);
        for (Quantity quantity : Quantity.onSite()) {
            if (offers(entity, quantity, side) || !Double.isNaN(truth(level, pos, quantity, side))) found.add(quantity);
        }
        return new ArrayList<>(found);
    }

    /** 用一件仪器量一次。zero 是这件仪器自己的零点偏差。 */
    public static Gauge.Reading read(Level level, BlockPos pos, Quantity quantity, @Nullable Direction side, Gauge gauge, double zero) {
        return gauge.read(truth(level, pos, quantity, side), zero, level.getRandom().nextGaussian());
    }

    private Measures() {}
}

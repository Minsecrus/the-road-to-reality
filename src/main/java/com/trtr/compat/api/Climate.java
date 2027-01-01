package com.trtr.compat.api;

import java.util.Objects;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * 气候接缝：水轮封冻、冷脆、风车阵风都从这里问"这里现在冷不冷"；要问几度，用 {@code fluid.Atmosphere}，
 * 它把 {@link #seasonK} 算在里面。两边是同一把尺：封冻的界线就是年均 272 K（{@code process.AirTemperature}）。
 * 默认实现只看群系（冷到会下雪），与接缝出现之前的行为相同；季节模组接入时换掉实现。
 * 这个包里不出现任何第三方类型。
 */
public final class Climate {
    public interface Service {
        /** 露天水面封冻、含磷铁冷脆。 */
        boolean isFreezing(Level level, BlockPos pos);

        /** 现在是否冬季。 */
        boolean isWinter(Level level, BlockPos pos);

        /** 风车功率的季节系数。 */
        default double windFactor(Level level, BlockPos pos) {
            return 1.0;
        }

        /** 现在这个季节比全年平均高低几度，K。没有季节系统就是 0。 */
        default double seasonK(Level level, BlockPos pos) {
            return 0;
        }

        /** 实现的名字，诊断和测试用。 */
        default String name() {
            return "default";
        }
    }

    /** 没有季节系统时：终年寒冷的群系封冻，也只有那里算冬季。 */
    public static final Service DEFAULT = new Service() {
        @Override
        public boolean isFreezing(Level level, BlockPos pos) {
            return coldBiome(level, pos);
        }

        @Override
        public boolean isWinter(Level level, BlockPos pos) {
            return coldBiome(level, pos);
        }
    };

    private static volatile Service service = DEFAULT;

    /** 群系冷到会下雪（原版判据）。 */
    public static boolean coldBiome(Level level, BlockPos pos) {
        return level.getBiome(pos).value().coldEnoughToSnow(pos);
    }

    public static boolean isFreezing(Level level, BlockPos pos) {
        return service.isFreezing(level, pos);
    }

    public static boolean isWinter(Level level, BlockPos pos) {
        return service.isWinter(level, pos);
    }

    public static double windFactor(Level level, BlockPos pos) {
        return service.windFactor(level, pos);
    }

    public static double seasonK(Level level, BlockPos pos) {
        return service.seasonK(level, pos);
    }

    public static Service get() {
        return service;
    }

    public static void set(Service replacement) {
        service = Objects.requireNonNull(replacement);
    }

    private Climate() {}
}

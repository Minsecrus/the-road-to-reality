package com.trtr.dressing;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * 排放的出口（docs/019 焙烧、018 污染）：堆烧的 SO2 从这里报出去。
 * 污染、大气模块还没有落地，默认什么都不做，只记一个累计数；届时用 {@link #setSink} 接上。
 */
public final class Emissions {
    public interface Sink {
        void release(Level level, BlockPos pos, String substanceId, double mol);
    }

    private static final Sink NONE = (level, pos, substanceId, mol) -> { };
    private static volatile Sink sink = NONE;
    private static final Map<String, Double> TOTALS = new ConcurrentHashMap<>();

    /** 污染模块接管排放。传 null 恢复为不处理。 */
    public static void setSink(Sink next) {
        sink = next == null ? NONE : next;
    }

    /** 在 pos 处向大气放出 mol 摩尔的某种物质。 */
    public static void release(Level level, BlockPos pos, String substanceId, double mol) {
        if (mol <= 0 || level == null || level.isClientSide()) {
            return;
        }
        TOTALS.merge(substanceId, mol, Double::sum);
        sink.release(level, pos, substanceId, mol);
    }

    /** 开服以来某种物质的累计排放量（mol）。调试和测试用。 */
    public static double total(String substanceId) {
        return TOTALS.getOrDefault(substanceId, 0.0);
    }

    private Emissions() {}
}

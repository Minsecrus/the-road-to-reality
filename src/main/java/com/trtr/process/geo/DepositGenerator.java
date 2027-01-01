package com.trtr.process.geo;

import com.trtr.process.Ores;

/**
 * 把矿床写进一块区域（通常是一个区块）。只通过 {@link BlockSink} 接触世界，
 * 所以同一段代码既跑在世界生成里，也跑在单元测试的内存方块表上。
 */
public final class DepositGenerator {
    /** 世界的抽象：能查地面高度、判断可否替换、放方块。 */
    public interface BlockSink {
        int minY();

        /** 该柱地面以上第一格空气的 y（树、水不算地面）。 */
        int surfaceY(int x, int z);

        /** 这一格现在的方块是否允许被该矿床替换（围岩或矿床额外列出的方块）。 */
        boolean canReplace(int x, int y, int z, DepositType type);

        /** 放矿石方块；方块没有品位状态时忽略 grade。 */
        void place(int x, int y, int z, String block, Ores.Grade grade);

        /** 这座矿床已经被人挖掉了几成，0～1。生成区块的线程会问，答的人自己保证不碰存档。 */
        default double worked(DepositInstance deposit) {
            return 0;
        }

        /** 在地面上放一个地表迹象（转石、指示植物）；放不下返回 false。 */
        boolean placeOnSurface(int x, int z, String block);
    }

    public record Stats(int ore, int accessory, int indicators) {
        public Stats plus(Stats other) {
            return new Stats(ore + other.ore, accessory + other.accessory, indicators + other.indicators);
        }
    }

    /** 采空区回填用的废石。 */
    static final String BACKFILL = "trtr:waste_rock";
    /** 一间采房四格见方；为了看得出来是人挖的，不是零星少了几块。 */
    private static final int ROOM = 2;

    /**
     * 这一格在不在采空了的采房里。早年采矿是房柱法：一间一间地挖，中间留下矿柱，挖空的拿废石填上。
     * 哪几间先挖由矿床的种子定，所以挖得多了只会多几间，先后生成的区块接得上。
     */
    public static boolean workedOut(DepositInstance deposit, double share, int x, int y, int z) {
        return share > 0 && GeoNoise.unit(deposit.seed() ^ 0x5EA3L, x >> ROOM, y >> ROOM, z >> ROOM) < share;
    }

    /** 在 [minX, maxX] × [minZ, maxZ] 内生成这处矿床落进来的部分。 */
    public static Stats generate(DepositInstance deposit, int minX, int minZ, int maxX, int maxZ, BlockSink sink) {
        DepositType type = deposit.type();
        int ore = 0;
        int accessory = 0;
        int indicators = 0;
        double worked = sink.worked(deposit);
        int fromX = Math.max(minX, deposit.minX());
        int toX = Math.min(maxX, deposit.maxX());
        int fromZ = Math.max(minZ, deposit.minZ());
        int toZ = Math.min(maxZ, deposit.maxZ());
        for (int x = fromX; x <= toX; x++) {
            for (int z = fromZ; z <= toZ; z++) {
                if (!deposit.columnMayContain(x, z)) continue;
                int surface = sink.surfaceY(x, z);
                int bottom = Math.max(sink.minY(), deposit.minY(surface));
                for (int y = deposit.maxY(surface); y >= bottom; y--) {
                    DepositInstance.Sample sample = deposit.sample(x, y, z, surface);
                    if (sample == null || !sink.canReplace(x, y, z, type)) continue;
                    if (workedOut(deposit, worked, x, y, z)) {
                        sink.place(x, y, z, BACKFILL, sample.grade());
                        continue;
                    }
                    sink.place(x, y, z, sample.block(), sample.grade());
                    if (sample.accessory()) accessory++;
                    else ore++;
                }
            }
        }
        indicators += scatter(deposit, type.floatStones(), 1, minX, minZ, maxX, maxZ, sink);
        indicators += scatter(deposit, type.plant(), 2, minX, minZ, maxX, maxZ, sink);
        return new Stats(ore, accessory, indicators);
    }

    /** 某一格地表出现迹象的概率：矿体正上方最密，向外衰减；下坡方向比上坡方向多（转石是滚下去的）。 */
    public static double indicatorChance(DepositType.Indicator indicator, double distance, boolean downslope) {
        if (distance > indicator.radius()) return 0;
        double falloff = indicator.radius() <= 0 ? 1 : 1 - distance / (indicator.radius() + 1.0);
        return indicator.density() * falloff * falloff * (downslope ? 1.0 : 0.35);
    }

    private static int scatter(DepositInstance deposit, DepositType.Indicator indicator, int salt,
            int minX, int minZ, int maxX, int maxZ, BlockSink sink) {
        if (indicator == null) return 0;
        int placed = 0;
        int reach = deposit.type().reach();
        for (int x = Math.max(minX, deposit.x() - reach); x <= Math.min(maxX, deposit.x() + reach); x++) {
            for (int z = Math.max(minZ, deposit.z() - reach); z <= Math.min(maxZ, deposit.z() + reach); z++) {
                double distance = deposit.horizontalDistance(x, z);
                if (distance > indicator.radius()) continue;
                double roll = GeoNoise.unit(deposit.seed() + 1000 + salt, x, z);
                if (roll >= indicator.density()) continue; // 上限是 density，先用它粗筛，省掉大多数地面高度查询
                boolean downslope = sink.surfaceY(x, z) <= deposit.surfaceY() + 1;
                if (roll < indicatorChance(indicator, distance, downslope) && sink.placeOnSurface(x, z, indicator.block())) {
                    placed++;
                }
            }
        }
        return placed;
    }

    private DepositGenerator() {}
}

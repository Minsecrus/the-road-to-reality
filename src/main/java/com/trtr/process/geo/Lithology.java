package com.trtr.process.geo;

import com.trtr.process.geo.RockType.RockClass;

/**
 * 岩性省（docs/015 岩石）。两层低频场：第一层把世界划成 300～600 格的省并定岩类，
 * 第二层在省内定亚类；沉积岩、火山岩和变质岩在省内再按倾斜的地层成层交替。
 * 只依赖种子和坐标，所以相邻区块、重新生成和单元测试得到同一结果。
 */
public final class Lithology {
    /** 省的平均尺寸（格）。 */
    public static final int CELL = 420;
    private static final double WARP = 70;

    public record Province(long id, RockClass rockClass, RockType primary, double tiltX, double tiltZ) {}

    /** 一根竖直柱上的岩性：省和地层偏移只算一次，逐格查询只剩一次散列。 */
    public final class Column {
        private final Province province;
        private final double offset;

        private Column(Province province, double offset) {
            this.province = province;
            this.offset = offset;
        }

        public Province province() {
            return province;
        }

        public RockType rockAt(int y) {
            return switch (province.rockClass()) {
                case PLUTONIC, WEATHERED -> province.primary();
                case CLASTIC -> clastic(stratum(y, 10));
                case CHEMICAL -> banded(stratum(y, 16), 0.60, RockType.LIMESTONE, RockType.DOLOMITE, RockType.SHALE);
                case VOLCANIC -> banded(stratum(y, 14), 0.60, RockType.ANDESITE, RockType.BASALT, RockType.TUFF);
                case METAMORPHIC -> banded(stratum(y, 22), 0.65, RockType.SLATE, RockType.SCHIST, RockType.QUARTZITE, RockType.MARBLE);
            };
        }

        private double stratum(int y, int thickness) {
            return GeoNoise.unit(province.id(), GeoNoise.floor((y + offset) / thickness), thickness);
        }

        private RockType clastic(double roll) {
            boolean red = province.primary() == RockType.RED_SANDSTONE;
            if (roll < 0.45) return province.primary();
            if (roll < 0.50) return red ? RockType.SANDSTONE : RockType.RED_SANDSTONE;
            return roll < 0.83 ? RockType.SHALE : RockType.CONGLOMERATE;
        }

        private RockType banded(double roll, double primaryShare, RockType... rocks) {
            if (roll < primaryShare) return province.primary();
            double step = (1 - primaryShare) / (rocks.length - 1);
            int index = (int) ((roll - primaryShare) / step);
            for (RockType rock : rocks) {
                if (rock == province.primary()) continue;
                if (index-- == 0) return rock;
            }
            return province.primary();
        }
    }

    private final long seed;

    public Lithology(long worldSeed) {
        this.seed = GeoNoise.mix(worldSeed ^ 0x4C6974686F6CL);
    }

    public Province provinceAt(int x, int z) {
        double wx = x + WARP * GeoNoise.fbm2(seed + 1, x / 180.0, z / 180.0);
        double wz = z + WARP * GeoNoise.fbm2(seed + 2, x / 180.0, z / 180.0);
        int cellX = GeoNoise.floor(wx / CELL);
        int cellZ = GeoNoise.floor(wz / CELL);
        double best = Double.MAX_VALUE;
        long bestId = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                long id = GeoNoise.hash(seed, cellX + dx, cellZ + dz);
                double px = (cellX + dx + 0.15 + 0.7 * GeoNoise.unit(id)) * CELL;
                double pz = (cellZ + dz + 0.15 + 0.7 * GeoNoise.unit(GeoNoise.mix(id + 1))) * CELL;
                double distance = (px - wx) * (px - wx) + (pz - wz) * (pz - wz);
                if (distance < best) {
                    best = distance;
                    bestId = id;
                }
            }
        }
        return province(bestId);
    }

    public Column column(int x, int z) {
        Province province = provinceAt(x, z);
        double offset = province.tiltX() * x + province.tiltZ() * z + 5 * GeoNoise.value2(seed + 3, x / 70.0, z / 70.0);
        return new Column(province, offset);
    }

    public RockType rockAt(int x, int y, int z) {
        return column(x, z).rockAt(y);
    }

    private static Province province(long id) {
        double classRoll = GeoNoise.unit(GeoNoise.mix(id + 2));
        double subRoll = GeoNoise.unit(GeoNoise.mix(id + 3));
        RockClass rockClass;
        RockType primary;
        if (classRoll < 0.26) {
            rockClass = RockClass.CLASTIC;
            primary = subRoll < 0.25 ? RockType.RED_SANDSTONE : RockType.SANDSTONE;
        } else if (classRoll < 0.44) {
            rockClass = RockClass.CHEMICAL;
            primary = subRoll < 0.65 ? RockType.LIMESTONE : RockType.DOLOMITE;
        } else if (classRoll < 0.62) {
            rockClass = RockClass.PLUTONIC;
            // 辉长岩那一段分出一半给蛇纹岩（蚀变的超基性岩体）：花岗岩、闪长岩省不变，
            // 铬铁矿和硫化镍矿两种岩石都认，总面积也不变
            primary = subRoll < 0.5 ? RockType.GRANITE : subRoll < 0.8 ? RockType.DIORITE
                    : subRoll < 0.9 ? RockType.GABBRO : RockType.SERPENTINITE;
        } else if (classRoll < 0.80) {
            rockClass = RockClass.VOLCANIC;
            primary = subRoll < 0.45 ? RockType.ANDESITE : subRoll < 0.8 ? RockType.BASALT : RockType.TUFF;
        } else {
            rockClass = RockClass.METAMORPHIC;
            primary = subRoll < 0.3 ? RockType.SLATE : subRoll < 0.6 ? RockType.SCHIST
                    : subRoll < 0.85 ? RockType.QUARTZITE : RockType.MARBLE;
        }
        double tiltX = (GeoNoise.unit(GeoNoise.mix(id + 4)) - 0.5) * 0.3;
        double tiltZ = (GeoNoise.unit(GeoNoise.mix(id + 5)) - 0.5) * 0.3;
        return new Province(id, rockClass, primary, tiltX, tiltZ);
    }
}

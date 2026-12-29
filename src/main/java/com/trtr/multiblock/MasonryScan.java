package com.trtr.multiblock;

import java.util.List;

/**
 * 一次自由砌筑扫描的结果（docs/025）。不可变。失败时 failure != NONE，几何量为 0，
 * failureAt 指向出问题的那一格（漏气处、不合格壁材），供核心部件显示。
 */
public record MasonryScan(
        Failure failure, Pos failureAt, Pos seed,
        int volume, int height, int widthX, int widthZ, int crossSection, List<Integer> layerAreas,
        int openings, int mouthArea, int wallCount, int surfaceArea,
        double minRatingK, Cell.Lining lining, boolean mortared, boolean doubleWalled,
        Pos min, Pos max, List<Pos> interior, List<Pos> walls) {

    public enum Failure {
        NONE,
        /** 核心旁边没有空格可作内膛。 */
        NO_INTERIOR,
        /** 内膛没有封闭：洪泛漏到了外面。 */
        NOT_ENCLOSED,
        /** 围住内膛的方块里有不带耐温等级的，或低于设备要求的等级。 */
        WALL_NOT_RATED,
        /** 内膛超过尺寸上限。 */
        TOO_LARGE,
        /** 设备要求砂浆砌筑而壁上有干砌的方块。 */
        NOT_MORTARED;

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public record Pos(int x, int y, int z) {
        public Pos offset(int dx, int dy, int dz) {
            return new Pos(x + dx, y + dy, z + dz);
        }
    }

    public boolean valid() {
        return failure == Failure.NONE;
    }

    /** 顶部敞口（竖窑的装料口）。 */
    public boolean openTop() {
        return mouthArea > 0;
    }

    /** 开口总数：壁上的开口部件 + 敞开的顶口（算一个）。 */
    public int totalOpenings() {
        return openings + (openTop() ? 1 : 0);
    }

    /** 结构包围盒（含壁，失败时为搜索范围）是否包含该格：用于判断一次方块更新是否让缓存失效。 */
    public boolean watches(int x, int y, int z) {
        return x >= min.x() && x <= max.x() && y >= min.y() && y <= max.y() && z >= min.z() && z <= max.z();
    }

    static MasonryScan failed(Failure failure, Pos at, Pos seed, Pos min, Pos max) {
        return new MasonryScan(failure, at, seed, 0, 0, 0, 0, 0, List.of(), 0, 0, 0, 0, 0, Cell.Lining.NEUTRAL,
                false, false, min, max, List.of(), List.of());
    }
}

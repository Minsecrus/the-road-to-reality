package com.trtr.multiblock;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.trtr.multiblock.MasonryScan.Failure;
import com.trtr.multiblock.MasonryScan.Pos;

/**
 * 自由砌筑扫描（docs/018、023、025）：从核心旁的一个空格向内洪泛，找出由合格壁材围成的封闭内膛，
 * 算出容积、高度、截面、开口、壁材最低耐温、酸碱性、是否砂浆砌筑、是否双层壁。
 * 纯几何，只通过 {@link CellLookup} 读世界。
 *
 * 敞口竖窑：allowOpenTop 时，若不封顶的洪泛漏气，就从高到低给内膛加一个"虚拟盖子"，
 * 取仍然封闭的最高一层作为窑口；盖子以上的空气不算内膛。
 */
public final class MasonryScanner {
    public static final int MAX_WIDTH = 11;
    public static final int MAX_HEIGHT = 16;
    private static final int[][] SIDES = {{0, 1, 0}, {0, -1, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}};

    /**
     * @param maxWidth      内膛水平方向上限（两个方向都是）
     * @param maxHeight     内膛高度上限
     * @param allowOpenTop  允许顶部敞口（竖窑、石灰窑）
     * @param minRatingK    设备要求的最低壁材耐温；0 表示有等级即可
     * @param requireMortar 是否必须砂浆砌筑
     */
    public record Options(int maxWidth, int maxHeight, boolean allowOpenTop, double minRatingK, boolean requireMortar) {
        public static Options closed() {
            return new Options(MAX_WIDTH, MAX_HEIGHT, false, 0, false);
        }

        public static Options shaft() {
            return new Options(MAX_WIDTH, MAX_HEIGHT, true, 0, false);
        }

        public Options withMinRating(double ratingK) {
            return new Options(maxWidth, maxHeight, allowOpenTop, ratingK, requireMortar);
        }

        public Options withMortarRequired(boolean required) {
            return new Options(maxWidth, maxHeight, allowOpenTop, minRatingK, required);
        }

        public Options withLimits(int width, int height) {
            return new Options(width, height, allowOpenTop, minRatingK, requireMortar);
        }
    }

    /** 依次尝试各个种子格，返回第一个成功的结果；都不成功则返回第一个有内膛的失败（种子按优先级排列）。 */
    public static MasonryScan scan(CellLookup world, List<Pos> seeds, Options options) {
        MasonryScan last = null;
        for (Pos seed : seeds) {
            MasonryScan result = scan(world, seed, options);
            if (result.valid()) {
                return result;
            }
            if (last == null || last.failure() == Failure.NO_INTERIOR) {
                last = result;
            }
        }
        if (last == null) {
            Pos origin = new Pos(0, 0, 0);
            return MasonryScan.failed(Failure.NO_INTERIOR, origin, origin, origin, origin);
        }
        return last;
    }

    public static MasonryScan scan(CellLookup world, Pos seed, Options options) {
        int reachXZ = options.maxWidth() + 1;
        int reachY = options.maxHeight() + 1;
        Pos searchMin = seed.offset(-reachXZ - 1, -reachY - 1, -reachXZ - 1);
        Pos searchMax = seed.offset(reachXZ + 1, reachY + 1, reachXZ + 1);
        if (world.at(seed.x(), seed.y(), seed.z()).kind() != Cell.Kind.OPEN) {
            return MasonryScan.failed(Failure.NO_INTERIOR, seed, seed, searchMin, searchMax);
        }
        Fill fill = fill(world, seed, options, Integer.MAX_VALUE);
        if (fill.leak != null && options.allowOpenTop()) {
            for (int lid = seed.y() + options.maxHeight() - 1; lid >= seed.y(); lid--) {
                Fill capped = fill(world, seed, options, lid);
                if (capped.leak == null) {
                    fill = capped;
                    break;
                }
            }
        }
        if (fill.leak != null) {
            return MasonryScan.failed(Failure.NOT_ENCLOSED, fill.leak, seed, searchMin, searchMax);
        }
        return measure(world, seed, options, fill, searchMin, searchMax);
    }

    private static final class Fill {
        final Set<Pos> cells = new LinkedHashSet<>();
        Pos leak;
        int lid;
    }

    /** 六向洪泛；lid 以上的格子不进入。越出搜索范围即为漏气。 */
    private static Fill fill(CellLookup world, Pos seed, Options options, int lid) {
        Fill fill = new Fill();
        fill.lid = lid;
        int reachXZ = options.maxWidth() + 1;
        int reachY = options.maxHeight() + 1;
        ArrayDeque<Pos> queue = new ArrayDeque<>();
        queue.add(seed);
        fill.cells.add(seed);
        while (!queue.isEmpty()) {
            Pos at = queue.poll();
            for (int[] side : SIDES) {
                Pos next = at.offset(side[0], side[1], side[2]);
                if (next.y() > lid || fill.cells.contains(next)) {
                    continue;
                }
                if (world.at(next.x(), next.y(), next.z()).kind() != Cell.Kind.OPEN) {
                    continue;
                }
                if (Math.abs(next.x() - seed.x()) > reachXZ || Math.abs(next.z() - seed.z()) > reachXZ
                        || Math.abs(next.y() - seed.y()) > reachY) {
                    fill.leak = next;
                    return fill;
                }
                fill.cells.add(next);
                queue.add(next);
            }
        }
        return fill;
    }

    private static MasonryScan measure(CellLookup world, Pos seed, Options options, Fill fill, Pos searchMin, Pos searchMax) {
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (Pos cell : fill.cells) {
            minX = Math.min(minX, cell.x());
            minY = Math.min(minY, cell.y());
            minZ = Math.min(minZ, cell.z());
            maxX = Math.max(maxX, cell.x());
            maxY = Math.max(maxY, cell.y());
            maxZ = Math.max(maxZ, cell.z());
        }
        int widthX = maxX - minX + 1, widthZ = maxZ - minZ + 1, height = maxY - minY + 1;
        if (widthX > options.maxWidth() || widthZ > options.maxWidth() || height > options.maxHeight()) {
            return MasonryScan.failed(Failure.TOO_LARGE, seed, seed, searchMin, searchMax);
        }
        int[] layers = new int[height];
        Set<Pos> walls = new LinkedHashSet<>();
        Set<Pos> openings = new HashSet<>();
        Set<Pos> mouth = new HashSet<>();
        int surface = 0;
        boolean doubleWalled = true;
        Pos unrated = null;
        for (Pos cell : fill.cells) {
            layers[cell.y() - minY]++;
            for (int[] side : SIDES) {
                Pos next = cell.offset(side[0], side[1], side[2]);
                if (fill.cells.contains(next)) {
                    continue;
                }
                surface++;
                Cell found = world.at(next.x(), next.y(), next.z());
                switch (found.kind()) {
                    case OPEN -> mouth.add(next); // only possible above the lid
                    case OPENING -> openings.add(next);
                    case SOLID -> {
                        if (options.allowOpenTop() && side[1] == 1 && cell.y() == maxY && found.isHopper()) mouth.add(next);
                        else unrated = unrated == null ? next : unrated;
                    }
                    case WALL -> {
                        walls.add(next);
                        if (world.at(next.x() + side[0], next.y() + side[1], next.z() + side[2]).kind() != Cell.Kind.WALL) {
                            doubleWalled = false;
                        }
                    }
                }
            }
        }
        if (unrated != null) {
            return MasonryScan.failed(Failure.WALL_NOT_RATED, unrated, seed, searchMin, searchMax);
        }
        double minRating = Double.POSITIVE_INFINITY;
        boolean mortared = true, acidic = false, basic = false;
        Pos weakest = null, dry = null;
        for (Pos wall : walls) {
            Cell cell = world.at(wall.x(), wall.y(), wall.z());
            if (cell.isCore()) {
                continue;
            }
            if (cell.ratingK() < minRating) {
                minRating = cell.ratingK();
                weakest = wall;
            }
            if (!cell.mortared()) {
                mortared = false;
                dry = dry == null ? wall : dry;
            }
            acidic |= cell.lining() == Cell.Lining.ACIDIC;
            basic |= cell.lining() == Cell.Lining.BASIC;
        }
        if (weakest == null) {
            // Nothing but the core and openings around the cavity: not a furnace.
            return MasonryScan.failed(Failure.WALL_NOT_RATED, seed, seed, searchMin, searchMax);
        }
        if (minRating < options.minRatingK()) {
            return MasonryScan.failed(Failure.WALL_NOT_RATED, weakest, seed, searchMin, searchMax);
        }
        if (options.requireMortar() && !mortared) {
            return MasonryScan.failed(Failure.NOT_MORTARED, dry, seed, searchMin, searchMax);
        }
        Cell.Lining lining = acidic == basic ? Cell.Lining.NEUTRAL : acidic ? Cell.Lining.ACIDIC : Cell.Lining.BASIC;
        int widest = 0;
        List<Integer> layerAreas = new ArrayList<>();
        for (int area : layers) {
            layerAreas.add(area);
            widest = Math.max(widest, area);
        }
        return new MasonryScan(Failure.NONE, null, seed, fill.cells.size(), height, widthX, widthZ, widest,
                List.copyOf(layerAreas), openings.size(), mouth.size(), walls.size(), surface, minRating, lining, mortared,
                doubleWalled, new Pos(minX - 2, minY - 2, minZ - 2), new Pos(maxX + 2, maxY + 2, maxZ + 2),
                List.copyOf(fill.cells), List.copyOf(walls));
    }

    private MasonryScanner() {}
}

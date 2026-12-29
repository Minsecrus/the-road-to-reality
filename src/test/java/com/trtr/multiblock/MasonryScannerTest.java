package com.trtr.multiblock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.trtr.multiblock.MasonryScan.Failure;
import com.trtr.multiblock.MasonryScan.Pos;
import com.trtr.multiblock.MasonryScanner.Options;
import org.junit.jupiter.api.Test;

/** 自由砌筑扫描（docs/018、025）：纯几何，不需要 Minecraft。 */
class MasonryScannerTest {
    private static final Cell BRICK = Cell.wall(RefractoryTier.TIER_2, Cell.Lining.ACIDIC, false);
    private static final Cell MORTARED = Cell.wall(RefractoryTier.TIER_2, Cell.Lining.ACIDIC, true);
    private static final Cell FIREBRICK = Cell.wall(RefractoryTier.TIER_3, Cell.Lining.ACIDIC, false);
    private static final Cell MAGNESIA = Cell.wall(RefractoryTier.TIER_5, Cell.Lining.BASIC, false);
    private static final Pos SEED = new Pos(0, 0, 0);

    /** 一个小世界：没放东西的地方都是空气。 */
    private static final class World implements CellLookup {
        final Map<Pos, Cell> cells = new HashMap<>();

        @Override
        public Cell at(int x, int y, int z) {
            return cells.getOrDefault(new Pos(x, y, z), Cell.OPEN);
        }

        void set(int x, int y, int z, Cell cell) {
            cells.put(new Pos(x, y, z), cell);
        }

        /** 用壁材包住一个 [x0..x1]×[y0..y1]×[z0..z1] 的内膛（一层厚，含顶和底；roof=false 时不封顶）。 */
        World box(int x0, int y0, int z0, int x1, int y1, int z1, Cell wall, boolean roof) {
            for (int x = x0 - 1; x <= x1 + 1; x++) {
                for (int y = y0 - 1; y <= y1 + 1; y++) {
                    for (int z = z0 - 1; z <= z1 + 1; z++) {
                        boolean inside = x >= x0 && x <= x1 && y >= y0 && y <= y1 && z >= z0 && z <= z1;
                        boolean lid = y == y1 + 1;
                        // Only the faces count: skip edges and corners so that a missing corner is not a leak.
                        int outside = (x < x0 || x > x1 ? 1 : 0) + (y < y0 || y > y1 ? 1 : 0) + (z < z0 || z > z1 ? 1 : 0);
                        if (!inside && outside == 1 && (roof || !lid)) {
                            set(x, y, z, wall);
                        }
                    }
                }
            }
            return this;
        }
    }

    private static MasonryScan closed(World world) {
        return MasonryScanner.scan(world, SEED, Options.closed());
    }

    private static MasonryScan shaft(World world) {
        return MasonryScanner.scan(world, SEED, Options.shaft());
    }

    @Test
    void ratedTemperaturesFollowTheLiningTable() {
        double[] expected = {1350, 1500, 1850, 2000, 2100};
        for (RefractoryTier tier : RefractoryTier.values()) {
            assertEquals(expected[tier.ordinal()], tier.ratingK());
            assertEquals("refractory/tier_" + (tier.ordinal() + 1), tier.tagPath());
        }
    }

    @Test
    void closedChamberIsMeasured() {
        MasonryScan scan = closed(new World().box(0, 0, 0, 2, 1, 2, BRICK, true));
        assertTrue(scan.valid());
        assertEquals(18, scan.volume());
        assertEquals(2, scan.height());
        assertEquals(3, scan.widthX());
        assertEquals(3, scan.widthZ());
        assertEquals(9, scan.crossSection());
        assertEquals(List.of(9, 9), scan.layerAreas());
        assertEquals(2 * 9 + 4 * 6, scan.surfaceArea());
        assertEquals(42, scan.wallCount());
        assertEquals(0, scan.totalOpenings());
        assertFalse(scan.openTop());
        assertEquals(1500, scan.minRatingK());
        assertEquals(Cell.Lining.ACIDIC, scan.lining());
        assertFalse(scan.mortared());
        assertFalse(scan.doubleWalled());
    }

    @Test
    void openTopShaftNeedsTheShaftOption() {
        World world = new World().box(0, 0, 0, 0, 2, 0, BRICK, false);
        MasonryScan scan = shaft(world);
        assertTrue(scan.valid());
        assertEquals(3, scan.volume());
        assertEquals(3, scan.height());
        assertEquals(1, scan.crossSection());
        assertEquals(1, scan.mouthArea());
        assertTrue(scan.openTop());
        assertEquals(1, scan.totalOpenings());
        assertEquals(13, scan.wallCount());
        assertEquals(Failure.NOT_ENCLOSED, closed(world).failure());
    }

    @Test
    void shaftMouthIsTheHighestFullyWalledLayer() {
        // Walls four high on three sides, three high on the fourth: the cavity ends at the lower rim.
        World world = new World().box(0, 0, 0, 0, 3, 0, BRICK, false);
        world.cells.remove(new Pos(1, 3, 0));
        MasonryScan scan = shaft(world);
        assertTrue(scan.valid());
        assertEquals(3, scan.height());
    }

    @Test
    void missingWallBlockIsReportedAsNotEnclosed() {
        World world = new World().box(0, 0, 0, 2, 2, 2, BRICK, true);
        world.cells.remove(new Pos(-1, 1, 1));
        MasonryScan scan = closed(world);
        assertEquals(Failure.NOT_ENCLOSED, scan.failure());
        assertFalse(scan.valid());
        assertEquals(0, scan.volume());
        // With an open top allowed, the cavity simply ends below the gap: one layer high instead of three.
        MasonryScan pan = shaft(world);
        assertTrue(pan.valid());
        assertEquals(1, pan.height());
        assertEquals(9, pan.mouthArea());
        // A gap in the bottom layer, or a missing floor, cannot be explained away like that.
        world.cells.remove(new Pos(-1, 0, 1));
        assertEquals(Failure.NOT_ENCLOSED, shaft(world).failure());
        World floorless = new World().box(0, 0, 0, 0, 2, 0, BRICK, false);
        floorless.cells.remove(new Pos(0, -1, 0));
        assertEquals(Failure.NOT_ENCLOSED, shaft(floorless).failure());
    }

    @Test
    void unratedWallBlockIsReportedWithItsPosition() {
        World world = new World().box(0, 0, 0, 1, 1, 1, BRICK, true);
        world.set(2, 1, 0, Cell.SOLID);
        MasonryScan scan = closed(world);
        assertEquals(Failure.WALL_NOT_RATED, scan.failure());
        assertEquals(new Pos(2, 1, 0), scan.failureAt());
    }

    @Test
    void weakestWallSetsTheRatingAndDevicesMayDemandMore() {
        World world = new World().box(0, 0, 0, 1, 1, 1, FIREBRICK, true);
        assertEquals(1850, closed(world).minRatingK());
        world.set(-1, 0, 0, BRICK);
        assertEquals(1500, closed(world).minRatingK());
        MasonryScan strict = MasonryScanner.scan(world, SEED, Options.closed().withMinRating(1850));
        assertEquals(Failure.WALL_NOT_RATED, strict.failure());
        assertEquals(new Pos(-1, 0, 0), strict.failureAt());
        assertTrue(MasonryScanner.scan(world, SEED, Options.closed().withMinRating(1500)).valid());
    }

    @Test
    void mortarCountsOnlyWhenEveryWallBlockIsBonded() {
        World world = new World().box(0, 0, 0, 0, 2, 0, MORTARED, false);
        assertTrue(shaft(world).mortared());
        assertTrue(MasonryScanner.scan(world, SEED, Options.shaft().withMortarRequired(true)).valid());
        world.set(1, 1, 0, BRICK);
        assertFalse(shaft(world).mortared());
        MasonryScan strict = MasonryScanner.scan(world, SEED, Options.shaft().withMortarRequired(true));
        assertEquals(Failure.NOT_MORTARED, strict.failure());
        assertEquals(new Pos(1, 1, 0), strict.failureAt());
    }

    @Test
    void liningChemistryIsAcidicBasicOrMixed() {
        assertEquals(Cell.Lining.ACIDIC, closed(new World().box(0, 0, 0, 0, 0, 0, BRICK, true)).lining());
        World basic = new World().box(0, 0, 0, 0, 0, 0, MAGNESIA, true);
        assertEquals(Cell.Lining.BASIC, closed(basic).lining());
        assertEquals(2100, closed(basic).minRatingK());
        basic.set(1, 0, 0, FIREBRICK);
        assertEquals(Cell.Lining.NEUTRAL, closed(basic).lining());
    }

    @Test
    void secondCourseAllRoundMakesItDoubleWalled() {
        World world = new World().box(0, 0, 0, 0, 1, 0, BRICK, true);
        assertFalse(closed(world).doubleWalled());
        world.box(-1, -1, -1, 1, 2, 1, BRICK, true);
        // box() skips edges, so the inner shell is still there and now has a second course behind every face.
        new World();
        assertTrue(closed(world).doubleWalled());
        world.cells.remove(new Pos(2, 0, 0));
        assertFalse(closed(world).doubleWalled());
    }

    @Test
    void openingBlocksAndTheCoreAreWallsOfTheirOwnKind() {
        World world = new World().box(0, 0, 0, 0, 2, 0, MORTARED, false);
        world.set(1, 0, 0, Cell.OPENING);
        world.set(0, -1, 0, Cell.CORE);
        MasonryScan scan = shaft(world);
        assertTrue(scan.valid());
        assertEquals(1, scan.openings());
        assertEquals(2, scan.totalOpenings());
        assertEquals(1500, scan.minRatingK());
        assertTrue(scan.mortared());
        assertEquals(12, scan.wallCount());
    }

    @Test
    void sizeLimitIsElevenByElevenBySixteen() {
        assertTrue(closed(new World().box(0, 0, 0, 10, 0, 0, BRICK, true)).valid());
        assertEquals(Failure.TOO_LARGE, closed(new World().box(0, 0, 0, 11, 0, 0, BRICK, true)).failure());
        assertTrue(closed(new World().box(0, 0, 0, 0, 0, 10, BRICK, true)).valid());
        assertEquals(Failure.TOO_LARGE, closed(new World().box(0, 0, 0, 0, 0, 11, BRICK, true)).failure());
        assertTrue(closed(new World().box(0, 0, 0, 0, 15, 0, BRICK, true)).valid());
        assertEquals(Failure.TOO_LARGE, closed(new World().box(0, 0, 0, 0, 16, 0, BRICK, true)).failure());
        MasonryScan full = closed(new World().box(0, 0, 0, 10, 15, 10, BRICK, true));
        assertTrue(full.valid());
        assertEquals(11 * 11 * 16, full.volume());
        assertEquals(Failure.TOO_LARGE,
                MasonryScanner.scan(new World().box(0, 0, 0, 3, 0, 0, BRICK, true), SEED, Options.closed().withLimits(3, 3)).failure());
    }

    @Test
    void openAirIsNotEnclosedRatherThanTooLarge() {
        assertEquals(Failure.NOT_ENCLOSED, shaft(new World()).failure());
    }

    @Test
    void seedsAreTriedInOrder() {
        World world = new World().box(0, 0, 0, 0, 0, 0, BRICK, true);
        MasonryScan scan = MasonryScanner.scan(world, List.of(new Pos(0, -1, 0), new Pos(5, 5, 5), SEED), Options.closed());
        assertTrue(scan.valid());
        assertEquals(SEED, scan.seed());
        // Every seed is a wall: there is no cavity at all.
        assertEquals(Failure.NO_INTERIOR,
                MasonryScanner.scan(world, List.of(new Pos(0, -1, 0), new Pos(1, 0, 0)), Options.closed()).failure());
        // A cavity that leaks is reported in preference to "no cavity".
        assertEquals(Failure.NOT_ENCLOSED,
                MasonryScanner.scan(world, List.of(new Pos(5, 5, 5), new Pos(0, -1, 0)), Options.closed()).failure());
    }

    @Test
    void watchBoxCoversWallsAndASecondCourse() {
        MasonryScan scan = closed(new World().box(0, 0, 0, 2, 1, 2, BRICK, true));
        assertTrue(scan.watches(-1, 0, 0));
        assertTrue(scan.watches(4, 3, 4));
        assertTrue(scan.watches(-2, -2, -2));
        assertFalse(scan.watches(-3, 0, 0));
        assertFalse(scan.watches(0, 4, 0));
        // A failed scan watches the whole search range, so that completing the wall triggers a rescan.
        MasonryScan failed = shaft(new World());
        assertTrue(failed.watches(10, 10, 10));
        assertFalse(failed.watches(40, 0, 0));
    }
}
